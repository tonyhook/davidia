import { HttpClient, HttpErrorResponse, HttpParams, HttpStatusCode } from '@angular/common/http';
import { computed, DOCUMENT, inject, Injectable, signal } from '@angular/core';

import { firstValueFrom } from 'rxjs';

import {
  requestErrors,
  type AudienceRole,
  type ErrorKey,
  type RequestErrorKey,
} from '@davidia/plugin-api';

import type { accountTranslations } from './account-translations';
import { SessionToken } from './session-token';

const networkErrorStatus = 0;
const authTimeoutMs = 8_000;

type AccountErrorKey = ErrorKey<typeof accountTranslations.messages.en>;

class AccountError extends Error {
  constructor(readonly key: AccountErrorKey) {
    super(key);
  }
}

function throwRequestError(error: unknown, key: AccountErrorKey): never {
  if (error instanceof HttpErrorResponse && error.status !== networkErrorStatus) {
    throw new AccountError(key);
  }
  throw error;
}

const platformRoles = ['GLOBAL_ADMIN', 'BIZ_ADMIN'] as const;
export type PlatformRole = (typeof platformRoles)[number];

export interface AccessContext {
  readonly pluginSlug: string | null;
  readonly tenantId: number | null;
  readonly audience: readonly AudienceRole[];
  readonly permissions: ReadonlySet<string>;
}

interface CurrentUserProfile {
  userId: number;
  username: string | null;
  bizId: number | null;
  pluginSlug: string | null;
  entryName: string;
  tenantOwned: boolean;
  platformRoles: readonly PlatformRole[];
}

interface Workspace {
  id: number;
  name: string;
  administrator: boolean;
}

interface Selection {
  active: number | null;
  memberships: Workspace[];
}

interface Session {
  selection: Selection;
  token: string;
  user: CurrentUserProfile;
}

type AuthOperation = 'idle' | 'restoring' | 'signingIn' | 'signingOut' | 'switching';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly document = inject(DOCUMENT);
  private readonly http = inject(HttpClient);
  private readonly requestErrors = inject(requestErrors);
  private readonly token = inject(SessionToken);
  private readonly session = signal<Session | null>(null);
  private readonly permissions = signal<ReadonlySet<string>>(new Set());
  private readonly operation = signal<AuthOperation>('idle');
  private readonly failure = signal<AccountErrorKey | RequestErrorKey | null>(null);

  // Once a business context has been active, never reuse it for another login.
  private hasOpenedSession = false;
  private revision = 0;
  private accessRequest?: Promise<boolean>;
  private signingIn?: {
    username: string;
    password: string;
    task: Promise<void>;
  };
  private signingOut?: Promise<void>;

  readonly authorization = computed(() => this.session()?.token ?? null);
  readonly user = computed(() => this.session()?.user ?? null);
  readonly businessAccount = computed(() => {
    const user = this.user();
    return user?.bizId != null && user.tenantOwned === false;
  });
  readonly memberships = computed(() => {
    const memberships = this.session()?.selection.memberships ?? [];
    const counts = new Map<string, number>();
    for (const { name } of memberships) {
      counts.set(name, (counts.get(name) ?? 0) + 1);
    }

    return memberships.map((item) => ({
      ...item,
      label: counts.get(item.name) === 1 ? item.name : `#${item.id} · ${item.name}`,
    }));
  });
  readonly workspace = computed(() =>
    this.memberships().find((item) => item.id === this.session()?.selection.active),
  );
  readonly canOperateBusiness = computed(
    () => this.businessAccount() && this.user()?.platformRoles.includes('BIZ_ADMIN') === true,
  );
  readonly access = computed<AccessContext>(() => {
    const user = this.user();
    const workspace = this.workspace();
    const audience: AudienceRole[] = [];
    if (workspace) {
      audience.push('TENANT_MEMBER');
      if (workspace.administrator) {
        audience.push('TENANT_ADMIN');
      }
    } else if (user) {
      const role = user.bizId === null ? 'GLOBAL_ADMIN' : 'BIZ_ADMIN';
      if (user.platformRoles.includes(role)) {
        audience.push(role);
      }
    }
    return {
      pluginSlug: user?.pluginSlug ?? null,
      tenantId: workspace?.id ?? null,
      audience,
      permissions: this.permissions(),
    };
  });
  readonly busy = computed(() => this.operation() !== 'idle');
  readonly error = this.failure.asReadonly();

  async restore() {
    let token = this.token.value;
    if (!token || this.operation() !== 'idle' || this.session()) {
      return;
    }

    const revision = this.begin('restoring');
    try {
      const user = await this.loadUser(token);
      const nextSession = await this.loadSelection(token, user);
      if (revision !== this.revision || this.token.value !== token) {
        if (nextSession.token !== token) {
          this.retire(nextSession.token);
        }
        return;
      }

      const selection = nextSession.selection;
      if (nextSession.token !== token) {
        token = nextSession.token;
        this.token.save(token);
      }

      if (user.tenantOwned && selection.active === null && selection.memberships.length === 1) {
        const only = selection.memberships[0];
        const next = await this.rotate(token, only.id);
        if (revision !== this.revision || this.token.value !== token) {
          this.retire(next);
          return;
        }

        token = next;
        this.token.save(token);
        selection.active = only.id;
      }

      this.hasOpenedSession = true;
      this.publish({
        token,
        user,
        selection,
      });
    } catch (error) {
      if (revision !== this.revision) {
        return;
      }

      this.token.clear();
      this.fail(error);
    } finally {
      if (revision === this.revision) {
        this.operation.set('idle');
      }
    }
  }

  login(username: string, password: string) {
    if (this.signingIn?.username === username && this.signingIn.password === password) {
      return this.signingIn.task;
    }

    const revision = this.begin(this.signingOut ? 'signingOut' : 'signingIn');
    const task = this.signIn(revision, username, password).finally(() => {
      if (revision !== this.revision) {
        return;
      }
      this.signingIn = undefined;
      this.operation.set('idle');
    });

    this.signingIn = {
      username,
      password,
      task,
    };
    return task;
  }

  cancelLogin() {
    if (this.operation() === 'restoring') {
      return;
    }

    this.signingIn = undefined;
    this.begin(this.signingOut ? 'signingOut' : 'idle');
  }

  async refreshWorkspaces() {
    const current = this.session();
    if (!current || this.busy()) {
      return;
    }

    const next = await this.loadSelection(current.token, current.user);
    if (this.session() !== current || this.token.value !== current.token || this.busy()) {
      if (next.token !== current.token) {
        this.retire(next.token);
      }
      return;
    }

    if (next.token !== current.token) {
      this.token.save(next.token);
      this.publish(null);
      this.document.location.replace('/');
      return;
    }

    this.publish({
      ...current,
      selection: next.selection,
    });
  }

  async changeWorkspace(id: number, action: 'enter' | 'exit') {
    const token = this.authorization();
    if (!token || this.busy()) {
      throw new Error('No active session');
    }

    const revision = this.begin('switching');
    try {
      const next = await this.rotate(token, id, action);
      if (revision !== this.revision || token !== this.token.value) {
        this.retire(next);
        throw new Error('Session changed');
      }

      this.token.save(next);
      this.publish(null);
      this.document.location.replace('/');
    } catch (error) {
      if (revision === this.revision) {
        this.operation.set('idle');
      }
      throw error;
    }
  }

  logout() {
    if (this.signingOut && !this.signingIn) {
      return this.signingOut;
    }

    this.signingIn = undefined;
    this.begin('signingOut');
    if (!this.signingOut) {
      this.signingOut = this.signOut().finally(() => {
        this.signingOut = undefined;
        if (!this.signingIn) {
          this.operation.set('idle');
        }
      });
    }

    return this.signingOut;
  }

  // Grant edits must not join a lookup that started before the edit.
  invalidateAccess() {
    this.accessRequest = undefined;
    this.permissions.set(new Set());
    void this.refreshAccess();
  }

  refreshAccess(): Promise<boolean> {
    if (this.accessRequest) {
      return this.accessRequest;
    }

    const session = this.session();
    if (
      !session?.user.pluginSlug ||
      (session.user.tenantOwned && session.selection.active === null)
    ) {
      return Promise.resolve(false);
    }

    const tenant = session.selection.active;
    const base = tenant === null ? '/api' : '/api/workspaces/' + tenant;
    const request = firstValueFrom(
      this.http.get<Record<string, unknown>>(base + '/access/permissions'),
    )
      .then((catalog) => new Set(Object.keys(catalog)))
      .catch(() => null)
      .then((permissions): boolean => {
        if (this.accessRequest !== request) {
          return false;
        }

        this.accessRequest = undefined;
        if (this.session() !== session || this.token.value !== session.token) {
          this.permissions.set(new Set());
          return false;
        }

        this.permissions.set(permissions ?? new Set());
        return permissions !== null;
      });
    this.accessRequest = request;
    return request;
  }

  private async signIn(revision: number, username: string, password: string) {
    let candidate: string | undefined;
    try {
      // A logout already sent to the server must settle before another login.
      if (this.signingOut) {
        await this.signingOut;
      }
      if (revision !== this.revision) {
        return;
      }

      this.operation.set('signingIn');
      if (!username || !password) {
        throw new AccountError('auth.login.errors.missingCredentials');
      }

      candidate = await this.authenticate(username, password);
      if (revision !== this.revision) {
        return;
      }

      const user = await this.loadUser(candidate);
      if (revision !== this.revision) {
        return;
      }

      const restored = await this.loadSelection(candidate, user);
      candidate = restored.token;
      const selection = restored.selection;
      if (revision !== this.revision) {
        return;
      }

      if (
        !user.platformRoles.includes('BIZ_ADMIN') &&
        selection.active === null &&
        selection.memberships.length === 1
      ) {
        const only = selection.memberships[0];
        candidate = await this.rotate(candidate, only.id);
        if (revision !== this.revision) {
          return;
        }
        selection.active = only.id;
      }

      const previous = this.session()?.token ?? this.token.value;
      const token = candidate;
      this.token.save(token);
      candidate = undefined;
      if (previous) {
        this.retire(previous);
      }

      if (this.hasOpenedSession) {
        // Destroy the old application, including plugin services and in-memory caches.
        // Only the new document may publish the next identity.
        this.publish(null);
        this.document.location.replace('/');
        return;
      }

      this.hasOpenedSession = true;
      this.publish({
        token,
        user,
        selection,
      });
    } catch (error) {
      if (revision === this.revision) {
        this.fail(error);
      }
    } finally {
      if (candidate) {
        this.retire(candidate);
      }
    }
  }

  private async signOut() {
    try {
      const token = this.token.value;
      if (token) {
        await this.revoke(token);
      }

      this.token.clear();
      this.publish(null);
    } catch (error) {
      if (!this.signingIn) {
        this.fail(error);
      }
    }
  }

  private publish(session: Session | null) {
    this.session.set(session);
    this.invalidateAccess();
  }

  private async authenticate(username: string, password: string) {
    const body = new HttpParams({
      fromObject: {
        username,
        password,
      },
    });
    const response = await firstValueFrom(
      this.http.post('/api/login', body, {
        timeout: authTimeoutMs,
        observe: 'response',
        responseType: 'text',
      }),
    ).catch((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === HttpStatusCode.Unauthorized) {
        throw new AccountError('auth.login.errors.invalidCredentials');
      }
      throwRequestError(error, 'auth.login.errors.signInFailed');
    });

    const token = response.headers.get('Authorization');
    if (!token) {
      throw new AccountError('auth.login.errors.signInFailed');
    }
    return token;
  }

  private async loadUser(token: string) {
    try {
      const user = await firstValueFrom(
        this.http.get<CurrentUserProfile>('/api/me', {
          timeout: authTimeoutMs,
          headers: { Authorization: token },
        }),
      );

      if (
        !user ||
        (user.username !== null && typeof user.username !== 'string') ||
        typeof user.userId !== 'number' ||
        (user.bizId === null
          ? user.pluginSlug !== null
          : typeof user.bizId !== 'number' ||
            typeof user.pluginSlug !== 'string' ||
            !user.pluginSlug) ||
        typeof user.entryName !== 'string' ||
        !Array.isArray(user.platformRoles) ||
        !user.platformRoles.every((role) => platformRoles.includes(role))
      ) {
        throw new AccountError('account.profile.errors.loadFailed');
      }
      return user;
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === HttpStatusCode.Unauthorized) {
        throw new AccountError('auth.session.errors.expired');
      }
      throwRequestError(error, 'account.profile.errors.loadFailed');
    }
  }

  // Failed cleanup of a superseded session must not affect the active one.
  private async loadSelection(
    token: string,
    user: CurrentUserProfile,
  ): Promise<Pick<Session, 'token' | 'selection'>> {
    if (user.bizId === null) {
      return {
        token,
        selection: {
          active: null,
          memberships: [],
        },
      };
    }

    const response = await firstValueFrom(
      this.http.get<Selection>('/api/workspaces', {
        headers: { Authorization: token },
        observe: 'response',
      }),
    );
    if (!response.body) {
      throw new AccountError('account.profile.errors.loadFailed');
    }

    return {
      token: response.headers.get('Authorization') ?? token,
      selection: response.body,
    };
  }

  private async rotate(token: string, id: number, action: 'enter' | 'exit' = 'enter') {
    const response = await firstValueFrom(
      this.http.post('/api/workspaces/' + id + (action === 'exit' ? '/exit' : ''), null, {
        headers: { Authorization: token },
        observe: 'response',
        responseType: 'text',
      }),
    );
    const next = response.headers.get('Authorization');
    if (!next || next === token) {
      throw new Error('Missing rotated session');
    }

    return next;
  }

  private retire(token: string) {
    if (token !== this.token.value) {
      void this.revoke(token, true).catch(() => {});
    }
  }

  private async revoke(token: string, keepalive = false) {
    try {
      await firstValueFrom(
        this.http.post('/api/logout', null, {
          keepalive,
          timeout: authTimeoutMs,
          headers: { Authorization: token },
          responseType: 'text',
        }),
      );
    } catch (error) {
      if (!(error instanceof HttpErrorResponse && error.status === HttpStatusCode.Unauthorized)) {
        throwRequestError(error, 'auth.session.errors.signOutFailed');
      }
    }
  }

  private begin(operation: AuthOperation) {
    this.failure.set(null);
    this.operation.set(operation);
    return ++this.revision;
  }

  private fail(error: unknown) {
    this.failure.set(error instanceof AccountError ? error.key : this.requestErrors.resolve(error));
  }
}
