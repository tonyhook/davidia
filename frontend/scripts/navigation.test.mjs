import assert from 'node:assert/strict';
import test from 'node:test';

import {
  assembleNavigation,
  workspaceNavigation,
} from '../apps/admin-web/src/app/core/navigation/items.ts';

const reports = {
  id: 'reports',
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

test('workspace orders plugins by the business and filters the example by tenant permissions', async () => {
  const { default: example } = await import('../packages/biz-example/src/index.ts');
  const menu = example.resources.find((resource) => resource.type === 'menu').value;
  const sources = [
    { owner: 'example', items: menu },
    { owner: 'other', items: menu },
  ];
  const allowed = ['other:report:read', 'example:report:read', 'example:record:read'];
  assert.deepEqual(
    workspaceNavigation(sources, allowed).map((item) => item.path),
    ['/biz/other/report', '/biz/example/records', '/biz/example/report'],
  );
  assert.deepEqual(
    workspaceNavigation(sources, ['example:record:read']).map((item) => item.id),
    ['example:records'],
  );
  assert.deepEqual(workspaceNavigation(sources, []), []);
});

test('client filters combine name or AppID with type and status', async () => {
  const { matchesClient } =
    await import('../apps/admin-web/src/app/features/clients/client-filter.ts');
  const client = {
    name: '湖畔',
    wechatAppId: 'wx123Ab',
    enabled: false,
    clientType: 'WECHAT_SERVICE_ACCOUNT',
  };
  assert.equal(matchesClient(client, 'wx123a', 'disabled', client.clientType), true);
  assert.equal(matchesClient(client, '湖', 'all', 'all'), true);
  assert.equal(matchesClient(client, '湖', 'enabled', 'all'), false);
  assert.equal(matchesClient(client, '', 'all', 'WECHAT_MINI_PROGRAM'), false);
});
