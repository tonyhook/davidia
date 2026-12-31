import { Component, computed, inject, input, model } from '@angular/core';
import { MatCheckboxModule } from '@angular/material/checkbox';

import { activeLanguage, injectTranslations } from '@davidia/plugin-api';

import { permissionLabels } from './access-model';
import type { ConsumerState } from './consumer-model';
import { tenantTranslations } from './translations';

@Component({
  selector: 'app-consumer-assignments',
  imports: [MatCheckboxModule],
  templateUrl: './consumer-assignments.html',
  styleUrl: './consumer-assignments.scss',
})
export class ConsumerAssignments {
  private readonly language = inject(activeLanguage);
  readonly text = injectTranslations(tenantTranslations);
  readonly state = input.required<ConsumerState>();
  readonly disabled = input.required<boolean>();
  readonly original = input.required<string[]>();
  readonly permissions = model.required<string[]>();
  readonly roles = model<number[]>();

  readonly roleOptions = computed(() => Object.values(this.state().roles));
  readonly choices = computed(() => {
    const catalog = this.state().permissions;
    const choices = permissionLabels(catalog, this.language());
    for (const key of this.original()) {
      if (!Object.hasOwn(catalog, key)) {
        choices.push({
          key,
          name: key + this.text().outsidePackage,
        });
      }
    }
    return choices;
  });

  toggle<T>(items: T[], value: T, checked: boolean) {
    return checked ? [...items, value] : items.filter((item) => item !== value);
  }
}
