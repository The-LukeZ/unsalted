export interface ApkAsset {
  name: string;
  downloadUrl: string;
  sizeBytes: number;
  formattedSize: string;
  downloadCount: number;
}

export interface ReleaseInfo {
  tagName: string;
  version: string;
  name: string;
  publishedAt: string;
  formattedDate: string;
  htmlUrl: string;
  prerelease: boolean;
  body: string;
  apk: ApkAsset | null;
}

export interface ReleasesPayload {
  latestStable: ReleaseInfo | null;
  releases: ReleaseInfo[];
  fetchedAt: string;
  source: 'github-api' | 'fallback';
}

const REPO = 'The-LukeZ/unsalted';
const RELEASES_API_URL = `https://api.github.com/repos/${REPO}/releases?per_page=15`;
export const GITHUB_REPO_URL = `https://github.com/${REPO}`;
export const GITHUB_RELEASES_URL = `${GITHUB_REPO_URL}/releases`;

interface GitHubAssetResponse {
  name: string;
  browser_download_url: string;
  size: number;
  download_count: number;
}

interface GitHubReleaseResponse {
  tag_name: string;
  name: string | null;
  published_at: string | null;
  created_at: string;
  html_url: string;
  prerelease: boolean;
  draft: boolean;
  body: string | null;
  assets: GitHubAssetResponse[];
}

export function formatBytes(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B';
  const units = ['B', 'KB', 'MB', 'GB'];
  const exponent = Math.min(Math.floor(Math.log(bytes) / Math.log(1024)), units.length - 1);
  const value = bytes / Math.pow(1024, exponent);
  return `${value >= 10 || exponent === 0 ? value.toFixed(0) : value.toFixed(1)} ${units[exponent]}`;
}

function formatDate(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return new Intl.DateTimeFormat('en-US', {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    timeZone: 'UTC',
  }).format(date);
}

function normalizeRelease(raw: GitHubReleaseResponse): ReleaseInfo {
  const apkRaw =
    raw.assets.find((asset) => asset.name.toLowerCase().endsWith('.apk')) ?? null;
  const publishedAt = raw.published_at ?? raw.created_at;
  const version = raw.tag_name.replace(/^v/, '');

  return {
    tagName: raw.tag_name,
    version,
    name: raw.name?.trim() || raw.tag_name,
    publishedAt,
    formattedDate: formatDate(publishedAt),
    htmlUrl: raw.html_url,
    prerelease: raw.prerelease,
    body: raw.body?.trim() ?? '',
    apk: apkRaw
      ? {
          name: apkRaw.name,
          downloadUrl: apkRaw.browser_download_url,
          sizeBytes: apkRaw.size,
          formattedSize: formatBytes(apkRaw.size),
          downloadCount: apkRaw.download_count,
        }
      : null,
  };
}

let cachedPayload: Promise<ReleasesPayload> | null = null;

/**
 * Fetches published releases from GitHub at build time so the deployed site
 * stays completely static with zero client-side API calls or rate limits.
 */
export function getReleases(): Promise<ReleasesPayload> {
  if (!cachedPayload) {
    cachedPayload = fetchReleases();
  }
  return cachedPayload;
}

async function fetchReleases(): Promise<ReleasesPayload> {
  const fetchedAt = new Date().toISOString();
  const headers: Record<string, string> = {
    Accept: 'application/vnd.github+json',
    'User-Agent': 'unsalted-web-build',
    'X-GitHub-Api-Version': '2022-11-28',
  };

  const token = process.env.GITHUB_TOKEN;
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  try {
    const response = await fetch(RELEASES_API_URL, {
      headers,
      signal: AbortSignal.timeout(10_000),
    });

    if (!response.ok) {
      console.warn(
        `[releases] GitHub API returned ${response.status} ${response.statusText}; using fallback state.`,
      );
      return { latestStable: null, releases: [], fetchedAt, source: 'fallback' };
    }

    const data = (await response.json()) as GitHubReleaseResponse[];
    const published = data
      .filter((item) => !item.draft)
      .map(normalizeRelease);

    const latestStable =
      published.find((item) => !item.prerelease) ?? published[0] ?? null;

    return {
      latestStable,
      releases: published,
      fetchedAt,
      source: 'github-api',
    };
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error);
    console.warn(`[releases] Could not fetch GitHub releases (${message}); using fallback state.`);
    return { latestStable: null, releases: [], fetchedAt, source: 'fallback' };
  }
}

export interface NotesBlock {
  type: 'heading' | 'list' | 'paragraph';
  text?: string;
  items?: string[];
}

/**
 * Parses common GitHub Release Markdown (headings, bullet lists, paragraphs)
 * into plain structured blocks so release notes render safely without raw HTML injection.
 */
export function parseReleaseNotes(markdown: string): NotesBlock[] {
  if (!markdown.trim()) return [];

  const blocks: NotesBlock[] = [];
  const lines = markdown.replace(/\r\n/g, '\n').split('\n');
  let listItems: string[] = [];

  const flushList = () => {
    if (listItems.length > 0) {
      blocks.push({ type: 'list', items: listItems });
      listItems = [];
    }
  };

  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line) {
      flushList();
      continue;
    }

    const headingMatch = line.match(/^#{1,4}\s+(.+)$/);
    if (headingMatch) {
      flushList();
      blocks.push({ type: 'heading', text: stripInlineMarkdown(headingMatch[1]) });
      continue;
    }

    const listMatch = line.match(/^[-*]\s+(.+)$/);
    if (listMatch) {
      listItems.push(stripInlineMarkdown(listMatch[1]));
      continue;
    }

    flushList();
    blocks.push({ type: 'paragraph', text: stripInlineMarkdown(line) });
  }

  flushList();
  return blocks;
}

function stripInlineMarkdown(value: string): string {
  return value
    .replace(/\[([^\]]+)\]\(([^)]+)\)/g, '$1')
    .replace(/`([^`]+)`/g, '$1')
    .replace(/\*\*([^*]+)\*\*/g, '$1')
    .replace(/\*([^*]+)\*/g, '$1')
    .trim();
}
