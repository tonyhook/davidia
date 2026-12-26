import { HttpErrorResponse } from '@angular/common/http';
import type { Provider } from '@angular/core';

import {
  defineTranslations,
  injectTranslations,
  requestErrors,
  type RequestErrors,
} from '@davidia/plugin-api';

import { providePluginTranslations } from '../i18n/plugin-translations';

const translations = defineTranslations({
  en: {
    'shared.request.errors.timeout': 'Request timed out. Please try again.',
    'shared.request.errors.networkUnavailable': 'Could not reach the server.',
    'shared.request.errors.failed': 'Request failed. Please try again.',
  },
  'zh-CN': {
    'shared.request.errors.timeout': '请求超时，请重试',
    'shared.request.errors.networkUnavailable': '无法连接服务，请稍后重试',
    'shared.request.errors.failed': '请求失败，请重试',
  },
});

export function provideRequestErrors(): Provider[] {
  return [
    providePluginTranslations('core', translations),
    {
      provide: requestErrors,
      useFactory: (): RequestErrors => ({
        text: injectTranslations(translations),
        resolve(error) {
          if (!(error instanceof HttpErrorResponse) || error.status !== 0) {
            return 'shared.request.errors.failed';
          }
          return error.error?.name === 'TimeoutError'
            ? 'shared.request.errors.timeout'
            : 'shared.request.errors.networkUnavailable';
        },
      }),
    },
  ];
}
