import { dirname, isAbsolute, relative, resolve, sep } from 'node:path';

export const pluginImports = {
  meta: {
    type: 'problem',
    messages: {
      privateImport: 'Use @davidia/plugin-api or a module inside this business package.',
    },
  },
  create(context) {
    const parts = context.filename.split(sep);
    const index = parts.findLastIndex(
      (part, i) => part === 'packages' && parts[i + 1]?.startsWith('biz-'),
    );
    const root = parts.slice(0, index + 2).join(sep);

    function check(node) {
      const source = node.source;
      const id = source?.value;
      if (typeof id !== 'string') {
        return;
      }

      if (id.startsWith('.') || isAbsolute(id)) {
        const path = relative(root, resolve(dirname(context.filename), id));
        if (path !== '..' && !path.startsWith('..' + sep) && !isAbsolute(path)) {
          return;
        }
      } else if (!id.startsWith('@davidia/') || id === '@davidia/plugin-api') {
        return;
      }

      context.report({
        node: source,
        messageId: 'privateImport',
      });
    }

    return {
      ImportDeclaration: check,
      ExportNamedDeclaration: check,
      ExportAllDeclaration: check,
      ImportExpression: check,
      TSImportType: check,
    };
  },
};
