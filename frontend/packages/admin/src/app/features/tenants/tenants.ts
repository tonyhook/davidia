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

import { NamespaceEditor } from './namespace-editor';
import { tenantEntriesPath, tenantsPath, type Tenant, type TenantEntry } from './records';
import { TenantEditor, type TenantEditorData } from './tenant-editor';
import { tenantTranslations } from './translations';

type StatusFilter = 'all' | 'enabled' | 'disabled';

const notificationDurationMs = 3_000;

@Component({
  selector: 'app-tenants',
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
  templateUrl: './tenants.html',
  styleUrl: './tenants.scss',
})
export class Tenants {
  private readonly http = inject(HttpClient);
  private readonly dialog = inject(MatDialog);
  private readonly notices = inject(MatSnackBar);
  private readonly paginator = viewChild(MatPaginator);
  private readonly sort = viewChild(MatSort);
  private readonly errors = inject(requestErrors);
  readonly text = injectTranslations(tenantTranslations);
  readonly narrow = toSignal(inject(BreakpointObserver).observe('(max-width: 740px)'));
  readonly columns = computed(() => [
    'name',
    ...(!this.narrow()?.matches ? ['host', 'activeAdministrators'] : []),
    'enabled',
    'actions',
  ]);
  readonly rows = new MatTableDataSource<Tenant>();
  readonly entries = signal<TenantEntry[]>([]);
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
        [row.name, row.host, row.id].join(' ').toLowerCase().includes(this.search())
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
      const [tenants, entries] = await Promise.all([
        firstValueFrom(this.http.get<Tenant[]>(tenantsPath)),
        firstValueFrom(this.http.get<TenantEntry[]>(tenantEntriesPath)),
      ]);

      this.entries.set(entries);
      this.rows.data = tenants;
    } catch (error) {
      this.rows.data = [];
      this.entries.set([]);
      this.error.set(managementFailure(error) === 'denied' ? 'denied' : this.errors.resolve(error));
    } finally {
      this.busy.set(false);
    }
  }

  manageNamespaces() {
    this.dialog
      .open<NamespaceEditor, TenantEntry[], TenantEntry>(NamespaceEditor, {
        width: '32rem',
        maxWidth: 'calc(100vw - 32px)',
        data: this.entries(),
      })
      .afterClosed()
      .subscribe((result) => {
        if (result) {
          this.notices.open(this.text().saved + ' · ' + result.host, undefined, {
            duration: notificationDurationMs,
          });
          void this.refresh();
        }
      });
  }

  open(item: Tenant | 'new', recovery = false) {
    this.dialog
      .open<TenantEditor, TenantEditorData, Tenant>(TenantEditor, {
        width: '32rem',
        maxWidth: 'calc(100vw - 32px)',
        data: {
          item,
          entries: this.entries(),
          recovery,
        },
      })
      .afterClosed()
      .subscribe((result) => {
        if (!result) {
          return;
        }

        this.rows.data =
          item === 'new'
            ? [...this.rows.data, result]
            : this.rows.data.map((row) => (row.id === result.id ? result : row));

        this.notices.open(
          (item === 'new' ? this.text().created : this.text().saved) + ' · ' + result.name,
          undefined,
          { duration: notificationDurationMs },
        );
      });
  }
}
