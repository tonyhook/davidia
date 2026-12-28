export const deploymentsPath = '/api/client-deployments';

export type ClientPlatform = 'WECHAT_MINI_PROGRAM' | 'IOS' | 'ANDROID' | 'WEB';

export interface Client {
  slug: string;
  en: string;
  zh: string;
  platforms: ClientPlatform[];
}

export interface Deployment {
  id: number;
  deploymentKey: string;
  clientSlug: string;
  platform: ClientPlatform;
  name: string;
  enabled: boolean;
  available: boolean;
  tenantIds: number[];
  appId: string | null;
  version: number;
}

export function deploymentRegistration(
  clientSlug: string,
  platform: ClientPlatform,
  tenantIds: number[],
  form: { name: string; appId?: string; appSecret?: string },
) {
  return {
    clientSlug,
    platform,
    name: form.name.trim(),
    tenantIds,
    ...(platform === 'WECHAT_MINI_PROGRAM'
      ? {
          appId: form.appId?.trim(),
          appSecret: form.appSecret,
        }
      : {}),
  };
}

export function deploymentEdit(
  item: Deployment,
  name: string,
  enabled: boolean,
  tenantIds: number[],
) {
  return {
    name: name.trim(),
    enabled,
    tenantIds,
    version: item.version,
  };
}

export function secretReplacement(item: Deployment, appSecret: string) {
  return {
    appSecret,
    version: item.version,
  };
}
