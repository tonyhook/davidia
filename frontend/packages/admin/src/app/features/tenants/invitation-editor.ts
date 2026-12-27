import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, DOCUMENT, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatProgressBarModule } from '@angular/material/progress-bar';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import type { DialogDismissal } from '#core/dialogs/dialogs';

import {
  invitationUrl,
  type InvitationInbox,
  type InvitationItem,
  type InvitationLink,
} from './invitation-model';
import { tenantTranslations } from './translations';

export interface InvitationEditorData {
  path: string;
  inbox: InvitationInbox;
  review?: InvitationItem;
}

@Component({
  selector: 'app-invitation-editor',
  imports: [DatePipe, MatButtonModule, MatCheckboxModule, MatDialogModule, MatProgressBarModule],
  templateUrl: './invitation-editor.html',
  styleUrls: ['./selection-editor.scss', './invitation-editor.scss'],
})
export class InvitationEditor implements DialogDismissal {
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<InvitationEditor, boolean>);
  private readonly document = inject(DOCUMENT);
  readonly data = inject<InvitationEditorData>(MAT_DIALOG_DATA);
  readonly text = injectTranslations(tenantTranslations);
  readonly selected = new Set<number>();
  readonly busy = signal(false);
  readonly failed = signal(false);
  readonly url = signal('');
  readonly qr = signal('');
  readonly copied = signal(false);
  readonly expiresAt = signal(0);
  administrator = false;
  approval = true;

  canDismiss() {
    return !this.busy();
  }

  toggle(id: number, checked: boolean) {
    if (checked) {
      this.selected.add(id);
    } else {
      this.selected.delete(id);
    }
  }

  async issue() {
    if (this.busy() || this.url()) {
      return;
    }

    this.busy.set(true);
    this.failed.set(false);
    try {
      const input = {
        roleIds: [...this.selected],
        administrator: this.administrator,
        approval: this.approval,
      };
      const link = await firstValueFrom(this.http.post<InvitationLink>(this.data.path, input));
      const url = invitationUrl(this.document.location.origin, link.token);
      this.url.set(url);
      this.expiresAt.set(link.expiresAt);
      void this.showCode(url);
    } catch {
      this.failed.set(true);
    } finally {
      this.busy.set(false);
    }
  }

  private async showCode(url: string) {
    try {
      const { default: generate } = await import('qrcode-generator');
      const code = generate(0, 'M');
      code.addData(url);
      code.make();
      this.qr.set(code.createDataURL(5));
    } catch {
      this.qr.set('');
    }
  }

  async copy(input: HTMLInputElement) {
    try {
      await navigator.clipboard.writeText(this.url());
      this.copied.set(true);
    } catch {
      input.focus();
      input.select();
    }
  }

  async decide(approve: boolean) {
    const item = this.data.review;
    if (!item || this.busy()) {
      return;
    }

    this.busy.set(true);
    this.failed.set(false);
    try {
      const path = this.data.path + '/' + item.invitation.id + '/decision';
      await firstValueFrom(this.http.post<void>(path, { approve }));
      this.ref.close(true);
    } catch {
      this.failed.set(true);
    } finally {
      this.busy.set(false);
    }
  }
}
