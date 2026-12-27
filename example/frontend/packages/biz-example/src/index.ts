import { defineTranslations, type BusinessPlugin } from '@davidia/plugin-api';

export const translations = defineTranslations({
  en: {
    'tickets.title': 'Support tickets',
    'tickets.empty': 'No support tickets yet.',
    'tickets.denied': 'You no longer have access to support tickets.',
    'records.title': 'Example records',
    'records.denied': 'You no longer have access to these records.',
    'records.empty': 'No example records yet.',
  },
  'zh-CN': {
    'tickets.title': '客服工单',
    'tickets.empty': '暂无客服工单。',
    'tickets.denied': '你已无权查看客服工单。',
    'records.title': '示例记录',
    'records.denied': '你已无权查看这些记录。',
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
          menu: {
            id: 'records',
            icon: 'description',
            label: (language) => translations.messages[language]['records.title'],
          },
          loadComponent: () => import('./records/records').then((m) => m.Records),
        },
        {
          path: 'tickets',
          permission: 'ticket:read',
          menu: {
            id: 'tickets',
            icon: 'support_agent',
            label: (language) => translations.messages[language]['tickets.title'],
          },
          loadComponent: () => import('./tickets/tickets').then((m) => m.Tickets),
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
