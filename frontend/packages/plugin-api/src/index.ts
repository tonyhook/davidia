import { inject, InjectionToken, type Signal } from '@angular/core';
import type { Route } from '@angular/router';

import type { PluginApi } from './api';

export const languages = ['en', 'zh-CN'] as const;
export type Language = (typeof languages)[number];

export interface TenantWorkspace {
  readonly tenantId: number;
  readonly permissions: readonly string[];
}

export const pluginApi = new InjectionToken<PluginApi>('Plugin API');

export const activeWorkspace = new InjectionToken<TenantWorkspace>('Active tenant workspace');

export interface PluginMenu {
  readonly id: string;
  readonly icon: string;
  readonly label: (language: Language) => string;
  readonly path: string;
  readonly queryParams?: Readonly<Record<string, string>>;
  readonly permission: string;
}

export interface PluginResourceMap {
  routes: (Route & { permission: string })[];
  menu: readonly PluginMenu[];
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

export interface BusinessPlugin {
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
