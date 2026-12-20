export interface PluginApiOptions {
  readonly slug: string;
  readonly baseUrl?: string;
  readonly tenantId?: number;
}

export interface PluginApi {
  tenant(path: string): string;
}

const reserved = new Set(['core', 'platform', 'iam', 'tenant', 'flyway']);

export function validatePluginSlug(slug: string): void {
  if (
    typeof slug !== 'string' ||
    slug.length > 32 ||
    !/^[a-z][a-z0-9]*(?:-[a-z0-9]+)*$/.test(slug) ||
    reserved.has(slug)
  ) {
    throw new Error(`Invalid or reserved plugin slug: ${slug}`);
  }
}

export function createPluginApi({ slug, baseUrl = '', tenantId }: PluginApiOptions): PluginApi {
  validatePluginSlug(slug);
  if (baseUrl && !/^https?:\/\/[^/?#\\\s]+(?:\/[^?#\\\s]*)?$/i.test(baseUrl)) {
    throw new Error('Expected an absolute HTTP(S) base URL');
  }
  if (tenantId !== undefined && (!Number.isSafeInteger(tenantId) || tenantId <= 0)) {
    throw new Error('Invalid tenant ID');
  }

  const prefix = baseUrl.replace(/\/+$/, '') + '/api/plugins/' + slug;
  return {
    tenant(path) {
      if (tenantId === undefined) {
        throw new Error('No active tenant');
      }
      return prefix + '/tenants/' + tenantId + localPath(path);
    },
  };
}

function localPath(path: string): string {
  if (!path.startsWith('/') || path.includes('//') || /[?#\\\s]/.test(path)) {
    throw new Error('Expected a plugin-local path');
  }
  for (const segment of path.split('/')) {
    const decoded = decodeURIComponent(segment);
    if (decoded === '.' || decoded === '..' || /[/\\]/.test(decoded)) {
      throw new Error('Invalid plugin path segment');
    }
  }
  return path;
}
