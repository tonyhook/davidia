import { HttpErrorResponse, httpResource, HttpStatusCode } from '@angular/common/http';
import { Component, inject } from '@angular/core';

import { injectTranslations, requestErrors } from '@davidia/plugin-api';

import { translations } from '../index';

@Component({
  selector: 'biz-example-tickets',
  templateUrl: './tickets.html',
})
export class Tickets {
  private readonly errors = inject(requestErrors);
  readonly text = injectTranslations(translations);
  readonly tickets = httpResource<string[]>(() => '/api/biz/example/tickets');

  message(error: unknown) {
    if (error instanceof HttpErrorResponse && error.status === HttpStatusCode.Forbidden) {
      return this.text()['tickets.denied'];
    }

    return this.errors.text()[this.errors.resolve(error)];
  }
}
