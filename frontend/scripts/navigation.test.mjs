import assert from 'node:assert/strict';
import test from 'node:test';

import { assembleNavigation, canOpen } from '../packages/admin/src/app/core/navigation/items.ts';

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

test('an administration page requires its declared audience', () => {
  const access = { audience: 'GLOBAL_ADMIN' };
  assert.equal(canOpen(access, 'GLOBAL_ADMIN'), true);
  assert.equal(canOpen(access, 'BIZ_ADMIN'), false);
  assert.equal(canOpen(access, null), false);
});

test('a shared administration page accepts either administrator', () => {
  const access = { audience: ['BIZ_ADMIN', 'TENANT_ADMIN'] };
  assert.equal(canOpen(access, 'BIZ_ADMIN'), true);
  assert.equal(canOpen(access, 'TENANT_ADMIN'), true);
  assert.equal(canOpen(access, 'GLOBAL_ADMIN'), false);
  assert.equal(canOpen(access, null), false);
});
