import { HttpClient } from '@angular/common/http';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { MatProgressBarModule } from '@angular/material/progress-bar';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import type { BusinessDomain } from './records';
import { businessDomainTranslations } from './translations';

interface Status {
  state: 'EMPTY' | 'RUNNING' | 'FAILED' | 'READY';
  configured: boolean;
  canGenerate: boolean;
}

const pollIntervalMs = 4_000;

@Component({
  selector: 'app-branding',
  imports: [MatButtonModule, MatDialogModule, MatProgressBarModule],
  templateUrl: './branding.html',
  styles: `
    img {
      display: block;
      max-width: 100%;
      border-radius: var(--mat-sys-corner-medium);
    }
    .preview {
      display: flex;
      gap: 16px;
      align-items: flex-start;
    }
    .illustration {
      width: 70%;
    }
    .icon {
      width: 18%;
    }
    h2,
    p {
      overflow-wrap: anywhere;
    }
  `,
})
export class Branding {
  readonly domain = inject<BusinessDomain>(MAT_DIALOG_DATA);
  readonly text = injectTranslations(businessDomainTranslations);
  readonly status = signal<Status | null>(null);
  readonly preview = signal<{ illustration: string; icon: string } | null>(null);
  readonly failed = signal(false);
  readonly busy = signal(false);
  private readonly endpoint = '/api/domains/' + this.domain.id + '/branding';
  private readonly http = inject(HttpClient);
  private readonly destroy = inject(DestroyRef);
  private poll?: ReturnType<typeof setTimeout>;

  constructor() {
    this.destroy.onDestroy(() => clearTimeout(this.poll));
    void this.load();
  }

  async load(generate = false) {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.failed.set(false);
    try {
      if (generate) {
        await firstValueFrom(this.http.post(this.endpoint, null));
      }
      const status = await firstValueFrom(this.http.get<Status>(this.endpoint));
      this.status.set(status);
      if (this.destroy.destroyed) {
        return;
      }
      if (status.state === 'READY') {
        this.preview.set(
          await firstValueFrom(
            this.http.get<{ illustration: string; icon: string }>(this.endpoint + '/preview'),
          ),
        );
      } else if (status.state === 'RUNNING') {
        this.poll = setTimeout(() => void this.load(), pollIntervalMs);
      }
    } catch {
      this.failed.set(true);
    } finally {
      this.busy.set(false);
    }
  }
}
