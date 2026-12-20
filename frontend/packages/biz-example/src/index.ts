import { defineTranslations, type BusinessPlugin } from '@davidia/plugin-api';

export const translations = defineTranslations({
  en: {
    'records.empty': 'No example records yet.',
    records: 'Example records',
    report: 'Example report',
    title: 'Title',
    artist: 'Artist',
    create: 'Add track',
    remove: 'Delete',
    cancel: 'Cancel',
    retry: 'Retry',
    confirm: 'Delete this track?',
    total: 'Total tracks',
    artists: 'Artists',
  },
  'zh-CN': {
    'records.empty': '暂无示例记录。',
    records: '示例记录',
    report: '示例报表',
    title: '曲名',
    artist: '音乐人',
    create: '新增曲目',
    remove: '删除',
    cancel: '取消',
    retry: '重试',
    confirm: '删除这首曲目？',
    total: '曲目总数',
    artists: '音乐人数',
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
        {
          path: 'report',
          permission: 'report:read',
          loadComponent: () => import('./report').then((m) => m.Report),
        },
      ],
    },
    {
      type: 'menu',
      value: [
        {
          id: 'records',
          path: 'records',
          icon: 'library_music',
          label: (lang) => translations.messages[lang].records,
          permission: 'record:read',
        },
        {
          id: 'report',
          path: 'report',
          icon: 'bar_chart',
          label: (lang) => translations.messages[lang].report,
          permission: 'report:read',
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
