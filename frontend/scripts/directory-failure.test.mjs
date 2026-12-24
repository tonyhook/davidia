import assert from 'node:assert/strict';
import test from 'node:test';

import '@angular/compiler';

import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';

import { directoryFailure } from '../apps/admin-web/src/app/core/http/directory-failure.ts';

test('administrator recovery distinguishes a duplicate username from a filled vacancy', () => {
  const status = HttpStatusCode.Conflict;
  const duplicate = new HttpErrorResponse({
    status,
    error: { code: 'duplicateUsername' },
  });
  const conflict = new HttpErrorResponse({ status });
  assert.equal(directoryFailure(duplicate, 'occupied'), 'duplicate');
  assert.equal(directoryFailure(conflict, 'occupied'), 'occupied');
  assert.equal(directoryFailure(conflict, 'conflict'), 'conflict');
  assert.equal(directoryFailure(conflict, 'duplicateRole'), 'duplicateRole');
});

test('directory failures distinguish invalid input, access, missing records and network errors', () => {
  for (const [status, expected] of [
    [HttpStatusCode.BadRequest, 'invalid'],
    [HttpStatusCode.Forbidden, 'denied'],
    [HttpStatusCode.Unauthorized, 'denied'],
    [HttpStatusCode.NotFound, 'missing'],
    [0, 'failed'],
  ]) {
    assert.equal(directoryFailure(new HttpErrorResponse({ status })), expected);
  }
});
