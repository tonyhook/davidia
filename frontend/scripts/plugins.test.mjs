import assert from 'node:assert/strict';
import test from 'node:test';

import { admitPlugins } from '../apps/admin-web/src/app/core/plugins/registry.ts';
import example from '../packages/biz-example/src/index.ts';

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
