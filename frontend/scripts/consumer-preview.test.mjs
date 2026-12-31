import assert from 'node:assert/strict';
import test from 'node:test';

import { previewGrants } from '../packages/admin/src/app/features/tenants/consumer-preview.ts';

const state = {
  permissions: { read: {}, write: {} },
  roles: { 1: { name: 'R', permissions: ['read', 'removed'] } },
  groups: { 2: { name: 'G', permissions: ['read', 'write'], roles: [1] } },
};
const user = {
  userEnabled: true,
  grantsActive: true,
  permissions: ['read'],
  roles: [1],
  groups: [2],
};

test('preview deduplicates grants, preserves all sources and excludes withdrawn permissions', () => {
  const result = previewGrants(state, user);

  assert.equal(result.effectiveCount, 2);
  assert.deepEqual(result.sources.get('read'), [
    [],
    ['role', 'R'],
    ['group', 'G'],
    ['group', 'G', 'R'],
  ]);
  assert.equal(result.sources.has('removed'), false);

  const revoked = previewGrants(state, { ...user, groups: [], permissions: [] });
  assert.equal(revoked.effectiveCount, 1);
  assert.deepEqual(revoked.sources.get('read'), [['role', 'R']]);
});

test('disabled users and paused grants retain selections without effective access', () => {
  for (const status of [{ userEnabled: false }, { grantsActive: false }]) {
    const result = previewGrants(state, { ...user, ...status });
    assert.equal(result.sources.size, 2);
    assert.equal(result.effectiveCount, 0);
  }
});
