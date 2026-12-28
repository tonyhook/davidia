import assert from 'node:assert/strict';
import test from 'node:test';

import {
  deploymentEdit,
  deploymentRegistration,
  secretReplacement,
} from '../packages/admin/src/app/features/clients/deployments.ts';

test('switching away from WeChat omits previously typed credentials', () => {
  const fields = { name: ' Test ', appId: 'wxTest', appSecret: 'test-only' };
  const common = { name: 'Test', clientSlug: 'mobile', tenantIds: [1, 2] };
  for (const platform of ['IOS', 'ANDROID', 'WEB']) {
    assert.deepEqual(deploymentRegistration('mobile', platform, [1, 2], fields), {
      ...common,
      platform,
    });
  }
  assert.deepEqual(deploymentRegistration('mobile', 'WECHAT_MINI_PROGRAM', [1, 2], fields), {
    ...fields,
    ...common,
    platform: 'WECHAT_MINI_PROGRAM',
  });
});

test('deployment edits and credential replacement send disjoint versioned requests', () => {
  const row = { id: 1, version: 3, appId: 'wxTest', deploymentKey: 'public' };
  assert.deepEqual(deploymentEdit(row, ' Test ', false, [2]), {
    name: 'Test',
    enabled: false,
    tenantIds: [2],
    version: 3,
  });
  assert.deepEqual(secretReplacement(row, 'sample'), { appSecret: 'sample', version: 3 });
});
