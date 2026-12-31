import assert from 'node:assert/strict';
import test from 'node:test';

import {
  assembleNavigation,
  canOpen,
  inScope,
  pageMenus,
  pluginPages,
  renderNavigation,
} from '../packages/admin/src/app/core/navigation/items.ts';

function pluginMenu(owner, routes) {
  return { owner, items: pageMenus(pluginPages(owner, routes), 'biz/' + owner + '/') };
}

const reports = {
  id: 'reports',
  access: {},
  path: '/reports',
  label: (language) => (language === 'en' ? 'Reports' : '数据报表'),
  icon: 'table_chart',
};

test('navigation keeps owner and declaration order without merging identical names', () => {
  const sources = ['sales', 'finance'].map((owner) => ({
    owner,
    items: [reports, { ...reports, id: 'summary' }],
  }));

  const items = assembleNavigation(sources);
  assert.deepEqual(
    items.map((item) => item.id),
    ['sales:reports', 'sales:summary', 'finance:reports', 'finance:summary'],
  );
  assert.equal(items[0].label('zh-CN'), '数据报表');
  assert.equal(items[0].label('en'), 'Reports');
  assert.deepEqual(assembleNavigation([]), []);
});

test('separate menu items can target the same route with different filters', () => {
  const items = ['contract', 'auction'].map((type) => ({
    ...reports,
    id: type,
    queryParams: { type },
  }));

  const links = assembleNavigation([{ owner: 'ads', items }]);
  assert.deepEqual(
    links.map(({ path, queryParams }) => [path, queryParams.type]),
    [
      ['/reports', 'contract'],
      ['/reports', 'auction'],
    ],
  );
});

test('one owner cannot reuse an ID or claim a qualified ID', () => {
  const source = { owner: 'sales', items: [reports] };
  assert.throws(() => assembleNavigation([source, source]), /Duplicate/);
  assert.throws(
    () => assembleNavigation([{ owner: 'sales', items: [{ ...reports, id: 'core:reports' }] }]),
    /Invalid/,
  );
});

test('plugin menus use the route and permission in their own namespace', () => {
  const menu = { id: 'records', icon: 'list', label: () => 'Records' };
  const routes = [{ path: 'records', permission: 'record:read', menu }];
  const [item] = assembleNavigation([pluginMenu('sample', routes)]);

  assert.equal(item.id, 'sample:records');
  assert.equal(item.path, '/biz/sample/records');
  assert.equal(item.access.key, 'sample:record:read');
  assert.throws(() => pluginMenu('sample', [{ permission: 'other:record:read' }]));
  assert.throws(() => pluginMenu('sample', [{ permission: '' }]));
  assert.throws(() => pluginMenu('sample', [{ path: '../admin', permission: null, menu }]));
});

test('plugin routes require explicit access even without a menu', () => {
  const menu = { id: 'settings', icon: 'settings', label: () => 'Settings' };
  const route = { path: 'settings', menu };

  assert.throws(() => pluginMenu('sample', [route]), /Invalid permission/);
  assert.throws(() => pluginMenu('sample', [{ path: 'hidden' }]), /Invalid permission/);
  const { items } = pluginMenu('sample', [{ ...route, permission: null }]);
  assert.equal(items[0].access.key, undefined);
});

test('plugin menus preserve audience alternatives and still require the permission', () => {
  const audience = ['BIZ_ADMIN', 'TENANT_ADMIN'];
  const [item] = pluginMenu('sample', [
    { path: 'reports', menu: reports, permission: 'report:read', audience },
  ]).items;
  assert.equal(item.access.key, 'sample:report:read');
  const context = { pluginSlug: 'sample', permissions: new Set(['sample:report:read']) };
  for (const audience of [['BIZ_ADMIN'], ['TENANT_MEMBER', 'TENANT_ADMIN']]) {
    assert.equal(canOpen(item.access, { ...context, audience }), true);
  }
  for (const audience of [['GLOBAL_ADMIN'], ['TENANT_MEMBER'], []]) {
    assert.equal(canOpen(item.access, { ...context, audience }), false);
  }
  assert.equal(canOpen({ audience: [] }, { ...context, audience: ['TENANT_ADMIN'] }), false);
});

test('the route and its menu entry share access requirements, including the plugin boundary', () => {
  const [page] = pluginPages('sample', [
    { path: 'reports', menu: reports, permission: 'report:read', audience: 'TENANT_ADMIN' },
  ]);
  const [entry] = pageMenus([page], 'biz/sample/');
  assert.equal(entry.access, page.access);
  const workspace = {
    audience: ['TENANT_MEMBER', 'TENANT_ADMIN'],
    pluginSlug: 'sample',
    permissions: new Set(['sample:report:read']),
  };
  assert.equal(inScope(page.access, workspace), true);
  assert.equal(canOpen(page.access, workspace), true);
  assert.equal(canOpen(entry.access, { ...workspace, permissions: new Set() }), false);
  assert.equal(canOpen(page.access, { ...workspace, audience: ['TENANT_MEMBER'] }), false);
  assert.equal(canOpen(entry.access, { ...workspace, pluginSlug: 'other' }), false);
  assert.equal(inScope(page.access, { ...workspace, audience: ['TENANT_MEMBER'] }), false);
  assert.equal(inScope(entry.access, { ...workspace, pluginSlug: 'other' }), false);
  assert.equal(inScope(entry.access, { ...workspace, pluginSlug: null }), false);
  const [hidden] = pluginPages('sample', [{ path: 'hidden', permission: null }]);
  assert.deepEqual(pageMenus([hidden]), []);
  assert.equal(inScope(hidden.access, { ...workspace, pluginSlug: 'other' }), false);
});

test('hosted pages require both an opted-in plugin and an administrator', () => {
  const access = { plugins: ['school', 'library'], audience: 'TENANT_ADMIN' };
  const admin = {
    audience: ['TENANT_MEMBER', 'TENANT_ADMIN'],
    pluginSlug: 'school',
    permissions: new Set(),
  };
  assert.equal(inScope(access, admin), true);
  assert.equal(inScope(access, { ...admin, pluginSlug: 'library' }), true);
  assert.equal(inScope(access, { ...admin, pluginSlug: 'example' }), false);
  assert.equal(inScope(access, { ...admin, audience: ['TENANT_MEMBER'] }), false);
  assert.equal(inScope({ ...access, plugins: [] }, admin), false);
});

test('only visible sections produce separators, independent of ownership and permissions', () => {
  const items = assembleNavigation([
    { owner: 'core', items: [reports] },
    { owner: 'core', section: 'sample', items: [{ ...reports, id: 'other' }] },
    { owner: 'sample', items: [reports] },
    { owner: 'sample', items: [{ ...reports, id: 'second' }] },
  ]);
  const separators = (rows) => renderNavigation(rows, 'en').map((item) => item.dividerBefore);
  assert.deepEqual(separators(items), [false, true, true, false]);
  assert.deepEqual(separators([items[0], ...items.slice(2)]), [false, true, false]);
  assert.deepEqual(separators(items.slice(2)), [false, false]);
  assert.deepEqual(separators([]), []);
});
