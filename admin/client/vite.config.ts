import { defineConfig } from 'vite';
import { svelte } from '@sveltejs/vite-plugin-svelte';
import {
  copyDemoAssets,
  demoArtwork,
  readDemoBestiary,
  readDemoMetro,
  readDemoWeaponLab,
} from './demo-assets.mjs';
export default defineConfig(({ mode }) => ({
  base: './',
  // The standalone panel image has no plugin sources. Only the demo reads config.yml.
  define:
    mode === 'demo'
      ? {
          __DEMO_BESTIARY__: JSON.stringify(readDemoBestiary()),
          __DEMO_METRO__: JSON.stringify(readDemoMetro()),
          __DEMO_WEAPON_LAB__: JSON.stringify(readDemoWeaponLab()),
        }
      : {},
  plugins: [
    svelte(),
    {
      name: 'demo-head',
      configureServer(server) {
        if (mode === 'demo') server.middlewares.use(demoArtwork);
      },
      writeBundle(options) {
        if (mode !== 'demo' || !options.dir) return;
        copyDemoAssets(options.dir);
      },
      transformIndexHtml(html) {
        if (mode !== 'demo') return html;
        return html
          .replace(/<link\s+rel="manifest"[^>]*>/g, '')
          .replace(
            '<title>DuckCatMine</title>',
            '<title>DuckCatMine · Démo</title>',
          );
      },
    },
  ],
  build: { outDir: '../public/v2', emptyOutDir: true, sourcemap: false },
  // Serve the demo's bundled portraits locally even when the panel API is offline.
  preview: mode === 'demo' ? { proxy: {} } : undefined,
  server: {
    proxy: {
      '/api': 'http://127.0.0.1:3000',
      '/icons': 'http://127.0.0.1:3000',
      '/weapons': 'http://127.0.0.1:3000',
      '/horror': 'http://127.0.0.1:3000',
    },
  },
}));
