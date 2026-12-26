import type { BusinessPlugin, Translations } from '@davidia/plugin-api';

export interface SelectedPlugin {
  readonly packageName: string;
  readonly plugin: BusinessPlugin;
}

const reserved = new Set(['core', 'platform', 'iam', 'tenant', 'flyway']);

export function admitPlugins(selected: readonly SelectedPlugin[]): BusinessPlugin[] {
  const slugs = new Set<string>();
  const tokens = new Set<Translations['token']>();

  return selected.map(({ packageName, plugin }) => {
    const { slug, name, version } = plugin.descriptor;
    if (
      typeof slug !== 'string' ||
      slug.length > 32 ||
      !/^[a-z][a-z0-9]*(?:-[a-z0-9]+)*$/.test(slug) ||
      reserved.has(slug)
    ) {
      throw new Error(`Invalid or reserved plugin slug: ${slug}`);
    }
    if (!name?.trim() || !version?.trim()) {
      throw new Error(`Missing name or version for plugin: ${slug}`);
    }

    if (slugs.has(slug)) {
      throw new Error(`Duplicate plugin slug: ${slug}`);
    }
    if (packageName !== '@davidia/biz-' + slug) {
      throw new Error(`Plugin slug ${slug} does not match ${packageName}`);
    }

    for (const resource of plugin.resources) {
      if (resource.type !== 'translations') {
        continue;
      }
      const { token } = resource.value;
      if (tokens.has(token)) {
        throw new Error(`Duplicate translation token for plugin: ${slug}`);
      }
      tokens.add(token);
    }

    slugs.add(slug);
    return plugin;
  });
}
