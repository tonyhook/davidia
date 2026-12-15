import { spawnSync } from 'node:child_process';
import { readFileSync } from 'node:fs';

import { availablePlugins, deploymentPlugins } from './business-plugins.mjs';

function pnpm(...args) {
  const options = {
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
const plugins = deploymentPlugins(tree, availablePlugins(dependencies));
pnpm('install', '--frozen-lockfile');
const selection = plugins.length ? ['--plugins=' + plugins.join(',')] : [];
pnpm('build', ...selection);
