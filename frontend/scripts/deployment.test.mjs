import assert from 'node:assert/strict';
import test from 'node:test';

import { availablePlugins, deploymentPlugins, verifyDeployment } from './business-plugins.mjs';

test('deployment follows resolved business modules, not profile names or all available pages', () => {
  const groupId = 'cc.tonyhook';
  const server = { groupId, artifactId: 'davidia-server' };
  const available = availablePlugins({
    '@davidia/plugin-api': 'workspace:*',
    '@davidia/biz-example': 'workspace:*',
    '@davidia/biz-extra': 'workspace:*',
    '@davidia/biz-unused': 'workspace:*',
  });
  assert.deepEqual(deploymentPlugins(server, available), []);

  const extra = { groupId, artifactId: 'biz-extra' };
  const tree = {
    ...server,
    children: [
      { groupId, artifactId: 'davidia-core' },
      { groupId: 'org.other', artifactId: 'biz-library' },
      { groupId, artifactId: 'biz-example', children: [extra] },
      extra,
    ],
  };

  assert.deepEqual(deploymentPlugins(tree, available), ['biz-example', 'biz-extra']);
  assert.throws(() => deploymentPlugins(tree, ['biz-example']), /@davidia\/biz-extra/);
});

test('an application must declare the same plugins on both sides', () => {
  const tree = {
    groupId: 'cc.tonyhook',
    artifactId: 'server',
    children: [],
  };
  const admin = { '@davidia/biz-example': 'workspace:*' };

  assert.throws(() => verifyDeployment(tree, admin), /Missing server dependency/);

  tree.children.push({ groupId: tree.groupId, artifactId: 'biz-example' });
  assert.throws(() => verifyDeployment(tree, {}), /Missing admin-web dependency/);

  verifyDeployment(tree, admin);
});
