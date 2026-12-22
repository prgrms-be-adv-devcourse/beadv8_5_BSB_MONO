import { fileURLToPath } from 'node:url';
import { resolve } from 'node:path';
import { analyze } from './analyze.mjs';

const root = resolve(fileURLToPath(new URL('../..', import.meta.url)));
const virtualId = 'virtual:architecture';
const resolvedId = '\0' + virtualId;

export default {
  server: { watch: { ignored: ['**/node_modules/**', '**/build/**', '**/.gradle/**', '**/.git/**'] } },
  plugins: [{
    name: 'repository-architecture',
    resolveId(id) {
      if (id === virtualId) return resolvedId;
    },
    load(id) {
      if (id === resolvedId) return 'export default ' + JSON.stringify(analyze(root));
    },
    configureServer(server) {
      const paths = ['k8s/base', 'k8s/overlays/aws', 'backend', 'frontend/src'];
      for (const path of paths) server.watcher.add(resolve(root, path));
      let timer;
      server.watcher.on('all', (event, path) => {
        if (!['add', 'change', 'unlink'].includes(event)) return;
        if (path.includes('/node_modules/') || path.includes('/build/') || path.includes('/.gradle/')) return;
        if (!/\.(yaml|yml|java|tsx?|kts)$/.test(path) || /\.(test|spec)\./.test(path)) return;
        if (!paths.some(p => path.startsWith(resolve(root, p) + '/'))) return;
        clearTimeout(timer);
        timer = setTimeout(() => {
          const mod = server.moduleGraph.getModuleById(resolvedId);
          if (mod) server.moduleGraph.invalidateModule(mod);
          server.ws.send({ type: 'full-reload' });
        }, 250);
      });
    }
  }]
};
