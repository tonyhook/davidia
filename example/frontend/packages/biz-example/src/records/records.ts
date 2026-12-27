import { HttpErrorResponse, httpResource, HttpStatusCode } from '@angular/common/http';
import { Component, inject } from '@angular/core';

import { activeTenantId, injectTranslations, requestErrors } from '@davidia/plugin-api';

import { translations } from '../index';

@Component({
  selector: 'biz-example-records',
  templateUrl: './records.html',
})
export class Records {
  private readonly tenantId = inject(activeTenantId);
  private readonly errors = inject(requestErrors);
  readonly text = injectTranslations(translations);
  readonly records = httpResource<string[]>(() => {
    const id = this.tenantId();
    return id === undefined ? undefined : '/api/biz/example/tenants/' + id + '/records';
  });

  message(error: unknown) {
    if (error instanceof HttpErrorResponse && error.status === HttpStatusCode.Forbidden) {
      return this.text()['records.denied'];
    }

    return this.errors.text()[this.errors.resolve(error)];
  }
}
