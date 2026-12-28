import assert from 'node:assert/strict';
import test from 'node:test';

import { entryEdit } from '../packages/admin/src/app/features/clients/entries.ts';

test('registration only submits the hostname', () => {
  assert.deepEqual(entryEdit('new', ' api.example.com ', true), { host: 'api.example.com' });
});

test('disabling an entry preserves the loaded version and leaves the original row intact', () => {
  const entry = Object.freeze({ id: 1, host: 'example.com', enabled: true, version: 0 });
  assert.deepEqual(entryEdit(entry, ' other.example.com ', false), {
    host: 'other.example.com',
    enabled: false,
    version: 0,
  });
});
