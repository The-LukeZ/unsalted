import { defineConfig } from 'cf/config';

export default defineConfig({
  worker: {
    name: 'unsalted-web',
    compatibilityDate: '2026-12-16',
    assets: {
      htmlHandling: 'auto-trailing-slash',
      notFoundHandling: '404-page',
    },
  },
});
