import { defineTranslations } from '@davidia/plugin-api';

export const shellTranslations = defineTranslations({
  en: {
    'shell.navigation': 'Navigation',
    'shell.preferences': 'Preferences',
    'shell.header.productName': 'Admin console',
    'shell.header.language': 'Language',
    'shell.header.systemDefault': 'System',
    'shell.header.appearance': 'Appearance',
    'shell.header.light': 'Light',
    'shell.header.dark': 'Dark',
  },
  'zh-CN': {
    'shell.navigation': '导航菜单',
    'shell.preferences': '偏好设置',
    'shell.header.productName': '管理后台',
    'shell.header.language': '语言',
    'shell.header.systemDefault': '跟随系统',
    'shell.header.appearance': '外观',
    'shell.header.light': '浅色',
    'shell.header.dark': '深色',
  },
});
