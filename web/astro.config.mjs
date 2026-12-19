import { defineConfig } from 'astro/config';

export default defineConfig({
  site: 'https://unsalted.thelukez.com',
  output: 'static',
  build: {
    format: 'directory',
  },
});
