import { Component } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { MatTooltipModule } from '@angular/material/tooltip';

import { injectPreferenceControls } from './preference-controls';

@Component({
  selector: 'app-preference-actions',
  imports: [MatButtonModule, MatIconModule, MatMenuModule, MatTooltipModule],
  templateUrl: './preference-actions.html',
  styleUrl: './preference-actions.scss',
})
export class PreferenceActions {
  readonly controls = injectPreferenceControls();
}
