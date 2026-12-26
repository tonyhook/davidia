import { hasModifierKey } from '@angular/cdk/keycodes';
import { inject, provideAppInitializer } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  MAT_DIALOG_DEFAULT_OPTIONS,
  MatDialog,
  MatDialogConfig,
  type MatDialogRef,
} from '@angular/material/dialog';

import { takeUntil } from 'rxjs';

export interface DialogDismissal {
  canDismiss(): boolean;
}

export function provideDialogs() {
  const defaults = new MatDialogConfig();
  defaults.disableClose = true;
  defaults.closePredicate = (result, _config, component) =>
    result !== undefined || !hasDismissalGuard(component) || component.canDismiss();

  return [
    {
      provide: MAT_DIALOG_DEFAULT_OPTIONS,
      useValue: defaults,
    },
    provideAppInitializer(() => {
      inject(MatDialog).afterOpened.pipe(takeUntilDestroyed()).subscribe(restoreEscape);
    }),
  ];
}

function hasDismissalGuard(component: unknown): component is DialogDismissal {
  return (
    typeof component === 'object' &&
    component !== null &&
    'canDismiss' in component &&
    typeof component.canDismiss === 'function'
  );
}

// Material groups Escape and backdrop clicks under disableClose. Restore only Escape.
function restoreEscape(dialog: MatDialogRef<unknown>) {
  dialog
    .keydownEvents()
    .pipe(takeUntil(dialog.beforeClosed()))
    .subscribe((event) => {
      if (
        event.key !== 'Escape' ||
        event.defaultPrevented ||
        event.isComposing ||
        hasModifierKey(event)
      ) {
        return;
      }

      event.preventDefault();
      dialog.close();
    });
}
