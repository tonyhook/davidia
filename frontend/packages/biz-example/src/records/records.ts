import { HttpClient, httpResource } from '@angular/common/http';
import { Component, inject, signal, viewChild, type TemplateRef } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog, MatDialogModule, type MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatTableModule } from '@angular/material/table';

import { firstValueFrom } from 'rxjs';

import { activeWorkspace, injectTranslations, pluginApi, requestErrors } from '@davidia/plugin-api';

import { translations } from '../index';

interface Track {
  id: number;
  title: string;
  artist: string;
}

@Component({
  selector: 'biz-example-records',
  imports: [
    MatButtonModule,
    MatCardModule,
    MatIconModule,
    MatTableModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
  ],
  templateUrl: './records.html',
  styles: `
    header {
      display: flex;
      align-items: center;
      justify-content: space-between;
      margin-bottom: 1.5rem;
    }
    h1 {
      margin: 0;
    }
    mat-card {
      overflow: hidden;
    }
    .mat-column-actions {
      width: 3rem;
    }
  `,
})
export class Records {
  private readonly workspace = inject(activeWorkspace);
  private readonly api = inject(pluginApi);
  private readonly http = inject(HttpClient);
  private readonly dialog = inject(MatDialog);
  private editorRef?: MatDialogRef<unknown>;
  private readonly editor = viewChild.required<TemplateRef<unknown>>('editor');
  private readonly url = this.api.tenant('/records');
  readonly canCreate = this.workspace.permissions.includes('example:record:create');
  readonly canDelete = this.workspace.permissions.includes('example:record:delete');
  readonly columns = this.canDelete ? ['title', 'artist', 'actions'] : ['title', 'artist'];
  readonly text = injectTranslations(translations);
  readonly errors = inject(requestErrors);
  readonly rows = httpResource<Track[]>(() => this.url);
  readonly saving = signal(false);
  readonly failure = signal<string | null>(null);

  open(track?: Track) {
    this.failure.set(null);
    this.editorRef = this.dialog.open(this.editor(), {
      data: track,
      width: '28rem',
    });
  }

  async save(event: SubmitEvent, track: Track | undefined, title: string, artist: string) {
    event.preventDefault();
    if (this.saving() || (!track && (!title.trim() || !artist.trim()))) {
      return;
    }
    this.saving.set(true);
    try {
      const request = track
        ? this.http.delete<void>(this.api.tenant('/records/' + track.id))
        : this.http.post<Track>(this.url, {
            title,
            artist,
          });
      await firstValueFrom<void | Track>(request);
      this.rows.reload();
      this.editorRef?.close();
    } catch (error) {
      this.failure.set(this.errors.text()[this.errors.resolve(error)]);
    } finally {
      this.saving.set(false);
    }
  }
}
