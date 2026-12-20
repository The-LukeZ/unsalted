import { GITHUB_REPO_URL, type ReleaseInfo } from "./releases";
import { localePath, useDict, type Locale } from "../i18n";

const AUTHOR_NAME = "LukeZ";
const AUTHOR_URL = "https://github.com/The-LukeZ";
const LICENSE_URL = "https://polyformproject.org/licenses/noncommercial/1.0.0";

/** Open Graph locale codes (language_REGION). */
export const ogLocales: Record<Locale, string> = {
    en: "en_US",
    de: "de_DE",
    fr: "fr_FR",
    es: "es_ES",
    it: "it_IT",
    pt: "pt_BR",
    ru: "ru_RU",
    pl: "pl_PL",
    tr: "tr_TR",
    hi: "hi_IN",
    id: "id_ID",
    zh: "zh_CN",
    ja: "ja_JP",
};

export function absolute(path: string, site: URL | string): string {
    return new URL(path, site).toString();
}

/** Serializes JSON-LD safely for an inline script (no `</script>` break-out). */
export function serializeJsonLd(graph: object[]): string {
    return JSON.stringify({ "@context": "https://schema.org", "@graph": graph }).replace(/</g, "\\u003c");
}

function author() {
    return { "@type": "Person", "@id": `${AUTHOR_URL}#person`, name: AUTHOR_NAME, url: AUTHOR_URL };
}

function website(locale: Locale, site: URL | string) {
    const dict = useDict(locale);
    return {
        "@type": "WebSite",
        "@id": `${absolute(localePath(locale), site)}#website`,
        url: absolute(localePath(locale), site),
        name: "Unsalted",
        description: dict.home.description,
        inLanguage: dict.htmlLang,
        publisher: { "@id": `${AUTHOR_URL}#person` },
    };
}

function application(locale: Locale, site: URL | string, release: ReleaseInfo | null) {
    const dict = useDict(locale);
    const t = dict.home;
    return {
        "@type": "MobileApplication",
        "@id": `${absolute("/", site)}#app`,
        name: "Unsalted",
        description: t.desc,
        url: absolute(localePath(locale), site),
        image: absolute("/butter-icon.png", site),
        screenshot: absolute("/og-image.png", site),
        applicationCategory: "MultimediaApplication",
        applicationSubCategory: "MusicPlayer",
        operatingSystem: "Android 13",
        inLanguage: dict.htmlLang,
        isAccessibleForFree: true,
        license: LICENSE_URL,
        codeRepository: GITHUB_REPO_URL,
        sameAs: [GITHUB_REPO_URL],
        author: author(),
        featureList: [t.playbackValue, t.safetyValue, t.editableValue, t.coverArtValue, t.formatsValue, t.privacyValue],
        offers: { "@type": "Offer", price: "0", priceCurrency: "USD", availability: "https://schema.org/InStock" },
        ...(release
            ? {
                  softwareVersion: release.version,
                  datePublished: release.publishedAt,
                  releaseNotes: release.htmlUrl,
                  ...(release.apk
                      ? {
                            downloadUrl: release.apk.downloadUrl,
                            fileSize: `${Math.round(release.apk.sizeBytes / 1024)} KB`,
                        }
                      : {}),
              }
            : {}),
    };
}

export function homeJsonLd(locale: Locale, site: URL | string, release: ReleaseInfo | null): object[] {
    const pageUrl = absolute(localePath(locale), site);
    return [
        author(),
        website(locale, site),
        application(locale, site, release),
        {
            "@type": "FAQPage",
            "@id": `${pageUrl}#faq`,
            url: pageUrl,
            inLanguage: useDict(locale).htmlLang,
            mainEntity: useDict(locale).faq.items.map((item) => ({
                "@type": "Question",
                name: item.q,
                acceptedAnswer: { "@type": "Answer", text: item.a },
            })),
        },
    ];
}

export function downloadJsonLd(locale: Locale, site: URL | string, release: ReleaseInfo | null): object[] {
    const dict = useDict(locale);
    const pageUrl = absolute(localePath(locale, "/download/"), site);
    return [
        author(),
        website(locale, site),
        application(locale, site, release),
        {
            "@type": "WebPage",
            "@id": `${pageUrl}#webpage`,
            url: pageUrl,
            name: dict.download.title,
            description: dict.download.description,
            inLanguage: dict.htmlLang,
            isPartOf: { "@id": `${absolute(localePath(locale), site)}#website` },
            about: { "@id": `${absolute("/", site)}#app` },
            breadcrumb: { "@id": `${pageUrl}#breadcrumb` },
        },
        {
            "@type": "BreadcrumbList",
            "@id": `${pageUrl}#breadcrumb`,
            itemListElement: [
                { "@type": "ListItem", position: 1, name: dict.nav.home, item: absolute(localePath(locale), site) },
                { "@type": "ListItem", position: 2, name: dict.nav.download, item: pageUrl },
            ],
        },
    ];
}
