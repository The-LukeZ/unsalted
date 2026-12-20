import { defineConfig } from "astro/config";

export default defineConfig({
    site: "https://unsalted.thelukez.com",
    output: "static",
    build: {
        format: "directory",
    },
    i18n: {
        locales: ["en", "de", "fr", "es", "it", "pt", "ru", "pl", "tr", "hi", "id", "zh", "ja"],
        defaultLocale: "en",
        routing: {
            prefixDefaultLocale: false,
        },
    },
    redirects: {
        "/en": "/",
        "/en/download": "/download/",
    },
});
