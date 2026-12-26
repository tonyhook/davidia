import { computed, inject, type Provider } from '@angular/core';

import { activeLanguage, languages, type Translations } from '@davidia/plugin-api';

export function providePluginTranslations(
  slug: string,
  { token, messages }: Translations,
): Provider {
  const keys = Object.keys(messages.en ?? {});
  for (const language of languages) {
    const dictionary = messages[language];
    if (
      !dictionary ||
      typeof dictionary !== 'object' ||
      Object.keys(dictionary).length !== keys.length ||
      keys.some((key) => !Object.hasOwn(dictionary, key) || typeof dictionary[key] !== 'string')
    ) {
      throw new Error(`Inconsistent translation keys for plugin: ${slug}`);
    }
  }
  return {
    provide: token,
    useFactory: () => {
      const language = inject(activeLanguage);
      return computed(() => messages[language()]);
    },
  };
}
