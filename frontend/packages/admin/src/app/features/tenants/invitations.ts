import { BreakpointObserver } from '@angular/cdk/layout';
import { DatePipe } from '@angular/common';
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
import { MatSort, MatSortModule } from '@angular/material/sort';
import { MatTableDataSource, MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';

import { firstValueFrom } from 'rxjs';

import { injectTranslations, requestErrors, type RequestErrorKey } from '@davidia/plugin-api';

import { AuthService } from '#core/auth/auth.service';
import { managementFailure } from '#core/http/management-failure';

import { InvitationEditor, type InvitationEditorData } from './invitation-editor';
import type { InvitationInbox, InvitationItem } from './invitation-model';
import { tenantTranslations } from './translations';

@Component({
  selector: 'app-invitations',
  imports: [
    DatePipe,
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
  templateUrl: './invitations.html',
  styleUrl: './invitations.scss',
})
export class Invitations {
  private readonly http = inject(HttpClient);
  private readonly paginator = viewChild(MatPaginator);
  private readonly sort = viewChild(MatSort);
  private readonly errors = inject(requestErrors);
  readonly text = injectTranslations(tenantTranslations);
  readonly narrow = toSignal(inject(BreakpointObserver).observe('(max-width: 740px)'));
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(MatDialog);
  private readonly path = '/api/workspaces/' + this.auth.workspace()?.id + '/invitations';
  readonly columns = computed(() =>
    this.narrow()?.matches ? ['name', 'status'] : ['name', 'roles', 'expires', 'status'],
  );
  readonly rows = new MatTableDataSource<InvitationItem>();
  readonly inbox = signal<InvitationInbox | null>(null);
  readonly query = signal('');
  readonly busy = signal(false);
  readonly error = signal<'denied' | RequestErrorKey | null>(null);
  readonly requestText = this.errors.text;

  constructor() {
    effect(() => {
      this.rows.paginator = this.paginator() ?? null;
      this.rows.sort = this.sort() ?? null;
    });

    this.rows.filterPredicate = (row, query) => {
      const { issuer, recipient } = row.invitation;
      return [issuer, recipient, this.text()[row.status], this.roles(row)]
        .join(' ')
        .toLowerCase()
        .includes(query);
    };
    this.rows.sortingDataAccessor = (row, column) => {
      switch (column) {
        case 'expires':
          return row.invitation.expiresAt;
        case 'roles':
          return this.roles(row);
        case 'status':
          return this.text()[row.status];
        default:
          return row.invitation.recipient ?? row.invitation.issuer ?? '';
      }
    };

    void this.refresh();
  }

  status(row: InvitationItem) {
    return this.text()[row.status];
  }

  roles(row: InvitationItem) {
    const t = this.text();
    const names = row.roles.map((role) => role.name ?? t.removedRole);
    if (row.invitation.administrator) {
      names.unshift(t.tenantAdmin);
    }

    return names.join(' · ') || t.memberOnly;
  }

  filter(query: string) {
    this.query.set(query);
    this.rows.filter = query.trim().toLowerCase();
    this.rows.paginator?.firstPage();
  }

  async refresh() {
    const workspace = this.auth.workspace();
    if (!workspace || this.busy()) {
      return;
    }

    this.busy.set(true);
    this.error.set(null);

    try {
      const inbox = await firstValueFrom(this.http.get<InvitationInbox>(this.path));
      this.inbox.set(inbox);
      this.rows.data = inbox.items;
    } catch (error) {
      this.inbox.set(null);
      this.rows.data = [];
      this.error.set(managementFailure(error) === 'denied' ? 'denied' : this.errors.resolve(error));
    } finally {
      this.busy.set(false);
    }
  }

  open(review?: InvitationItem) {
    const inbox = this.inbox();
    if (!inbox || this.busy()) {
      return;
    }

    this.dialog
      .open<InvitationEditor, InvitationEditorData, boolean>(InvitationEditor, {
        width: '32rem',
        maxWidth: 'calc(100vw - 32px)',
        data: {
          path: this.path,
          inbox,
          review,
        },
      })
      .afterClosed()
      .subscribe(() => void this.refresh());
  }
}
