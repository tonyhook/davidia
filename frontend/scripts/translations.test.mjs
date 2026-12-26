import assert from 'node:assert/strict';
import test from 'node:test';
import { Injector, runInInjectionContext, signal } from '@angular/core';

import { providePluginTranslations } from '../packages/admin/src/app/core/i18n/plugin-translations.ts';
import { admitPlugins } from '../packages/admin/src/app/core/plugins/registry.ts';
import {
  activeLanguage,
  defineTranslations,
  injectTranslations,
} from '../packages/plugin-api/src/index.ts';

const translations = defineTranslations({
  en: { 'records.empty': 'No sample records yet.' },
  'zh-CN': { 'records.empty': '暂无示例记录。' },
});

test('plugins can share a key and switch language without overwriting each other', () => {
  const other = defineTranslations({
    en: { 'records.empty': 'Empty' },
    'zh-CN': { 'records.empty': '空' },
  });

  const language = signal('en');
  const injector = Injector.create({
    providers: [
      {
        provide: activeLanguage,
        useValue: language,
      },
      providePluginTranslations('sample', translations),
      providePluginTranslations('other', other),
    ],
  });

  const read = (dictionary) =>
    runInInjectionContext(injector, () => injectTranslations(dictionary));
  const first = read(translations);
  const second = read(other);

  assert.equal(first()['records.empty'], 'No sample records yet.');
  assert.equal(second()['records.empty'], 'Empty');

  language.set('zh-CN');
  assert.equal(first()['records.empty'], '暂无示例记录。');
  assert.equal(second()['records.empty'], '空');

  injector.destroy();
});

test('the host rejects incomplete translations and repeated tokens', () => {
  for (const messages of [{ en: {} }, { en: { title: 'Title' }, 'zh-CN': { other: '标题' } }]) {
    assert.throws(
      () => providePluginTranslations('sample', defineTranslations(messages)),
      /Inconsistent/,
    );
  }

  const resource = { type: 'translations', value: translations };
  const plugin = {
    descriptor: { slug: 'sample', name: 'Sample', version: '1' },
    resources: [resource],
  };
  const selected = { packageName: '@davidia/biz-sample', plugin };

  assert.deepEqual(admitPlugins([selected]), [plugin]);
  assert.throws(
    () =>
      admitPlugins([
        selected,
        {
          packageName: '@davidia/biz-other',
          plugin: { descriptor: { ...plugin.descriptor, slug: 'other' }, resources: [resource] },
        },
      ]),
    /Duplicate translation token/,
  );
});
