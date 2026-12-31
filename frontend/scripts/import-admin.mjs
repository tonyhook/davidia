import { readFileSync } from 'node:fs';
import { registerHooks } from 'node:module';

import ts from 'typescript';

const admin = new URL('../packages/admin/src/app/', import.meta.url);

// Node strips types but cannot execute Angular decorators.
export async function importAdmin(path) {
  const hooks = registerHooks({
    resolve(id, context, next) {
      if (context.parentURL?.startsWith(admin.href) && id.startsWith('./') && !id.endsWith('.ts')) {
        return next(id + '.ts', context);
      }
      return next(id, context);
    },
    load(url, context, next) {
      if (!url.startsWith(admin.href) || !url.endsWith('.ts')) {
        return next(url, context);
      }
      const source = ts.transpile(readFileSync(new URL(url), 'utf8'), {
        target: ts.ScriptTarget.ES2022,
        module: ts.ModuleKind.ESNext,
        experimentalDecorators: true,
      });
      return { format: 'module', source, shortCircuit: true };
    },
  });
  try {
    return await import(new URL(path, admin));
  } finally {
    hooks.deregister();
  }
}
