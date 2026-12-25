import type { ChannelEpgSnapshot, EpgMap, IptvChannel, IptvPlaylist } from '../types/iptv';

export const DEFAULT_PLAYLISTS: IptvPlaylist[] = [
  {
    id: 'pl-bdix-iptv',
    name: 'BDIX IPTV',
    url: 'https://raw.githubusercontent.com/saeidrahmanbd/BDIX-IPTV/main/IPTV-Playlist.m3u',
    sourceType: 'url',
    scope: 'standard',
    enabled: true,
    detectedEpgUrls: ['https://raw.githubusercontent.com/saeidrahmanbd/BDIX-IPTV/main/epg/epg.xml'],
    channelCount: 0,
    workingCount: 0,
    offlineCount: 0,
    restrictedCount: 0,
    isDefault: true,
  },
  {
    id: 'pl-mrgify-bdix',
    name: 'Mrgify BDIX IPTV',
    url: 'https://github.com/abusaeeidx/Mrgify-BDIX-IPTV/raw/main/playlist.m3u',
    sourceType: 'url',
    scope: 'standard',
    enabled: true,
    detectedEpgUrls: [],
    channelCount: 0,
    workingCount: 0,
    offlineCount: 0,
    restrictedCount: 0,
    isDefault: true,
  },
  {
    id: 'pl-rokon-iptv',
    name: 'Rokon IPTV',
    url: 'https://raw.githubusercontent.com/time2shine/Rokon-IPTV/main/playlist.m3u',
    sourceType: 'url',
    scope: 'standard',
    enabled: true,
    detectedEpgUrls: ['https://rokon-iptv.pages.dev/epg.xml.gz'],
    channelCount: 0,
    workingCount: 0,
    offlineCount: 0,
    restrictedCount: 0,
    isDefault: true,
  },
];

export const REPO_URL = 'https://github.com/sironybd/iptv';
export const APK_DOWNLOAD_URL =
  'https://github.com/sironybd/iptv/releases/download/latest/IPTV-AndroidTV.apk';

export function hashString(input: string): string {
  let h = 2166136261;
  for (let i = 0; i < input.length; i++) {
    h ^= input.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return (h >>> 0).toString(36);
}

export function makeChannelId(playlistId: string, streamUrl: string, name: string): string {
  return `ch_${playlistId}_${hashString(`${streamUrl}|${name}`)}`;
}

export function normalizeEpgKey(raw: string): string {
  return raw.toLowerCase().replace(/[^a-z0-9]+/g, '');
}

export function getChannelColor(seed: string): string {
  const palette = [
    '#991b1b',
    '#1e3a8a',
    '#166534',
    '#6b21a8',
    '#9a3412',
    '#115e59',
    '#9f1239',
    '#3730a3',
    '#075985',
    '#3f6212',
  ];
  let sum = 0;
  for (let i = 0; i < seed.length; i++) sum += seed.charCodeAt(i);
  return palette[sum % palette.length];
}

export function getChannelInitials(name: string): string {
  const cleaned = name.replace(/[()[\]|/\\_-]+/g, ' ').trim();
  const parts = cleaned.split(/\s+/).filter(Boolean);
  if (parts.length >= 2) return `${parts[0][0]}${parts[1][0]}`.toUpperCase();
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return 'TV';
}

export function getChannelEpgSnapshot(
  channel: IptvChannel,
  epgMap: EpgMap,
  nowMs = Date.now()
): ChannelEpgSnapshot | null {
  const candidates: string[] = [];
  if (channel.tvgId) {
    candidates.push(channel.tvgId.toLowerCase());
    candidates.push(normalizeEpgKey(channel.tvgId));
  }
  if (channel.tvgName) {
    candidates.push(normalizeEpgKey(channel.tvgName));
  }
  candidates.push(normalizeEpgKey(channel.name));

  let list = undefined;
  for (const key of candidates) {
    if (key && epgMap[key]?.length) {
      list = epgMap[key];
      break;
    }
  }
  if (!list) return null;

  const currentIdx = list.findIndex((p) => p.startMs <= nowMs && nowMs < p.stopMs);
  if (currentIdx === -1) return null;

  const now = list[currentIdx];
  const duration = Math.max(1, now.stopMs - now.startMs);
  const progressPct = Math.max(2, Math.min(100, ((nowMs - now.startMs) / duration) * 100));
  return {
    now,
    next: list[currentIdx + 1],
    progressPct,
  };
}

export function getChannelUpcomingEpg(
  channel: IptvChannel,
  epgMap: EpgMap,
  nowMs = Date.now()
) {
  const candidates: string[] = [];
  if (channel.tvgId) {
    candidates.push(channel.tvgId.toLowerCase());
    candidates.push(normalizeEpgKey(channel.tvgId));
  }
  if (channel.tvgName) {
    candidates.push(normalizeEpgKey(channel.tvgName));
  }
  candidates.push(normalizeEpgKey(channel.name));

  for (const key of candidates) {
    if (key && epgMap[key]?.length) {
      return epgMap[key].filter((p) => p.stopMs > nowMs).slice(0, 6);
    }
  }
  return [];
}

export function formatClock(ms: number): string {
  try {
    return new Intl.DateTimeFormat(undefined, {
      hour: '2-digit',
      minute: '2-digit',
      hour12: true,
    }).format(new Date(ms));
  } catch {
    const d = new Date(ms);
    return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
  }
}

export function formatTimeRange(startMs: number, stopMs: number): string {
  return `${formatClock(startMs)} – ${formatClock(stopMs)}`;
}

export function isValidHttpUrl(raw: string): boolean {
  try {
    const u = new URL(raw.trim());
    return u.protocol === 'http:' || u.protocol === 'https:';
  } catch {
    return false;
  }
}

function derivePlaylistNameFromUrl(url: string, fallbackIndex: number): string {
  try {
    const parsed = new URL(url);
    const segments = parsed.pathname.split('/').filter(Boolean);
    const rawLast = segments[segments.length - 1] ?? '';
    const cleanedFile = decodeURIComponent(rawLast).replace(/\.(m3u8?|txt|php)$/i, '').trim();
    const generic = /^(playlist|index|list|tv|iptv|channels?|live|get)$/i.test(cleanedFile);
    const host = parsed.hostname.replace(/^www\./i, '');
    if (cleanedFile && !generic && cleanedFile.length >= 2) {
      return cleanedFile.replace(/[-_]+/g, ' ').slice(0, 40);
    }
    if (segments.length >= 2) {
      const parent = decodeURIComponent(segments[segments.length - 2]).replace(/[-_]+/g, ' ').trim();
      if (parent && parent.length >= 2 && !/^(main|master|raw|blob)$/i.test(parent)) {
        return parent.slice(0, 40);
      }
    }
    if (host) return host.slice(0, 40);
  } catch {
    // fallback below
  }
  return `Custom Playlist ${fallbackIndex}`;
}

export function extractPlaylistLinks(
  rawText: string,
  customBaseName?: string
): Array<{ url: string; name: string }> {
  const results: Array<{ url: string; name: string }> = [];
  const seen = new Set<string>();
  const urlRegex = /https?:\/\/[^\s,;'"<>]+/gi;
  const lines = rawText.split(/\r?\n/);

  for (const line of lines) {
    const trimmed = line.trim();
    if (!trimmed) continue;
    const matches = Array.from(trimmed.matchAll(urlRegex));
    if (matches.length === 0) continue;

    // Support optional "Name | https://..." or "Name, https://..." when one link is on the line
    let inlineName = '';
    if (matches.length === 1 && matches[0].index && matches[0].index > 0) {
      const prefix = trimmed
        .slice(0, matches[0].index)
        .replace(/[|,:;\-\s]+$/, '')
        .trim();
      if (prefix && !/^https?$/i.test(prefix)) {
        inlineName = prefix.slice(0, 40);
      }
    }

    for (const match of matches) {
      const cleaned = match[0].replace(/[)\],.;'">]+$/, '');
      if (!isValidHttpUrl(cleaned)) continue;
      const norm = normalizeStreamUrl(cleaned);
      if (seen.has(norm)) continue;
      seen.add(norm);
      results.push({
        url: cleaned,
        name: inlineName || derivePlaylistNameFromUrl(cleaned, results.length + 1),
      });
    }
  }

  const base = customBaseName?.trim() ?? '';
  if (base) {
    if (results.length === 1) {
      results[0] = { ...results[0], name: base };
    } else if (results.length > 1) {
      return results.map((item, idx) => ({
        ...item,
        name: `${base} (${idx + 1})`,
      }));
    }
  }

  return results;
}

export async function sha256Hex(text: string): Promise<string> {
  if (typeof crypto !== 'undefined' && crypto.subtle) {
    const buf = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text));
    return Array.from(new Uint8Array(buf))
      .map((b) => b.toString(16).padStart(2, '0'))
      .join('');
  }
  return hashString(`pin:${text}`);
}

export function normalizeStreamUrl(raw: string): string {
  return raw.trim().replace(/#.*$/, '').replace(/\/+$/, '').toLowerCase();
}

export function normalizeChannelStem(name: string): string {
  return name
    .toLowerCase()
    .replace(/\([^)]*\)|\[[^\]]*\]/g, ' ')
    .replace(/\b(fhd|uhd|hd|sd|4k|8k|1080p|720p|480p|360p|hevc|h264|h265|live|tv|backup|mirror|alt|server|srv|bdix|bd|vip|hq|lq|multi|audio|sub)\b/g, ' ')
    .replace(/[^a-z0-9]+/g, ' ')
    .trim();
}

function channelQualityScore(ch: IptvChannel, favSet: Set<string>): number {
  let score = 0;
  if (ch.status === 'working') score += 10000;
  else if (ch.status === 'restricted') score += 4000;
  else if (ch.status === 'untested') score += 2000;

  if (ch.status === 'working' && ch.latencyMs !== null) {
    score += Math.max(0, 3000 - Math.min(3000, ch.latencyMs));
  }
  if (ch.logoUrl) score += 200;
  if (ch.tvgId) score += 150;
  if (favSet.has(ch.id)) score += 500;
  return score;
}

/**
 * Removes duplicate channels across playlists (same stream URL or same normalized name).
 * Keeps the fastest working copy, preferring copies with logos, EPG IDs, and favorites.
 * Favorited channels are always preserved even when offline or unreachable.
 */
export function dedupeChannels(
  list: IptvChannel[],
  favoriteIds: Iterable<string> = []
): { unique: IptvChannel[]; removed: number } {
  const favSet = new Set(favoriteIds);
  const byUrl = new Map<string, IptvChannel>();
  const urlOrder: string[] = [];

  const mergeFavoriteMetadata = (fav: IptvChannel, other: IptvChannel): IptvChannel => {
    const otherIsBetter = channelQualityScore(other, new Set()) > channelQualityScore(fav, new Set());
    if (!otherIsBetter) return fav;
    return {
      ...fav,
      status: other.status,
      latencyMs: other.latencyMs,
      statusReason: other.statusReason,
      lastCheckedAt: other.lastCheckedAt ?? fav.lastCheckedAt,
      logoUrl: fav.logoUrl || other.logoUrl,
      tvgId: fav.tvgId || other.tvgId,
      tvgName: fav.tvgName || other.tvgName,
    };
  };

  // Pass 1: exact normalized stream URL dedupe
  for (const ch of list) {
    const key = normalizeStreamUrl(ch.streamUrl);
    const existing = byUrl.get(key);
    if (!existing) {
      byUrl.set(key, ch);
      urlOrder.push(key);
      continue;
    }
    const chFav = favSet.has(ch.id);
    const exFav = favSet.has(existing.id);
    if (chFav && !exFav) {
      byUrl.set(key, mergeFavoriteMetadata(ch, existing));
    } else if (exFav && !chFav) {
      byUrl.set(key, mergeFavoriteMetadata(existing, ch));
    } else if (channelQualityScore(ch, favSet) > channelQualityScore(existing, favSet)) {
      byUrl.set(key, ch);
    }
  }

  // Pass 2: same normalized channel name (only collapsing if the stem is descriptive)
  // Never replace or drop a favorited channel with a non-favorited copy.
  const byStem = new Map<string, IptvChannel>();
  const out: IptvChannel[] = [];
  const outIdxByStem = new Map<string, number>();

  for (const urlKey of urlOrder) {
    const ch = byUrl.get(urlKey)!;
    const stem = normalizeChannelStem(ch.name);
    if (stem.length < 3) {
      out.push(ch);
      continue;
    }
    const existing = byStem.get(stem);
    if (!existing) {
      byStem.set(stem, ch);
      outIdxByStem.set(stem, out.length);
      out.push(ch);
      continue;
    }
    const chFav = favSet.has(ch.id);
    const exFav = favSet.has(existing.id);
    if (chFav && exFav) {
      // Keep both distinct favorited entries so neither favorite disappears
      out.push(ch);
    } else if (chFav && !exFav) {
      // Keep the favorited channel (preserving its ID & URL)
      byStem.set(stem, ch);
      const idx = outIdxByStem.get(stem);
      if (idx !== undefined) out[idx] = ch;
    } else if (exFav && !chFav) {
      // Keep the existing favorited channel untouched even if it is offline
      continue;
    } else if (channelQualityScore(ch, favSet) > channelQualityScore(existing, favSet)) {
      byStem.set(stem, ch);
      const idx = outIdxByStem.get(stem);
      if (idx !== undefined) out[idx] = ch;
    }
  }

  return { unique: out, removed: Math.max(0, list.length - out.length) };
}

export type RelatedReason = 'Same name' | 'Same category' | 'More channels';

export interface RelatedChannelItem {
  channel: IptvChannel;
  reason: RelatedReason;
}

/**
 * YouTube-style related ordering:
 * 1) Same base name or shared leading brand keyword (e.g. T Sports / Sony / Star / Jamuna)
 * 2) Same category (fastest first)
 * 3) Other working channels (fastest first)
 */
export function rankRelatedChannels(
  current: IptvChannel,
  pool: IptvChannel[]
): RelatedChannelItem[] {
  const currentStem = normalizeChannelStem(current.name);
  const currentWords = currentStem.split(' ').filter((w) => w.length >= 3);
  const leadWord = currentWords[0] ?? '';
  const currentCat = (current.category || '').trim().toLowerCase();

  const sortFast = (a: IptvChannel, b: IptvChannel) =>
    (a.latencyMs ?? 99999) - (b.latencyMs ?? 99999);

  const sameName: IptvChannel[] = [];
  const sameCategory: IptvChannel[] = [];
  const others: IptvChannel[] = [];

  for (const ch of pool) {
    if (ch.id === current.id) continue;
    const stem = normalizeChannelStem(ch.name);
    const stemMatch =
      (currentStem.length >= 3 && (stem.includes(currentStem) || currentStem.includes(stem))) ||
      (leadWord.length >= 4 && stem.startsWith(leadWord));

    if (stemMatch) {
      sameName.push(ch);
    } else if (currentCat && (ch.category || '').trim().toLowerCase() === currentCat) {
      sameCategory.push(ch);
    } else {
      others.push(ch);
    }
  }

  sameName.sort(sortFast);
  sameCategory.sort(sortFast);
  others.sort(sortFast);

  return [
    ...sameName.map((channel) => ({ channel, reason: 'Same name' as const })),
    ...sameCategory.map((channel) => ({ channel, reason: 'Same category' as const })),
    ...others.map((channel) => ({ channel, reason: 'More channels' as const })),
  ];
}

export const MIN_CATEGORY_CHANNELS = 11; // Strictly more than 10 channels to be its own category; else "Other"
export const MAX_RECENT_DISPLAY = 10;    // Show at most 10 recently watched channels

export function buildDisplayCategories(
  channels: IptvChannel[],
  brandGroups: BrandGroup[] = []
): {
  categories: string[];
  categoryMap: Map<string, string>;
  brandByChannelId: Map<string, string>;
} {
  const brandByChannelId = new Map<string, string>();
  for (const group of brandGroups) {
    for (const ch of group.channels) {
      if (!brandByChannelId.has(ch.id)) {
        brandByChannelId.set(ch.id, group.name);
      }
    }
  }

  const brandNameByLower = new Map<string, string>();
  for (const group of brandGroups) {
    brandNameByLower.set(group.name.toLowerCase(), group.name);
  }

  const rawCounts = new Map<string, number>();
  for (const ch of channels) {
    if (brandByChannelId.has(ch.id)) continue;
    const raw = (ch.category || '').trim() || 'Other';
    rawCounts.set(raw, (rawCounts.get(raw) ?? 0) + 1);
  }

  const categoryMap = new Map<string, string>();
  const displayCounts = new Map<string, number>();

  for (const group of brandGroups) {
    const count = channels.filter((c) => brandByChannelId.get(c.id) === group.name).length;
    if (count > 0) {
      displayCounts.set(group.name, (displayCounts.get(group.name) ?? 0) + count);
    }
  }

  for (const [cat, count] of rawCounts.entries()) {
    const matchedBrand = brandNameByLower.get(cat.toLowerCase());
    const display = matchedBrand
      ? matchedBrand
      : count >= MIN_CATEGORY_CHANNELS && cat.toLowerCase() !== 'other'
      ? cat
      : 'Other';
    categoryMap.set(cat, display);
    displayCounts.set(display, (displayCounts.get(display) ?? 0) + count);
  }

  const categories = Array.from(displayCounts.entries())
    .sort((a, b) => {
      if (a[0] === 'Other') return 1;
      if (b[0] === 'Other') return -1;
      if (b[1] !== a[1]) return b[1] - a[1];
      return a[0].localeCompare(b[0]);
    })
    .map(([name]) => name);

  return { categories, categoryMap, brandByChannelId };
}

export function getDisplayCategory(
  channel: IptvChannel,
  categoryMap: Map<string, string>,
  brandByChannelId?: Map<string, string>
): string {
  const brand = brandByChannelId?.get(channel.id);
  if (brand) return brand;
  const raw = (channel.category || '').trim() || 'Other';
  return categoryMap.get(raw) ?? 'Other';
}

export function getAvailableCategories(
  channels: IptvChannel[]
): Array<{ name: string; count: number }> {
  const counts = new Map<string, number>();
  const canonicalName = new Map<string, string>();
  for (const ch of channels) {
    const raw = (ch.category || '').trim() || 'Other';
    const key = raw.toLowerCase();
    if (!canonicalName.has(key)) canonicalName.set(key, raw);
    counts.set(key, (counts.get(key) ?? 0) + 1);
  }
  return Array.from(counts.entries())
    .map(([key, count]) => ({ name: canonicalName.get(key) ?? key, count }))
    .sort((a, b) => {
      if (a.name.toLowerCase() === 'other') return 1;
      if (b.name.toLowerCase() === 'other') return -1;
      if (b.count !== a.count) return b.count - a.count;
      return a.name.localeCompare(b.name);
    });
}

export const MIN_BRAND_GROUP_CHANNELS = 6; // Strictly more than 5 channels sharing the same leading brand name

export interface BrandGroup {
  key: string;
  name: string;
  channels: IptvChannel[];
}

const BRAND_NOISE_TOKENS = new Set([
  'hd', 'sd', 'fhd', 'uhd', '4k', '8k', '1080p', '720p', '480p', '360p',
  'hevc', 'h264', 'h265', 'live', 'tv', 'bd', 'bdix', 'in', 'ind', 'us', 'usa',
  'uk', 'gb', 'pk', 'the', 'and', 'new', 'pro', 'plus', 'vip', 'hq', 'lq',
  'channel', 'ch', 'server', 'srv', 'backup', 'mirror', 'alt', 'my', 'all',
  'top', 'best', 'official', 'free', 'web', 'net', 'online', 'multi', 'audio', 'sub',
]);

function extractBrandToken(channelName: string): { key: string; raw: string } | null {
  const cleaned = channelName
    .replace(/\([^)]*\)|\[[^\]]*]/g, ' ')
    .replace(/[^a-zA-Z0-9]+/g, ' ')
    .trim();
  if (!cleaned) return null;
  const words = cleaned.split(/\s+/);
  for (const word of words) {
    const lower = word.toLowerCase();
    if (lower.length < 3) continue;
    if (/^\d+$/.test(lower)) continue;
    if (BRAND_NOISE_TOKENS.has(lower)) continue;
    return { key: lower, raw: word };
  }
  return null;
}

export function extractChannelBrandKey(channelName: string): string | null {
  return extractBrandToken(channelName)?.key ?? null;
}

function formatBrandLabel(rawSamples: string[], fallbackKey: string): string {
  // Preserve short all-caps acronyms (e.g. BBC, HBO, CNN, ESPN, MTV, ARY, PTV)
  let upperCount = 0;
  for (const s of rawSamples) {
    if (s.length <= 4 && s === s.toUpperCase() && /[A-Z]/.test(s)) upperCount++;
  }
  if (fallbackKey.length <= 4 && upperCount >= rawSamples.length / 2) {
    return fallbackKey.toUpperCase();
  }
  return fallbackKey.charAt(0).toUpperCase() + fallbackKey.slice(1);
}

export function detectBrandGroups(channels: IptvChannel[]): BrandGroup[] {
  const buckets = new Map<string, { channels: IptvChannel[]; samples: string[] }>();
  for (const ch of channels) {
    const token = extractBrandToken(ch.name);
    if (!token) continue;
    const entry = buckets.get(token.key);
    if (entry) {
      entry.channels.push(ch);
      if (entry.samples.length < 10) entry.samples.push(token.raw);
    } else {
      buckets.set(token.key, { channels: [ch], samples: [token.raw] });
    }
  }
  const groups: BrandGroup[] = [];
  for (const [key, entry] of buckets.entries()) {
    if (entry.channels.length >= MIN_BRAND_GROUP_CHANNELS) {
      groups.push({
        key,
        name: formatBrandLabel(entry.samples, key),
        channels: entry.channels,
      });
    }
  }
  groups.sort((a, b) => {
    if (b.channels.length !== a.channels.length) return b.channels.length - a.channels.length;
    return a.name.localeCompare(b.name);
  });
  return groups.slice(0, 30);
}

const LANGUAGE_ALIASES: Array<[RegExp, string]> = [
  [
    /\b(bn|ben|bengali|bangla|bdix|bangladesh|bangladeshi|dhaka|kolkata|calcutta|somoy|ekattor|jamuna|boishakhi|banglavision|maasranga|deepto|ekushey|mohona|nagorik|duronto|bijoy|ananda|star jalsha|jalsha|zee bangla|colors bangla|sony aath|sun bangla|akaash aath|abp ananda|atn bangla|atn news|channel i|channel 24|dbc news|gazi tv|gtv|independent tv|my tv|mytv|rtv|ntv|satv|t sports|bongo|toffee|bioscope|chorki)\b/i,
    'Bangla',
  ],
  [
    /\b(ta|tam|tamil|tamilnadu|chennai|kollywood|sun tv|sun music|sun news|sun life|ktv|adithya|star vijay|vijay tv|vijay super|zee tamil|zee thirai|colors tamil|jaya tv|jaya max|jaya plus|kalaignar|murasu|isaiaruvi|polimer|puthiya thalaimurai|thanthi|raj tv|raj musix|captain tv|makkal|vasanth|news18 tamil|sathiyam|dd podhigai)\b/i,
    'Tamil',
  ],
  [
    /\b(mr|mar|marathi|maharashtra|mumbai|pune|zee marathi|zee talkies|zee yuva|colors marathi|star pravah|sony marathi|fakt marathi|marathibana|abp majha|saam tv|tv9 marathi|news18 lokmat|jai maharashtra|lokshahi|maiboli|sangeet marathi|9x jhakaas|dd sahyadri)\b/i,
    'Marathi',
  ],
  [
    /\b(te|tel|telugu|andhra|telangana|hyderabad|tollywood|etv telugu|etv plus|etv cinema|etv andhra|gemini tv|gemini movies|gemini comedy|gemini music|star maa|maa tv|maa movies|maa gold|zee telugu|zee cinemalu|tv9 telugu|ntv telugu|abn andhra|sakshi tv|v6 news|hmtv|10tv|t news|dd saptagiri|dd yadagiri)\b/i,
    'Telugu',
  ],
  [
    /\b(ml|mal|malayalam|kerala|kochi|trivandrum|asianet|mazhavil|manorama|surya tv|surya movies|surya music|kairali|amrita tv|flowers tv|mathrubhumi|kaumudy|jeevan tv|zee keralam|we tv|kiran tv|media one|reporter tv|24 news|dd malayalam)\b/i,
    'Malayalam',
  ],
  [
    /\b(kn|kan|kannada|karnataka|bengaluru|bangalore|sandalwood|udaya|suvarna|star suvarna|zee kannada|colors kannada|tv9 kannada|public tv|kasturi|chintu|dd chandana)\b/i,
    'Kannada',
  ],
  [
    /\b(gu|guj|gujarati|gujarat|ahmedabad|surat|colors gujarati|zee 24 kalak|abp asmita|tv9 gujarati|sandesh news|vtv gujarati|gstv|dd girnar)\b/i,
    'Gujarati',
  ],
  [
    /\b(pa|pan|punjabi|punjab|chandigarh|ludhiana|amritsar|ptc punjabi|ptc chakde|ptc news|mh1|mh one|zee punjabi|brit asia|9x tashan|balle balle|pitaara|chardikla|dd punjabi)\b/i,
    'Punjabi',
  ],
  [
    /\b(or|ori|odia|oriya|odisha|bhubaneswar|tarang|sarthak|zee sarthak|otv|kanak news|prameya|kalinga tv|alankar|sidharth|manjari|dd odia)\b/i,
    'Odia',
  ],
  [
    /\b(bhojpuri|bihar|patna|dabangg|b4u kadak|b4u bhojpuri|filamchi|zee biscope|sangeet bhojpuri|oscar movies)\b/i,
    'Bhojpuri',
  ],
  [
    /\b(as|asm|assamese|assam|guwahati|northeast|prag news|dy365|news live|pratidin time|rang tv|ramdhenu|jonack|dd north east)\b/i,
    'Assamese',
  ],
  [
    /\b(hi|hin|hindi|bollywood|desi|bharat|hindustan|india|indian|aaj tak|abp news|abp ganga|zee news|zee tv|zee cinema|zee anmol|zee action|zee classic|zee bollywood|star plus|star bharat|star gold|star utsav|sony sab|sony max|sony wah|sony pal|sony set|sab tv|colors tv|colors rishtey|colors cineplex|ndtv india|republic bharat|news18 india|tv9 bharatvarsh|dd national|dd bharati|dd kisan|dangal|shemaroo|goldmines|b4u|9xm|9x jalwa|mastiii|zing|bindass|utv|big magic|ishara|manoranjan|sanskar|aastha)\b/i,
    'Hindi',
  ],
  [
    /\b(ur|urd|urdu|pakistan|pakistani|pak|lahore|karachi|islamabad|pindi|geo news|geo tv|geo kahani|geo super|ary digital|ary news|ary musik|ary qtv|hum tv|hum sitaray|hum masala|samaa|dunya|express news|bol news|ptv|dawn news|aaj news|92 news|abb takk|ktn|sindhi|pashto|khyber|apna|waseb)\b/i,
    'Urdu',
  ],
  [
    /\b(en|eng|english|usa|uk|british|american|hollywood|canada|australia|bbc|cnn|cnbc|bloomberg|msnbc|fox news|fox business|fox sports|abc news|cbs|nbc|pbs|hbo|cinemax|amc|tnt|tbs|syfy|axn|tlc|discovery|animal planet|nat geo|national geographic|history|hgtv|food network|travel channel|cartoon network|disney|nickelodeon|nick|pogo|boomerang|espn|sky sports|bt sport|tnt sports|eurosport|dazn|starz|showtime|sony pix|movies now|mnx|romedy|star movies|star world|comedy central|mtv|vh1|euronews|france 24|dw|nhk|wion|cgtn|sky news|willow|sony ten|star sports)\b/i,
    'English',
  ],
  [
    /\b(ar|ara|arabic|arab|mbc|rotana|al jazeera|alarabiya|al arabiya|dubai|abu dhabi|qatar|saudi|ksa|kuwait|oman|bahrain|egypt|nile|osn|spacetoon|iqraa|makkah|madinah|quran|bein)\b/i,
    'Arabic',
  ],
  [/\b(si|sin|sinhala|sri lanka|hiru|derana|sirasa|rupavahini|swarnavahini)\b/i, 'Sinhala'],
  [/\b(ne|nep|nepali|nepal|kathmandu|kantipur|ap1|avenues|sagarmatha)\b/i, 'Nepali'],
  [/\b(ru|rus|russian|russia)\b/i, 'Russian'],
  [/\b(zh|zho|chi|chinese|mandarin|cantonese|cctv|china|taiwan|hong kong)\b/i, 'Chinese'],
  [/\b(tr|tur|turkish|turkey|trt|atv|show tv)\b/i, 'Turkish'],
  [/\b(fa|per|fas|persian|farsi|iran|afghan|afghanistan|dari|tolo|manoto|gem tv)\b/i, 'Persian'],
  [/\b(ko|kor|korean|korea|kbs|mbc korea|sbs|arirang)\b/i, 'Korean'],
  [/\b(ja|jpn|japanese|japan|tokyo|fuji|tv asahi)\b/i, 'Japanese'],
  [/\b(fr|fra|fre|french|france|tf1|tv5)\b/i, 'French'],
  [/\b(es|spa|spanish|spain|latino|mexico|argentina|colombia|telemundo|univision)\b/i, 'Spanish'],
  [/\b(de|deu|ger|german|germany|zdf|ard|rtl|prosieben)\b/i, 'German'],
  [/\b(it|ita|italian|italy|rai|mediaset)\b/i, 'Italian'],
  [/\b(pt|por|portuguese|brazil|globo|rtp)\b/i, 'Portuguese'],
  [/\b(id|ind|indonesian|indonesia|jakarta|rcti|sctv|trans tv)\b/i, 'Indonesian'],
  [/\b(ms|msa|malay|malaysia|astro|rtm|tv3 malaysia)\b/i, 'Malay'],
  [/\b(th|tha|thai|thailand|bangkok)\b/i, 'Thai'],
];

const COUNTRY_TO_LANG: Record<string, string> = {
  bd: 'Bangla',
  bangladesh: 'Bangla',
  in: 'Hindi',
  india: 'Hindi',
  pk: 'Urdu',
  pakistan: 'Urdu',
  lk: 'Sinhala',
  np: 'Nepali',
  nepal: 'Nepali',
  us: 'English',
  usa: 'English',
  gb: 'English',
  uk: 'English',
  ca: 'English',
  au: 'English',
  ie: 'English',
  nz: 'English',
  ru: 'Russian',
  tr: 'Turkish',
  sa: 'Arabic',
  ae: 'Arabic',
  eg: 'Arabic',
  qa: 'Arabic',
  kw: 'Arabic',
  om: 'Arabic',
  bh: 'Arabic',
  jo: 'Arabic',
  lb: 'Arabic',
  iq: 'Arabic',
  ma: 'Arabic',
  cn: 'Chinese',
  tw: 'Chinese',
  hk: 'Chinese',
  jp: 'Japanese',
  kr: 'Korean',
  fr: 'French',
  es: 'Spanish',
  mx: 'Spanish',
  ar: 'Spanish',
  co: 'Spanish',
  de: 'German',
  at: 'German',
  ch: 'German',
  it: 'Italian',
  pt: 'Portuguese',
  br: 'Portuguese',
  id: 'Indonesian',
  my: 'Malay',
  th: 'Thai',
  ir: 'Persian',
  af: 'Persian',
};

export function inferChannelLanguage(ch: IptvChannel): string {
  // 1) Explicit tvg-language from M3U playlist
  if (ch.language && ch.language.trim()) {
    const raw = ch.language.trim();
    for (const [rx, label] of LANGUAGE_ALIASES) {
      if (rx.test(raw)) return label;
    }
    const clean = raw.charAt(0).toUpperCase() + raw.slice(1).toLowerCase();
    if (clean.length >= 2 && clean.length <= 20) return clean;
  }

  // 2) Country code / name cue (check name/category language aliases first so e.g. IN Tamil -> Tamil)
  const combined = `${ch.category || ''} ${ch.name || ''}`;
  for (const [rx, label] of LANGUAGE_ALIASES) {
    if (rx.test(combined)) return label;
  }

  if (ch.country && ch.country.trim()) {
    const code = ch.country.trim().toLowerCase();
    if (COUNTRY_TO_LANG[code]) return COUNTRY_TO_LANG[code];
  }

  // 3) Check URL country/domain hints (.bd, .pk, bdix)
  const urlLower = (ch.streamUrl || '').toLowerCase();
  if (urlLower.includes('bdix') || /\.bd(\/|:|$)/.test(urlLower)) return 'Bangla';

  return 'Other';
}

export const ALL_LANGUAGES_SENTINEL = '__ALL__';

export const PRIORITY_LANGUAGES = ['Bangla', 'Hindi', 'Urdu', 'English', 'Chinese'] as const;

const PRIORITY_LANGUAGE_RANK = new Map<string, number>(
  PRIORITY_LANGUAGES.map((lang, idx) => [lang.toLowerCase(), idx])
);

export function getAvailableLanguages(
  channels: IptvChannel[]
): Array<{ name: string; count: number }> {
  const counts = new Map<string, number>();
  for (const ch of channels) {
    const lang = inferChannelLanguage(ch);
    counts.set(lang, (counts.get(lang) ?? 0) + 1);
  }
  return Array.from(counts.entries())
    .map(([name, count]) => ({ name, count }))
    .sort((a, b) => {
      if (a.name === 'Other') return 1;
      if (b.name === 'Other') return -1;
      const rankA = PRIORITY_LANGUAGE_RANK.get(a.name.toLowerCase()) ?? 999;
      const rankB = PRIORITY_LANGUAGE_RANK.get(b.name.toLowerCase()) ?? 999;
      if (rankA !== rankB) return rankA - rankB;
      if (b.count !== a.count) return b.count - a.count;
      return a.name.localeCompare(b.name);
    });
}

