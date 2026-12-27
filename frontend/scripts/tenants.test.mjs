import assert from 'node:assert/strict';
import test from 'node:test';

import '@angular/compiler';

import {
  packageEdit,
  permissionLabels,
} from '../packages/admin/src/app/features/tenants/access-model.ts';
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

test('package edits retain the version even when removing the last grant', () => {
  const created = packageEdit(' Basic ', ['example:record:read'], [7], 'new');
  assert.deepEqual(created, {
    name: 'Basic',
    permissions: ['example:record:read'],
    tenantIds: [7],
  });

  const item = { ...created, id: 1, version: 0 };
  assert.deepEqual(packageEdit('Basic', [], [], item), {
    name: 'Basic',
    permissions: [],
    tenantIds: [],
    version: 0,
  });
});

test('changing language preserves the fully qualified permission key', () => {
  const key = 'example:record:read';
  const catalog = { [key]: { en: 'Read records', zh: '查看记录' } };
  assert.deepEqual(permissionLabels(catalog, 'zh-CN'), [{ key, name: '查看记录' }]);
  assert.deepEqual(permissionLabels(catalog, 'en'), [{ key, name: 'Read records' }]);
});
