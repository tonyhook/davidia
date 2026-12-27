import { BreakpointObserver } from '@angular/cdk/layout';
import { HttpClient } from '@angular/common/http';
import { Component, computed, effect, inject, signal, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginator, MatPaginatorModule } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatSort, MatSortModule } from '@angular/material/sort';
import { MatTableDataSource, MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';

import { firstValueFrom } from 'rxjs';

import { injectTranslations, requestErrors, type RequestErrorKey } from '@davidia/plugin-api';

import { managementFailure } from '#core/http/management-failure';

import { packagesPath, type PermissionCatalog, type Plan } from './access-model';
import { PackageEditor, type PackageEditorData } from './package-editor';
import { tenantsPath, type Tenant } from './records';
import { tenantTranslations } from './translations';

const notificationDurationMs = 3_000;

@Component({
  selector: 'app-packages',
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
  templateUrl: './packages.html',
  styleUrl: './packages.scss',
})
export class Packages {
  private readonly http = inject(HttpClient);
  private readonly dialog = inject(MatDialog);
  private readonly notices = inject(MatSnackBar);
  private readonly paginator = viewChild(MatPaginator);
  private readonly sort = viewChild(MatSort);
  private readonly errors = inject(requestErrors);
  readonly text = injectTranslations(tenantTranslations);
  readonly narrow = toSignal(inject(BreakpointObserver).observe('(max-width: 740px)'));
  readonly columns = computed(() => [
    'name',
    ...(!this.narrow()?.matches ? ['permissions', 'recipients'] : []),
    'actions',
  ]);
  readonly rows = new MatTableDataSource<Plan>();
  readonly tenants = signal<Tenant[]>([]);
  readonly catalog = signal<PermissionCatalog>({});
  readonly query = signal('');
  readonly busy = signal(false);
  readonly error = signal<'denied' | RequestErrorKey | null>(null);
  readonly requestText = this.errors.text;
  private readonly search = computed(() => this.query().trim().toLowerCase());

  constructor() {
    effect(() => {
      this.rows.paginator = this.paginator() ?? null;
      this.rows.sort = this.sort() ?? null;
    });

    this.rows.filterPredicate = (row, query) =>
      [row.name, ...row.permissions].join(' ').toLowerCase().includes(query) ||
      this.tenants().some(
        (tenant) =>
          row.tenantIds.includes(tenant.id) &&
          [tenant.name, tenant.host].join(' ').toLowerCase().includes(query),
      );

    void this.refresh();
  }

  filter(query: string) {
    this.query.set(query);
    this.rows.filter = this.search();
    this.rows.paginator?.firstPage();
  }

  async refresh() {
    if (this.busy()) {
      return;
    }

    this.busy.set(true);
    this.error.set(null);

    try {
      const [plans, tenants, catalog] = await Promise.all([
        firstValueFrom(this.http.get<Plan[]>(packagesPath)),
        firstValueFrom(this.http.get<Tenant[]>(tenantsPath)),
        firstValueFrom(this.http.get<PermissionCatalog>(packagesPath + '/permissions')),
      ]);

      this.tenants.set(tenants);
      this.catalog.set(catalog);
      this.rows.data = plans;
    } catch (error) {
      this.rows.data = [];
      this.tenants.set([]);
      this.catalog.set({});
      this.error.set(managementFailure(error) === 'denied' ? 'denied' : this.errors.resolve(error));
    } finally {
      this.busy.set(false);
    }
  }

  open(item: Plan | 'new') {
    this.dialog
      .open<PackageEditor, PackageEditorData, Plan>(PackageEditor, {
        width: '32rem',
        maxWidth: 'calc(100vw - 32px)',
        data: {
          item,
          tenants: this.tenants(),
          catalog: this.catalog(),
        },
      })
      .afterClosed()
      .subscribe((result) => {
        if (!result) {
          return;
        }

        this.rows.data =
          item === 'new'
            ? [...this.rows.data, result]
            : this.rows.data.map((row) => (row.id === result.id ? result : row));

        this.notices.open(
          (item === 'new' ? this.text().created : this.text().saved) + ' · ' + result.name,
          undefined,
          { duration: notificationDurationMs },
        );
      });
  }
}
