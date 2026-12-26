import assert from 'node:assert/strict';
import test from 'node:test';

import example from '../packages/biz-example/src/index.ts';

test('the example plugin supplies the records route', () => {
  assert.equal(example.descriptor.slug, 'example');
  const routes = example.resources.find(({ type }) => type === 'routes');
  assert.equal(routes.value[0].path, 'records');
});

test('the records page supplies an empty message in both languages', () => {
  const resource = example.resources.find(({ type }) => type === 'translations');
  assert.equal(resource.value.messages.en['records.empty'], 'No example records yet.');
  assert.equal(resource.value.messages['zh-CN']['records.empty'], '暂无示例记录。');
});
