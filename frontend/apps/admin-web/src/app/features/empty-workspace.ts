import { Component } from '@angular/core';

import { injectTranslations } from '@davidia/plugin-api';

import { shellTranslations } from '@core/i18n/shell-translations';

@Component({
  selector: 'app-empty-workspace',
  template: `
    <h1>{{ text()['shell.workspace'] }}</h1>
    <p>{{ text()['shell.workspace.empty'] }}</p>
  `,
})
export class EmptyWorkspace {
  readonly text = injectTranslations(shellTranslations);
}
