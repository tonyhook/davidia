import { Component } from '@angular/core';

import { injectTranslations } from '@davidia/plugin-api';

import { translations } from '../index';

@Component({
  selector: 'biz-example-records',
  template: `<p>{{ text()['records.empty'] }}</p>`,
})
export class Records {
  readonly text = injectTranslations(translations);
}
