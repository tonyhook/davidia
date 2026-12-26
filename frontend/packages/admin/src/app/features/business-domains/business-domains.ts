import { BreakpointObserver } from '@angular/cdk/layout';
import { HttpClient } from '@angular/common/http';
import { Component, computed, effect, inject, signal, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatChipsModule } from '@angular/material/chips';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginator, MatPaginatorModule } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatSort, MatSortModule } from '@angular/material/sort';
import { MatTableDataSource, MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';

import { firstValueFrom } from 'rxjs';

import { injectTranslations, requestErrors, type RequestErrorKey } from '@davidia/plugin-api';

import { managementFailure } from '#core/http/management-failure';

import { Branding } from './branding';
import { BusinessDomainEditor, type BusinessDomainEditorData } from './business-domain-editor';
import type { BusinessDomain, InstalledPlugin } from './records';
import { businessDomainTranslations } from './translations';

type StatusFilter = 'all' | 'enabled' | 'disabled';

const notificationDurationMs = 3_000;

@Component({
  selector: 'app-business-domains',
  imports: [
    MatButtonModule,
    MatCardModule,
    MatChipsModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatPaginatorModule,
    MatProgressBarModule,
    MatSelectModule,
    MatSortModule,
    MatTableModule,
    MatTooltipModule,
  ],
  templateUrl: './business-domains.html',
  styleUrl: './business-domains.scss',
})
export class BusinessDomains {
  private readonly http = inject(HttpClient);
  private readonly dialog = inject(MatDialog);
  private readonly notices = inject(MatSnackBar);
  private readonly paginator = viewChild(MatPaginator);
  private readonly sort = viewChild(MatSort);
  private readonly errors = inject(requestErrors);
  readonly path = '/api/domains';
  readonly text = injectTranslations(businessDomainTranslations);
  readonly narrow = toSignal(inject(BreakpointObserver).observe('(max-width: 740px)'));
  readonly columns = computed(() => [
    'name',
    ...(!this.narrow()?.matches ? ['pluginSlug', 'host'] : []),
    'enabled',
    'actions',
  ]);
  readonly rows = new MatTableDataSource<BusinessDomain>();
  readonly plugins = signal<InstalledPlugin[]>([]);
  readonly available = signal<InstalledPlugin[]>([]);
  readonly query = signal('');
  readonly status = signal<StatusFilter>('all');
  readonly busy = signal(false);
  readonly error = signal<'denied' | RequestErrorKey | null>(null);
  readonly requestText = this.errors.text;
  private readonly search = computed(() => this.query().trim().toLowerCase());

  constructor() {
    effect(() => {
      this.rows.paginator = this.paginator() ?? null;
      this.rows.sort = this.sort() ?? null;
    });

    this.rows.filterPredicate = (row) => {
      const status = this.status();
      return (
        (status === 'all' || row.enabled === (status === 'enabled')) &&
        [row.name, row.pluginSlug, row.host, row.description, row.id]
          .join(' ')
          .toLowerCase()
          .includes(this.search())
      );
    };

    void this.refresh();
  }

  filter(query: string, status: StatusFilter) {
    this.query.set(query);
    this.status.set(status);

    this.rows.filter = status + ':' + query;
    this.rows.paginator?.firstPage();
  }

  async refresh() {
    if (this.busy()) {
      return;
    }

    this.busy.set(true);
    this.error.set(null);

    try {
      const [domains, plugins] = await Promise.all([
        firstValueFrom(this.http.get<BusinessDomain[]>(this.path)),
        firstValueFrom(this.http.get<InstalledPlugin[]>(this.path + '/plugins')),
      ]);

      this.plugins.set(plugins);
      this.setRows(domains);
    } catch (error) {
      this.setRows([]);
      this.error.set(managementFailure(error) === 'denied' ? 'denied' : this.errors.resolve(error));
    } finally {
      this.busy.set(false);
    }
  }

  branding(row: BusinessDomain) {
    this.dialog.open(Branding, {
      width: '30rem',
      maxWidth: 'calc(100vw - 32px)',
      data: row,
    });
  }

  installed(slug: string) {
    return this.plugins().some((plugin) => plugin.slug === slug);
  }

  open(item: BusinessDomain | 'new') {
    this.dialog
      .open<BusinessDomainEditor, BusinessDomainEditorData, BusinessDomain>(BusinessDomainEditor, {
        width: '32rem',
        maxWidth: 'calc(100vw - 32px)',
        data: {
          item,
          plugins: this.available(),
          path: this.path,
        },
      })
      .afterClosed()
      .subscribe((result) => {
        if (!result) {
          return;
        }

        this.setRows(
          item === 'new'
            ? [...this.rows.data, result]
            : this.rows.data.map((row) => (row.id === result.id ? result : row)),
        );

        this.notices.open(
          (item === 'new' ? this.text().created : this.text().saved) + ' · ' + result.name,
          undefined,
          { duration: notificationDurationMs },
        );
      });
  }

  private setRows(domains: BusinessDomain[]) {
    this.rows.data = domains;

    const assigned = new Set(domains.map((row) => row.pluginSlug));
    this.available.set(this.plugins().filter((plugin) => !assigned.has(plugin.slug)));
  }
}
