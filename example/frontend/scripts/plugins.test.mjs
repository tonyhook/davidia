import assert from 'node:assert/strict';
import test from 'node:test';

import example from '../packages/biz-example/src/index.ts';

test('the example plugin supplies the records route', () => {
  assert.equal(example.descriptor.slug, 'example');
  const routes = example.resources.find(({ type }) => type === 'routes');
  const page = routes.value[0];
  assert.equal(page.path, 'records');
  assert.equal(page.permission, 'record:read');
  assert.equal(page.menu.label('en'), 'Example records');
  assert.equal(page.menu.label('zh-CN'), '示例记录');
});

test('the records page supplies an empty message in both languages', () => {
  const resource = example.resources.find(({ type }) => type === 'translations');
  assert.equal(resource.value.messages.en['records.empty'], 'No example records yet.');
  assert.equal(resource.value.messages['zh-CN']['records.empty'], '暂无示例记录。');
});

test('the business workspace offers support tickets with a separate permission', () => {
  const routes = example.resources.find(({ type }) => type === 'routes');
  const page = routes.value.find(({ path }) => path === 'tickets');
  assert.equal(page.permission, 'ticket:read');
  assert.equal(page.menu.label('en'), 'Support tickets');
  assert.equal(page.menu.label('zh-CN'), '客服工单');
});
