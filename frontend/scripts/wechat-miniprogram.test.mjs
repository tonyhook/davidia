import assert from 'node:assert/strict';
import test from 'node:test';

import { createClient, RequestError } from '../packages/wechat-miniprogram/src/index.ts';

const deployment = { endpoint: 'https://api.example.com', deploymentKey: 'public' };

test('adds the deployment key and keeps authorization local to a single request', async () => {
  const sent = [];
  const client = createClient(
    {
      request(options) {
        sent.push(options);
        options.success({ statusCode: 200, data: 'ok' });
      },
    },
    'example',
    deployment,
  );
  assert.equal(await client.post('/login', { code: 'once' }), 'ok');
  await client.get('/records', 'Bearer visit');
  await client.get('/home');
  assert.equal(sent[0].url, 'https://api.example.com/api/client/example/login');
  assert.deepEqual(sent[0].data, { code: 'once' });
  assert.equal(sent[1].header.Authorization, 'Bearer visit');
  assert.deepEqual(sent[2].header, { 'X-Deployment-Key': 'public' });
});

test('rejects invalid paths and reports HTTP and network failures without retrying', async () => {
  let calls = 0;
  const client = createClient(
    {
      request(options) {
        if (++calls === 1) {
          options.success({ statusCode: 401, data: 'private' });
        } else {
          options.fail();
        }
      },
    },
    'example',
    deployment,
  );
  for (const path of ['//outside', '/../../other', '/%2e%2e/other', 'https://other']) {
    assert.throws(() => client.get(path));
  }
  await assert.rejects(
    client.get('/records'),
    (e) => e instanceof RequestError && e.status === 401,
  );
  await assert.rejects(client.get('/records'), (e) => e.status === 0);
  assert.equal(calls, 2);
});
