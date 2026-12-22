import type { AppClient } from './records';

export function matchesClient(client: AppClient, query: string, status: string, type: string) {
  return (
    (type === 'all' || type === client.clientType) &&
    (status === 'all' || client.enabled === (status === 'enabled')) &&
    [client.name, client.wechatAppId].some((value) =>
      value.toLowerCase().includes(query.trim().toLowerCase()),
    )
  );
}
