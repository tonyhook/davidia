import { copyFileSync, mkdirSync } from 'node:fs';
import { join, resolve } from 'node:path';

const root = resolve(import.meta.dirname, '..');
const source = join(root, 'apps/miniapp-example');

export function packageExample(output) {
  mkdirSync(join(output, 'miniprogram/pages/home'), { recursive: true });

  // Only ship source files. DevTools can create project-local settings beside them.
  for (const file of [
    'README.md',
    'README.zh.md',
    'project.config.json',
    'tsconfig.json',
    'miniprogram/app.ts',
    'miniprogram/app.json',
    'miniprogram/config.ts',
    'miniprogram/native.d.ts',
    'miniprogram/pages/home/index.ts',
    'miniprogram/pages/home/index.wxml',
    'miniprogram/pages/home/index.wxss',
  ]) {
    copyFileSync(join(source, file), join(output, file));
  }

  copyFileSync(
    join(root, 'packages/wechat-miniprogram/src/index.ts'),
    join(output, 'miniprogram/sdk.ts'),
  );
}

if (import.meta.main) {
  const output = join(root, 'dist/miniapp-example');
  packageExample(output);
  console.log(output);
}
