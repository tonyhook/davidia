import assert from 'node:assert/strict';
import test from 'node:test';

import { choices } from '../apps/admin-web/src/app/features/grants/records.ts';

test('unavailable permissions and suspended members appear only on existing grants', () => {
  const catalog = {
    permissions: [{ key: 'record:read', available: false }],
    targets: [{ id: 2, enabled: false }],
  };
  assert.deepEqual(choices({ catalog }), { permissions: [], targets: [] });
  assert.deepEqual(
    choices({ catalog, item: { permissions: ['record:read'], targets: [2] } }),
    catalog,
  );
});
