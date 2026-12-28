interface Runtime {
  request(options: {
    url: string;
    method: 'GET' | 'POST';
    header: Record<string, string>;
    data?: Record<string, unknown>;
    success(response: { statusCode: number; data: unknown }): void;
    fail(): void;
  }): unknown;
}

interface Deployment {
  endpoint: string;
  deploymentKey: string;
}

export class RequestError extends Error {
  readonly status: number;

  constructor(status: number) {
    super(status ? 'HTTP ' + status : 'Network request failed');
    this.status = status;
  }
}

export function createClient(wx: Runtime, plugin: string, deployment: Deployment) {
  const { endpoint, deploymentKey } = deployment;
  if (
    !/^https?:\/\/[a-z0-9.-]+(:\d+)?$/i.test(endpoint) ||
    !/^[a-z][a-z0-9]*(-[a-z0-9]+)*$/.test(plugin) ||
    !deploymentKey.trim()
  ) {
    throw new Error('Invalid client configuration');
  }

  const base = endpoint + '/api/client/' + plugin;

  function request<T>(
    method: 'GET' | 'POST',
    path: string,
    data?: Record<string, unknown>,
    authorization?: string,
  ): Promise<T> {
    if (
      !path.startsWith('/') ||
      path.startsWith('//') ||
      path
        .split('?')[0]
        .split('/')
        .some((segment) => segment === '..' || segment === '.' || /[%\\#]/.test(segment))
    ) {
      throw new Error('Expected a relative API path');
    }

    const header: Record<string, string> = { 'X-Deployment-Key': deploymentKey };
    if (authorization) {
      header.Authorization = authorization;
    }

    return new Promise((resolve, reject) => {
      wx.request({
        url: base + path,
        method,
        header,
        data,
        success({ statusCode, data }) {
          if (statusCode >= 200 && statusCode < 300) {
            resolve(data as T);
          } else {
            reject(new RequestError(statusCode));
          }
        },
        fail: () => reject(new RequestError(0)),
      });
    });
  }

  return {
    get<T>(path: string, authorization?: string) {
      return request<T>('GET', path, undefined, authorization);
    },
    post<T>(path: string, data: Record<string, unknown>, authorization?: string) {
      return request<T>('POST', path, data, authorization);
    },
  };
}
