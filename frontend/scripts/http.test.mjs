import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
import test from 'node:test';

import '@angular/compiler';

import { HttpErrorResponse, HttpRequest } from '@angular/common/http';
import { Injector, signal } from '@angular/core';

import { managementFailure } from '../packages/admin/src/app/core/http/management-failure.ts';
import { timeoutInterceptor } from '../packages/admin/src/app/core/http/timeout.interceptor.ts';
import { activeLanguage, requestErrors } from '../packages/plugin-api/src/index.ts';

// Node requires a file extension for the host's relative TypeScript import.
const hooks = registerHooks({
  resolve(id, context, next) {
    return next(id === '../i18n/plugin-translations' ? id + '.ts' : id, context);
  },
});
const { provideRequestErrors } =
  await import('../packages/admin/src/app/core/http/request-errors.ts');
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

test('management requests distinguish stale versions from duplicate keys', () => {
  const stale = new HttpErrorResponse({ status: 409, error: { code: 'staleVersion' } });
  const duplicate = new HttpErrorResponse({ status: 409 });

  assert.equal(managementFailure(stale), 'staleVersion');
  assert.equal(managementFailure(duplicate), 'duplicateKey');
});

test('management requests distinguish invalid input, denied access and server errors', () => {
  const error = (status) => new HttpErrorResponse({ status });

  assert.equal(managementFailure(error(400)), 'invalid');
  assert.equal(managementFailure(error(401)), 'denied');
  assert.equal(managementFailure(error(403)), 'denied');
  assert.equal(managementFailure(error(500)), 'failed');
});
