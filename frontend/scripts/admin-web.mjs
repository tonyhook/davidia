import { spawnSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';

const [command, ...args] = process.argv.slice(2);
const app = 'apps/admin-web';
const readJson = (file) => JSON.parse(readFileSync(file, 'utf8'));
const { dependencies } = readJson(`${app}/package.json`);
const available = Object.keys(dependencies)
  .filter((name) => name.startsWith('@davidia/biz-'))
  .map((name) => name.slice('@davidia/'.length));

const flags = args.filter((arg) => arg === '--plugins' || arg.startsWith('--plugins='));
const selected = flags.length ? flags[0].slice('--plugins='.length).split(',') : [];
if (flags.length > 1 || selected.some((name) => !available.includes(name))) {
  console.error(`Expected --plugins=<comma-separated names>. Available: ${available.join(', ')}`);
  process.exit(1);
}
const plugins = [...new Set(selected)];
const angularArgs = args.filter((arg) => !flags.includes(arg));
const selectionId = createHash('sha256').update(JSON.stringify(plugins)).digest('hex').slice(0, 16);
const target = `${app}/.generated/${command === 'serve' ? 'serve' : 'build-' + selectionId}`;
mkdirSync(target, { recursive: true });
const packages = plugins.map((name) => JSON.stringify('@davidia/' + name));
const imports = packages.map((name, index) => `import plugin${index} from ${name};`);
const entries = packages.map((name, index) => `{ packageName: ${name}, plugin: plugin${index} }`);
writeFileSync(
  `${target}/plugins.ts`,
  [
    "import type { SelectedPlugin } from '@core/plugins/registry';",
    ...imports,
    `export const plugins: SelectedPlugin[] = [${entries.join(', ')}];`,
    '',
  ].join('\n'),
);

// TypeScript replaces the entire paths map when a child config overrides it.
const { paths } = readJson(`${app}/tsconfig.app.json`).compilerOptions;
for (const key of Object.keys(paths)) {
  paths[key] = paths[key].map((path) => '../../' + path);
}
paths['@davidia/active-plugins'] = ['./plugins.ts'];
writeFileSync(
  `${target}/tsconfig.json`,
  JSON.stringify({
    extends: '../../tsconfig.app.json',
    compilerOptions: { paths },
  }),
);
if (command === 'build') {
  angularArgs.push('--ts-config', `${target}/tsconfig.json`);
} else {
  angularArgs.push('--build-target', 'admin-web:build:pluginDev');
}
const require = createRequire(import.meta.url);
const result = spawnSync(
  process.execPath,
  [require.resolve('@angular/cli/bin/ng.js'), command, 'admin-web', ...angularArgs],
  { stdio: 'inherit' },
);
if (result.error) {
  throw result.error;
}
process.exitCode = result.status ?? 1;
