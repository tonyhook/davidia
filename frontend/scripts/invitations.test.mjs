import assert from 'node:assert/strict';
import test from 'node:test';

import { invitationUrl } from '../packages/admin/src/app/features/tenants/invitation-model.ts';

test('invitation links keep the token out of HTTP paths and query parameters', () => {
  const url = new URL(invitationUrl('http://school.localhost:4200', 'abc-_89'));

  assert.equal(url.origin, 'http://school.localhost:4200');
  assert.equal(url.pathname, '/join');
  assert.equal(url.search, '');
  assert.equal(url.hash, '#abc-_89');
});
