import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
import test from 'node:test';

import '@angular/compiler';

import { HttpErrorResponse, HttpRequest } from '@angular/common/http';
import { Injector, signal } from '@angular/core';

import { timeoutInterceptor } from '../apps/admin-web/src/app/core/http/timeout.interceptor.ts';
import { activeLanguage, requestErrors } from '../packages/plugin-api/src/index.ts';

// Node requires a file extension for the host's relative TypeScript import.
const hooks = registerHooks({
  resolve(id, context, next) {
    return next(id === '../i18n/plugin-translations' ? id + '.ts' : id, context);
  },
});
const { provideRequestErrors } =
  await import('../apps/admin-web/src/app/core/http/request-errors.ts');
hooks.deregister();

test('HTTP requests default to 15 seconds and preserve explicit business timeouts', () => {
  const timeout = (options) =>
    timeoutInterceptor(
      new HttpRequest('GET', '/api/records', options),
      (request) => request.timeout,
    );
  assert.equal(timeout({}), 15_000);
  assert.equal(timeout({ timeout: 60_000 }), 60_000);
});

test('Core distinguishes timeouts, network failures and other errors without a business plugin', () => {
  const language = signal('en');
  const injector = Injector.create({
    providers: [{ provide: activeLanguage, useValue: language }, provideRequestErrors()],
  });
  const errors = injector.get(requestErrors);
  const timeout = errors.resolve(
    new HttpErrorResponse({
      status: 0,
      error: new DOMException('Request timed out', 'TimeoutError'),
    }),
  );
  assert.equal(timeout, 'shared.request.errors.timeout');
  assert.equal(
    errors.resolve(new HttpErrorResponse({ status: 0 })),
    'shared.request.errors.networkUnavailable',
  );
  assert.equal(
    errors.resolve(new HttpErrorResponse({ status: 503 })),
    'shared.request.errors.failed',
  );
  assert.equal(errors.resolve(new Error()), 'shared.request.errors.failed');
  assert.equal(errors.text()[timeout], 'Request timed out. Please try again.');
  language.set('zh-CN');
  assert.equal(errors.text()[timeout], '请求超时，请重试');
  injector.destroy();
});

test('stale edits prompt a refresh without changing duplicate error messages', async () => {
  const { directoryFailure } =
    await import('../apps/admin-web/src/app/core/http/directory-failure.ts');
  for (const feature of ['tenants', 'business-domains']) {
    const { failure } = await import(`../apps/admin-web/src/app/features/${feature}/records.ts`);
    assert.equal(
      failure(new HttpErrorResponse({ status: 409, error: { code: 'staleVersion' } })),
      'changed',
    );
    assert.equal(failure(new HttpErrorResponse({ status: 409 })), 'duplicate');
  }
  const { failure: appFailure } =
    await import('../apps/admin-web/src/app/features/applications/records.ts');
  const { failure: clientFailure } =
    await import('../apps/admin-web/src/app/features/clients/records.ts');
  const stale = new HttpErrorResponse({ status: 409, error: { code: 'staleVersion' } });
  const duplicate = new HttpErrorResponse({ status: 409 });
  assert.equal(directoryFailure(stale, 'duplicateRole'), 'changed');
  assert.equal(appFailure(stale), 'changed');
  assert.equal(clientFailure(stale), 'changed');
  assert.equal(directoryFailure(duplicate, 'duplicateRole'), 'duplicateRole');
  assert.equal(appFailure(duplicate), 'duplicate');
  assert.equal(clientFailure(duplicate), 'conflict');
});
