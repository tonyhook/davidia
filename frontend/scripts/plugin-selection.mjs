import { constants, copyFileSync, existsSync, readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

import { availablePlugins } from './business-plugins.mjs';

export const root = fileURLToPath(new URL('../../', import.meta.url));
export const backend = resolve(root, 'backend');
export const frontend = resolve(root, 'frontend');
const manifest = JSON.parse(readFileSync(resolve(frontend, 'apps/admin-web/package.json'), 'utf8'));
export const available = availablePlugins(manifest.dependencies)
  .filter((name) => existsSync(resolve(backend, name, 'pom.xml')))
  .map((name) => name.slice('biz-'.length));

function configuredPlugins() {
  const file = resolve(root, 'conf/plugins.json');
  if (!existsSync(file)) {
    copyFileSync(resolve(root, 'conf/plugins.example.json'), file, constants.COPYFILE_EXCL);
  }
  let settings;
  try {
    settings = JSON.parse(readFileSync(file, 'utf8'));
  } catch (error) {
    throw new Error('conf/plugins.json: ' + error.message);
  }
  if (
    !Array.isArray(settings?.plugins) ||
    !settings.plugins.every((name) => typeof name === 'string')
  ) {
    throw new Error('conf/plugins.json: expected a "plugins" array of plugin names.');
  }
  return settings.plugins;
}

export function selectPlugins(names, load = configuredPlugins) {
  if (names.includes('--core')) {
    if (names.length !== 1) {
      throw new Error('Use either --core or explicit plugin names.');
    }
    return [];
  }
  const plugins = [...new Set(names.length ? names : load())];
  for (const slug of plugins) {
    if (!available.includes(slug)) {
      throw new Error('Unknown plugin: ' + slug + '. Available: ' + available.join(', '));
    }
  }
  return plugins;
}

export function mavenProjects(plugins) {
  return ['-pl', 'platform-server', '-am', ...(plugins.length ? ['-P' + plugins.join(',')] : [])];
}
