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
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatTooltipModule } from '@angular/material/tooltip';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import { failure, type BusinessDomain } from './records';
import { businessDomainTranslations } from './translations';

export interface BusinessDomainEditorData {
  item: BusinessDomain | 'new';
  path: string;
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
    MatSlideToggleModule,
    MatTooltipModule,
  ],
  templateUrl: './business-domain-editor.html',
  styleUrl: './business-domain-editor.scss',
})
export class BusinessDomainEditor {
  private readonly data = inject<BusinessDomainEditorData>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<BusinessDomainEditor, BusinessDomain>);
  private readonly http = inject(HttpClient);
  readonly text = injectTranslations(businessDomainTranslations);
  readonly item = this.data.item;
  readonly enabled = signal(this.item === 'new' || this.item.enabled);
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof failure> | null>(null);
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
      this.error.set(failure(error));
    } finally {
      this.busy.set(false);
      this.ref.disableClose = false;
    }
  }
}
