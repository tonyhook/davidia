import { Clipboard } from '@angular/cdk/clipboard';
import { BreakpointObserver } from '@angular/cdk/layout';
import { HttpClient } from '@angular/common/http';
import { Component, computed, effect, inject, signal, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatChipsModule } from '@angular/material/chips';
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
import { tenantsPath, type Tenant } from '#features/tenants/records';

import { DeploymentEditor, type DeploymentEditorData } from './deployment-editor';
import { deploymentsPath, type Client, type Deployment } from './deployments';
import { clientTranslations } from './translations';

const notificationDurationMs = 3_000;

@Component({
  selector: 'app-client-deployments',
  imports: [
    MatButtonModule,
    MatCardModule,
    MatChipsModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatPaginatorModule,
    MatProgressBarModule,
    MatSortModule,
    MatTableModule,
    MatTooltipModule,
  ],
  templateUrl: './client-deployments.html',
  styleUrl: './client-deployments.scss',
})
export class ClientDeployments {
  private readonly http = inject(HttpClient);
  private readonly dialog = inject(MatDialog);
  private readonly notices = inject(MatSnackBar);
  private readonly clipboard = inject(Clipboard);
  private readonly paginator = viewChild(MatPaginator);
  private readonly sort = viewChild(MatSort);
  private readonly errors = inject(requestErrors);

  readonly text = injectTranslations(clientTranslations);
  readonly narrow = toSignal(inject(BreakpointObserver).observe('(max-width: 740px)'));
  readonly clients = signal<Client[]>([]);
  readonly tenants = signal<Tenant[]>([]);
  readonly columns = computed(() => [
    'name',
    ...(!this.narrow()?.matches ? ['coverage', 'enabled'] : []),
    'actions',
  ]);
  readonly rows = new MatTableDataSource<Deployment>();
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
      [row.name, row.deploymentKey, row.clientSlug, row.appId, row.platform]
        .join(' ')
        .toLowerCase()
        .includes(query);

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
      const [rows, clients, tenants] = await Promise.all([
        firstValueFrom(this.http.get<Deployment[]>(deploymentsPath)),
        firstValueFrom(this.http.get<Client[]>(deploymentsPath + '/clients')),
        firstValueFrom(this.http.get<Tenant[]>(tenantsPath)),
      ]);

      this.clients.set(clients);
      this.tenants.set(tenants);
      this.rows.data = rows;
    } catch (error) {
      this.rows.data = [];
      this.error.set(managementFailure(error) === 'denied' ? 'denied' : this.errors.resolve(error));
    } finally {
      this.busy.set(false);
    }
  }

  open(item?: Deployment, replaceSecret = false) {
    this.dialog
      .open<DeploymentEditor, DeploymentEditorData, Deployment>(DeploymentEditor, {
        width: '32rem',
        maxWidth: 'calc(100vw - 32px)',
        data: {
          item,
          replaceSecret,
          clients: this.clients(),
          tenants: this.tenants(),
        },
      })
      .afterClosed()
      .subscribe((result) => {
        if (!result) {
          return;
        }

        if (item) {
          this.rows.data = this.rows.data.map((row) => (row.id === item.id ? result : row));
        } else {
          this.rows.data = [result, ...this.rows.data];
          this.filter('');
        }

        this.notices.open(
          (item ? this.text().saved : this.text().created) + ' · ' + result.name,
          undefined,
          { duration: notificationDurationMs },
        );
      });
  }

  platformLabel(row: Deployment) {
    return this.text()[row.platform];
  }

  copy(key: string) {
    this.notices.open(
      this.clipboard.copy(key) ? this.text().copied : this.text().copyFailed,
      undefined,
      { duration: notificationDurationMs },
    );
  }
}
