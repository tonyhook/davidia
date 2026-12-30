import assert from 'node:assert/strict';
import test from 'node:test';

import { admitPlugins, selectPlugins } from '../packages/admin/src/app/core/plugins/registry.ts';

const sample = { descriptor: { slug: 'sample', name: 'Sample', version: '1' }, resources: [] };
const selected = { packageName: '@davidia/biz-sample', plugin: sample };

test('admin registration must match the application dependencies in both directions', () => {
  const dependencies = { '@davidia/admin': 'workspace:*', [selected.packageName]: 'workspace:*' };
  const plugins = { [selected.packageName]: sample };

  assert.deepEqual(selectPlugins({ '@davidia/admin': 'workspace:*' }, {}), []);
  assert.deepEqual(admitPlugins(selectPlugins(dependencies, plugins)), [sample]);
  assert.throws(() => selectPlugins(dependencies, {}), /Missing admin plugin/);
  assert.throws(() => selectPlugins({}, plugins), /Undeclared admin plugin/);
});

test('the host accepts an empty selection or a valid plugin', () => {
  assert.deepEqual(admitPlugins([]), []);
  assert.deepEqual(admitPlugins([selected]), [sample]);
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
    const plugin = { descriptor: { ...sample.descriptor, slug }, resources: [] };
    assert.throws(() => admitPlugins([{ ...selected, plugin }]), /Invalid or reserved/);
  }

  const plugin = { descriptor: { ...sample.descriptor, version: ' ' }, resources: [] };
  assert.throws(() => admitPlugins([{ ...selected, plugin }]), /Missing name or version/);
});
