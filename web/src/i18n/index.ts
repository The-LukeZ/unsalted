import { getRelativeLocaleUrl } from "astro:i18n";
import { en, type Dict } from "./en";
import { de } from "./de";
import { fr } from "./fr";
import { es } from "./es";
import { it } from "./it";
import { pt } from "./pt";
import { ru } from "./ru";
import { pl } from "./pl";
import { tr } from "./tr";
import { hi } from "./hi";
import { id } from "./id";
import { zh } from "./zh";
import { ja } from "./ja";

export const locales = ["en", "de", "fr", "es", "it", "pt", "ru", "pl", "tr", "hi", "id", "zh", "ja"] as const;
export type Locale = (typeof locales)[number];
export const defaultLocale: Locale = "en";

export const localeNames: Record<Locale, string> = {
    en: "English",
    de: "Deutsch",
    fr: "Français",
    es: "Español",
    it: "Italiano",
    pt: "Português (Brasil)",
    ru: "Русский",
    pl: "Polski",
    tr: "Türkçe",
    hi: "हिन्दी",
    id: "Bahasa Indonesia",
    zh: "简体中文",
    ja: "日本語",
};

const dictionaries: Record<Locale, Dict> = {
    en,
    de,
    fr,
    es,
    it,
    pt,
    ru,
    pl,
    tr,
    hi,
    id,
    zh,
    ja,
};

export function isLocale(value: string | undefined): value is Locale {
    return !!value && (locales as readonly string[]).includes(value);
}

export function getLocale(currentLocale: string | undefined): Locale {
    return isLocale(currentLocale) ? currentLocale : defaultLocale;
}

export function useDict(locale: Locale): Dict {
    return dictionaries[locale];
}

/** Replaces `{name}` placeholders. */
export function fill(template: string, values: Record<string, string>): string {
    return template.replace(/\{(\w+)\}/g, (_, key) => values[key] ?? "");
}

/** Site path for a locale: English has no prefix. `path` is "/" or "/download/". */
export function localePath(locale: Locale, path = "/"): string {
    return getRelativeLocaleUrl(locale, path.replace(/^\//, ""));
}

/** Strips a leading locale segment: "/de/download/" becomes "/download/". */
export function stripLocale(pathname: string): string {
    const match = pathname.match(new RegExp(`^/(${locales.join("|")})(/.*)?$`));
    return match ? (match[2] ?? "/") : pathname;
}

export function formatDate(iso: string, locale: Locale): string {
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) return iso;
    return new Intl.DateTimeFormat(locale, {
        year: "numeric",
        month: "short",
        day: "numeric",
        timeZone: "UTC",
    }).format(date);
}

export function formatSize(bytes: number, locale: Locale): string {
    if (!Number.isFinite(bytes) || bytes <= 0) return "0 B";
    const units = ["B", "KB", "MB", "GB"];
    const exponent = Math.min(Math.floor(Math.log(bytes) / Math.log(1024)), units.length - 1);
    const value = bytes / Math.pow(1024, exponent);
    const digits = value >= 10 || exponent === 0 ? 0 : 1;
    const number = new Intl.NumberFormat(locale, {
        minimumFractionDigits: digits,
        maximumFractionDigits: digits,
    }).format(value);
    return `${number} ${units[exponent]}`;
}
