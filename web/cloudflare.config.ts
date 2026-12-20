import { defineConfig } from "cf/config";

export default defineConfig({
    worker: {
        name: "unsalted-web",
        compatibilityDate: "2026-12-19",
        domains: [
            {
                hostname: "unsalted.thelukez.com",
                production: true,
                previews: false,
            },
        ],
        cache: {
            enabled: true,
        },
        assets: {
            htmlHandling: "auto-trailing-slash",
            notFoundHandling: "404-page",
        },
    },
});
