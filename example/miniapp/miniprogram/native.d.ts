import type { createClient } from './sdk';

declare global {
  const wx: Parameters<typeof createClient>[0] & {
    login(options: { success(value: { code: string }): void; fail(): void }): void;
  };

  function App(options: Record<string, never>): void;

  function Page<Data, Methods>(
    options: { data: Data } & Methods &
      ThisType<
        Methods & {
          data: Data;
          setData(patch: Partial<Data>): void;
        }
      >,
  ): void;
}
