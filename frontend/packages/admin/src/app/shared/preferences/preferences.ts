import { Component } from '@angular/core';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatIconModule } from '@angular/material/icon';

import { injectPreferenceControls } from './preference-controls';

@Component({
  selector: 'app-preferences',
  imports: [MatButtonToggleModule, MatIconModule],
  templateUrl: './preferences.html',
  styleUrl: './preferences.scss',
})
export class Preferences {
  readonly controls = injectPreferenceControls();
}
