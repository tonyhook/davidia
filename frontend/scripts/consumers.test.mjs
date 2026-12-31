import assert from 'node:assert/strict';
import { afterEach, test } from 'node:test';
import { setImmediate as settle } from 'node:timers/promises';

import '@angular/compiler';

import { BreakpointObserver } from '@angular/cdk/layout';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { DOCUMENT, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { BrowserTestingModule, platformBrowserTesting } from '@angular/platform-browser/testing';
import { ActivatedRoute } from '@angular/router';

import { of, Subject } from 'rxjs';

import { providePluginTranslations } from '../packages/admin/src/app/core/i18n/plugin-translations.ts';
import { tenantTranslations } from '../packages/admin/src/app/features/tenants/translations.ts';
import { activeLanguage, activeTenantId, requestErrors } from '../packages/plugin-api/src/index.ts';
import { importAdmin } from './import-admin.mjs';

const { Consumers } = await importAdmin('features/tenants/consumers.ts');

TestBed.initTestEnvironment(BrowserTestingModule, platformBrowserTesting());
afterEach(() => TestBed.resetTestingModule());

const user = { key: '1', display: 'before', enabled: true, values: {} };

function setup(t) {
  const tenant = signal(1);
  const closed = new Subject();
  const grants = new Subject();
  const dialogs = [];
  const pages = [];
  let items = [user];
  const http = {
    get(path, { params }) {
      if (path.endsWith('/consumer-access')) {
        return grants;
      }

      pages.push(params);
      const start = params.page * params.size;
      return of({
        fields: [],
        items: items.slice(start, start + params.size),
        total: items.length,
      });
    },
  };
  const dialog = {
    open(component, options) {
      dialogs.push(options.data);
      return { afterClosed: () => closed, close: () => closed.next() };
    },
  };
  const forms = { edit: async () => class Editor {} };

  TestBed.configureTestingModule({
    providers: [
      { provide: DOCUMENT, useValue: { querySelectorAll: () => [] } },
      { provide: HttpClient, useValue: http },
      { provide: MatDialog, useValue: dialog },
      { provide: MatSnackBar, useValue: { open() {} } },
      { provide: BreakpointObserver, useValue: { observe: () => of({ matches: false }) } },
      { provide: ActivatedRoute, useValue: { snapshot: { data: { kind: 'subject', forms } } } },
      { provide: activeTenantId, useValue: tenant },
      { provide: activeLanguage, useValue: signal('en') },
      { provide: requestErrors, useValue: { resolve: () => 'shared.request.errors.failed' } },
      providePluginTranslations('core', tenantTranslations),
    ],
  });
  const list = TestBed.runInInjectionContext(() => new Consumers());
  TestBed.tick();
  t.mock.timers.enable({ apis: ['setTimeout'] });

  return {
    list,
    tenant,
    closed,
    grants,
    dialogs,
    pages,
    forms,
    replace(rows) {
      items = rows;
    },
  };
}

test('a pending search cannot suppress the refresh after a plugin form closes', async (t) => {
  const { list, closed, dialogs, replace } = setup(t);
  await settle();
  list.filter('1');
  const edit = list.openForm('edit', user);
  await settle();
  t.mock.timers.tick(500);
  await settle();
  assert.equal(dialogs.length, 1);

  replace([{ ...user, display: 'after' }]);
  closed.next();
  await edit;
  await settle();
  assert.equal(list.rows()[0].display, 'after');
});

test('a delayed grant lookup still opens for the selected user during search', async (t) => {
  const { list, grants, dialogs } = setup(t);
  await settle();
  list.filter('1');
  const grant = list.grant(user);
  t.mock.timers.tick(500);
  await settle();
  grants.next({ user });
  await grant;
  assert.equal(dialogs.length, 1);
});

test('deleting the last user on a page reloads the last valid page with the current query', async (t) => {
  const { list, replace, pages } = setup(t);
  await settle();
  replace(Array(11).fill(user));
  list.filter('before');
  list.page({ pageIndex: 1, pageSize: 10 });
  await settle();

  replace(Array(10).fill(user));
  await list.refresh();
  assert.equal(list.index, 0);
  assert.equal(list.rows().length, 10);
  assert.equal(list.total(), 10);
  assert.equal(pages.at(-1).search, 'before');
});

test('an empty directory resets pagination without another request', async (t) => {
  const { list, replace, pages } = setup(t);
  await settle();
  replace([]);
  list.page({ pageIndex: 2, pageSize: 10 });
  await settle();

  assert.equal(pages.length, 2);
  assert.equal(list.index, 0);
  assert.equal(list.total(), 0);
  assert.deepEqual(list.rows(), []);
});

test('a late plugin form cannot open after leaving and reentering a tenant', async (t) => {
  const { list, tenant, dialogs, forms } = setup(t);
  await settle();
  const editor = Promise.withResolvers();
  forms.edit = () => editor.promise;
  const edit = list.openForm('edit', user);

  tenant.set(2);
  TestBed.tick();
  tenant.set(1);
  TestBed.tick();
  editor.resolve(class Editor {});
  await edit;

  assert.deepEqual(dialogs, []);
  assert.equal(list.busy(), false);
});

test('a late grant response cannot open in another tenant', async (t) => {
  const { list, grants, dialogs, tenant } = setup(t);
  await settle();
  const grant = list.grant(user);
  tenant.set(2);
  TestBed.tick();
  grants.next({ user });
  await grant;

  assert.deepEqual(dialogs, []);
  assert.equal(list.error(), null);
});

test('denied grants and plugin loading failures have distinct errors', async (t) => {
  const { list, grants, forms } = setup(t);
  await settle();
  const grant = list.grant(user);
  grants.error(new HttpErrorResponse({ status: 403 }));
  await grant;
  assert.equal(list.error(), 'denied');

  forms.edit = async () => {
    throw new Error('Unavailable');
  };
  await list.openForm('edit', user);
  assert.equal(list.error(), 'consumerFormFailed');
});
