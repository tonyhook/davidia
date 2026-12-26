import { Component } from '@angular/core';

import { injectTranslations } from '@davidia/plugin-api';

import { translations } from '../index';

@Component({
  selector: 'biz-example-records',
  templateUrl: './records.html',
})
export class Records {
  readonly text = injectTranslations(translations);
}
