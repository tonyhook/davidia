import { httpResource } from '@angular/common/http';
import { Component, computed, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatProgressBarModule } from '@angular/material/progress-bar';

import { injectTranslations, pluginApi, requestErrors } from '@davidia/plugin-api';

import { translations } from './index';

interface ArtistCount {
  artist: string;
  tracks: number;
}

@Component({
  selector: 'biz-example-report',
  imports: [MatCardModule, MatProgressBarModule, MatButtonModule],
  template: `
    @let t = text();
    <h1>{{ t.report }}</h1>
    @if (rows.error(); as error) {
      <p role="alert">
        {{ errors.text()[errors.resolve(error)] }}
        <button matButton (click)="rows.reload()">{{ t.retry }}</button>
      </p>
    } @else if (rows.hasValue()) {
      <mat-card appearance="outlined">
        <mat-card-content>
          <header>
            <div>
              {{ t.total }}<strong>{{ total() }}</strong>
            </div>
            <div>
              {{ t.artists }}<strong>{{ rows.value().length }}</strong>
            </div>
          </header>
          @for (row of rows.value(); track row.artist) {
            <section>
              <span>{{ row.artist }}</span><mat-progress-bar
                mode="determinate"
                [value]="(100 * row.tracks) / total()"
                [attr.aria-label]="row.artist"
              /><span>{{ row.tracks }}</span>
            </section>
          } @empty {
            <p>{{ t['records.empty'] }}</p>
          }
        </mat-card-content>
      </mat-card>
    }
  `,
  styles: `
    header {
      display: flex;
      gap: 4rem;
      margin-block: 1rem 2rem;
      color: var(--mat-sys-on-surface-variant);
    }
    strong {
      display: block;
      font: var(--mat-sys-headline-large);
      color: var(--mat-sys-on-surface);
    }
    section {
      display: grid;
      grid-template-columns: minmax(5rem, 25%) 1fr auto;
      align-items: center;
      gap: 1rem;
      padding-block: 0.75rem;
      overflow-wrap: anywhere;
    }
  `,
})
export class Report {
  private readonly api = inject(pluginApi);
  readonly text = injectTranslations(translations);
  readonly errors = inject(requestErrors);
  readonly rows = httpResource<ArtistCount[]>(() => this.api.tenant('/report'));
  readonly total = computed(
    () => this.rows.value()?.reduce((sum, row) => sum + row.tracks, 0) ?? 0,
  );
}
