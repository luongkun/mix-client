import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

/* The renderer is loaded from disk by Electron, so every asset path has to be
   relative instead of rooted at "/". */
export default defineConfig({
  base: './',
  plugins: [react(), tailwindcss()],
  server: {
    port: 5183,
    strictPort: true,
    watch: {
      /* electron-builder writes the unpacked app next to the sources and keeps
         its temp files locked while packing, which killed the dev server with
         EBUSY: resource busy or locked. None of these are inputs.
         `release*` (not just `release/`) is deliberate: builds made with
         --config.directories.output=release-foo used to slip past the exact
         match and reintroduce the same lock-up. Same for dist-check and the
         copied jre. */
      ignored: [
        '**/release*/**',
        '**/dist*/**',
        '**/jre/**',
        '**/build/**',
        '**/.tmp/**'
      ]
    }
  },
  build: {
    outDir: 'dist',
    emptyOutDir: true,
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (id.includes('node_modules/three/')) return 'three';
          if (id.includes('node_modules/skinview3d/')) return 'skinview3d';
          if (id.includes('node_modules/react') || id.includes('node_modules/scheduler')) return 'react-vendor';
        }
      }
    }
  }
});
