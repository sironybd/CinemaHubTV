export type LanguageCode = 'hi' | 'bn' | 'en' | 'zh';

export const LANGUAGE_LABELS: Record<LanguageCode, string> = {
  hi: 'Hindi',
  bn: 'Bangla',
  en: 'English',
  zh: 'Chinese (Mandarin)',
};

export const LANGUAGE_SHORT: Record<LanguageCode, string> = {
  hi: 'HI',
  bn: 'BN',
  en: 'EN',
  zh: 'ZH',
};

export const DEFAULT_LANGUAGE_ORDER: LanguageCode[] = ['hi', 'bn', 'en', 'zh'];

export type MediaType = 'movie' | 'series';

export type ServerType = 'bdix' | 'http-dir' | 'hls' | 'jellyfin' | 'emby' | 'm3u' | 'nas';

export type ServerStatus = 'available' | 'unavailable' | 'restricted' | 'untested';

export interface MediaSource {
  id: string;
  serverId: string;
  serverName: string;
  protocol: 'hls' | 'mp4' | 'http-dir' | 'jellyfin' | 'emby';
  streamUrl: string;
  quality: '4K' | '1080p' | '720p' | 'HD';
  reachable: boolean;
  latencyMs: number;
}

export interface EpisodeItem {
  id: string;
  seasonNumber: number;
  episodeNumber: number;
  title: string;
  runtimeMinutes: number;
  synopsis: string;
  sources: MediaSource[];
}

export interface SeasonGroup {
  seasonNumber: number;
  title: string;
  episodes: EpisodeItem[];
}

export interface PosterTheme {
  from: string;
  via: string;
  to: string;
  accent: string;
  motif: 'noir' | 'river' | 'cosmos' | 'bamboo' | 'horizon' | 'pulse';
}

export interface MediaItem {
  id: string;
  title: string;
  normalizedTitle?: string;
  type: MediaType;
  originalLanguage: LanguageCode;
  availableAudio: LanguageCode[];
  availableSubtitles: LanguageCode[];
  genres: string[];
  year: number;
  rating: number;
  runtimeMinutes: number;
  cast: string[];
  synopsis: string;
  posterUrl?: string;
  backdropUrl?: string;
  posterTheme: PosterTheme;
  sources: MediaSource[];
  seasons?: SeasonGroup[];
  trendingScore: number;
  watchCount: number;
  addedAt: string;
  featured?: boolean;
  playable?: boolean;
}

export interface LiveChannel {
  id: string;
  name: string;
  category: string;
  language: LanguageCode;
  logoText: string;
  logoUrl?: string;
  accent: string;
  streamUrl: string;
  serverId: string;
  isBangladeshFeatured?: boolean;
  isAuthorizedDemo?: boolean;
}

export interface ServerConfig {
  id: string;
  name: string;
  type: ServerType;
  baseUrl: string;
  isInternationalSafe: boolean;
  enabled: boolean;
  status: ServerStatus;
  latencyMs: number | null;
  note: string;
  isCustom?: boolean;
}

export interface WatchProgress {
  mediaId: string;
  episodeId?: string;
  seasonNumber?: number;
  episodeNumber?: number;
  episodeTitle?: string;
  positionSeconds: number;
  durationSeconds: number;
  updatedAt: number;
}

export interface UserPreferences {
  languageOrder: LanguageCode[];
  defaultSubtitleLang: LanguageCode | 'off';
  subtitleSyncMs: number;
  autoNextEpisode: boolean;
  onboardingCompleted: boolean;
  externalPlayer: 'browser' | 'vlc' | 'mxplayer';
}

export type ActiveTab = 'home' | 'movies' | 'series' | 'live' | 'search' | 'mylist' | 'overview' | 'settings';

export interface ActivePlayback {
  media: MediaItem;
  episode?: EpisodeItem;
  source: MediaSource;
  liveChannel?: LiveChannel;
}
