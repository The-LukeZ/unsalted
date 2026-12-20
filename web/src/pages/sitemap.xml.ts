import type { APIRoute } from "astro";
import { locales, localePath, defaultLocale } from "../i18n";
import { getReleases } from "../lib/releases";

const paths = ["/", "/download/"];

export const GET: APIRoute = async ({ site }) => {
    const { latestStable } = await getReleases();
    const abs = (locale: (typeof locales)[number], path: string) => new URL(localePath(locale, path), site).toString();

    const urls = paths.flatMap((path) =>
        locales.map((locale) => {
            const links = [
                ...locales.map(
                    (alt) => `    <xhtml:link rel="alternate" hreflang="${alt}" href="${abs(alt, path)}" />`
                ),
                `    <xhtml:link rel="alternate" hreflang="x-default" href="${abs(defaultLocale, path)}" />`,
            ].join("\n");
            const lastmod =
                path === "/download/" && latestStable
                    ? `\n    <lastmod>${latestStable.publishedAt.slice(0, 10)}</lastmod>`
                    : "";
            return `  <url>\n    <loc>${abs(locale, path)}</loc>${lastmod}\n${links}\n  </url>`;
        })
    );

    const xml = `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:xhtml="http://www.w3.org/1999/xhtml">\n${urls.join("\n")}\n</urlset>\n`;
    return new Response(xml, { headers: { "Content-Type": "application/xml; charset=utf-8" } });
};
