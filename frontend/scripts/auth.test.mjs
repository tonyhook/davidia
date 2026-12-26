import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { registerHooks } from 'node:module';
import test from 'node:test';
import { setImmediate as settle } from 'node:timers/promises';

import '@angular/compiler';

import { HttpClient, HttpErrorResponse, HttpHeaders, HttpRequest } from '@angular/common/http';
import { DOCUMENT, Injector, runInInjectionContext } from '@angular/core';

import { Subject } from 'rxjs';
import ts from 'typescript';

import { timeoutInterceptor } from '../packages/admin/src/app/core/http/timeout.interceptor.ts';
import { requestErrors } from '../packages/plugin-api/src/index.ts';

// Node strips types but cannot execute Angular decorators.
const auth = new URL('../packages/admin/src/app/core/auth/', import.meta.url);
const hooks = registerHooks({
  resolve(id, context, next) {
    return next(['./session-token', './auth.service'].includes(id) ? id + '.ts' : id, context);
  },
  load(url, context, next) {
    if (!url.startsWith(auth.href) || !url.endsWith('.ts')) {
      return next(url, context);
    }

    const source = ts.transpile(readFileSync(new URL(url), 'utf8'), {
      target: ts.ScriptTarget.ES2022,
      module: ts.ModuleKind.ESNext,
      experimentalDecorators: true,
    });
    return { format: 'module', source, shortCircuit: true };
  },
});
const { AuthService } = await import(new URL('auth.service.ts', auth));
const { SessionToken } = await import(new URL('session-token.ts', auth));
const { authInterceptor } = await import(new URL('auth.interceptor.ts', auth));
hooks.deregister();

function setup(value = null) {
  const token = {
    value,
    save(next) {
      this.value = next;
    },
    clear() {
      this.value = null;
    },
  };

  const pending = [];
  const navigations = [];

  function send(method, path, body, options) {
    const response = new Subject();
    const req = new HttpRequest(method, path, body, {
      headers: new HttpHeaders(options?.headers),
      timeout: options?.timeout,
    });

    return runInInjectionContext(injector, () =>
      timeoutInterceptor(req, (timed) =>
        authInterceptor(timed, (request) => {
          pending.push({
            path,
            token: request.headers.get('Authorization'),
            timeout: request.timeout,
            response,
          });
          return response;
        }),
      ),
    );
  }

  const http = {
    post: (path, body, options) => send('POST', path, body, options),
    get: (path, options) => send('GET', path, null, options),
  };
  const injector = Injector.create({
    providers: [
      { provide: DOCUMENT, useValue: { location: { replace: (url) => navigations.push(url) } } },
      { provide: HttpClient, useValue: http },
      { provide: AuthService, useFactory: () => new AuthService() },
      { provide: SessionToken, useValue: token },
      { provide: requestErrors, useValue: { resolve: () => 'shared.request.errors.failed' } },
    ],
  });

  const service = injector.get(AuthService);

  function take(path, expected = null) {
    const item = pending.shift();
    assert.equal(item?.path, '/api/' + path);
    assert.equal(item.token, expected);
    return item.response;
  }

  async function issue(name) {
    take('login').next({ headers: new HttpHeaders({ Authorization: name }) });
    await settle();
  }

  return { service, token, take, issue, pending, http, navigations };
}

const profile = (username) => ({
  userId: 1,
  username,
  bizId: null,
  pluginSlug: null,
  entryName: 'Davidia',
  platformRoles: ['GLOBAL_ADMIN'],
});
const failure = (status) => new HttpErrorResponse({ status });

test('the entry determines which platform role can open its administration menu', async () => {
  for (const [bizId, platformRoles, expected] of [
    [null, ['GLOBAL_ADMIN', 'BIZ_ADMIN'], 'GLOBAL_ADMIN'],
    [7, ['GLOBAL_ADMIN', 'BIZ_ADMIN'], 'BIZ_ADMIN'],
    [7, ['GLOBAL_ADMIN'], null],
    [null, ['BIZ_ADMIN'], null],
    [7, [], null],
  ]) {
    const { service, take } = setup('A');
    const restore = service.restore();
    take('me', 'A').next({
      ...profile('A'),
      bizId,
      pluginSlug: bizId === null ? null : 'example',
      platformRoles,
    });
    await restore;

    assert.deepEqual(service.user().platformRoles, platformRoles);
    assert.equal(service.adminRole(), expected);
  }
});

test('rejects missing or malformed platform roles', async () => {
  for (const platformRoles of [undefined, true, ['UNKNOWN_ROLE']]) {
    const { service, take } = setup('A');
    const restore = service.restore();
    take('me', 'A').next({ ...profile('A'), platformRoles });
    await restore;

    assert.equal(service.user(), null);
    assert.equal(service.error(), 'account.profile.errors.loadFailed');
  }
});

test('failed account switch keeps the active user and bearer token', async () => {
  const { service, token, take, issue, navigations } = setup('A');
  const restore = service.restore();
  take('me', 'A').next(profile('A'));
  await restore;

  const login = service.login('B', 'pw');
  await issue('B');
  assert.equal(token.value, 'A');
  take('me', 'B').error(failure(401));
  await login;
  take('logout', 'B').next(null);

  assert.equal(service.user().username, 'A');
  assert.equal(token.value, 'A');
  assert.equal(service.error(), 'auth.session.errors.expired');
  assert.deepEqual(navigations, []);

  const retry = service.login('B', 'pw');
  await issue('B2');
  take('me', 'B2').next(profile('B'));
  await retry;

  assert.equal(service.user(), null);
  assert.equal(service.authorization(), null);
  assert.deepEqual(navigations, ['/']);
  assert.equal(token.value, 'B2');

  take('logout', 'A').error(failure(500));
  await settle();
  assert.equal(service.error(), null);
});

test('same credentials share a request, changed password wins over a late profile', async () => {
  const { service, token, take, issue } = setup();
  const first = service.login('user', 'one');
  assert.equal(service.login('user', 'one'), first);
  await issue('old');
  const late = take('me', 'old');

  const second = service.login('user', 'two');
  await issue('new');
  take('me', 'new').next(profile('new'));
  await second;

  late.next(profile('old'));
  await first;
  take('logout', 'old').next(null);

  assert.equal(token.value, 'new');
  assert.equal(service.user().username, 'new');
  assert.equal(service.busy(), false);
});

test('logout supersedes restoration and login, including late token issuance', async () => {
  const { service, token, take, issue } = setup('A');
  const restore = service.restore();
  const late = take('me', 'A');

  const login = service.login('B', 'pw');
  const logout = service.logout();
  assert.equal(service.logout(), logout);
  await issue('B');
  take('logout', 'A').next(null);
  take('logout', 'B').next(null);

  late.error(failure(401));
  await Promise.all([restore, login, logout]);

  assert.equal(token.value, null);
  assert.equal(service.user(), null);
  assert.equal(service.error(), null);
  assert.equal(service.busy(), false);
});

test('only the latest login waits for the pending logout', async () => {
  const { service, token, take, issue, pending } = setup('A');
  const logout = service.logout();
  const response = take('logout', 'A');

  const first = service.login('B', 'pw');
  const second = service.login('C', 'pw');
  assert.equal(pending.length, 0);

  response.error(failure(401));
  await logout;
  await issue('C');
  take('me', 'C').next(profile('C'));
  await Promise.all([first, second]);

  assert.equal(token.value, 'C');
  assert.equal(pending.length, 0);
});

test('failed logout preserves the session and cancels a queued login when repeated', async () => {
  const { service, token, take, pending } = setup('A');
  const restore = service.restore();
  take('me', 'A').next(profile('A'));
  await restore;

  const logout = service.logout();
  const login = service.login('B', 'pw');
  service.logout();
  take('logout', 'A').error(failure(500));
  await Promise.all([logout, login]);

  assert.equal(service.error(), 'auth.session.errors.signOutFailed');
  assert.equal(token.value, 'A');
  assert.equal(service.user().username, 'A');
  assert.equal(pending.length, 0);
});

test('cancelling a switch keeps the active session despite a late response', async () => {
  const { service, token, take, issue } = setup('A');
  const restore = service.restore();
  take('me', 'A').next(profile('A'));
  await restore;

  const login = service.login('B', 'pw');
  await issue('B');
  const response = take('me', 'B');

  service.cancelLogin();
  assert.equal(service.busy(), false);
  response.next(profile('B'));
  await login;
  take('logout', 'B').next(null);

  assert.equal(token.value, 'A');
  assert.equal(service.user().username, 'A');
  assert.equal(service.error(), null);
});

test('late restoration failure cannot clear a newer session', async () => {
  const { service, token, take, issue } = setup('A');
  const restore = service.restore();
  const response = take('me', 'A');

  const login = service.login('B', 'pw');
  await issue('B');
  take('me', 'B').next(profile('B'));
  await login;
  take('logout', 'A').next(null);

  response.error(failure(401));
  await restore;

  assert.equal(token.value, 'B');
  assert.equal(service.user().username, 'B');
  assert.equal(service.error(), null);
});

test('previous errors do not replace the latest failed login or end its busy state', async () => {
  const { service, take } = setup();
  const first = service.login('A', 'pw');
  const response = take('login');
  const second = service.login('B', 'pw');

  response.error(failure(500));
  await first;
  assert.equal(service.busy(), true);
  assert.equal(service.error(), null);

  take('login').error(failure(401));
  await second;
  assert.equal(service.error(), 'auth.login.errors.invalidCredentials');
  assert.equal(service.busy(), false);
});

test('only a verified session authenticates ordinary API requests', async () => {
  const { service, http, take } = setup('saved');
  const restoring = service.restore();
  const profileRequest = take('me', 'saved');

  http.get('/api/records');
  take('records');

  profileRequest.next(profile('A'));
  await restoring;

  http.get('/api/records');
  take('records', 'saved');
});

test('failed restoration discards unverified credentials and permits a fresh login', async () => {
  for (const status of [0, 401, 503]) {
    const { service, http, token, take, issue } = setup('saved');
    const restoring = service.restore();
    take('me', 'saved').error(failure(status));
    await restoring;

    assert.equal(token.value, null);
    assert.equal(service.user(), null);
    assert.equal(service.busy(), false);

    http.get('/api/records');
    take('records');

    const login = service.login('B', 'pw');
    await issue('B');
    take('me', 'B').next(profile('B'));
    await login;
    assert.equal(service.user().username, 'B');
  }
});

test('a login queued during logout starts at home without reusing the old business page', async () => {
  const { service, token, take, issue, navigations } = setup('A');
  const restore = service.restore();
  take('me', 'A').next(profile('A'));
  await restore;

  const logout = service.logout();
  const login = service.login('B', 'pw');
  take('logout', 'A').next(null);
  await logout;

  await issue('B');
  take('me', 'B').next(profile('B'));
  await login;

  assert.deepEqual(navigations, ['/']);
  assert.equal(token.value, 'B');
  assert.equal(service.user(), null);
});

test('login, profile and logout requests each use the authentication timeout', async () => {
  const { service, take, pending, issue } = setup();
  const login = service.login('A', 'pw');
  assert.equal(pending[0].timeout, 8_000);
  await issue('A');
  assert.equal(pending[0].timeout, 8_000);
  take('me', 'A').next(profile('A'));
  await login;

  const logout = service.logout();
  assert.equal(pending[0].timeout, 8_000);
  take('logout', 'A').next(null);
  await logout;
});
