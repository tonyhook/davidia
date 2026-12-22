import { HttpClient, HttpErrorResponse, HttpStatusCode } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule, type NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatTooltipModule } from '@angular/material/tooltip';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import { clientTypes, failure, type AppClient } from './records';
import { clientTranslations } from './translations';

export interface ClientEditorData {
  item: AppClient | 'new';
  path: string;
  secret: boolean;
}

@Component({
  selector: 'app-client-editor',
  imports: [
    FormsModule,
    MatSelectModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatProgressBarModule,
    MatSlideToggleModule,
    MatTooltipModule,
  ],
  templateUrl: './client-editor.html',
})
export class ClientEditor {
  private readonly ref = inject(MatDialogRef<ClientEditor, AppClient>);
  private readonly http = inject(HttpClient);
  readonly text = injectTranslations(clientTranslations);
  private readonly data = inject<ClientEditorData>(MAT_DIALOG_DATA);
  readonly item = this.data.item;
  readonly secret = this.data.secret;
  readonly types = clientTypes;

  readonly enabled = signal(this.item === 'new' || this.item.enabled);
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof clientFailure> | null>(null);

  async save(form: NgForm) {
    if (form.invalid) {
      form.control.markAllAsTouched();
      return;
    }
    if (this.busy()) {
      return;
    }
    this.error.set(null);
    this.busy.set(true);
    this.ref.disableClose = true;
    const { name, clientType, wechatAppId, appSecret } = form.value;
    const path = this.data.path;
    try {
      let result: AppClient;
      if (this.item === 'new') {
        result = await firstValueFrom(
          this.http.post<AppClient>(path + '/wechat-clients', {
            name,
            clientType,
            wechatAppId,
            appSecret,
          }),
        );
      } else if (this.secret) {
        await firstValueFrom(
          this.http.put<void>(path + '/wechat-clients/' + this.item.id + '/secret', { appSecret }),
        );
        result = this.item;
      } else {
        result = await firstValueFrom(
          this.http.put<AppClient>(path + '/clients/' + this.item.id, {
            name,
            clientType,
            enabled: this.enabled(),
            version: this.item.version,
          }),
        );
      }
      this.ref.close(result);
    } catch (error) {
      this.error.set(clientFailure(error));
    } finally {
      this.busy.set(false);
      this.ref.disableClose = false;
    }
  }
}

function clientFailure(error: unknown): keyof typeof clientTranslations.messages.en {
  if (error instanceof HttpErrorResponse) {
    switch (error.status) {
      case HttpStatusCode.UnprocessableEntity:
        return 'ipDenied';
      case HttpStatusCode.BadGateway:
        return 'unavailable';
      case HttpStatusCode.ServiceUnavailable:
        return 'keyUnavailable';
    }
  }
  return failure(error);
}
