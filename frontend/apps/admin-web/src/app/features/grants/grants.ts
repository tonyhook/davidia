import { HttpClient } from '@angular/common/http';
import { Component, inject, signal, type OnInit } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { ActivatedRoute } from '@angular/router';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import { directoryFailure, type DirectoryFailure } from '@core/http/directory-failure';
import { directoryTranslations } from '@core/i18n/directory-translations';
import { TenantWorkspace } from '@core/navigation/tenant-workspace';

import { GrantEditor } from './grant-editor';
import type { Catalog, Definition, EditorData } from './records';

@Component({
  selector: 'app-grants',
  imports: [MatButtonModule, MatCardModule, MatIconModule, MatProgressBarModule],
  templateUrl: './grants.html',
  styleUrl: './grants.scss',
})
export class Grants implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly dialog = inject(MatDialog);
  private readonly workspace = inject(TenantWorkspace);
  readonly text = injectTranslations(directoryTranslations);
  readonly roles = !!inject(ActivatedRoute).snapshot.data['roles'];
  private readonly path = this.roles
    ? '/api/tenants/' + this.workspace.active()?.tenantId + '/roles'
    : '/api/packages';
  readonly catalog = signal<Catalog | null>(null);
  readonly error = signal<DirectoryFailure | null>(null);

  ngOnInit() {
    void this.load();
  }

  async load() {
    this.error.set(null);
    this.catalog.set(null);
    try {
      this.catalog.set(await firstValueFrom(this.http.get<Catalog>(this.path)));
    } catch (error) {
      this.error.set(directoryFailure(error));
    }
  }

  async edit(item?: Definition) {
    const catalog = this.catalog();
    if (!catalog) {
      return;
    }
    const ref = this.dialog.open<GrantEditor, EditorData, boolean>(GrantEditor, {
      width: '36rem',
      data: {
        catalog,
        item,
        path: this.path,
        roles: this.roles,
      },
    });
    if (await firstValueFrom(ref.afterClosed())) {
      await this.workspace.open();
      await this.load();
    }
  }
}
