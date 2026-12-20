import { defineTranslations } from '@davidia/plugin-api';

export const shellTranslations = defineTranslations({
  en: {
    'shell.workspace': 'Tenant workspace',
    'shell.workspace.empty': 'No business pages are available for this tenant.',
    'shell.tenant': 'Switch tenant',
    'shell.workspace.errors.load': 'Could not open the workspace.',
    'shell.retry': 'Retry',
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
    'shell.workspace': '租户工作区',
    'shell.workspace.empty': '当前租户暂无可用的业务页面。',
    'shell.tenant': '切换租户',
    'shell.workspace.errors.load': '无法打开租户工作区。',
    'shell.retry': '重试',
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
