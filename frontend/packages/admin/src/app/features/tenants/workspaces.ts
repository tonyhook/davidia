import { Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatTooltipModule } from '@angular/material/tooltip';

import { injectTranslations } from '@davidia/plugin-api';

import { AuthService } from '#core/auth/auth.service';

import { tenantTranslations } from './translations';

@Component({
  selector: 'app-workspaces',
  imports: [MatButtonModule, MatCardModule, MatIconModule, MatProgressBarModule, MatTooltipModule],
  templateUrl: './workspaces.html',
  styleUrl: './workspaces.scss',
})
export class Workspaces {
  readonly auth = inject(AuthService);
  readonly text = injectTranslations(tenantTranslations);
  readonly loading = signal(false);
  readonly failed = signal(false);

  constructor() {
    void this.refresh();
  }

  async refresh() {
    if (this.loading() || this.auth.busy()) {
      return;
    }

    this.loading.set(true);
    this.failed.set(false);
    try {
      await this.auth.refreshWorkspaces();
    } catch {
      this.failed.set(true);
    } finally {
      this.loading.set(false);
    }
  }

  async select(id: number, action: 'enter' | 'exit') {
    this.failed.set(false);
    try {
      await this.auth.changeWorkspace(id, action);
    } catch {
      this.failed.set(true);
    }
  }
}
