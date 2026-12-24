import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, signal, type OnInit } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatMenuModule } from '@angular/material/menu';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { ActivatedRoute } from '@angular/router';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import { AuthService } from '@core/auth/auth.service';
import { directoryFailure, type DirectoryFailure } from '@core/http/directory-failure';
import { directoryTranslations } from '@core/i18n/directory-translations';
import { TenantWorkspace } from '@core/navigation/tenant-workspace';
import type { TenantEntry } from '@features/tenants/records';

import { AccountEditor } from './account-editor';
import type { Account, AccountAction } from './records';

@Component({
  selector: 'app-accounts',
  imports: [
    MatButtonModule,
    MatCardModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatMenuModule,
    MatSelectModule,
    MatProgressBarModule,
  ],
  templateUrl: './accounts.html',
  styleUrl: './accounts.scss',
})
export class Accounts implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly dialog = inject(MatDialog);
  readonly self = inject(AuthService).user()?.userId;
  readonly text = injectTranslations(directoryTranslations);
  readonly members = !!inject(ActivatedRoute).snapshot.data['members'];
  readonly entries = signal<TenantEntry[]>([]);
  readonly entry = signal<TenantEntry | undefined>(undefined);
  private readonly business = !this.members && inject(AuthService).adminRole() === 'BIZ_ADMIN';
  private readonly base = this.members
    ? '/api/tenants/' + inject(TenantWorkspace).active()?.tenantId + '/members'
    : '/api/accounts';
  readonly rows = signal<Account[]>([]);
  readonly busy = signal(false);
  readonly error = signal<DirectoryFailure | null>(null);
  readonly search = signal('');
  readonly filtered = computed(() =>
    this.rows().filter((row) => row.username.toLowerCase().includes(this.search())),
  );

  readonly link = signal('');

  get path() {
    if (!this.business) {
      return this.base;
    }
    const entry = this.entry();
    if (!entry) {
      throw new Error('Business account management requires an entry');
    }
    return '/api/entries/' + entry.namespaceId + '/accounts';
  }

  ngOnInit() {
    void this.load();
  }

  async load(entry?: TenantEntry) {
    this.error.set(null);
    this.busy.set(true);
    try {
      if (entry) {
        this.entry.set(entry);
      } else if (this.business && !this.entry()) {
        const entries = await firstValueFrom(this.http.get<TenantEntry[]>('/api/entries'));
        this.entries.set(entries);
        this.entry.set(entries.find((e) => e.primaryEntry));
      }
      this.rows.set(await firstValueFrom(this.http.get<Account[]>(this.path)));
    } catch (error) {
      this.error.set(directoryFailure(error));
    } finally {
      this.busy.set(false);
    }
  }

  async invite() {
    this.error.set(null);
    this.busy.set(true);
    this.link.set('');
    try {
      const { token } = await firstValueFrom(
        this.http.post<{ token: string }>(this.path.replace(/members$/, 'invitations'), {}),
      );
      this.link.set(location.origin + '/join#' + token);
    } catch (error) {
      this.error.set(directoryFailure(error));
    } finally {
      this.busy.set(false);
    }
  }

  async edit(action: AccountAction['action'], row?: Account) {
    const ref = this.dialog.open<AccountEditor, AccountAction, boolean>(AccountEditor, {
      data: {
        path: this.path + (row ? '/' + row.id : ''),
        action,
        username: row?.username,
      },
    });
    if (await firstValueFrom(ref.afterClosed())) {
      if (row?.id === this.self) {
        location.reload();
        return;
      }
      await this.load();
    }
  }
}
