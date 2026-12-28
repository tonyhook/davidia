import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { mkdtempSync, rmSync } from 'node:fs';
import { createRequire } from 'node:module';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';

function setup(t) {
  const temp = mkdtempSync(join(tmpdir(), 'example-miniapp-'));
  t.after(() => rmSync(temp, { recursive: true, force: true }));
  const target = join(temp, 'source');
  const js = join(temp, 'compiled');
  const require = createRequire(import.meta.url);

  execFileSync(join(import.meta.dirname, '../../export-miniapp'), [target]);
  const root = join(target, 'miniprogram');
  for (const route of require(join(root, 'app.json')).pages) {
    assert.ok(require(join(root, `${route}.json`)));
  }

  execFileSync(process.execPath, [
    require.resolve('typescript/bin/tsc'),
    '-p',
    target,
    '--noEmit',
    'false',
    '--rootDir',
    root,
    '--outDir',
    js,
  ]);

  const config = require(join(js, 'config.js'));
  config.deployment.deploymentKey = 'public';

  let page;
  const calls = [];
  const responses = [];
  function respond(data, statusCode = 200) {
    responses.push({ statusCode, data });
  }

  globalThis.wx = {
    login({ success }) {
      success({ code: 'mock' });
    },
    request(options) {
      calls.push(options);
      options.success(responses.shift());
    },
  };
  globalThis.Page = (options) => {
    page = {
      ...options,
      setData(patch) {
        Object.assign(this.data, patch);
      },
    };
  };
  t.after(() => {
    delete globalThis.wx;
    delete globalThis.Page;
  });
  require(join(js, 'pages/home/index.js'));
  return { page, calls, respond };
}

const finish = () => new Promise((resolve) => setImmediate(resolve));

test('the exported Mini Program signs in, selects a tenant and drops its session on logout', async (t) => {
  const { page, calls, respond } = setup(t);
  respond({ client: 'miniapp' });
  respond({ token: 'session' });
  respond([
    { id: 4, name: 'School' },
    { id: 9, name: 'School' },
    { id: 12, name: 'College' },
  ]);
  respond([{ tenantId: 4, signedInAt: 1000 }]);
  respond(null);

  page.onLoad();
  await finish();
  assert.equal(page.data.connected, true);

  page.login();
  page.login();
  await finish();
  assert.equal(page.data.signedIn, true);

  page.select({ detail: { value: '0' } });
  await finish();
  assert.deepEqual(
    page.data.tenants.map((tenant) => tenant.label),
    ['#4 · School', '#9 · School', 'College'],
  );
  assert.equal(page.data.selected, '#4 · School');
  assert.ok(page.data.time);
  assert.equal(calls[3].url, 'https://api.example.com/api/client/example/tenants/4/records');
  assert.equal(calls[3].header.Authorization, 'Bearer session');
  assert.equal(calls[0].header.Authorization, undefined);

  page.logout();
  await finish();
  assert.equal(calls.length, 5);
  assert.ok(calls.every((call) => call.header['X-Deployment-Key'] === 'public'));
  assert.equal(page.data.signedIn, false);
  assert.deepEqual(page.data.tenants, []);
});

test('refreshing coverage after a denial clears the old selection and keeps the session', async (t) => {
  const { page, calls, respond } = setup(t);
  respond({ client: 'miniapp' });
  page.onLoad();
  await finish();

  respond({ token: 'session' });
  respond([{ id: 4, name: 'School' }]);
  page.login();
  await finish();

  respond(null, 403);
  page.select({ detail: { value: '0' } });
  await finish();
  assert.ok(page.data.error);
  assert.equal(page.data.selected, '');

  respond({ client: 'miniapp' });
  respond([{ id: 9, name: 'College' }]);
  page.onLoad();
  await finish();
  assert.equal(page.data.signedIn, true);
  assert.equal(page.data.error, '');
  assert.equal(page.data.selected, '');
  assert.equal(page.data.time, '');

  respond([{ tenantId: 9, signedInAt: 2000 }]);
  page.select({ detail: { value: '0' } });
  await finish();
  assert.equal(page.data.selected, 'College');
  assert.ok(page.data.time);
  assert.equal(calls.at(-1).header.Authorization, 'Bearer session');
  assert.ok(calls.at(-1).url.endsWith('/tenants/9/records'));

  respond([]);
  await page.loadTenants();
  assert.deepEqual(page.data.tenants, []);
  assert.equal(page.data.selected, '');
  assert.equal(page.data.time, '');
});
