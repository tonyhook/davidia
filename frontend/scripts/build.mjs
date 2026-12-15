import { spawnSync } from 'node:child_process';

import { available, backend, mavenProjects, selectPlugins } from './plugin-selection.mjs';

function main(args) {
  if (args.includes('--help') || args.includes('-h')) {
    console.log(
      'Usage: ./build [--core | plugin ...]\n       ./build --list\nDefault: conf/plugins.json\nExample: ./build example',
    );
    return;
  }
  if (args.length === 1 && args[0] === '--list') {
    console.log(available.join('\n'));
    return;
  }

  const plugins = selectPlugins(args);
  console.log('Plugins: ' + (plugins.join(', ') || '(core only)'));
  const result = spawnSync('./mvnw', [...mavenProjects(plugins), 'clean', 'package'], {
    cwd: backend,
    stdio: 'inherit',
  });
  if (result.error) {
    throw result.error;
  }
  if (result.status !== 0) {
    process.exitCode = result.status ?? 1;
    return;
  }
  console.log('JAR: backend/platform-server/target/davidia.jar');
}

try {
  main(process.argv.slice(2));
} catch (error) {
  console.error('[build] ' + error.message);
  process.exitCode = 1;
}
