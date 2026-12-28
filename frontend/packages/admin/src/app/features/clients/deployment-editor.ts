import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule, type NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';

import { firstValueFrom } from 'rxjs';

import { activeLanguage, injectTranslations } from '@davidia/plugin-api';

import type { DialogDismissal } from '#core/dialogs/dialogs';
import { managementFailure } from '#core/http/management-failure';
import type { Tenant } from '#features/tenants/records';

import {
  deploymentEdit,
  deploymentRegistration,
  deploymentsPath,
  secretReplacement,
  type Client,
  type ClientPlatform,
  type Deployment,
} from './deployments';
import { clientTranslations } from './translations';

export interface DeploymentEditorData {
  item?: Deployment;
  replaceSecret: boolean;
  clients: Client[];
  tenants: Tenant[];
}

@Component({
  selector: 'app-deployment-editor',
  imports: [
    FormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
    MatSelectModule,
    MatSlideToggleModule,
  ],
  templateUrl: './deployment-editor.html',
})
export class DeploymentEditor implements DialogDismissal {
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<DeploymentEditor, Deployment>);

  readonly language = inject(activeLanguage);
  readonly text = injectTranslations(clientTranslations);
  readonly data = inject<DeploymentEditorData>(MAT_DIALOG_DATA);
  readonly item = this.data.item;
  readonly enabled = signal(this.item?.enabled ?? true);
  readonly client = signal(this.data.clients[0]);
  readonly platform = signal<ClientPlatform>(this.item?.platform ?? this.client().platforms[0]);
  readonly busy = signal(false);
  readonly error = signal<
    ReturnType<typeof managementFailure> | 'secretUnavailable' | 'wechatUnavailable' | null
  >(null);

  canDismiss() {
    return !this.busy();
  }

  select(client: Client) {
    this.client.set(client);
    this.platform.set(client.platforms[0]);
  }

  async save(form: NgForm) {
    if (form.invalid || this.busy() || this.error() === 'staleVersion') {
      return;
    }

    const request = this.request(form.value);
    this.busy.set(true);
    this.error.set(null);

    try {
      this.ref.close(await firstValueFrom(request));
    } catch (error) {
      const code = error instanceof HttpErrorResponse ? error.error?.code : null;
      this.error.set(
        code === 'secretUnavailable' || code === 'wechatUnavailable'
          ? code
          : managementFailure(error),
      );
    } finally {
      this.busy.set(false);
    }
  }

  private request(value: { name: string; tenantIds: number[]; appId?: string; appSecret: string }) {
    if (!this.item) {
      const body = deploymentRegistration(
        this.client().slug,
        this.platform(),
        value.tenantIds,
        value,
      );
      return this.http.post<Deployment>(deploymentsPath, body);
    }

    const path = deploymentsPath + '/' + this.item.id;
    if (this.data.replaceSecret) {
      const body = secretReplacement(this.item, value.appSecret);
      return this.http.put<Deployment>(path + '/secret', body);
    }

    const body = deploymentEdit(this.item, value.name, this.enabled(), value.tenantIds);
    return this.http.put<Deployment>(path, body);
  }
}
