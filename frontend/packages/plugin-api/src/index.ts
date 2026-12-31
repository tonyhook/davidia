import { inject, InjectionToken, type Signal, type Type } from '@angular/core';
import type { Route } from '@angular/router';

export const languages = ['en', 'zh-CN'] as const;
export type Language = (typeof languages)[number];

export const activeTenantId = new InjectionToken<Signal<number | undefined>>('Active tenant ID');

export type AudienceRole = 'GLOBAL_ADMIN' | 'BIZ_ADMIN' | 'TENANT_ADMIN' | 'TENANT_MEMBER';
export type Audience = AudienceRole | readonly [AudienceRole, ...AudienceRole[]];

export interface PluginRoute extends Route {
  /** Use null only when the plugin page requires no additional permission. */
  permission: string | null;
  /** Any listed audience may enter, subject to the permission check. */
  audience?: Audience;
  menu?: {
    id: string;
    icon: string;
    label: (language: Language) => string;
  };
}

export interface PluginResourceMap {
  routes: PluginRoute[];
  translations: Translations;
}

export type PluginResource<K extends keyof PluginResourceMap = keyof PluginResourceMap> = {
  [T in K]: {
    readonly type: T;
    readonly value: PluginResourceMap[T];
  };
}[K];

export interface PluginDescriptor {
  readonly slug: string;
  readonly name: string;
  readonly version: string;
}

/** Passed as dialog data. Only the plugin loads and edits the entity. */
export interface ConsumerFormContext {
  readonly title: string;
  readonly tenantId: number;
  readonly key?: string;
}

export type ConsumerForm = () => Promise<Type<unknown>>;

export interface ConsumerForms {
  readonly create?: ConsumerForm;
  readonly edit?: ConsumerForm;
  readonly remove?: ConsumerForm;
}

export interface BusinessPlugin {
  readonly consumerUsers?: ConsumerForms;
  readonly descriptor: PluginDescriptor;
  readonly resources: readonly PluginResource[];
}

export const activeLanguage = new InjectionToken<Signal<Language>>('Active language');

export type ErrorKey<T> = Extract<keyof T, `${string}.errors.${string}`>;

type Dictionary = Readonly<Record<string, string>>;

export interface Translations<T extends Dictionary = Dictionary> {
  readonly token: InjectionToken<Signal<T>>;
  readonly messages: Readonly<Record<Language, T>>;
}

export function defineTranslations<T extends Dictionary>(
  messages: {
    en: T;
  } & Record<Language, NoInfer<T>>,
): Translations<T> {
  return {
    token: new InjectionToken<Signal<T>>('Plugin translations'),
    messages,
  };
}

export function injectTranslations<T extends Dictionary>(translations: Translations<T>) {
  return inject(translations.token);
}

export type RequestErrorKey =
  | 'shared.request.errors.timeout'
  | 'shared.request.errors.networkUnavailable'
  | 'shared.request.errors.failed';

export interface RequestErrors {
  readonly text: Signal<Readonly<Record<RequestErrorKey, string>>>;
  resolve(error: unknown): RequestErrorKey;
}

export const requestErrors = new InjectionToken<RequestErrors>('Request errors');
