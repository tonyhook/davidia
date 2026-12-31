import { BreakpointObserver } from '@angular/cdk/layout';
import { HttpClient } from '@angular/common/http';
import { Component, computed, DestroyRef, effect, inject, signal, untracked } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatChipsModule } from '@angular/material/chips';
import { MatDialog, type MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, type PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatSortModule, type Sort } from '@angular/material/sort';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { ActivatedRoute } from '@angular/router';

import { firstValueFrom } from 'rxjs';

import {
  activeLanguage,
  activeTenantId,
  injectTranslations,
  requestErrors,
  type ConsumerFormContext,
  type ConsumerForms,
  type RequestErrorKey,
} from '@davidia/plugin-api';

import { managementFailure } from '#core/http/management-failure';

import { ConsumerGrantsEditor, type ConsumerGrantsData } from './consumer-grants';
import { consumerAccessPath, type ConsumerState } from './consumer-model';
import { tenantTranslations } from './translations';

const notificationDurationMs = 3_000;
const searchDelayMs = 220;
const formTitles = {
  create: 'newUser',
  edit: 'editUser',
  remove: 'removeUser',
} as const;

interface Field {
  key: string;
  zh: string;
  en: string;
}

interface Profile {
  key: string;
  display: string;
  enabled: boolean;
  values: Record<string, string>;
}

interface Page {
  fields: Field[];
  items: Profile[];
  total: number;
}

@Component({
  selector: 'app-consumers',
  imports: [
    MatButtonModule,
    MatCardModule,
    MatChipsModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatPaginatorModule,
    MatProgressBarModule,
    MatSortModule,
    MatTableModule,
    MatTooltipModule,
  ],
  templateUrl: './consumers.html',
  styleUrl: './consumers.scss',
})
export class Consumers {
  private readonly http = inject(HttpClient);
  private readonly dialog = inject(MatDialog);
  private readonly notices = inject(MatSnackBar);
  private readonly tenant = inject(activeTenantId);
  private readonly language = inject(activeLanguage);
  private readonly errors = inject(requestErrors);
  private readonly loading = signal(false);
  private readonly opening = signal(false);
  private activeDialog?: MatDialogRef<unknown>;
  private request = 0;
  private workspace = 0;
  private timer?: ReturnType<typeof setTimeout>;

  readonly text = injectTranslations(tenantTranslations);
  readonly requestText = this.errors.text;
  readonly narrow = toSignal(inject(BreakpointObserver).observe('(max-width: 740px)'));
  readonly forms: ConsumerForms = inject(ActivatedRoute).snapshot.data['forms'];
  readonly fields = signal<Field[]>([]);
  readonly columns = computed(() => [
    'key',
    'display',
    ...this.fields().map((field) => 'field-' + field.key),
    'enabled',
    'actions',
  ]);
  readonly rows = signal<Profile[]>([]);
  readonly total = signal(0);
  readonly busy = computed(() => this.loading() || this.opening());
  readonly error = signal<
    'denied' | 'consumerFormFailed' | 'consumerGrantsFailed' | RequestErrorKey | null
  >(null);
  readonly query = signal('');
  index = 0;
  size = 10;
  sort: Sort = {
    active: 'key',
    direction: 'asc',
  };

  constructor() {
    effect(() => {
      const id = this.tenant();
      this.reset();
      this.query.set('');
      this.index = 0;
      this.rows.set([]);
      this.fields.set([]);
      this.total.set(0);
      this.error.set(null);
      this.loading.set(false);
      this.opening.set(false);

      if (id) {
        untracked(() => void this.refresh());
      }
    });

    inject(DestroyRef).onDestroy(() => this.reset());
  }

  private reset() {
    this.workspace++;
    this.request++;
    clearTimeout(this.timer);
    this.activeDialog?.close();
    this.activeDialog = undefined;
  }

  fieldName(field: Field) {
    return this.language() === 'en' ? field.en : field.zh;
  }

  description(row: Profile) {
    const values = this.fields().map((field) => row.values[field.key]);
    return [row.display, ...values].filter(Boolean).join(' · ') || '#' + row.key;
  }

  filter(query: string) {
    clearTimeout(this.timer);
    this.query.set(query);
    this.index = 0;
    this.timer = setTimeout(() => void this.refresh(), searchDelayMs);
  }

  page(event: PageEvent) {
    this.index = event.pageIndex;
    this.size = event.pageSize;
    void this.refresh();
  }

  order(sort: Sort) {
    this.sort = sort;
    this.index = 0;
    void this.refresh();
  }

  async refresh(): Promise<void> {
    clearTimeout(this.timer);
    const tenantId = this.tenant();
    if (!tenantId) {
      return;
    }

    const request = ++this.request;
    this.loading.set(true);
    this.error.set(null);

    try {
      const result = await firstValueFrom(
        this.http.get<Page>('/api/workspaces/' + tenantId + '/consumer-profiles', {
          params: {
            search: this.query(),
            page: this.index,
            size: this.size,
            sort: this.sort.active,
            descending: this.sort.direction === 'desc',
          },
        }),
      );
      if (request !== this.request || this.tenant() !== tenantId) {
        return;
      }

      const last = Math.max(0, Math.ceil(result.total / this.size) - 1);
      if (this.index > last) {
        this.index = last;
        if (result.total > 0) {
          return this.refresh();
        }
      }

      this.fields.set(result.fields);
      this.rows.set(result.items);
      this.total.set(result.total);
    } catch (error) {
      if (request === this.request) {
        this.rows.set([]);
        this.total.set(0);
        this.error.set(
          managementFailure(error) === 'denied' ? 'denied' : this.errors.resolve(error),
        );
      }
    } finally {
      if (request === this.request) {
        this.loading.set(false);
      }
    }
  }

  async openForm(action: keyof ConsumerForms, row?: Profile) {
    const tenantId = this.tenant();
    const load = this.forms[action];
    if (!tenantId || !load || this.busy()) {
      return;
    }

    const workspace = this.workspace;
    this.opening.set(true);
    this.error.set(null);

    try {
      const component = await load();
      if (workspace !== this.workspace || this.tenant() !== tenantId) {
        return;
      }

      const dialog = this.dialog.open<unknown, ConsumerFormContext, void>(component, {
        width: '32rem',
        maxWidth: 'calc(100vw - 32px)',
        data: {
          title: this.text()[formTitles[action]],
          tenantId,
          key: row?.key,
        },
      });
      this.activeDialog = dialog;
      await firstValueFrom(dialog.afterClosed());

      if (dialog === this.activeDialog && this.tenant() === tenantId) {
        this.activeDialog = undefined;
        await this.refresh();
      }
    } catch {
      if (workspace === this.workspace) {
        this.error.set('consumerFormFailed');
      }
    } finally {
      if (workspace === this.workspace) {
        this.opening.set(false);
      }
    }
  }

  async grant(row: Profile) {
    const tenantId = this.tenant();
    if (!tenantId || !row.key || this.busy()) {
      return;
    }

    const workspace = this.workspace;
    const path = consumerAccessPath(tenantId);
    this.opening.set(true);
    this.error.set(null);

    try {
      const state = await firstValueFrom(
        this.http.get<ConsumerState>(path, { params: { key: row.key } }),
      );
      if (workspace !== this.workspace || this.tenant() !== tenantId) {
        return;
      }
      if (state.user?.key !== row.key) {
        this.error.set('consumerGrantsFailed');
        return;
      }

      const dialog = this.dialog.open<ConsumerGrantsEditor, ConsumerGrantsData, boolean>(
        ConsumerGrantsEditor,
        {
          width: '32rem',
          maxWidth: 'calc(100vw - 32px)',
          data: {
            path,
            state,
            user: state.user,
          },
        },
      );
      this.activeDialog = dialog;
      dialog.afterClosed().subscribe((saved) => {
        if (dialog !== this.activeDialog || this.tenant() !== tenantId) {
          return;
        }

        this.activeDialog = undefined;
        if (saved) {
          this.notices.open(this.text().saved, undefined, { duration: notificationDurationMs });
          void this.refresh();
        }
      });
    } catch (error) {
      if (workspace === this.workspace) {
        this.error.set(
          managementFailure(error) === 'denied' ? 'denied' : this.errors.resolve(error),
        );
      }
    } finally {
      if (workspace === this.workspace) {
        this.opening.set(false);
      }
    }
  }
}
