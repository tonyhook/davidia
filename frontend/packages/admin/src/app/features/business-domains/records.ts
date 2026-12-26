export interface InstalledPlugin {
  slug: string;
  name: string;
}

export interface BusinessDomain {
  id: number;
  name: string;
  enabled: boolean;
  version: number;
  host?: string;
  description?: string;
  pluginSlug: string;
}
