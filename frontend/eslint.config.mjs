import tseslint from 'typescript-eslint';

export default [
  { ignores: ['**/.generated/**', '**/dist/**', '**/.angular/**', '**/coverage/**'] },
  {
    files: ['**/*.{ts,js,mjs,cjs}'],
    rules: { curly: ['error', 'all'] },
  },
  {
    files: ['**/*.ts'],
    languageOptions: {
      parser: tseslint.parser,
      parserOptions: { experimentalDecorators: true },
    },
    plugins: { '@typescript-eslint': tseslint.plugin },
    rules: {
      'object-curly-newline': [
        'error',
        { ObjectExpression: { minProperties: 2, consistent: true } },
      ],
      'object-property-newline': 'error',
      '@typescript-eslint/consistent-type-imports': 'error',
      '@typescript-eslint/no-import-type-side-effects': 'error',
    },
  },
  {
    files: ['apps/admin-web/src/app/**/*.ts'],
    rules: {
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            {
              regex: '^(?:[.][.]/)+(?:core|shared|features)/|^[.]/(?:core|shared|features)/',
              message: 'Use @core, @shared or @features for imports across application areas.',
            },
          ],
        },
      ],
    },
  },
];
