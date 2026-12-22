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
import { MatMenuModule } from '@angular/material/menu';
import { MatPaginator, MatPaginatorIntl, MatPaginatorModule } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatSort, MatSortModule } from '@angular/material/sort';
import { MatTableDataSource, MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { RouterLink } from '@angular/router';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import { TenantWorkspace } from '@core/navigation/tenant-workspace';

import { AppEditor, type AppEditorData } from './app-editor';
import { failure, type TenantApp } from './records';
import { appTranslations } from './translations';

const notificationDurationMs = 3_000;

@Component({
  selector: 'app-applications',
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
  templateUrl: './applications.html',
  styleUrl: './applications.scss',
})
export class Applications {
  private readonly workspace = inject(TenantWorkspace);
  private readonly http = inject(HttpClient);
  private readonly dialog = inject(MatDialog);
  private readonly notices = inject(MatSnackBar);
  private readonly paginator = viewChild(MatPaginator);
  private readonly sort = viewChild(MatSort);
  private readonly labels = inject(MatPaginatorIntl);
  readonly text = injectTranslations(appTranslations);
  readonly narrow = toSignal(inject(BreakpointObserver).observe('(max-width: 740px)'));
  readonly columns = ['name', 'clientCount', 'enabled', 'actions'];
  readonly path = '/api/tenants/' + this.workspace.active()!.tenantId + '/apps';
  readonly rows = new MatTableDataSource<TenantApp>();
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
        row.name.toLowerCase().includes(this.query().trim().toLowerCase())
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
      this.rows.data = await firstValueFrom(this.http.get<TenantApp[]>(this.path));
    } catch (error) {
      this.error.set(failure(error));
    } finally {
      this.busy.set(false);
    }
  }

  open(item: TenantApp | 'new') {
    this.dialog
      .open<AppEditor, AppEditorData, TenantApp>(AppEditor, {
        width: '32rem',
        maxWidth: 'calc(100vw - 32px)',
        data: {
          item,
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
