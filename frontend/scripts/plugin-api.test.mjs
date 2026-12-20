import assert from 'node:assert/strict';
import test from 'node:test';

import { createPluginApi } from '../packages/plugin-api/src/api.ts';

test('tenant URLs require an active tenant', () => {
  const api = createPluginApi({ slug: 'test-charts' });
  assert.throws(() => api.tenant('/records'), /No active tenant/);
});

test('a client keeps the original tenant scope and supports an absolute service URL', () => {
  const options = { slug: 'example', baseUrl: 'https://example.test/service/', tenantId: 12 };
  const api = createPluginApi(options);
  options.tenantId = 23;
  assert.equal(
    api.tenant('/records/7'),
    'https://example.test/service/api/plugins/example/tenants/12/records/7',
  );
  assert.equal(
    createPluginApi(options).tenant('/records'),
    'https://example.test/service/api/plugins/example/tenants/23/records',
  );
});

test('clients reject invalid scope and paths that can leave their namespace', () => {
  for (const tenantId of [0, -1, 1.5, NaN, Number.MAX_SAFE_INTEGER + 1]) {
    assert.throws(() => createPluginApi({ slug: 'example', tenantId }));
  }
  for (const slug of ['core', '../other', 'Example']) {
    assert.throws(() => createPluginApi({ slug }));
  }
  for (const baseUrl of ['//other.test', 'https://host/?a', 'file:///tmp']) {
    assert.throws(() => createPluginApi({ slug: 'example', baseUrl }));
  }
  const api = createPluginApi({ slug: 'example', tenantId: 1 });
  for (const path of [
    'records',
    '//host',
    '/../other',
    '/%2e%2e/other',
    '/a%2fb',
    '/a\\b',
    '/a?b',
    '/a#b',
  ]) {
    assert.throws(() => api.tenant(path));
  }
});
