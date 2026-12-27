import { BreakpointObserver } from '@angular/cdk/layout';
import { HttpClient } from '@angular/common/http';
import { Component, computed, effect, inject, signal, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginator, MatPaginatorModule } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSort, MatSortModule } from '@angular/material/sort';
import { MatTableDataSource, MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';

import { firstValueFrom } from 'rxjs';

import {
  activeLanguage,
  injectTranslations,
  requestErrors,
  type RequestErrorKey,
} from '@davidia/plugin-api';

import { AuthService } from '#core/auth/auth.service';
import { managementFailure } from '#core/http/management-failure';

import { permissionLabels, type PermissionCatalog } from './access-model';
import { tenantTranslations } from './translations';

@Component({
  selector: 'app-tenant-permissions',
  imports: [
    MatButtonModule,
    MatCardModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatPaginatorModule,
    MatProgressBarModule,
    MatSortModule,
    MatTableModule,
    MatTooltipModule,
  ],
  templateUrl: './tenant-permissions.html',
  styleUrl: './tenant-permissions.scss',
})
export class TenantPermissions {
  private readonly http = inject(HttpClient);
  private readonly paginator = viewChild(MatPaginator);
  private readonly sort = viewChild(MatSort);
  private readonly errors = inject(requestErrors);
  readonly text = injectTranslations(tenantTranslations);
  readonly narrow = toSignal(inject(BreakpointObserver).observe('(max-width: 740px)'));
  private readonly auth = inject(AuthService);
  private readonly language = inject(activeLanguage);
  readonly columns = computed(() => (this.narrow()?.matches ? ['name'] : ['name', 'key']));
  readonly rows = new MatTableDataSource<{ key: string; name: string }>();
  private readonly catalog = signal<PermissionCatalog>({});
  readonly query = signal('');
  readonly busy = signal(false);
  readonly error = signal<'denied' | RequestErrorKey | null>(null);
  readonly requestText = this.errors.text;

  constructor() {
    effect(() => {
      this.rows.paginator = this.paginator() ?? null;
      this.rows.sort = this.sort() ?? null;
    });

    effect(() => {
      this.rows.data = permissionLabels(this.catalog(), this.language());
    });

    void this.refresh();
  }

  filter(query: string) {
    this.query.set(query);
    this.rows.filter = query.trim().toLowerCase();
    this.rows.paginator?.firstPage();
  }

  async refresh() {
    const workspace = this.auth.workspace();
    if (!workspace || this.busy()) {
      return;
    }

    this.busy.set(true);
    this.error.set(null);

    try {
      const catalog = await firstValueFrom(
        this.http.get<PermissionCatalog>('/api/workspaces/' + workspace.id + '/permissions'),
      );
      this.catalog.set(catalog);
    } catch (error) {
      this.catalog.set({});
      this.error.set(managementFailure(error) === 'denied' ? 'denied' : this.errors.resolve(error));
    } finally {
      this.busy.set(false);
    }
  }
}
