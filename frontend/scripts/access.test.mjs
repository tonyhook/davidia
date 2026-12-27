import assert from 'node:assert/strict';
import test from 'node:test';

import {
  accessEdit,
  accessPath,
  choices,
  grantSelections,
} from '../packages/admin/src/app/features/tenants/access-model.ts';

test('workspace routes keep business and tenant operations separate', () => {
  assert.equal(accessPath('roles'), '/api/access/roles');
  assert.equal(accessPath('groups', 9), '/api/workspaces/9/access/groups');
});

test('role selections use qualified keys and retain version zero on removal', () => {
  const key = 'example:record:read';
  const directory = { roles: [], permissions: { [key]: { en: 'Read', zh: '查看' } } };
  const [permission] = choices(directory, 'zh-CN');

  assert.equal(permission.name, '查看');
  assert.deepEqual(accessEdit('roles', ' Reader ', new Set([permission.id]), 'new'), {
    name: 'Reader',
    permissions: [key],
  });
  const item = { id: 1, version: 0, name: 'Reader', items: [key] };
  assert.deepEqual(accessEdit('roles', 'Reader', new Set(), item), {
    name: 'Reader',
    permissions: [],
    version: 0,
  });
});

test('group choices preserve numeric identity across duplicate and missing usernames', () => {
  const people = [
    { id: 1, username: 'sam', host: 'north.example', enabled: true },
    { id: 2, username: 'sam', host: 'south.example', enabled: true },
    { id: 3, username: null, host: null, enabled: false },
  ];
  const options = choices({ groups: [], people }, 'en');

  assert.notEqual(options[0].hint, options[1].hint);
  assert.equal(options[2].name, '#3');
  assert.equal(options[2].disabled, true);
  assert.deepEqual(accessEdit('groups', 'Staff', new Set([options[1].id]), 'new'), {
    name: 'Staff',
    people: [2],
  });
});

test('group grants do not select people with matching IDs or reactivate suspended accounts', () => {
  const grants = {
    directIds: [2],
    groupIds: [1],
    people: [
      { id: 1, enabled: true },
      { id: 2, enabled: false },
      { id: 3, enabled: false },
    ],
  };
  const { direct, groups, people } = grantSelections(grants);

  assert.deepEqual(
    people.map((person) => person.id),
    [1, 2],
  );
  assert.deepEqual([...direct], [2]);
  direct.delete(2);
  assert.deepEqual([...groups], [1]);
  assert.deepEqual(grants.directIds, [2]);
});
