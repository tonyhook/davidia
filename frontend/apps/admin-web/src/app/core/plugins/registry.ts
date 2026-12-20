import type { BusinessPlugin, Translations } from '@davidia/plugin-api';
import { validatePluginSlug } from '@davidia/plugin-api/api';

export interface SelectedPlugin {
  readonly packageName: string;
  readonly plugin: BusinessPlugin;
}

export function admitPlugins(selected: readonly SelectedPlugin[]): BusinessPlugin[] {
  const slugs = new Set<string>();
  const tokens = new Set<Translations['token']>();
  return selected.map(({ packageName, plugin }) => {
    const { slug, name, version } = plugin.descriptor;
    validatePluginSlug(slug);
    if (!name?.trim() || !version?.trim()) {
      throw new Error(`Missing name or version for plugin: ${slug}`);
    }
    if (slugs.has(slug)) {
      throw new Error(`Duplicate plugin slug: ${slug}`);
    }
    if (packageName !== '@davidia/biz-' + slug) {
      throw new Error(`Plugin slug ${slug} does not match ${packageName}`);
    }
    const pages = plugin.resources.flatMap((resource) =>
      resource.type === 'routes' ? resource.value : [],
    );
    const menuIds = new Set<string>();
    for (const resource of plugin.resources) {
      if (resource.type === 'menu') {
        for (const item of resource.value) {
          if (!item.id.trim() || item.id.includes(':') || menuIds.has(item.id)) {
            throw new Error('Invalid or duplicate menu ID for ' + slug + ': ' + item.id);
          }
          if (
            !/^[a-z0-9-]+(?:\/[a-z0-9-]+)*$/.test(item.path) ||
            !pages.some((page) => page.path === item.path && page.permission === item.permission)
          ) {
            throw new Error('Missing matching route for ' + slug + ': ' + item.id);
          }
          menuIds.add(item.id);
        }
      }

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
