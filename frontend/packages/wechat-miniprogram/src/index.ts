interface Reply {
  statusCode: number;
  data: unknown;
  header: Record<string, string>;
}

interface Wechat {
  login(options: { success(result: { code: string }): void; fail(error: unknown): void }): void;
  request(options: {
    url: string;
    method: 'GET' | 'POST';
    data?: Record<string, unknown>;
    header: Record<string, string>;
    success(result: Reply): void;
    fail(error: unknown): void;
  }): void;
}

export class RequestError extends Error {
  readonly status: number;

  constructor(status: number) {
    super(`HTTP ${status}`);
    this.status = status;
  }
}

export function createClient(wx: Wechat, origin: string, slug: string) {
  if (!/^https:\/\/[a-z\d.-]+(:\d+)?$/i.test(origin) || !/^[a-z][a-z0-9-]*$/.test(slug)) {
    throw new Error('Invalid plugin endpoint');
  }

  const base = `${origin}/api/apps/plugins/${slug}`;
  let authorization: string | undefined;

  async function send(
    path: string,
    method: 'GET' | 'POST',
    data?: Record<string, unknown>,
    anonymous = false,
  ) {
    if (!/^\/[a-zA-Z0-9_/-]+$/.test(path)) {
      throw new Error('Invalid plugin path');
    }

    const credential = anonymous ? undefined : authorization;
    const result = await new Promise<Reply>((resolve, reject) => {
      wx.request({
        url: base + path,
        method,
        data,
        header: credential ? { Authorization: credential } : {},
        success: resolve,
        fail: reject,
      });
    });

    if (result.statusCode === 401 && credential === authorization) {
      authorization = undefined;
    }
    if (result.statusCode < 200 || result.statusCode >= 300) {
      throw new RequestError(result.statusCode);
    }

    return result;
  }

  return {
    async login() {
      const code = await new Promise<string>((resolve, reject) => {
        wx.login({
          success: (result) => resolve(result.code),
          fail: reject,
        });
      });

      const result = await send('/login', 'POST', { code }, true);
      const entry = Object.entries(result.header).find(
        ([name]) => name.toLowerCase() === 'authorization',
      );
      if (!entry || !/^Bearer [\w-]+$/i.test(entry[1])) {
        throw new Error('Missing session credential');
      }

      authorization = entry[1];
    },

    async request<T>(
      path: string,
      method: 'GET' | 'POST' = 'GET',
      data?: Record<string, unknown>,
    ): Promise<T> {
      return (await send(path, method, data)).data as T;
    },

    async logout() {
      const credential = authorization;
      if (credential) {
        await send('/logout', 'POST');
        if (credential === authorization) {
          authorization = undefined;
        }
      }
    },
  };
}
