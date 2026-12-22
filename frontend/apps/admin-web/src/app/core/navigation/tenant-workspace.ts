import { HttpClient, HttpErrorResponse, HttpStatusCode } from '@angular/common/http';
import { computed, inject, Injectable, signal } from '@angular/core';

import { firstValueFrom } from 'rxjs';

import type { TenantWorkspace as PluginWorkspace } from '@davidia/plugin-api';

import { AuthService } from '@core/auth/auth.service';

interface WorkspaceSnapshot extends PluginWorkspace {
  readonly platformRoles: readonly string[];
}

interface Tenant {
  id: number;
  name: string;
}

@Injectable({ providedIn: 'root' })
export class TenantWorkspace {
  private readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  private readonly selection = signal<WorkspaceSnapshot | null>(null);
  private pendingTenant?: number;

  readonly tenants = signal<readonly Tenant[]>([]);
  readonly busy = signal(false);
  readonly failed = signal(false);
  readonly active = computed(() => (this.auth.user() ? this.selection() : null));
  readonly administrator = computed(
    () => this.active()?.platformRoles?.includes('TENANT_ADMIN') ?? false,
  );
  readonly current = computed(() => this.tenants().find((t) => t.id === this.active()?.tenantId));

  refresh(tenantId: number, enabled: boolean) {
    if (!enabled && this.active()?.tenantId === tenantId) {
      location.reload();
      return;
    }
    void this.open();
  }

  retry() {
    return this.open(this.pendingTenant);
  }

  async open(target?: number) {
    const user = this.auth.user();
    const authorization = this.auth.authorization();
    if (!authorization || !user || user.bizId === null || this.busy()) {
      return;
    }
    const key = 'workspace.' + user.bizId + '.' + user.userId;
    this.pendingTenant = target;
    this.busy.set(true);
    this.failed.set(false);
    try {
      const tenants = await firstValueFrom(this.http.get<Tenant[]>('/api/me/tenants'));
      if (authorization !== this.auth.authorization()) {
        return;
      }
      const previous = this.active();
      const current = previous?.tenantId;
      const preferred = target ?? current ?? Number(localStorage.getItem(key));
      const tenant =
        tenants.find((t) => t.id === preferred) ??
        tenants.find((t) => t.id === current) ??
        tenants[0];
      if (!tenant) {
        this.pendingTenant = undefined;
        this.tenants.set([]);
        this.selection.set(null);
        if (current !== undefined) {
          location.replace('/');
        }
        return;
      }
      const response = await firstValueFrom(
        this.http.post<WorkspaceSnapshot>('/api/me/workspace/' + tenant.id, null, {
          observe: 'response',
        }),
      );
      if (authorization !== this.auth.authorization() || !response.body) {
        return;
      }
      const token = response.headers.get('Authorization');
      if (token) {
        this.auth.rotate(token);
      }
      localStorage.setItem(key, String(tenant.id));
      this.pendingTenant = undefined;
      if (
        previous &&
        (target !== undefined ||
          current !== tenant.id ||
          permissionsChanged(previous, response.body))
      ) {
        this.selection.set(null);
        if (current !== tenant.id && location.pathname.startsWith('/apps/')) {
          location.replace('/apps');
          return;
        }
        location.reload();
        return;
      }
      this.tenants.set(tenants);
      this.selection.set(response.body);
    } catch (error) {
      if (authorization !== this.auth.authorization()) {
        return;
      }
      if (error instanceof HttpErrorResponse && error.status === HttpStatusCode.Unauthorized) {
        this.pendingTenant = undefined;
        this.tenants.set([]);
        this.selection.set(null);
        this.auth.expire(authorization);
      } else {
        this.failed.set(true);
      }
    } finally {
      this.busy.set(false);
    }
  }
}

function permissionsChanged(previous: WorkspaceSnapshot, next: WorkspaceSnapshot) {
  const permissions = new Set(next.permissions);
  return (
    previous.platformRoles?.includes('TENANT_ADMIN') !==
      next.platformRoles?.includes('TENANT_ADMIN') ||
    previous.permissions.length !== permissions.size ||
    previous.permissions.some((key) => !permissions.has(key))
  );
}
