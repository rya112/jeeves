import preact from '@preact/preset-vite';
import { defineConfig } from 'vite';

/**
 * Which build is installed, to check in the footer: "v1.2.0" in published versions,
 * "PR #45 · 0ac8aea" in CI, "local" elsewhere.
 */
function buildLabel(): string {
  const version = process.env.JEEVES_VERSION;
  if (version) return `v${version}`;
  const commit = process.env.JEEVES_COMMIT?.slice(0, 7);
  if (!commit) return 'local';
  const pr = process.env.JEEVES_PR;
  return pr ? `PR #${pr} · ${commit}` : commit;
}

export default defineConfig({
  plugins: [preact()],
  define: { __BUILD__: JSON.stringify(buildLabel()) },
  base: './',
  build: { outDir: 'dist', emptyOutDir: true },
});
