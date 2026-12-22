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

import { timeoutInterceptor } from '../apps/admin-web/src/app/core/http/timeout.interceptor.ts';
import { requestErrors } from '../packages/plugin-api/src/index.ts';

// Node strips types but cannot execute Angular decorators.
const auth = new URL('../apps/admin-web/src/app/core/auth/', import.meta.url);
const workspaceUrl = new URL('../navigation/tenant-workspace.ts', auth);
const hooks = registerHooks({
  resolve(id, context, next) {
    if (id === '@core/auth/auth.service') {
      return next(new URL('auth.service.ts', auth).href, context);
    }
    return next(['./session-token', './auth.service'].includes(id) ? id + '.ts' : id, context);
  },
  load(url, context, next) {
    if (url !== workspaceUrl.href && (!url.startsWith(auth.href) || !url.endsWith('.ts'))) {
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
const { TenantWorkspace } = await import(workspaceUrl);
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
    put: (path, body, options) => send('PUT', path, body, options),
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
  const workspace = () => runInInjectionContext(injector, () => new TenantWorkspace());
  return { service, token, take, issue, pending, http, navigations, workspace };
}

const profile = (username) => ({
  userId: 1,
  username,
  bizId: null,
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
    take('me', 'A').next({ ...profile('A'), bizId, platformRoles });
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

const lake = { id: 1, name: 'Lake' };
const valley = { id: 2, name: 'Valley' };

async function openWorkspace(t) {
  const storage = new Map();
  const reload = t.mock.fn();
  const browser = {
    location: { reload, pathname: '/workspace', replace: t.mock.fn() },
    localStorage: {
      getItem: (key) => storage.get(key) ?? null,
      setItem: (key, value) => storage.set(key, value),
    },
  };
  for (const [key, value] of Object.entries(browser)) {
    const original = Object.getOwnPropertyDescriptor(globalThis, key);
    Object.defineProperty(globalThis, key, { value, configurable: true });
    t.after(() => {
      if (original) {
        Object.defineProperty(globalThis, key, original);
      } else {
        delete globalThis[key];
      }
    });
  }

  const { service, take, workspace, token } = setup('A');
  const restore = service.restore();
  take('me', 'A').next({ ...profile('A'), bizId: 7, platformRoles: [] });
  await restore;

  async function select(tenants, target) {
    take('me/tenants', token.value).next(tenants);
    await settle();
    return take('me/workspace/' + target.id, token.value);
  }
  function snapshot(tenant, authorization) {
    return {
      headers: new HttpHeaders({ Authorization: authorization }),
      body: { tenantId: tenant.id, permissions: tenant === lake ? ['example:record:create'] : [] },
    };
  }

  const current = workspace();
  const opening = current.open();
  (await select([lake, valley], lake)).next(snapshot(lake, 'A'));
  await opening;
  assert.equal(current.current(), lake);
  return { current, workspace, select, snapshot, reload, storage, token, service, take };
}

test('workspace retries the selected tenant and rotates the token before reloading', async (t) => {
  const { current, select, snapshot, reload, storage, token } = await openWorkspace(t);
  const switching = current.open(valley.id);
  (await select([lake, valley], valley)).error(failure(503));
  await switching;
  assert.equal(current.failed(), true);
  assert.equal(current.current(), lake);
  assert.equal(storage.get('workspace.7.1'), '1');
  assert.equal(reload.mock.callCount(), 0);

  const retry = current.retry();
  (await select([lake, valley], valley)).next(snapshot(valley, 'B'));
  await retry;
  assert.equal(current.failed(), false);
  assert.equal(current.active(), null);
  assert.equal(token.value, 'B');
  assert.equal(storage.get('workspace.7.1'), '2');
  assert.equal(reload.mock.callCount(), 1);
});

test('workspace discards the previous selection when membership changes during retry', async (t) => {
  const { current, select, snapshot, reload } = await openWorkspace(t);
  const switching = current.open(valley.id);
  (await select([lake, valley], valley)).error(failure(503));
  await switching;

  const retry = current.retry();
  (await select([valley], valley)).next(snapshot(valley, 'B'));
  await retry;
  assert.equal(current.active(), null);
  assert.equal(reload.mock.callCount(), 1);
});

test('disabling the active tenant restores only the remaining workspace and permissions', async (t) => {
  const { current, workspace, select, snapshot, reload } = await openWorkspace(t);
  current.refresh(lake.id, false);
  assert.equal(reload.mock.callCount(), 1);

  const restored = workspace();
  const opening = restored.open();
  (await select([valley], valley)).next(snapshot(valley, 'B'));
  await opening;
  assert.equal(restored.current(), valley);
  assert.deepEqual(restored.tenants(), [valley]);
  assert.deepEqual(restored.active().permissions, []);
  assert.equal(reload.mock.callCount(), 1);
});

test('a lost switch response followed by a 401 ends the expired session', async (t) => {
  const { current, select, token, service, take } = await openWorkspace(t);
  const switching = current.open(valley.id);
  (await select([lake, valley], valley)).error(failure(0));
  await switching;
  assert.equal(current.failed(), true);

  const retry = current.retry();
  take('me/tenants', 'A').error(failure(401));
  await retry;
  assert.equal(token.value, null);
  assert.equal(service.user(), null);
  assert.equal(service.error(), 'auth.session.errors.expired');
  assert.equal(current.active(), null);
  assert.deepEqual(current.tenants(), []);
  assert.equal(current.failed(), false);
});

test('a late workspace 401 cannot expire a replacement token', async (t) => {
  const { current, select, service, token } = await openWorkspace(t);
  const switching = current.open(valley.id);
  const response = await select([lake, valley], valley);
  service.rotate('B');
  response.error(failure(401));
  await switching;
  assert.equal(token.value, 'B');
  assert.equal(service.error(), null);
  assert.equal(current.current(), lake);
});

test('refreshing the same tenant only reloads when its permissions change', async (t) => {
  const { current, select, snapshot, reload } = await openWorkspace(t);
  const unchanged = current.open();
  (await select([lake, valley], lake)).next(snapshot(lake, 'A'));
  await unchanged;
  assert.equal(reload.mock.callCount(), 0);

  const changed = current.open();
  const response = snapshot(lake, 'A');
  response.body.permissions = ['example:record:read'];
  (await select([lake], lake)).next(response);
  await changed;
  assert.equal(reload.mock.callCount(), 1);
  assert.equal(current.active(), null);
});

test('password changes end only the session that submitted the change', async () => {
  const { service, take } = setup('A');
  const restore = service.restore();
  take('me', 'A').next({ ...profile('A'), platformRoles: [] });
  await restore;
  const bad = service.changePassword('incorrect', 'new-password');
  take('me/password', 'A').error(failure(400));
  await assert.rejects(bad);
  assert.equal(service.authorization(), 'A');
  const change = service.changePassword('old-password', 'new-password');
  take('me/password', 'A').next(null);
  await change;
  assert.equal(service.user(), null);
  assert.equal(service.error(), 'account.profile.errors.changed');
});

test('changing tenant administration reloads the workspace even with unchanged plugin grants', async (t) => {
  const { current, select, snapshot, reload } = await openWorkspace(t);
  assert.equal(current.administrator(), false);
  const opening = current.open();
  const response = snapshot(lake, 'A');
  response.body.platformRoles = ['TENANT_ADMIN'];
  (await select([lake, valley], lake)).next(response);
  await opening;
  assert.equal(reload.mock.callCount(), 1);
});

test('switching tenants leaves the previous application detail route', async (t) => {
  const { current, select, snapshot } = await openWorkspace(t);
  location.pathname = '/apps/14/clients';
  const switching = current.open(valley.id);
  (await select([lake, valley], valley)).next(snapshot(valley, 'B'));
  await switching;
  assert.equal(location.replace.mock.calls[0].arguments[0], '/apps');
  assert.equal(current.active(), null);
});
