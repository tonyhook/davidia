import { signal } from '@angular/core';

export function preference<T extends string>(key: string, choices: readonly T[]) {
  const saved = localStorage.getItem(key);
  const value = signal<T | 'system'>(choices.find((choice) => choice === saved) ?? 'system');

  function select(choice: T | 'system') {
    if (choice === 'system') {
      localStorage.removeItem(key);
    } else {
      localStorage.setItem(key, choice);
    }
    value.set(choice);
  }

  return {
    value: value.asReadonly(),
    select,
  };
}
