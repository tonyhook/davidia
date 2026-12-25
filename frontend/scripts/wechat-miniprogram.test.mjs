import assert from 'node:assert/strict';
import test from 'node:test';

import { createClient } from '../packages/wechat-miniprogram/src/index.ts';

test('only explicit login exchanges a code and credentials stay in one client', async () => {
  const calls = [];
  const wx = {
    login({ success }) {
      calls.push('login');
      success({ code: 'temporary' });
    },
    request(options) {
      calls.push(options);
      options.success({
        statusCode: options.url.endsWith('/expired') ? 401 : 200,
        data: 'ok',
        header: { authorization: 'Bearer example' },
      });
    },
  };

  const client = createClient(wx, 'https://example.org', 'sample');
  const other = createClient(wx, 'https://example.org', 'other');
  assert.deepEqual(calls, []);

  assert.equal(await client.request('/home'), 'ok');
  assert.deepEqual(calls[0].header, {});

  await client.login();
  assert.equal(calls[1], 'login');
  assert.equal(calls[2].url, 'https://example.org/api/apps/plugins/sample/login');
  assert.deepEqual(calls[2].data, { code: 'temporary' });

  await other.request('/home');
  assert.deepEqual(calls.at(-1).header, {});
  await client.request('/home');
  assert.deepEqual(calls.at(-1).header, { Authorization: 'Bearer example' });

  await assert.rejects(client.request('/../other/home'));
  await assert.rejects(client.request('/expired'), { status: 401 });
  await client.request('/home');
  assert.deepEqual(calls.at(-1).header, {});

  await client.login();
  await client.logout();
  assert.equal(calls.at(-1).header.Authorization, 'Bearer example');
  await client.request('/home');
  assert.deepEqual(calls.at(-1).header, {});
});
