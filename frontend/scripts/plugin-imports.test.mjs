import assert from 'node:assert/strict';
import test from 'node:test';

import { ESLint } from 'eslint';

const eslint = new ESLint();

async function violations(code) {
  const [result] = await eslint.lintText(code, { filePath: 'packages/biz-sample/src/page.ts' });
  return result.messages.map((message) => message.ruleId);
}

test('business pages can use the public API, libraries and local modules', async () => {
  assert.deepEqual(
    await violations(`
    import { activeTenantId } from '@davidia/plugin-api';
    import { inject } from '@angular/core';
    export { page } from './page';
    export const lazy = () => import('../src/lazy');
  `),
    [],
  );
});

test('business pages cannot import the host or reach across package boundaries', async () => {
  for (const code of [
    "import { bootstrapAdmin } from '@davidia/admin';",
    "import type { X } from '@davidia/plugin-api/src/index';",
    "export * from '../../../../platform/frontend/packages/admin/src/app/core/navigation/items';",
    "export { X } from '../../biz-other/src/page';",
    "const load = () => import('@davidia/biz-other');",
    "type X = import('@davidia/admin').X;",
  ]) {
    assert.ok((await violations(code)).includes('davidia/plugin-imports'), code);
  }
});
