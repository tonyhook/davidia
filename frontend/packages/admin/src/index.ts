import { bootstrapApplication } from '@angular/platform-browser';

import type { BusinessPlugin } from '@davidia/plugin-api';

import { AdminApp } from './app/app';
import { adminConfig } from './app/app.config';
import { selectPlugins } from './app/core/plugins/registry';

export function bootstrapAdmin<D extends Record<string, string>>(
  dependencies: D,
  plugins: Record<Extract<keyof D, `@davidia/biz-${string}`>, BusinessPlugin>,
) {
  return bootstrapApplication(AdminApp, adminConfig(selectPlugins(dependencies, plugins)));
}
