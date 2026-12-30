import { spawnSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

import { verifyDeployment } from './business-plugins.mjs';

function pnpm(cwd, ...args) {
  const options = {
    cwd,
    stdio: 'inherit',
    shell: process.platform === 'win32',
  };

  let result = spawnSync('pnpm', args, options);
  if (result.error?.code === 'ENOENT') {
    result = spawnSync('corepack', ['pnpm', ...args], options);
  }

  if (result.error) {
    throw result.error;
  }
  if (result.status !== 0) {
    process.exit(result.status ?? 1);
  }
}

const tree = JSON.parse(readFileSync(process.argv[2], 'utf8'));
const { dependencies } = JSON.parse(readFileSync('apps/admin-web/package.json', 'utf8'));
verifyDeployment(tree, dependencies);

for (const cwd of new Set([resolve(import.meta.dirname, '..'), process.cwd()])) {
  pnpm(cwd, 'install', '--frozen-lockfile');
}

pnpm(process.cwd(), 'exec', 'eslint', 'packages/biz-*/**/*.ts', '--no-error-on-unmatched-pattern');
pnpm(process.cwd(), 'build');
