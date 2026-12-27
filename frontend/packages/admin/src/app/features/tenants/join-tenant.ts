import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { catchError, firstValueFrom, map, of, startWith, switchMap } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import { AuthService } from '#core/auth/auth.service';

import type { InvitationItem } from './invitation-model';
import { tenantTranslations } from './translations';

@Component({
  selector: 'app-join-tenant',
  imports: [DatePipe, MatButtonModule, MatCardModule, MatProgressBarModule, RouterLink],
  templateUrl: './join-tenant.html',
  styleUrl: './join-tenant.scss',
})
export class JoinTenant {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  readonly text = injectTranslations(tenantTranslations);
  readonly busy = signal(false);
  readonly failed = signal(false);
  readonly accepted = signal<InvitationItem | null>(null);
  readonly joined = computed(() => {
    const tenantId = this.accepted()?.invitation.tenantId;
    return this.auth.memberships().some((workspace) => workspace.id === tenantId);
  });

  readonly preview = toSignal(
    inject(ActivatedRoute).fragment.pipe(
      switchMap((token) => {
        this.failed.set(false);
        this.accepted.set(null);
        if (!token) {
          return of(null);
        }

        return this.http.post<InvitationItem>('/api/invitations/preview', { token }).pipe(
          map((item) => ({
            item,
            token,
          })),
          catchError(() => of(null)),
          startWith(undefined),
        );
      }),
    ),
  );

  async accept() {
    const preview = this.preview();
    if (!preview || this.busy() || this.accepted()) {
      return;
    }

    this.busy.set(true);
    try {
      await firstValueFrom(
        this.http.post<void>('/api/invitations/accept', { token: preview.token }),
      );
      if (this.preview() === preview) {
        this.accepted.set(preview.item);
      }
    } catch {
      this.failed.set(true);
      return;
    } finally {
      this.busy.set(false);
    }

    if (!preview.item.invitation.approval) {
      await this.refresh();
    }
  }

  async refresh() {
    this.busy.set(true);
    this.failed.set(false);

    try {
      await this.auth.refreshWorkspaces();
    } catch {
      this.failed.set(true);
    } finally {
      this.busy.set(false);
    }
  }
}
