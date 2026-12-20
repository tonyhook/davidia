import assert from 'node:assert/strict';
import test from 'node:test';

import { admitPlugins } from '../apps/admin-web/src/app/core/plugins/registry.ts';
import example from '../packages/biz-example/src/index.ts';
import { availablePlugins, deploymentPlugins } from './business-plugins.mjs';

const selected = { packageName: '@davidia/biz-example', plugin: example };

test('the platform needs no plugin, and the example supplies its own descriptor and routes', () => {
  assert.deepEqual(admitPlugins([]), []);
  const [plugin] = admitPlugins([selected]);
  assert.equal(plugin.descriptor.slug, 'example');
  assert.equal(plugin.resources[0].type, 'routes');
  assert.equal(plugin.resources[0].value[0].path, 'records');
});

test('the host rejects collisions and a slug that does not match its package', () => {
  assert.throws(() => admitPlugins([selected, selected]), /Duplicate/);
  assert.throws(
    () => admitPlugins([{ ...selected, packageName: '@davidia/biz-other' }]),
    /does not match/,
  );
});

test('the host validates the descriptor before accepting a plugin', () => {
  for (const slug of ['core', 'platform', 'UPPER', 'a_b', '-a', 'a--b', 'a-', 'a'.repeat(33)]) {
    const plugin = { descriptor: { ...example.descriptor, slug }, resources: [] };
    assert.throws(() => admitPlugins([{ ...selected, plugin }]), /Invalid or reserved/);
  }
  const plugin = { descriptor: { ...example.descriptor, version: ' ' }, resources: [] };
  assert.throws(() => admitPlugins([{ ...selected, plugin }]), /Missing name or version/);
});

test('deployment follows resolved business modules, not profile names or all available pages', () => {
  const groupId = 'com.addavidia.platform';
  const server = { groupId, artifactId: 'platform-server' };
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
      { groupId, artifactId: 'platform-core' },
      { groupId: 'org.other', artifactId: 'biz-library' },
      { groupId, artifactId: 'biz-example', children: [extra] },
      extra,
    ],
  };
  assert.deepEqual(deploymentPlugins(tree, available), ['biz-example', 'biz-extra']);
  assert.throws(() => deploymentPlugins(tree, ['biz-example']), /@davidia\/biz-extra/);
});

test('plugin menu links must target their own route with the same permission', () => {
  for (const [path, permission] of [
    ['../tenants', 'record:read'],
    ['records', 'report:read'],
  ]) {
    const plugin = {
      ...example,
      resources: [
        example.resources[0],
        { type: 'menu', value: [{ id: 'records', path, permission }] },
      ],
    };
    assert.throws(() => admitPlugins([{ ...selected, plugin }]), /matching route/);
  }
});
