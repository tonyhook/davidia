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
import { MatPaginator, MatPaginatorModule } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatSort, MatSortModule } from '@angular/material/sort';
import { MatTableDataSource, MatTableModule } from '@angular/material/table';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import { AuthService } from '#core/auth/auth.service';
import { managementFailure } from '#core/http/management-failure';

import { AccountEditor, type AccountAction } from './account-editor';
import { MemberChange, type MemberChangeData, type MemberChangeResult } from './member-change';
import { tenantTranslations } from './translations';

interface Member {
  id: number;
  username: string | null;
  administrator: boolean;
  tenantOwned: boolean;
  enabled: boolean;
  membershipEnabled: boolean;
  accountEnabled: boolean;
}

type StatusFilter = 'all' | 'enabled' | 'disabled';

@Component({
  selector: 'app-members',
  imports: [
    MatMenuModule,
    MatProgressBarModule,
    MatButtonModule,
    MatCardModule,
    MatChipsModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatPaginatorModule,
    MatSelectModule,
    MatSortModule,
    MatTableModule,
  ],
  templateUrl: './members.html',
  styleUrl: './members.scss',
})
export class Members {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(MatDialog);
  private readonly notices = inject(MatSnackBar);
  readonly workspace = this.auth.workspace;
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof managementFailure> | null>(null);
  private readonly paginator = viewChild(MatPaginator);
  private readonly sort = viewChild(MatSort);
  readonly text = injectTranslations(tenantTranslations);
  readonly narrow = toSignal(inject(BreakpointObserver).observe('(max-width: 740px)'));
  readonly columns = computed(() => [
    'username',
    ...(!this.narrow()?.matches ? ['tenantOwned', 'administrator'] : []),
    'enabled',
    'actions',
  ]);
  readonly rows = new MatTableDataSource<Member>();
  readonly query = signal('');
  readonly status = signal<StatusFilter>('all');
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
        (row.username ?? '#' + row.id).toLowerCase().includes(this.search())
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
    const workspace = this.workspace();
    if (!workspace?.administrator || this.busy()) {
      return;
    }

    this.busy.set(true);
    this.error.set(null);

    try {
      this.rows.data = await firstValueFrom(
        this.http.get<Member[]>('/api/workspaces/' + workspace.id + '/members'),
      );
    } catch (error) {
      this.rows.data = [];
      this.error.set(managementFailure(error));
    } finally {
      this.busy.set(false);
    }
  }

  change(member: Member, change: MemberChangeData['change']) {
    const workspace = this.workspace();
    if (!workspace?.administrator) {
      return;
    }

    this.dialog
      .open<MemberChange, MemberChangeData, MemberChangeResult>(MemberChange, {
        width: '28rem',
        maxWidth: 'calc(100vw - 32px)',
        data: {
          tenantId: workspace.id,
          id: member.id,
          name: member.username ?? '#' + member.id,
          change,
        },
      })
      .afterClosed()
      .subscribe((result) => {
        if (result?.currentMember) {
          window.location.replace('/');
        } else if (result) {
          void this.refresh();
        }
      });
  }

  open() {
    const workspace = this.workspace();
    if (!workspace?.administrator) {
      return;
    }

    this.dialog
      .open<AccountEditor, AccountAction, boolean>(AccountEditor, {
        data: {
          kind: 'member',
          tenantId: workspace.id,
        },
        width: '32rem',
        maxWidth: 'calc(100vw - 32px)',
      })
      .afterClosed()
      .subscribe((saved) => {
        if (!saved) {
          return;
        }

        this.notices.open(this.text().created, undefined, {
          duration: 3000,
        });
        void this.refresh();
      });
  }
}
