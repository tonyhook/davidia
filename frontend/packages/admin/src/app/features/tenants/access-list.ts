import { BreakpointObserver } from '@angular/cdk/layout';
import { HttpClient } from '@angular/common/http';
import { Component, computed, effect, inject, signal, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog } from '@angular/material/dialog';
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
  activeLanguage,
  injectTranslations,
  requestErrors,
  type RequestErrorKey,
} from '@davidia/plugin-api';

import { AuthService } from '#core/auth/auth.service';
import { managementFailure } from '#core/http/management-failure';

import { AccessEditor, type AccessEditorData } from './access-editor';
import {
  accessPath,
  choices,
  type AccessEntry,
  type AccessKind,
  type Directory,
  type RoleGrants,
} from './access-model';
import { RoleGrantsEditor, type RoleGrantsData } from './role-grants';
import { tenantTranslations } from './translations';

const notificationDurationMs = 3_000;

@Component({
  selector: 'app-access-list',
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
  templateUrl: './access-list.html',
  styleUrl: './access-list.scss',
})
export class AccessList {
  private readonly http = inject(HttpClient);
  private readonly dialog = inject(MatDialog);
  private readonly auth = inject(AuthService);
  private readonly notices = inject(MatSnackBar);
  private readonly paginator = viewChild(MatPaginator);
  private readonly sort = viewChild(MatSort);
  private readonly errors = inject(requestErrors);
  readonly text = injectTranslations(tenantTranslations);
  readonly narrow = toSignal(inject(BreakpointObserver).observe('(max-width: 740px)'));
  readonly kind: AccessKind = inject(ActivatedRoute).snapshot.data['kind'];
  readonly roles = this.kind === 'roles';
  private readonly path = accessPath(this.kind, this.auth.workspace()?.id);
  private readonly language = inject(activeLanguage);
  readonly columns = computed(() => [
    'name',
    ...(!this.narrow()?.matches ? ['items'] : []),
    'actions',
  ]);
  readonly rows = new MatTableDataSource<AccessEntry>();
  private readonly directory = signal<Directory | null>(null);
  readonly options = computed(() => {
    const data = this.directory();
    return data ? choices(data, this.language()) : [];
  });
  private readonly labels = computed(
    () => new Map(this.options().map((option) => [option.id, option])),
  );
  readonly query = signal('');
  readonly busy = signal(false);
  readonly error = signal<'denied' | RequestErrorKey | null>(null);
  readonly requestText = this.errors.text;
  private readonly search = computed(() => this.query().trim().toLowerCase());

  constructor() {
    effect(() => {
      this.rows.paginator = this.paginator() ?? null;
      this.rows.sort = this.sort() ?? null;
    });

    this.rows.filterPredicate = (row, query) =>
      row.name.toLowerCase().includes(query) ||
      row.items.some((id) => {
        const choice = this.labels().get(id);
        return [id, choice?.name, choice?.hint].join(' ').toLowerCase().includes(query);
      });

    void this.refresh();
  }

  inactive(row: AccessEntry) {
    return row.items.filter((id) => this.labels().get(id)?.disabled !== false).length;
  }

  filter(query: string) {
    this.query.set(query);
    this.rows.filter = this.search();
    this.rows.paginator?.firstPage();
  }

  async refresh() {
    if (this.busy()) {
      return;
    }

    this.busy.set(true);
    this.error.set(null);

    try {
      const data = await firstValueFrom(this.http.get<Directory>(this.path));

      this.directory.set(data);
      this.rows.data = 'roles' in data ? data.roles : data.groups;
    } catch (error) {
      this.rows.data = [];
      this.directory.set(null);
      this.error.set(managementFailure(error) === 'denied' ? 'denied' : this.errors.resolve(error));
    } finally {
      this.busy.set(false);
    }
  }

  async assign(item: AccessEntry) {
    const path = this.path + '/' + item.id + '/grants';
    this.busy.set(true);

    try {
      const grants = await firstValueFrom(this.http.get<RoleGrants>(path));
      this.dialog
        .open<RoleGrantsEditor, RoleGrantsData, boolean>(RoleGrantsEditor, {
          width: '32rem',
          maxWidth: 'calc(100vw - 32px)',
          data: {
            path,
            grants,
          },
        })
        .afterClosed()
        .subscribe((saved) => {
          if (saved) {
            this.notify(this.text().saved);
          }
        });
    } catch (error) {
      this.error.set(managementFailure(error) === 'denied' ? 'denied' : this.errors.resolve(error));
    } finally {
      this.busy.set(false);
    }
  }

  open(item: AccessEntry | 'new', remove = false) {
    this.dialog
      .open<AccessEditor, AccessEditorData, boolean>(AccessEditor, {
        width: '32rem',
        maxWidth: 'calc(100vw - 32px)',
        data: {
          item,
          remove,
          kind: this.kind,
          path: this.path,
          options: this.options(),
        },
      })
      .afterClosed()
      .subscribe((saved) => {
        if (!saved) {
          return;
        }

        const t = this.text();
        this.notify(remove ? t.deleted : item === 'new' ? t.created : t.saved);
      });
  }

  private notify(message: string) {
    this.auth.invalidateAccess();
    this.notices.open(message, undefined, { duration: notificationDurationMs });
    void this.refresh();
  }
}
