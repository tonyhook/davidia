import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { createRequire } from 'node:module';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';

import { packageExample } from './package-example-miniapp.mjs';

test('standalone Example uses the SDK for guest access, sign-in, expiry and logout', async (t) => {
  const root = mkdtempSync(join(tmpdir(), 'davidia-example-'));
  t.after(() => {
    delete globalThis.wx;
    delete globalThis.Page;
    rmSync(root, {
      recursive: true,
      force: true,
    });
  });
  packageExample(root);

  const require = createRequire(import.meta.url);
  const project = require(join(root, 'project.config.json'));
  assert.equal(project.appid, 'touristappid');
  const source = join(root, project.miniprogramRoot);
  const [home] = require(join(source, 'app.json')).pages;
  const markup = readFileSync(join(source, home + '.wxml'), 'utf8');
  assert.match(markup, /bindtap="toggleSession"/);
  assert.match(markup, /bindtap="refresh"/);

  const out = join(root, 'compiled');
  execFileSync(process.execPath, [
    require.resolve('typescript/bin/tsc'),
    '-p',
    root,
    '--noEmit',
    'false',
    '--rootDir',
    source,
    '--outDir',
    out,
  ]);

  const calls = [];
  let expired = false;
  let page;
  globalThis.Page = (options) => {
    page = {
      ...options,
      setData(patch) {
        Object.assign(this.data, patch);
      },
    };
  };
  globalThis.wx = {
    login({ success }) {
      calls.push('wx.login');
      success({ code: 'test-code' });
    },
    request({ method, url, header, data, success }) {
      const path = new URL(url).pathname;
      calls.push(method + ' ' + path);
      const login = path.endsWith('/login');
      const signedIn = header.Authorization === 'Bearer test';
      if (login) {
        assert.deepEqual(data, { code: 'test-code' });
        assert.equal(header.Authorization, undefined);
      }
      if (path.endsWith('/logout')) {
        assert.ok(signedIn);
      }
      success({
        statusCode: expired ? 401 : login || method === 'POST' ? 204 : 200,
        header: login ? { Authorization: 'Bearer test' } : {},
        data: {
          title: 'Example',
          signedIn,
        },
      });
    },
  };

  require(join(out, home + '.js'));
  await page.onLoad();
  assert.match(page.data.error, /config.ts/);
  assert.deepEqual(calls, []);

  require(join(out, 'config.js')).origin = 'https://api.example.org';
  await page.refresh();
  assert.equal(page.data.status, '访客');
  await Promise.all([page.toggleSession(), page.toggleSession()]);
  assert.equal(page.data.status, '已登录');
  await page.toggleSession();
  assert.equal(page.data.status, '访客');
  assert.deepEqual(calls, [
    'GET /api/apps/plugins/example/home',
    'wx.login',
    'POST /api/apps/plugins/example/login',
    'GET /api/apps/plugins/example/home',
    'POST /api/apps/plugins/example/logout',
    'GET /api/apps/plugins/example/home',
  ]);

  await page.toggleSession();
  expired = true;
  await page.refresh();
  assert.match(page.data.error, /失效/);
  expired = false;
  await page.refresh();
  assert.equal(page.data.status, '访客');
  assert.equal(page.data.error, '');
});
