import { HttpClient } from '@angular/common/http';
import { Component, inject, signal, type OnInit } from '@angular/core';
import { FormsModule, type NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import { directoryFailure, type DirectoryFailure } from '@core/http/directory-failure';
import { directoryTranslations } from '@core/i18n/directory-translations';

interface Plugin {
  name: string;
  installed: boolean;
  binding: { pluginSlug: string; enabled: boolean; displayOrder: number; version: number | null };
}

@Component({
  selector: 'app-domain-plugins',
  imports: [
    FormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSlideToggleModule,
  ],
  templateUrl: './domain-plugins.html',
  styleUrl: './domain-plugins.scss',
})
export class DomainPlugins implements OnInit {
  private readonly http = inject(HttpClient);
  readonly data = inject<{ id: number; name: string }>(MAT_DIALOG_DATA);
  private readonly path = '/api/domains/' + this.data.id + '/plugins';
  readonly text = injectTranslations(directoryTranslations);
  readonly rows = signal<Plugin[] | null>(null);
  readonly busy = signal(false);
  readonly error = signal<DirectoryFailure | null>(null);
  readonly saved = signal('');

  ngOnInit() {
    void this.load();
  }

  async load(plugin?: Plugin, form?: NgForm) {
    this.error.set(null);
    this.busy.set(true);
    this.saved.set('');
    try {
      if (plugin) {
        plugin.binding = await firstValueFrom(
          this.http.put<Plugin['binding']>(this.path, plugin.binding),
        );
        form?.form.markAsPristine();
        this.saved.set(plugin.binding.pluginSlug);
      } else {
        this.rows.set(await firstValueFrom(this.http.get<Plugin[]>(this.path)));
      }
    } catch (error) {
      this.error.set(directoryFailure(error));
    } finally {
      this.busy.set(false);
    }
  }
}
