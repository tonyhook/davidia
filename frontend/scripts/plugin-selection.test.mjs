import assert from 'node:assert/strict';
import test from 'node:test';

import { mavenProjects, selectPlugins } from './plugin-selection.mjs';

test('only an empty command line reads the shared plugin configuration', () => {
  assert.deepEqual(
    selectPlugins([], () => ['example']),
    ['example'],
  );
  assert.deepEqual(
    selectPlugins([], () => []),
    [],
  );
  assert.deepEqual(selectPlugins(['--core'], assert.fail), []);
  assert.deepEqual(selectPlugins(['example'], assert.fail), ['example']);
});

test('development and packaging select the same Maven projects', () => {
  assert.deepEqual(mavenProjects(selectPlugins(['--core'])), ['-pl', 'platform-server', '-am']);
  assert.deepEqual(mavenProjects(selectPlugins(['example', 'example'])), [
    '-pl',
    'platform-server',
    '-am',
    '-Pexample',
  ]);
});

test('rejects unknown plugins and ambiguous configuration before invoking Maven', () => {
  assert.throws(() => selectPlugins(['not-installed']), /Unknown plugin/);
  assert.throws(() => selectPlugins(['--core', 'example']), /either --core/);
});
