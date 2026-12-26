import { bootstrapApplication } from '@angular/platform-browser';

import { AdminApp } from './app/app';
import { adminConfig } from './app/app.config';
import type { SelectedPlugin } from './app/core/plugins/registry';

export function bootstrapAdmin(plugins: readonly SelectedPlugin[] = []) {
  return bootstrapApplication(AdminApp, adminConfig(plugins));
}
