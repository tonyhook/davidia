import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { ActivatedRoute } from '@angular/router';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import { AuthService } from '@core/auth/auth.service';
import { directoryFailure, type DirectoryFailure } from '@core/http/directory-failure';
import { directoryTranslations } from '@core/i18n/directory-translations';
import { TenantWorkspace } from '@core/navigation/tenant-workspace';

@Component({
  selector: 'app-join',
  imports: [MatButtonModule],
  template: `
    @let t = text();
    <h1>{{ t.join }}</h1>
    <p>{{ auth.user()?.username }}</p>
    @if (error(); as key) {
      <p role="alert">{{ key === 'missing' ? t.invalidInvite : t[key] }}</p>
    }
    <button matButton="filled" [disabled]="busy()" (click)="accept()">{{ t.join }}</button>
    <a matButton href="/">{{ t.cancel }}</a>
  `,
})
export class Join {
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute);
  private readonly workspace = inject(TenantWorkspace);
  readonly auth = inject(AuthService);
  readonly text = injectTranslations(directoryTranslations);
  readonly busy = signal(false);
  readonly error = signal<DirectoryFailure | null>(null);

  async accept() {
    this.error.set(null);
    this.busy.set(true);
    try {
      const id = await firstValueFrom(
        this.http.post<number>('/api/me/invitations', { token: this.route.snapshot.fragment }),
      );
      history.replaceState(null, '', '/');
      await this.workspace.open(id);
      location.replace('/');
    } catch (error) {
      this.error.set(directoryFailure(error));
      this.busy.set(false);
    }
  }
}
