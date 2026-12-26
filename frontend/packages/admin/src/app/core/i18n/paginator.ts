import { effect, type Provider } from '@angular/core';
import { MAT_PAGINATOR_DEFAULT_OPTIONS, MatPaginatorIntl } from '@angular/material/paginator';

import { injectTranslations } from '@davidia/plugin-api';

import { shellTranslations } from './shell-translations';

function paginatorLabels() {
  const text = injectTranslations(shellTranslations);
  const labels = new MatPaginatorIntl();
  labels.getRangeLabel = (page, size, total) => {
    if (!size || !total) {
      return '0 / ' + total;
    }

    const start = page * size;
    return start + 1 + '–' + Math.min(total, start + size) + ' / ' + total;
  };

  effect(() => {
    const t = text();
    labels.itemsPerPageLabel = t['shell.paginator.perPage'];
    labels.nextPageLabel = t['shell.paginator.next'];
    labels.previousPageLabel = t['shell.paginator.previous'];
    labels.firstPageLabel = t['shell.paginator.first'];
    labels.lastPageLabel = t['shell.paginator.last'];
    labels.changes.next();
  });

  return labels;
}

export function providePagination(): Provider[] {
  return [
    {
      provide: MatPaginatorIntl,
      useFactory: paginatorLabels,
    },
    {
      provide: MAT_PAGINATOR_DEFAULT_OPTIONS,
      useValue: {
        pageSize: 10,
        pageSizeOptions: [10, 25, 50],
      },
    },
  ];
}
