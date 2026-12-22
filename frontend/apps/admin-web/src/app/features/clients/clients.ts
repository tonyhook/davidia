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
import { MatMenuModule } from '@angular/material/menu';
import { MatPaginator, MatPaginatorIntl, MatPaginatorModule } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatSort, MatSortModule } from '@angular/material/sort';
import { MatTableDataSource, MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import { TenantWorkspace } from '@core/navigation/tenant-workspace';
import type { TenantApp } from '@features/applications/records';

import { ClientEditor, type ClientEditorData } from './client-editor';
import { matchesClient } from './client-filter';
import { clientTypes, failure, type AppClient, type ClientType } from './records';
import { clientTranslations } from './translations';

const notificationDurationMs = 3_000;

@Component({
  selector: 'app-clients',
  imports: [
    RouterLink,
    MatButtonModule,
    MatCardModule,
    MatChipsModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatMenuModule,
    MatPaginatorModule,
    MatProgressBarModule,
    MatSelectModule,
    MatSortModule,
    MatTableModule,
    MatTooltipModule,
  ],
  providers: [MatPaginatorIntl],
  templateUrl: './clients.html',
  styleUrl: './clients.scss',
})
export class Clients {
  private readonly workspace = inject(TenantWorkspace);
  private readonly http = inject(HttpClient);
  private readonly dialog = inject(MatDialog);
  private readonly notices = inject(MatSnackBar);
  private readonly paginator = viewChild(MatPaginator);
  private readonly sort = viewChild(MatSort);
  private readonly labels = inject(MatPaginatorIntl);
  readonly text = injectTranslations(clientTranslations);
  readonly narrow = toSignal(inject(BreakpointObserver).observe('(max-width: 740px)'));
  readonly app = signal<TenantApp | null>(null);
  readonly types = clientTypes;
  readonly type = signal('all');
  readonly columns = computed(() =>
    this.narrow()?.matches
      ? ['name', 'enabled', 'actions']
      : ['name', 'clientType', 'wechatAppId', 'enabled', 'actions'],
  );
  readonly route = inject(ActivatedRoute);
  readonly path =
    '/api/tenants/' +
    this.workspace.active()!.tenantId +
    '/apps/' +
    Number(this.route.snapshot.paramMap.get('appId'));
  readonly rows = new MatTableDataSource<AppClient>();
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
    this.rows.filterPredicate = (row) =>
      matchesClient(row, this.query(), this.status(), this.type());
    void this.refresh();
  }

  typeLabel(type: ClientType) {
    return this.text()[type];
  }

  filter(query: string, status: string, type = this.type()) {
    this.type.set(type);
    this.query.set(query);
    this.status.set(status);
    this.rows.filter = JSON.stringify([query, status, type]);
    this.rows.paginator?.firstPage();
  }

  async refresh() {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      const [app, clients] = await Promise.all([
        firstValueFrom(this.http.get<TenantApp>(this.path)),
        firstValueFrom(this.http.get<AppClient[]>(this.path + '/clients')),
      ]);
      this.app.set(app);
      this.rows.data = clients;
    } catch (error) {
      this.rows.data = [];
      this.app.set(null);
      this.error.set(failure(error));
    } finally {
      this.busy.set(false);
    }
  }

  open(item: AppClient | 'new', secret = false) {
    this.dialog
      .open<ClientEditor, ClientEditorData, AppClient>(ClientEditor, {
        width: '32rem',
        maxWidth: 'calc(100vw - 32px)',
        data: {
          item,
          secret,
          path: this.path,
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
