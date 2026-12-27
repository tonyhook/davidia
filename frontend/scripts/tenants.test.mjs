import assert from 'node:assert/strict';
import test from 'node:test';

import '@angular/compiler';

import {
  entryEdit,
  firstAdministrator,
} from '../packages/admin/src/app/features/tenants/records.ts';

test('a namespace edit identifies the previous host without resubmitting ownership', () => {
  const entry = { namespaceId: 9, host: 'school.example.com', primaryEntry: false };
  assert.deepEqual(entryEdit('new', ' school.example.com '), { host: entry.host });
  assert.deepEqual(entryEdit(entry, ' new.example.com '), {
    host: 'new.example.com',
    previousHost: entry.host,
  });
});

test('selecting a domain account excludes previously entered credentials', () => {
  const form = { name: 'School', username: 'teacher', password: 'test-only' };

  assert.deepEqual(firstAdministrator(0, form), { username: 'teacher', password: 'test-only' });
  assert.deepEqual(firstAdministrator(8, form), { administratorId: 8 });
});
