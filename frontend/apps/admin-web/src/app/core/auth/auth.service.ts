import { HttpClient, HttpErrorResponse, HttpParams, HttpStatusCode } from '@angular/common/http';
import { computed, DOCUMENT, inject, Injectable, signal } from '@angular/core';

import { firstValueFrom } from 'rxjs';

import { requestErrors, type ErrorKey, type RequestErrorKey } from '@davidia/plugin-api';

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

interface CurrentUserProfile {
  userId: number;
  username: string;
  bizId: number | null;
  entryName: string;
  platformRoles: readonly PlatformRole[];
}

interface Session {
  token: string;
  user: CurrentUserProfile;
}

type AuthOperation = 'idle' | 'restoring' | 'signingIn' | 'signingOut';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly document = inject(DOCUMENT);
  private readonly http = inject(HttpClient);
  private readonly requestErrors = inject(requestErrors);
  private readonly token = inject(SessionToken);
  private readonly session = signal<Session | null>(null);
  private readonly operation = signal<AuthOperation>('idle');
  private readonly failure = signal<AccountErrorKey | RequestErrorKey | null>(null);

  // Once a business context has been active, never reuse it for another login.
  private hasOpenedSession = false;
  private revision = 0;
  private signingIn?: {
    username: string;
    password: string;
    task: Promise<void>;
  };
  private signingOut?: Promise<void>;

  readonly authorization = computed(() => this.session()?.token ?? null);
  readonly user = computed(() => this.session()?.user ?? null);
  readonly adminRole = computed(() => {
    const user = this.user();
    if (!user) {
      return null;
    }
    const required = user.bizId === null ? 'GLOBAL_ADMIN' : 'BIZ_ADMIN';
    return user.platformRoles.includes(required) ? required : null;
  });
  readonly busy = computed(() => this.operation() !== 'idle');
  readonly error = this.failure.asReadonly();

  async restore() {
    const token = this.token.value;
    if (!token || this.operation() !== 'idle' || this.session()) {
      return;
    }
    const revision = this.begin('restoring');
    try {
      const user = await this.loadUser(token);
      if (revision === this.revision) {
        this.hasOpenedSession = true;
        this.session.set({
          token,
          user,
        });
      }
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

  rotate(token: string) {
    const session = this.session();
    if (session) {
      this.token.save(token);
      this.session.set({
        ...session,
        token,
      });
    }
  }

  async changePassword(currentPassword: string, newPassword: string) {
    const token = this.authorization();
    if (!token) {
      return;
    }
    await firstValueFrom(
      this.http.put<void>('/api/me/password', {
        currentPassword,
        newPassword,
      }),
    );
    if (this.authorization() === token) {
      this.expire(token);
      this.failure.set('account.profile.errors.changed');
    }
  }

  expire(token: string) {
    if (this.authorization() !== token) {
      return;
    }
    this.token.clear();
    this.session.set(null);
    this.failure.set('auth.session.errors.expired');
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
        this.session.set(null);
        this.document.location.replace('/');
        return;
      }
      this.hasOpenedSession = true;
      this.session.set({
        token,
        user,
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
      this.session.set(null);
    } catch (error) {
      if (!this.signingIn) {
        this.fail(error);
      }
    }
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
        typeof user.username !== 'string' ||
        typeof user.userId !== 'number' ||
        (user.bizId !== null && typeof user.bizId !== 'number') ||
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
