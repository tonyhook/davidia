import { spawn } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { createServer } from 'node:net';
import { constants as osConstants } from 'node:os';
import { delimiter, resolve } from 'node:path';

const root = process.cwd();
const backend = resolve(root, 'backend');
const frontend = resolve(root, 'frontend');
const platform = resolve(import.meta.dirname, '..');
const [serverModule, mainClass, ...options] = process.argv.slice(2);

const apiPort = 8080;
const debugPort = 5005;
const defaultWebPort = 4200;
const maxPort = 65_535;
const shutdownGraceMs = 5_000;
const config = resolve(root, 'conf/application.yml');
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

async function main(args) {
  if (args.includes('--help') || args.includes('-h')) {
    console.log('Usage: ./launch [--backend | --frontend] [--debug]');
    return;
  }
  if (args.some((arg) => !['--backend', '--frontend', '--debug'].includes(arg))) {
    throw new Error('Expected --backend or --frontend');
  }

  const server = !args.includes('--frontend');
  const web = !args.includes('--backend');
  const debug = args.includes('--debug');
  if (debug && !server) {
    throw new Error('--debug requires the backend.');
  }
  if (!server && !web) {
    throw new Error('Use ./launch without flags to start both services.');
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
    if (debug) {
      await checkPort('127.0.0.1', debugPort);
    }
  }

  if (web) {
    for (const cwd of new Set([platform, frontend])) {
      await run(cwd, 'corepack', ['pnpm', 'install', '--frozen-lockfile']);
    }
  }

  const tasks = [];
  if (server) {
    await run(backend, './mvnw', [
      'package',
      '-DskipTests',
      '-Ddavidia.skipFrontend=true',
      'dependency:build-classpath',
      '-DincludeScope=runtime',
      '-Dmdep.outputFile=target/dev-classpath',
    ]);

    const target = resolve(backend, serverModule, 'target');
    const cp = readFileSync(resolve(target, 'dev-classpath'), 'utf8').trim().split(delimiter);
    console.log(`API: http://localhost:${apiPort}`);
    tasks.push(
      run(root, 'java', [
        ...(debug
          ? [`-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=127.0.0.1:${debugPort}`]
          : []),
        '-cp',
        [resolve(target, 'classes'), ...cp].join(delimiter),
        mainClass,
        '--spring.config.additional-location=optional:file:' + config,
        `--server.port=${apiPort}`,
      ]),
    );
  }

  if (web) {
    console.log('Admin: http://localhost:' + port);
    tasks.push(run(frontend, 'corepack', ['pnpm', 'start', '--port=' + port]));
  }

  await Promise.race(tasks);
  stop(0);
}

try {
  await main(options);
} catch (error) {
  if (!stopping) {
    console.error('[launch] ' + error.message);
  }
  stop(1);
}
