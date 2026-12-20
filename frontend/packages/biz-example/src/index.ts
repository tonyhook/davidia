import { defineTranslations, type BusinessPlugin } from '@davidia/plugin-api';

export const translations = defineTranslations({
  en: {
    'records.empty': 'No example records yet.',
  },
  'zh-CN': {
    'records.empty': '暂无示例记录。',
  },
});

const example: BusinessPlugin = {
  descriptor: {
    slug: 'example',
    name: 'Example',
    version: '0.0.1-SNAPSHOT',
  },
  resources: [
    {
      type: 'routes',
      value: [
        {
          path: 'records',
          permission: 'record:read',
          loadComponent: () => import('./records/records').then((m) => m.Records),
        },
      ],
    },
    {
      type: 'translations',
      value: translations,
    },
  ],
};

export default example;
