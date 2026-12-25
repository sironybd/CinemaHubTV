export type PlaylistScope = 'standard' | 'incognito';

export type ChannelStatus = 'working' | 'offline' | 'restricted' | 'untested';

export interface IptvPlaylist {
  id: string;
  name: string;
  url: string; // Empty string if imported purely from a local file
  sourceType: 'url' | 'file';
  fileName?: string;
  scope: PlaylistScope;
  enabled: boolean;
  epgUrl?: string;
  detectedEpgUrls: string[];
  lastScannedAt?: number;
  lastError?: string;
  channelCount: number;
  workingCount: number;
  offlineCount: number;
  restrictedCount: number;
  isDefault?: boolean;
}

export interface IptvChannel {
  id: string;
  playlistId: string;
  playlistName: string;
  scope: PlaylistScope;
  name: string;
  category: string;
  logoUrl?: string;
  tvgId?: string;
  tvgName?: string;
  language?: string;
  country?: string;
  streamUrl: string;
  httpReferrer?: string;
  userAgent?: string;
  status: ChannelStatus;
  latencyMs: number | null;
  statusReason?: string;
  lastCheckedAt?: number;
}

export interface EpgProgram {
  title: string;
  desc?: string;
  startMs: number;
  stopMs: number;
}

export type EpgMap = Record<string, EpgProgram[]>;

export interface ChannelEpgSnapshot {
  now: EpgProgram;
  next?: EpgProgram;
  progressPct: number;
}

export interface ScanProgress {
  active: boolean;
  phase: 'idle' | 'playlists' | 'probing' | 'epg';
  label: string;
  checked: number;
  total: number;
  workingFound: number;
}

export type ThumbnailSize = 'small' | 'medium' | 'large';

export type MaxLatencyOption = 0 | 200 | 400 | 800;

export type AutoDeleteDays = 0 | 7 | 14 | 30 | 60 | 90;

export type ScanMode = 'first_time' | 'on_launch' | 'every_n_days';

export type PlayerStep2Mode = 'recent' | 'frequent' | 'favorite';

export type PlayerStepMode = 'none' | 'recent' | 'frequent' | 'favorite' | 'category' | 'all';

export type NavSection =
  | 'home'
  | 'favorites'
  | 'playlists'
  | 'search'
  | 'incognito'
  | 'settings';
