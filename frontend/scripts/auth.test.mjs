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
    if (path === 'workspaces') {
      return {
        next: (body, authorization) =>
          item.response.next({
            body,
            headers: new HttpHeaders(authorization ? { Authorization: authorization } : {}),
          }),
      };
    }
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
  tenantOwned: false,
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
    if (bizId !== null) {
      await settle();
      take('workspaces', 'A').next({ active: null, memberships: [] });
    }
    await restore;

    assert.deepEqual(service.user().platformRoles, platformRoles);
    assert.deepEqual(service.access().audience, expected ? [expected] : []);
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

test('entering a workspace stores the rotated token before reopening the page', async () => {
  const { service, take, token, navigations } = setup('A');
  const restore = service.restore();
  take('me', 'A').next({
    ...profile('teacher'),
    bizId: 7,
    pluginSlug: 'example',
    platformRoles: [],
  });
  await settle();
  take('workspaces', 'A').next({
    active: null,
    memberships: [{ id: 9, name: 'School', administrator: true }],
  });
  await restore;

  take('access/permissions', 'A').next({});
  const enter = service.changeWorkspace(9, 'enter');
  take('workspaces/9', 'A').next({ headers: new HttpHeaders({ Authorization: 'B' }) });
  await enter;

  assert.equal(token.value, 'B');
  assert.deepEqual(navigations, ['/']);
});

test('a delayed workspace switch cannot replace a newer session', async () => {
  const { service, take, token, navigations } = setup('A');
  const restore = service.restore();
  take('me', 'A').next({
    ...profile('teacher'),
    bizId: 7,
    pluginSlug: 'example',
    platformRoles: [],
  });
  await settle();
  take('workspaces', 'A').next({
    active: null,
    memberships: [{ id: 9, name: 'School', administrator: true }],
  });
  await restore;

  take('access/permissions', 'A').next({});
  const enter = service.changeWorkspace(9, 'enter');
  token.save('C');
  take('workspaces/9', 'A').next({ headers: new HttpHeaders({ Authorization: 'B' }) });

  await assert.rejects(enter);
  assert.equal(token.value, 'C');
  assert.deepEqual(navigations, []);
});

test('login automatically enters only a sole membership and publishes the rotated session', async () => {
  for (const count of [0, 1, 2]) {
    const { service, issue, take, token, pending } = setup();
    const login = service.login('teacher', 'password');
    await issue('A');
    take('me', 'A').next({
      ...profile('teacher'),
      bizId: 7,
      pluginSlug: 'example',
      platformRoles: [],
    });
    await settle();

    const memberships = Array.from({ length: count }, (_, index) => ({
      id: index + 1,
      name: String(index),
      administrator: true,
    }));
    take('workspaces', 'A').next({ active: null, memberships });
    if (count === 1) {
      await settle();
      assert.equal(service.user(), null);
      take('workspaces/1', 'A').next({ headers: new HttpHeaders({ Authorization: 'B' }) });
    }
    await login;

    assert.deepEqual(
      service.memberships(),
      memberships.map((item) => ({ ...item, label: item.name })),
    );
    assert.equal(service.workspace()?.id, count === 1 ? 1 : undefined);
    assert.equal(token.value, count === 1 ? 'B' : 'A');
    take(count === 1 ? 'workspaces/1/access/permissions' : 'access/permissions', token.value).next(
      {},
    );
    await settle();
    assert.equal(service.access().tenantId, count === 1 ? 1 : null);
    assert.equal(pending.length, 0);
  }
});

test('workspace labels distinguish namesakes without changing tenant names', async () => {
  const { service, take } = setup('A');
  const restore = service.restore();
  take('me', 'A').next({
    ...profile('teacher'),
    bizId: 7,
    pluginSlug: 'example',
    tenantOwned: false,
    platformRoles: [],
  });
  await settle();

  take('workspaces', 'A').next({
    active: 9,
    memberships: [
      { id: 4, name: 'School', administrator: true },
      { id: 9, name: 'School', administrator: true },
      { id: 12, name: 'College', administrator: false },
    ],
  });
  await restore;

  assert.deepEqual(
    service.memberships().map((item) => item.label),
    ['#4 · School', '#9 · School', 'College'],
  );
  assert.equal(service.workspace().label, '#9 · School');
  assert.equal(service.workspace().name, 'School');
});

test('workspace choice follows account ownership even with identical memberships', async () => {
  for (const tenantOwned of [true, false]) {
    const { service, take } = setup('A');
    const restore = service.restore();
    take('me', 'A').next({
      ...profile('teacher'),
      bizId: 7,
      pluginSlug: 'example',
      tenantOwned,
      platformRoles: [],
    });
    await settle();

    take('workspaces', 'A').next({
      active: 9,
      memberships: [{ id: 9, name: 'School', administrator: true }],
    });
    await restore;

    assert.equal(service.businessAccount(), !tenantOwned);
    assert.equal(service.workspace().name, 'School');
  }
});

test('restoring a tenant account without an active workspace enters its only tenant', async () => {
  const { service, take, token } = setup('A');
  const restore = service.restore();
  take('me', 'A').next({
    ...profile('teacher'),
    bizId: 7,
    pluginSlug: 'example',
    tenantOwned: true,
    platformRoles: [],
  });
  await settle();

  take('workspaces', 'A').next({
    active: null,
    memberships: [{ id: 9, name: 'School', administrator: true }],
  });
  await settle();
  take('workspaces/9', 'A').next({ headers: new HttpHeaders({ Authorization: 'B' }) });
  await restore;

  assert.equal(token.value, 'B');
  assert.equal(service.workspace().id, 9);
  assert.equal(service.businessAccount(), false);
  take('workspaces/9/access/permissions', 'B').next({ 'example:ticket:read': {} });
  await settle();
  assert.deepEqual(service.access().permissions, new Set(['example:ticket:read']));
});

test('exit rotates the login and refresh leaves the sole available tenant unselected', async () => {
  const user = { ...profile('power'), bizId: 7, pluginSlug: 'example', platformRoles: [] };
  const memberships = [{ id: 9, name: 'School', administrator: true }];
  const current = setup('A');
  const restore = current.service.restore();
  current.take('me', 'A').next(user);
  await settle();
  current.take('workspaces', 'A').next({ active: 9, memberships });
  await restore;

  const previous = current.take('workspaces/9/access/permissions', 'A');
  const exit = current.service.changeWorkspace(9, 'exit');
  current.take('workspaces/9/exit', 'A').next({ headers: new HttpHeaders({ Authorization: 'B' }) });
  await exit;
  previous.next({ 'example:record:read': {} });
  await settle();
  assert.equal(current.service.access().permissions.size, 0);
  assert.equal(current.service.access().tenantId, null);
  assert.equal(current.token.value, 'B');
  assert.deepEqual(current.navigations, ['/']);

  const next = setup(current.token.value);
  const refresh = next.service.restore();
  next.take('me', 'B').next(user);
  await settle();
  next.take('workspaces', 'B').next({ active: null, memberships });
  await refresh;

  assert.equal(next.service.user().username, 'power');
  assert.equal(next.service.workspace(), undefined);
  next.take('access/permissions', 'B').next({});
  assert.equal(next.pending.length, 0);
});

test('domain operations and tenant administration are mutually exclusive', async () => {
  const user = {
    ...profile('operator'),
    bizId: 7,
    pluginSlug: 'example',
    tenantOwned: false,
    platformRoles: ['BIZ_ADMIN'],
  };
  const memberships = [{ id: 9, name: 'School', administrator: true }];
  const current = setup();
  const login = current.service.login('operator', 'password');
  await current.issue('A');
  current.take('me', 'A').next(user);
  await settle();
  current.take('workspaces', 'A').next({ active: null, memberships });
  await login;

  assert.deepEqual(current.service.access().audience, ['BIZ_ADMIN']);
  assert.equal(current.service.workspace(), undefined);

  const next = setup('B');
  const restore = next.service.restore();
  next.take('me', 'B').next(user);
  await settle();
  next.take('workspaces', 'B').next({ active: 9, memberships });
  await restore;

  assert.equal(next.service.canOperateBusiness(), true);
  assert.deepEqual(next.service.access().audience, ['TENANT_MEMBER', 'TENANT_ADMIN']);
  assert.equal(next.service.workspace().administrator, true);

  const member = setup('C');
  const resume = member.service.restore();
  member.take('me', 'C').next(user);
  await settle();
  member.take('workspaces', 'C').next({
    active: 9,
    memberships: [{ id: 9, name: 'School', administrator: false }],
  });
  await resume;

  assert.deepEqual(member.service.access().audience, ['TENANT_MEMBER']);
});

test('a verified identity can have no local username', async () => {
  const { service, take } = setup('A');
  const restore = service.restore();
  take('me', 'A').next({ ...profile(null), bizId: 7, pluginSlug: 'example', platformRoles: [] });
  await settle();
  take('workspaces', 'A').next({ active: null, memberships: [] });
  await restore;

  assert.equal(service.user().username, null);
  assert.equal(service.user().userId, 1);
});

test('restoring an expired workspace keeps the account only under the rotated token', async () => {
  const { service, take, token } = setup('A');
  const restore = service.restore();
  take('me', 'A').next({
    ...profile('operator'),
    bizId: 7,
    pluginSlug: 'example',
    platformRoles: ['BIZ_ADMIN'],
  });
  await settle();
  take('workspaces', 'A').next({ active: null, memberships: [] }, 'B');
  await restore;

  assert.equal(service.workspace(), undefined);
  assert.deepEqual(service.access().audience, ['BIZ_ADMIN']);
  assert.equal(service.authorization(), 'B');
  assert.equal(token.value, 'B');
  take('access/permissions', 'B').next({ 'example:record:read': {} });
  await settle();
  assert.deepEqual(service.access().permissions, new Set(['example:record:read']));
});

test('losing the workspace while signed in reloads the application with a fresh token', async () => {
  const { service, take, token, navigations } = setup('A');
  const restore = service.restore();
  take('me', 'A').next({
    ...profile('member'),
    bizId: 7,
    pluginSlug: 'example',
    platformRoles: [],
  });
  await settle();
  take('workspaces', 'A').next({
    active: 9,
    memberships: [{ id: 9, name: 'School', administrator: true }],
  });
  await restore;

  take('workspaces/9/access/permissions', 'A').next({});
  const refresh = service.refreshWorkspaces();
  take('workspaces', 'A').next({ active: null, memberships: [] }, 'B');
  await refresh;
  assert.equal(token.value, 'B');
  assert.deepEqual(navigations, ['/']);
});

test('menu and route share an in-flight lookup but never reuse revoked grants', async () => {
  const { service, take, pending } = setup('A');
  const restore = service.restore();
  take('me', 'A').next({ ...profile('A'), bizId: 7, pluginSlug: 'example', platformRoles: [] });
  await settle();
  take('workspaces', 'A').next({
    active: 9,
    memberships: [{ id: 9, name: 'School', administrator: false }],
  });
  await restore;

  const key = 'example:record:read';
  const path = 'workspaces/9/access/permissions';
  const route = service.refreshAccess();
  take(path, 'A').next({ [key]: {} });
  assert.equal(pending.length, 0);
  await route;
  assert.deepEqual(service.access(), {
    pluginSlug: 'example',
    tenantId: 9,
    audience: ['TENANT_MEMBER'],
    permissions: new Set([key]),
  });

  const delayed = service.refreshAccess();
  const outdated = take(path, 'A');
  service.invalidateAccess();
  assert.equal(service.access().permissions.has(key), false);

  const latest = service.refreshAccess();
  take(path, 'A').next({});
  await latest;
  outdated.next({ [key]: {} });
  assert.equal(await delayed, false);
  assert.equal(service.access().permissions.has(key), false);

  const restored = service.refreshAccess();
  take(path, 'A').next({ [key]: {} });
  await restored;
  assert.equal(service.access().permissions.has(key), true);

  const failed = service.refreshAccess();
  take(path, 'A').error(failure(403));
  assert.equal(await failed, false);
  assert.equal(service.access().permissions.has(key), false);
  assert.deepEqual(service.access().audience, ['TENANT_MEMBER']);
});

test('a delayed permission response cannot repopulate a signed-out session', async () => {
  const { service, take } = setup('A');
  const restore = service.restore();
  take('me', 'A').next({
    ...profile('A'),
    bizId: 7,
    pluginSlug: 'example',
    platformRoles: ['BIZ_ADMIN'],
  });
  await settle();
  take('workspaces', 'A').next({ active: null, memberships: [] });
  await restore;

  const previous = take('access/permissions', 'A');
  const logout = service.logout();
  take('logout', 'A').next({});
  await logout;

  previous.next({ 'example:record:read': {} });
  await settle();
  assert.deepEqual(service.access(), {
    pluginSlug: null,
    tenantId: null,
    audience: [],
    permissions: new Set(),
  });
});
