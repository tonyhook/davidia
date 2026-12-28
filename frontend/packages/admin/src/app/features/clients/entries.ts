export const entriesPath = '/api/client-entries';

export interface ClientEntry {
  id: number;
  host: string;
  enabled: boolean;
  version: number;
}

export function entryEdit(item: ClientEntry | 'new', host: string, enabled: boolean) {
  const value = host.trim();
  return item === 'new'
    ? { host: value }
    : {
        host: value,
        enabled,
        version: item.version,
      };
}
