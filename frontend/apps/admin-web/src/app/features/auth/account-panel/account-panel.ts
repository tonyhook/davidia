import { Component, computed, inject, linkedSignal, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';

import { injectTranslations, requestErrors } from '@davidia/plugin-api';

import { accountTranslations } from '@core/auth/account-translations';
import { AuthService } from '@core/auth/auth.service';
import { shellTranslations } from '@core/i18n/shell-translations';

@Component({
  selector: 'app-account-panel',
  imports: [MatButtonModule, MatCardModule, MatIconModule, MatFormFieldModule, MatInputModule],
  templateUrl: './account-panel.html',
  styleUrl: './account-panel.scss',
})
export class AccountPanel {
  readonly shellText = injectTranslations(shellTranslations);
  readonly reveal = signal(false);
  readonly auth = inject(AuthService);
  readonly switching = linkedSignal({
    source: this.auth.user,
    computation: () => false,
  });
  private readonly accountText = injectTranslations(accountTranslations);
  private readonly requestText = inject(requestErrors).text;
  readonly text = computed(() => ({
    ...this.accountText(),
    ...this.requestText(),
  }));

  login(event: SubmitEvent, username: string, password: string) {
    event.preventDefault();
    void this.auth.login(username, password);
  }
}
