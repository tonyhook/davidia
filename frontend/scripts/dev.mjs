import { spawn } from 'node:child_process';
import { constants, copyFileSync, existsSync, readFileSync } from 'node:fs';
import { createServer } from 'node:net';
import { constants as osConstants } from 'node:os';
import { delimiter, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

import { availablePlugins } from './business-plugins.mjs';

const apiPort = 8080;
const defaultWebPort = 4200;
const maxPort = 65_535;
const shutdownGraceMs = 5_000;
const root = fileURLToPath(new URL('../../', import.meta.url));
const backend = resolve(root, 'backend');
const frontend = resolve(root, 'frontend');
const config = resolve(root, 'conf/application.yml');
const manifest = JSON.parse(readFileSync(resolve(frontend, 'apps/admin-web/package.json'), 'utf8'));
const available = availablePlugins(manifest.dependencies)
  .filter((name) => existsSync(resolve(backend, name, 'pom.xml')))
  .map((name) => name.slice('biz-'.length));

const groups = new Set();
let stopping = false;

function stop(code) {
  if (stopping) {
    return;
  }
  stopping = true;
  process.exitCode = code;
  // Each tool owns a process group, including Maven's JVM and Angular's CLI.
  function terminate(signal) {
    for (const pid of groups) {
      try {
        process.kill(-pid, signal);
      } catch (error) {
        if (error.code !== 'ESRCH') {
          throw error;
        }
      }
    }
  }
  terminate('SIGTERM');
  setTimeout(() => terminate('SIGKILL'), shutdownGraceMs).unref();
}

// Shells encode signal termination as 128 plus the signal number.
const signalExitBase = 128;
for (const signal of ['SIGINT', 'SIGTERM']) {
  process.on(signal, () => stop(signalExitBase + osConstants.signals[signal]));
}

function run(cwd, executable, args) {
  if (stopping) {
    throw new Error('Stopped');
  }
  return new Promise((done, fail) => {
    const child = spawn(executable, args, {
      cwd,
      detached: true,
      stdio: ['ignore', 'inherit', 'inherit'],
    });
    if (child.pid) {
      groups.add(child.pid);
    }
    child.once('error', fail);
    child.once('exit', (code, signal) => {
      groups.delete(child.pid);
      if (code === 0) {
        done();
      } else {
        fail(new Error(executable + ' exited (' + (signal ?? code) + ')'));
      }
    });
  });
}

function checkPort(host, port) {
  return new Promise((done, fail) => {
    const server = createServer();
    server.once('error', (error) =>
      fail(
        new Error(
          host +
            ':' +
            port +
            ' ' +
            error.code +
            ' — stop the existing service or start only the other side.',
        ),
      ),
    );
    server.listen(port, host, () => server.close(done));
  });
}

function configuredPlugins() {
  const file = resolve(root, 'conf/dev.json');
  if (!existsSync(file)) {
    copyFileSync(resolve(root, 'conf/dev.example.json'), file, constants.COPYFILE_EXCL);
  }
  let settings;
  try {
    settings = JSON.parse(readFileSync(file, 'utf8'));
  } catch (error) {
    throw new Error('conf/dev.json: ' + error.message);
  }
  if (
    !Array.isArray(settings?.plugins) ||
    !settings.plugins.every((name) => typeof name === 'string')
  ) {
    throw new Error('conf/dev.json: expected a "plugins" array of plugin names.');
  }
  return settings.plugins;
}

async function main(args) {
  if (args.includes('--help') || args.includes('-h')) {
    console.log(
      'Usage: ./dev [--backend | --frontend] [plugin ...]\n       ./dev --configured\n       ./dev --list\nExample: ./dev example',
    );
    return;
  }
  if (args.length === 1 && args[0] === '--list') {
    console.log(available.join('\n'));
    return;
  }
  const server = !args.includes('--frontend');
  const web = !args.includes('--backend');
  if (!server && !web) {
    throw new Error('Use ./dev without flags to start both services.');
  }
  const names = args.filter((arg) => arg !== '--frontend' && arg !== '--backend');
  if (names.includes('--configured') && names.length !== 1) {
    throw new Error('Use either --configured or explicit plugin names.');
  }
  const plugins = [...new Set(names[0] === '--configured' ? configuredPlugins() : names)];
  for (const slug of plugins) {
    if (!available.includes(slug)) {
      throw new Error('Unknown plugin: ' + slug + '. Available: ' + available.join(', '));
    }
  }
  if (server && !existsSync(config)) {
    throw new Error('Configure conf/application.yml from conf/application.example.yml first.');
  }
  const port = Number(process.env.DAVIDIA_DEV_PORT ?? defaultWebPort);
  if (web) {
    if (!Number.isInteger(port) || port < 1 || port > maxPort || port === apiPort) {
      throw new Error('Invalid DAVIDIA_DEV_PORT');
    }
    await checkPort('localhost', port);
  }
  if (server) {
    await checkPort('127.0.0.1', apiPort);
  }
  console.log('Plugins: ' + (plugins.join(', ') || '(core only)'));
  const modules = plugins.map((slug) => 'biz-' + slug);
  if (web) {
    const install = ['install', '--frozen-lockfile'];
    try {
      await run(frontend, 'pnpm', install);
    } catch (error) {
      if (error.code !== 'ENOENT') {
        throw error;
      }
      await run(frontend, 'corepack', ['pnpm', ...install]);
    }
  }
  const tasks = [];
  if (server) {
    await run(backend, './mvnw', [
      '-pl',
      'platform-server',
      '-am',
      ...(plugins.length ? ['-P' + plugins.join(',')] : []),
      'compile',
      'dependency:build-classpath',
      '-DincludeScope=runtime',
      '-Dmdep.outputFile=target/dev-classpath',
    ]);
    const target = resolve(backend, 'platform-server/target');
    const cp = readFileSync(resolve(target, 'dev-classpath'), 'utf8').trim().split(delimiter);
    for (const module of modules) {
      if (!cp.includes(resolve(backend, module, 'target/classes'))) {
        throw new Error('Maven profile did not load ' + module);
      }
    }
    console.log(`API: http://localhost:${apiPort}`);
    tasks.push(
      run(root, 'java', [
        '-cp',
        [resolve(target, 'classes'), ...cp].join(delimiter),
        'com.addavidia.platform.DavidiaApplication',
        '--spring.config.location=file:' + config,
        `--server.port=${apiPort}`,
      ]),
    );
  }
  if (web) {
    console.log('Admin: http://localhost:' + port);
    tasks.push(
      run(frontend, process.execPath, [
        'scripts/admin-web.mjs',
        'serve',
        '--port=' + port,
        ...(modules.length ? ['--plugins=' + modules.join(',')] : []),
      ]),
    );
  }
  await Promise.race(tasks);
  stop(0);
}

try {
  await main(process.argv.slice(2));
} catch (error) {
  if (!stopping) {
    console.error('[dev] ' + error.message);
  }
  stop(1);
}
