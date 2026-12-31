import assert from 'node:assert/strict';
import test from 'node:test';

import '@angular/compiler';

import { HttpClient } from '@angular/common/http';
import { Injector, runInInjectionContext, signal } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

import { providePluginTranslations } from '../packages/admin/src/app/core/i18n/plugin-translations.ts';
import {
  packageEdit,
  permissionLabels,
} from '../packages/admin/src/app/features/tenants/access-model.ts';
import {
  entryEdit,
  firstAdministrator,
} from '../packages/admin/src/app/features/tenants/records.ts';
import { tenantTranslations } from '../packages/admin/src/app/features/tenants/translations.ts';
import { activeLanguage } from '../packages/plugin-api/src/index.ts';
import { importAdmin } from './import-admin.mjs';

const { PackageEditor } = await importAdmin('features/tenants/package-editor.ts');

test('a namespace edit identifies the previous host without resubmitting ownership', () => {
  const entry = { namespaceId: 9, host: 'school.example.com', primaryEntry: false };
  assert.deepEqual(entryEdit('new', ' school.example.com '), { host: entry.host });
  assert.deepEqual(entryEdit(entry, ' new.example.com '), {
    host: 'new.example.com',
    previousHost: entry.host,
  });
});

test('selecting a domain account excludes previously entered credentials', () => {
  const form = { name: 'School', username: 'teacher', password: 'test-only' };

  assert.deepEqual(firstAdministrator(0, form), { username: 'teacher', password: 'test-only' });
  assert.deepEqual(firstAdministrator(8, form), { administratorId: 8 });
});

test('package edits retain the version even when removing the last grant', () => {
  const created = packageEdit(' Basic ', ['example:record:read'], [7], 'new');
  assert.deepEqual(created, {
    name: 'Basic',
    permissions: ['example:record:read'],
    tenantIds: [7],
  });

  const item = { ...created, id: 1, version: 0 };
  assert.deepEqual(packageEdit('Basic', [], [], item), {
    name: 'Basic',
    permissions: [],
    tenantIds: [],
    version: 0,
  });
});

test('changing language preserves the fully qualified permission key', () => {
  const key = 'example:record:read';
  const catalog = { [key]: { en: 'Read records', zh: '查看记录' } };
  assert.deepEqual(permissionLabels(catalog, 'zh-CN'), [{ key, name: '查看记录' }]);
  assert.deepEqual(permissionLabels(catalog, 'en'), [{ key, name: 'Read records' }]);
});

function packageEditor(t, catalog, language = signal('en')) {
  const injector = Injector.create({
    providers: [
      { provide: MAT_DIALOG_DATA, useValue: { item: 'new', tenants: [], catalog } },
      { provide: MatDialogRef, useValue: {} },
      { provide: HttpClient, useValue: {} },
      { provide: activeLanguage, useValue: language },
      providePluginTranslations('core', tenantTranslations),
    ],
  });
  t.after(() => injector.destroy());
  return runInInjectionContext(injector, () => new PackageEditor());
}

test('the package editor separates identically named permissions across languages', (t) => {
  const admin = 'example:record:read';
  const consumer = 'example:consumer:record:read';
  const labels = { en: 'Read', zh: '查看' };
  const catalog = {
    [admin]: { ...labels, scope: 'TENANT' },
    [consumer]: { ...labels, scope: 'CONSUMER' },
    'example:ticket:read': { ...labels, scope: 'BUSINESS' },
  };
  const language = signal('zh-CN');
  const editor = packageEditor(t, catalog, language);
  assert.deepEqual(editor.options(), [
    { label: 'packageMembers', items: [{ key: admin, name: '查看' }] },
    { label: 'packageConsumers', items: [{ key: consumer, name: '查看' }] },
  ]);
  language.set('en');
  assert.deepEqual(editor.options(), [
    { label: 'packageMembers', items: [{ key: admin, name: 'Read' }] },
    { label: 'packageConsumers', items: [{ key: consumer, name: 'Read' }] },
  ]);
});

test('the package editor omits empty permission groups', (t) => {
  const key = 'example:consumer:record:read';
  const catalog = { [key]: { scope: 'CONSUMER', en: 'Read', zh: '查看' } };
  assert.deepEqual(packageEditor(t, catalog).options(), [
    { label: 'packageConsumers', items: [{ key, name: 'Read' }] },
  ]);
  assert.deepEqual(packageEditor(t, {}).options(), []);
});
