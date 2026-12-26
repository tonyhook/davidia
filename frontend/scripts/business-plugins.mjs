export function availablePlugins(dependencies) {
  return Object.keys(dependencies)
    .filter((name) => name.startsWith('@davidia/biz-'))
    .map((name) => name.slice('@davidia/'.length));
}

export function deploymentPlugins(tree, available) {
  const plugins = new Set();

  function visit({ groupId, artifactId, children = [] }) {
    if (groupId === tree.groupId && artifactId.startsWith('biz-')) {
      if (!/^biz-[a-z][a-z0-9]*(?:-[a-z0-9]+)*$/.test(artifactId)) {
        throw new Error(`Invalid business module name: ${artifactId}`);
      }
      if (!available.includes(artifactId)) {
        throw new Error(
          `Missing admin-web dependency for ${groupId}:${artifactId}: @davidia/${artifactId}`,
        );
      }

      plugins.add(artifactId);
    }

    children.forEach(visit);
  }

  visit(tree);
  return [...plugins];
}

export function verifyDeployment(tree, dependencies) {
  const declared = availablePlugins(dependencies);
  const resolved = deploymentPlugins(tree, declared);

  for (const name of declared) {
    if (!resolved.includes(name)) {
      throw new Error('Missing server dependency for @davidia/' + name);
    }
  }
}
