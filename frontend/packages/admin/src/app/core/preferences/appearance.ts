import { effect, Injectable } from '@angular/core';

import { preference } from './preference';

@Injectable({ providedIn: 'root' })
export class Appearance {
  readonly preference = preference('davidia.appearance', ['light', 'dark'] as const);

  constructor() {
    effect(() => {
      const mode = this.preference.value();
      document.documentElement.style.colorScheme = mode === 'system' ? '' : mode;
    });
  }
}
