export interface UnfurledMediaItem {
    url: string;
}

export interface DiscordTextDisplayComponent {
    type: 10;
    content: string;
}

export interface DiscordThumbnailComponent {
    type: 11;
    media: UnfurledMediaItem;
    description?: string;
    spoiler?: boolean;
}

export interface DiscordLinkButtonComponent {
    type: 2;
    style: 5;
    url: string;
    label?: string;
    disabled?: boolean;
}

export interface DiscordSectionComponent {
    type: 9;
    components: DiscordTextDisplayComponent[];
    accessory: DiscordThumbnailComponent | DiscordLinkButtonComponent;
}

export interface DiscordMediaGalleryItem {
    media: UnfurledMediaItem;
    description?: string;
    spoiler?: boolean;
}

export interface DiscordMediaGalleryComponent {
    type: 12;
    items: DiscordMediaGalleryItem[];
}

export interface DiscordSeparatorComponent {
    type: 14;
    divider?: boolean;
    spacing?: 1 | 2;
}

export interface DiscordActionRowComponent {
    type: 1;
    components: DiscordLinkButtonComponent[];
}

export type DiscordContainerChild =
    | DiscordActionRowComponent
    | DiscordSectionComponent
    | DiscordTextDisplayComponent
    | DiscordMediaGalleryComponent
    | DiscordSeparatorComponent;

export interface DiscordContainerComponent {
    type: 17;
    accent_color?: number;
    spoiler?: boolean;
    components: DiscordContainerChild[];
}

export interface DiscordComponentEmbedPayload {
    component: DiscordContainerComponent;
}

/** Butter Gold (#f0cc69) as a 24-bit RGB integer for Discord embed accent_color. */
export const UNSALTED_ACCENT_COLOR = 0xf0cc69;

const MAX_COMPONENT_EMBED_BYTES = 3000;

export function serializeDiscordEmbed(payload: DiscordComponentEmbedPayload): string {
    const json = JSON.stringify(payload);
    const byteLength = new TextEncoder().encode(json).length;
    if (byteLength > MAX_COMPONENT_EMBED_BYTES) {
        throw new Error(
            `Discord component embed exceeds ${MAX_COMPONENT_EMBED_BYTES} bytes (got ${byteLength} bytes).`
        );
    }
    return json;
}
