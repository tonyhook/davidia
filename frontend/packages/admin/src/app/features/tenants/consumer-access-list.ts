import { BreakpointObserver } from '@angular/cdk/layout';
import { HttpClient } from '@angular/common/http';
import { Component, computed, effect, inject, signal, untracked, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog, type MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginator, MatPaginatorModule } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatSort, MatSortModule } from '@angular/material/sort';
import { MatTableDataSource, MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { ActivatedRoute } from '@angular/router';

import { firstValueFrom } from 'rxjs';

import {
  activeTenantId,
  injectTranslations,
  requestErrors,
  type RequestErrorKey,
} from '@davidia/plugin-api';

import { managementFailure } from '#core/http/management-failure';

import { ConsumerEditor, type ConsumerEditorData } from './consumer-editor';
import {
  consumerAccessPath,
  type ConsumerEntry,
  type ConsumerKind,
  type ConsumerState,
} from './consumer-model';
import { tenantTranslations } from './translations';

const notificationDurationMs = 3_000;

@Component({
  selector: 'app-consumer-access-list',
  imports: [
    MatButtonModule,
    MatCardModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatPaginatorModule,
    MatProgressBarModule,
    MatSortModule,
    MatTableModule,
    MatTooltipModule,
  ],
  templateUrl: './consumer-access-list.html',
  styleUrl: './access-list.scss',
})
export class ConsumerAccessList {
  private readonly http = inject(HttpClient);
  private readonly dialog = inject(MatDialog);
  private readonly tenant = inject(activeTenantId);
  private readonly notices = inject(MatSnackBar);
  private readonly errors = inject(requestErrors);
  private readonly paginator = viewChild(MatPaginator);
  private readonly sort = viewChild(MatSort);
  private activeDialog?: MatDialogRef<ConsumerEditor, boolean>;
  private request = 0;
  private state?: ConsumerState;

  readonly text = injectTranslations(tenantTranslations);
  readonly requestText = this.errors.text;
  readonly narrow = toSignal(inject(BreakpointObserver).observe('(max-width: 740px)'));
  readonly kind: ConsumerKind = inject(ActivatedRoute).snapshot.data['kind'];
  readonly roles = this.kind === 'role';
  readonly columns = computed(() => {
    if (this.narrow()?.matches) {
      return ['name', 'actions'];
    }
    return this.roles
      ? ['name', 'permissions', 'actions']
      : ['name', 'roles', 'permissions', 'actions'];
  });
  readonly rows = new MatTableDataSource<ConsumerEntry>();
  readonly query = signal('');
  readonly busy = signal(false);
  readonly error = signal<'denied' | RequestErrorKey | null>(null);

  constructor() {
    this.rows.filterPredicate = (row, query) => row.name.toLowerCase().includes(query);

    effect(() => {
      this.rows.paginator = this.paginator() ?? null;
      this.rows.sort = this.sort() ?? null;
    });

    effect((onCleanup) => {
      const tenantId = this.tenant();
      untracked(() => {
        this.state = undefined;
        this.rows.data = [];
        this.filter('');
        this.busy.set(false);
        this.error.set(null);
        if (tenantId) {
          void this.refresh();
        }
      });

      onCleanup(() => {
        this.request++;
        this.activeDialog?.close(false);
        this.activeDialog = undefined;
      });
    });
  }

  inactive(row: ConsumerEntry) {
    const catalog = this.state?.permissions;
    return catalog ? row.permissions.filter((key) => !Object.hasOwn(catalog, key)).length : 0;
  }

  filter(query: string) {
    this.query.set(query);
    this.rows.filter = query.trim().toLowerCase();
    this.rows.paginator?.firstPage();
  }

  async refresh() {
    const tenantId = this.tenant();
    if (!tenantId || this.busy()) {
      return;
    }

    const request = ++this.request;
    this.busy.set(true);
    this.error.set(null);

    try {
      const state = await firstValueFrom(
        this.http.get<ConsumerState>(consumerAccessPath(tenantId)),
      );
      if (request !== this.request || this.tenant() !== tenantId) {
        return;
      }

      this.state = state;
      this.rows.data = Object.values(this.roles ? state.roles : state.groups);
    } catch (error) {
      if (request === this.request) {
        this.state = undefined;
        this.rows.data = [];
        this.error.set(
          managementFailure(error) === 'denied' ? 'denied' : this.errors.resolve(error),
        );
      }
    } finally {
      if (request === this.request) {
        this.busy.set(false);
      }
    }
  }

  open(item: ConsumerEntry | 'new', remove = false) {
    const tenantId = this.tenant();
    if (!tenantId || !this.state || this.busy()) {
      return;
    }

    const dialog = this.dialog.open<ConsumerEditor, ConsumerEditorData, boolean>(ConsumerEditor, {
      width: '32rem',
      maxWidth: 'calc(100vw - 32px)',
      data: {
        path: consumerAccessPath(tenantId),
        kind: this.kind,
        state: this.state,
        item,
        remove,
      },
    });
    this.activeDialog = dialog;
    dialog.afterClosed().subscribe((saved) => {
      if (dialog !== this.activeDialog || this.tenant() !== tenantId) {
        return;
      }

      this.activeDialog = undefined;
      if (saved) {
        const message = remove ? this.text().deleted : this.text().saved;
        this.notices.open(message, undefined, { duration: notificationDurationMs });
        void this.refresh();
      }
    });
  }
}
