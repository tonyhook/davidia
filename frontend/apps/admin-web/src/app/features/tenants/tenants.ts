import { BreakpointObserver } from '@angular/cdk/layout';
import { HttpClient } from '@angular/common/http';
import { Component, effect, inject, signal, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatChipsModule } from '@angular/material/chips';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginator, MatPaginatorIntl, MatPaginatorModule } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatSort, MatSortModule } from '@angular/material/sort';
import { MatTableDataSource, MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import { directoryTranslations } from '@core/i18n/directory-translations';
import { TenantWorkspace } from '@core/navigation/tenant-workspace';
import { Administrators } from '@features/accounts/administrators';

import { failure, tenantsPath, type Tenant, type TenantEntry } from './records';
import { TenantEditor, type TenantEditorData } from './tenant-editor';
import { tenantTranslations } from './translations';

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
  providers: [MatPaginatorIntl],
  templateUrl: './tenants.html',
  styleUrl: './tenants.scss',
})
export class Tenants {
  private readonly workspace = inject(TenantWorkspace);
  private readonly http = inject(HttpClient);
  readonly directory = injectTranslations(directoryTranslations);
  private readonly dialog = inject(MatDialog);
  private readonly notices = inject(MatSnackBar);
  private readonly paginator = viewChild(MatPaginator);
  private readonly sort = viewChild(MatSort);
  private readonly labels = inject(MatPaginatorIntl);
  readonly text = injectTranslations(tenantTranslations);
  readonly narrow = toSignal(inject(BreakpointObserver).observe('(max-width: 740px)'));
  readonly columns = ['name', 'enabled', 'actions'];
  readonly entries = signal<TenantEntry[]>([]);
  readonly rows = new MatTableDataSource<Tenant>();
  readonly query = signal('');
  readonly status = signal('all');
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof failure> | null>(null);

  constructor() {
    effect(() => {
      this.rows.paginator = this.paginator() ?? null;
      this.rows.sort = this.sort() ?? null;
    });
    effect(() => {
      const t = this.text();
      Object.assign(this.labels, {
        itemsPerPageLabel: t.perPage,
        nextPageLabel: t.next,
        previousPageLabel: t.previous,
        firstPageLabel: t.first,
        lastPageLabel: t.last,
      });
      this.labels.getRangeLabel = (page, size, total) =>
        total
          ? page * size + 1 + '–' + Math.min(total, (page + 1) * size) + ' / ' + total
          : '0 / 0';
      this.labels.changes.next();
    });
    this.rows.filterPredicate = (row) => {
      const status = this.status();
      return (
        (status === 'all' || row.enabled === (status === 'enabled')) &&
        [row.name, row.id, row.host]
          .join(' ')
          .toLowerCase()
          .includes(this.query().trim().toLowerCase())
      );
    };
    void this.refresh();
  }

  filter(query: string, status: string) {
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
      const [entries, tenants] = await Promise.all([
        firstValueFrom(this.http.get<TenantEntry[]>('/api/entries')),
        firstValueFrom(this.http.get<Tenant[]>(tenantsPath)),
      ]);
      this.entries.set(entries);
      this.rows.data = tenants;
    } catch (error) {
      this.error.set(failure(error));
    } finally {
      this.busy.set(false);
    }
  }

  administrators(row: { id: number; name: string; namespaceId?: number }) {
    this.dialog.open(Administrators, {
      data: {
        path: '/api/tenants/' + row.id + '/administrators',
        name: row.name,
        tenant: true,
        namespaceId: row.namespaceId,
      },
    });
  }

  open(item: Tenant | 'new') {
    this.dialog
      .open<TenantEditor, TenantEditorData, Tenant>(TenantEditor, {
        width: '32rem',
        maxWidth: 'calc(100vw - 32px)',
        data: {
          item,
          entries: this.entries(),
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
        if (item === 'new' || item.enabled !== result.enabled) {
          this.workspace.refresh(result.id, result.enabled);
        }
        this.notices.open(
          (item === 'new' ? this.text().created : this.text().saved) + ' · ' + result.name,
          undefined,
          { duration: notificationDurationMs },
        );
      });
  }
}
