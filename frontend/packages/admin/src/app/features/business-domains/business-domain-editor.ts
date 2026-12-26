import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule, type NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatDividerModule } from '@angular/material/divider';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatTooltipModule } from '@angular/material/tooltip';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import type { DialogDismissal } from '#core/dialogs/dialogs';
import { managementFailure } from '#core/http/management-failure';

import type { BusinessDomain, InstalledPlugin } from './records';
import { businessDomainTranslations } from './translations';

export interface BusinessDomainEditorData {
  item: BusinessDomain | 'new';
  path: string;
  plugins: InstalledPlugin[];
}
@Component({
  selector: 'app-business-domain-editor',
  imports: [
    FormsModule,
    MatButtonModule,
    MatDialogModule,
    MatDividerModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatProgressBarModule,
    MatSelectModule,
    MatSlideToggleModule,
    MatTooltipModule,
  ],
  templateUrl: './business-domain-editor.html',
  styleUrl: './business-domain-editor.scss',
})
export class BusinessDomainEditor implements DialogDismissal {
  private readonly data = inject<BusinessDomainEditorData>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<BusinessDomainEditor, BusinessDomain>);
  private readonly http = inject(HttpClient);
  readonly text = injectTranslations(businessDomainTranslations);
  readonly item = this.data.item;
  readonly plugins = this.data.plugins;
  selected = this.plugins.length === 1 ? this.plugins[0] : undefined;
  name = this.item === 'new' ? (this.selected?.name ?? '') : this.item.name;
  readonly enabled = signal(this.item === 'new' || this.item.enabled);
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof managementFailure> | null>(null);

  canDismiss() {
    return !this.busy();
  }

  selectPlugin(slug: string) {
    const previous = this.selected;
    this.selected = this.plugins.find((plugin) => plugin.slug === slug);

    if (!this.name || this.name === previous?.name) {
      this.name = this.selected?.name ?? '';
    }
  }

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

    const body = form.value;
    const { item, path } = this.data;
    try {
      const result = await firstValueFrom(
        item === 'new'
          ? this.http.post<BusinessDomain>(path, body)
          : this.http.put<BusinessDomain>(path + '/' + item.id, {
              ...body,
              enabled: this.enabled(),
              version: item.version,
            }),
      );

      this.ref.close(result);
    } catch (error) {
      this.error.set(managementFailure(error));
    } finally {
      this.busy.set(false);
    }
  }
}
