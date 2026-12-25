import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  ALL_LANGUAGES_SENTINEL,
  DEFAULT_PLAYLISTS,
  MAX_RECENT_DISPLAY,
  dedupeChannels,
  extractPlaylistLinks,
  getAvailableCategories,
  getAvailableLanguages,
  inferChannelLanguage,
  isValidHttpUrl,
  makeChannelId,
  normalizeStreamUrl,
  sha256Hex,
} from '../data/defaultPlaylists';
import type {
  AutoDeleteDays,
  ChannelStatus,
  EpgMap,
  IptvChannel,
  IptvPlaylist,
  MaxLatencyOption,
  PlaylistScope,
  ScanMode,
  PlayerStep2Mode,
  PlayerStepMode,
  ScanProgress,
  ThumbnailSize,
} from '../types/iptv';

const STORAGE = {
  playlists: 'cinemahub_iptv_playlists_v1',
  channels: 'cinemahub_iptv_channels_v1',
  favorites: 'cinemahub_iptv_favorites_v1',
  favoriteSnapshots: 'iptv_favorite_snapshots_v1',
  recent: 'cinemahub_iptv_recent_v1',
  watchCounts: 'iptv_watch_counts_v1',
  hidden: 'iptv_hidden_ids_v1',
  hiddenSnapshots: 'iptv_hidden_snapshots_v1',
  languages: 'iptv_selected_languages_v1',
  languagesConfigured: 'iptv_selected_languages_configured_v1',
  languagesSentinelV2: 'iptv_selected_languages_v2',
  epg: 'cinemahub_iptv_epg_v1',
  scanMode: 'iptv_scan_mode_v1',
  scanIntervalDays: 'iptv_scan_interval_days_v1',
  lastScanAt: 'iptv_last_scan_at_v1',
  thumbnailSize: 'iptv_thumbnail_size_v1',
  maxLatency: 'iptv_max_latency_v1',
  playerStep2Mode: 'iptv_player_step2_mode_v1',
  playerStep3Mode: 'iptv_player_step3_mode_v1',
  playerStep4Mode: 'iptv_player_step4_mode_v1',
  playerControlsTimeoutSeconds: 'iptv_player_controls_timeout_sec_v1',
  showHomeFavorites: 'iptv_show_home_favorites_v1',
  showHomeFrequent: 'iptv_show_home_frequent_v1',
  showHomeRecent: 'iptv_show_home_recent_v1',
  showHomeCategories: 'iptv_show_home_categories_v1',
  customBrandRowsEnabled: 'iptv_custom_brand_rows_enabled_v1',
  disabledBrandGroups: 'iptv_disabled_brand_groups_v1',
  disabledCategories: 'iptv_disabled_categories_v1',
  sidebarPinned: 'iptv_sidebar_pinned_v1',
  errorSkipSeconds: 'iptv_error_skip_seconds_v1',
  showSkipNowButton: 'iptv_show_skip_now_btn_v1',
  showStayHereButton: 'iptv_show_stay_here_btn_v1',
  incPlaylists: 'cinemahub_incognito_playlists_v1',
  incChannels: 'cinemahub_incognito_channels_v1',
  incFavorites: 'cinemahub_incognito_favorites_v1',
  incFavoriteSnapshots: 'iptv_inc_favorite_snapshots_v1',
  incRecent: 'cinemahub_incognito_recent_v1',
  incWatchCounts: 'iptv_inc_watch_counts_v1',
  incHidden: 'iptv_inc_hidden_ids_v1',
  incHiddenSnapshots: 'iptv_inc_hidden_snapshots_v1',
  incPin: 'cinemahub_incognito_pin_v1',
  incEpg: 'cinemahub_incognito_epg_v1',
  profile2Enabled: 'iptv_profile2_enabled_v1',
  profile2Name: 'iptv_profile2_name_v1',
  profile2AutoDeleteDays: 'iptv_profile2_autodelete_days_v1',
  profile2LastUsedAt: 'iptv_profile2_last_used_v1',
  channelSyncOffsets: 'iptv_channel_sync_offsets_v1',
  incChannelSyncOffsets: 'iptv_inc_channel_sync_offsets_v1',
};

const IDB_NAME = 'cinemahub_iptv_cache_v1';
const IDB_STORE = 'kv';

function openCacheDb(): Promise<IDBDatabase | null> {
  if (typeof indexedDB === 'undefined') return Promise.resolve(null);
  return new Promise((resolve) => {
    try {
      const req = indexedDB.open(IDB_NAME, 1);
      req.onupgradeneeded = () => {
        const db = req.result;
        if (!db.objectStoreNames.contains(IDB_STORE)) {
          db.createObjectStore(IDB_STORE);
        }
      };
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => resolve(null);
    } catch {
      resolve(null);
    }
  });
}

async function idbGet<T>(key: string): Promise<T | null> {
  const db = await openCacheDb();
  if (!db) return null;
  return new Promise((resolve) => {
    try {
      const tx = db.transaction(IDB_STORE, 'readonly');
      const store = tx.objectStore(IDB_STORE);
      const req = store.get(key);
      req.onsuccess = () => resolve((req.result as T) ?? null);
      req.onerror = () => resolve(null);
    } catch {
      resolve(null);
    }
  });
}

async function idbSet(key: string, value: unknown): Promise<void> {
  const db = await openCacheDb();
  if (!db) return;
  await new Promise<void>((resolve) => {
    try {
      const tx = db.transaction(IDB_STORE, 'readwrite');
      tx.objectStore(IDB_STORE).put(value, key);
      tx.oncomplete = () => resolve();
      tx.onerror = () => resolve();
    } catch {
      resolve();
    }
  });
}

function compactChannelForLocalStorage(ch: IptvChannel): IptvChannel {
  return {
    id: ch.id,
    playlistId: ch.playlistId,
    playlistName: ch.playlistName,
    scope: ch.scope,
    name: ch.name,
    category: ch.category,
    logoUrl: ch.logoUrl || undefined,
    tvgId: ch.tvgId || undefined,
    tvgName: ch.tvgName || undefined,
    language: ch.language || undefined,
    country: ch.country || undefined,
    streamUrl: ch.streamUrl,
    httpReferrer: ch.httpReferrer || undefined,
    userAgent: ch.userAgent || undefined,
    status: ch.status,
    latencyMs: ch.latencyMs,
    lastCheckedAt: ch.lastCheckedAt,
  };
}

function readJson<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

function writeJson(key: string, value: unknown) {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // Ignore storage quota errors cleanly
  }
}

function mergeDefaultPlaylists(saved: IptvPlaylist[]): IptvPlaylist[] {
  if (!Array.isArray(saved) || saved.length === 0) return DEFAULT_PLAYLISTS;
  const byId = new Set(saved.map((p) => p.id));
  const missingDefaults = DEFAULT_PLAYLISTS.filter((d) => !byId.has(d.id));
  // Only re-add defaults if nothing was loaded yet; respect user deletions after first seed
  return saved.length > 0 ? saved : [...saved, ...missingDefaults];
}

function recomputePlaylistCounts(playlists: IptvPlaylist[], channels: IptvChannel[]): IptvPlaylist[] {
  const counts = new Map<string, { total: number; working: number; offline: number; restricted: number }>();
  for (const ch of channels) {
    const entry = counts.get(ch.playlistId) ?? { total: 0, working: 0, offline: 0, restricted: 0 };
    entry.total++;
    if (ch.status === 'working') entry.working++;
    else if (ch.status === 'offline') entry.offline++;
    else if (ch.status === 'restricted') entry.restricted++;
    counts.set(ch.playlistId, entry);
  }
  return playlists.map((p) => {
    const c = counts.get(p.id) ?? { total: 0, working: 0, offline: 0, restricted: 0 };
    return {
      ...p,
      channelCount: c.total,
      workingCount: c.working,
      offlineCount: c.offline,
      restrictedCount: c.restricted,
    };
  });
}

interface RawParsedChannel {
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
}

const IDLE_PROGRESS: ScanProgress = {
  active: false,
  phase: 'idle',
  label: '',
  checked: 0,
  total: 0,
  workingFound: 0,
};

export function useIptvStore() {
  const [playlists, setPlaylists] = useState<IptvPlaylist[]>(() =>
    mergeDefaultPlaylists(readJson<IptvPlaylist[]>(STORAGE.playlists, []))
  );
  const [channels, setChannels] = useState<IptvChannel[]>(() =>
    readJson<IptvChannel[]>(STORAGE.channels, [])
  );
  const [favorites, setFavorites] = useState<string[]>(() =>
    readJson<string[]>(STORAGE.favorites, [])
  );
  const [favoriteSnapshots, setFavoriteSnapshots] = useState<Record<string, IptvChannel>>(() =>
    readJson<Record<string, IptvChannel>>(STORAGE.favoriteSnapshots, {})
  );
  const [recentIds, setRecentIds] = useState<string[]>(() =>
    readJson<string[]>(STORAGE.recent, [])
  );
  const [watchCounts, setWatchCounts] = useState<Record<string, number>>(() =>
    readJson<Record<string, number>>(STORAGE.watchCounts, {})
  );
  const [channelSyncOffsets, setChannelSyncOffsets] = useState<Record<string, number>>(() => {
    const raw = readJson<Record<string, number>>(STORAGE.channelSyncOffsets, {});
    const clean: Record<string, number> = {};
    if (raw && typeof raw === 'object') {
      for (const [k, v] of Object.entries(raw)) {
        if (typeof v === 'number' && Number.isFinite(v) && Math.round(v) !== 0) {
          clean[k] = Math.max(-2000, Math.min(2000, Math.round(v)));
        }
      }
    }
    return clean;
  });
  const [hiddenIds, setHiddenIds] = useState<string[]>(() =>
    readJson<string[]>(STORAGE.hidden, [])
  );
  const [hiddenSnapshots, setHiddenSnapshots] = useState<Record<string, IptvChannel>>(() =>
    readJson<Record<string, IptvChannel>>(STORAGE.hiddenSnapshots, {})
  );
  const [isBootLoading, setIsBootLoading] = useState<boolean>(() => channels.length === 0);
  const [selectedLanguages, setSelectedLanguages] = useState<string[]>(() => {
    const configured = readJson<boolean>(STORAGE.languagesConfigured, false);
    if (!configured) return ['Bangla', 'Hindi'];
    const saved = readJson<string[]>(STORAGE.languages, ['Bangla', 'Hindi']);
    const v2 = readJson<boolean>(STORAGE.languagesSentinelV2, false);
    if (!v2 && Array.isArray(saved) && saved.length === 0) {
      return [ALL_LANGUAGES_SENTINEL];
    }
    return Array.isArray(saved) ? saved : ['Bangla', 'Hindi'];
  });
  const [epgMap, setEpgMap] = useState<EpgMap>(() =>
    readJson<EpgMap>(STORAGE.epg, {})
  );
  const [scanMode, setScanMode] = useState<ScanMode>(() => {
    const saved = readJson<string>(STORAGE.scanMode, 'first_time');
    return saved === 'on_launch' || saved === 'every_n_days' ? saved : 'first_time';
  });
  const [scanIntervalDays, setScanIntervalDaysState] = useState<number>(() => {
    const saved = readJson<number>(STORAGE.scanIntervalDays, 7);
    if (!Number.isFinite(saved)) return 7;
    return Math.min(365, Math.max(1, Math.round(saved)));
  });
  const [lastScanAt, setLastScanAt] = useState<number>(() => {
    const saved = readJson<number>(STORAGE.lastScanAt, 0);
    return Number.isFinite(saved) && saved > 0 ? saved : 0;
  });
  const setScanIntervalDays = useCallback((days: number) => {
    const clamped = Number.isFinite(days) ? Math.min(365, Math.max(1, Math.round(days))) : 7;
    setScanIntervalDaysState(clamped);
  }, []);
  const [thumbnailSize, setThumbnailSize] = useState<ThumbnailSize>(() => {
    const saved = readJson<string>(STORAGE.thumbnailSize, 'medium');
    return saved === 'small' || saved === 'large' ? saved : 'medium';
  });
  const [maxLatencyMs, setMaxLatencyMs] = useState<MaxLatencyOption>(() => {
    const saved = readJson<number>(STORAGE.maxLatency, 0);
    return saved === 200 || saved === 400 || saved === 800 ? saved : 0;
  });
  const [playerStep2Mode, setPlayerStep2Mode] = useState<PlayerStep2Mode>(() => {
    const saved = readJson<string>(STORAGE.playerStep2Mode, 'recent');
    return saved === 'frequent' || saved === 'favorite' ? saved : 'recent';
  });
  const [playerStep3Mode, setPlayerStep3Mode] = useState<PlayerStepMode>(() => {
    const saved = readJson<string>(STORAGE.playerStep3Mode, 'category');
    return ['none', 'recent', 'frequent', 'favorite', 'category', 'all'].includes(saved)
      ? (saved as PlayerStepMode)
      : 'category';
  });
  const [playerStep4Mode, setPlayerStep4Mode] = useState<PlayerStepMode>(() => {
    const saved = readJson<string>(STORAGE.playerStep4Mode, 'all');
    return ['none', 'recent', 'frequent', 'favorite', 'category', 'all'].includes(saved)
      ? (saved as PlayerStepMode)
      : 'all';
  });
  const [playerControlsTimeoutSeconds, setPlayerControlsTimeoutSecondsState] = useState<number>(() => {
    const saved = readJson<number>(STORAGE.playerControlsTimeoutSeconds, 10);
    return [5, 8, 10, 15, 20, 30, 45, 60].includes(saved) ? saved : 10;
  });
  const setPlayerControlsTimeoutSeconds = useCallback((sec: number) => {
    const clean = [5, 8, 10, 15, 20, 30, 45, 60].includes(sec) ? sec : 10;
    setPlayerControlsTimeoutSecondsState(clean);
  }, []);
  const [showHomeFavorites, setShowHomeFavorites] = useState<boolean>(() =>
    readJson<boolean>(STORAGE.showHomeFavorites, true)
  );
  const [showHomeFrequent, setShowHomeFrequent] = useState<boolean>(() =>
    readJson<boolean>(STORAGE.showHomeFrequent, true)
  );
  const [showHomeRecent, setShowHomeRecent] = useState<boolean>(() =>
    readJson<boolean>(STORAGE.showHomeRecent, true)
  );
  const [showHomeCategories, setShowHomeCategories] = useState<boolean>(() =>
    readJson<boolean>(STORAGE.showHomeCategories, true)
  );
  const [customBrandRowsEnabled, setCustomBrandRowsEnabled] = useState<boolean>(() =>
    readJson<boolean>(STORAGE.customBrandRowsEnabled, true)
  );
  const [disabledBrandGroups, setDisabledBrandGroups] = useState<string[]>(() => {
    const saved = readJson<string[]>(STORAGE.disabledBrandGroups, []);
    return Array.isArray(saved) ? saved.filter((s) => typeof s === 'string') : [];
  });
  const toggleBrandGroup = useCallback((brandKey: string) => {
    const normalized = brandKey.trim().toLowerCase();
    if (!normalized) return;
    setDisabledBrandGroups((prev) =>
      prev.includes(normalized) ? prev.filter((k) => k !== normalized) : [...prev, normalized]
    );
  }, []);
  const enableAllBrandGroups = useCallback(() => {
    setDisabledBrandGroups([]);
  }, []);
  const [disabledCategories, setDisabledCategories] = useState<string[]>(() => {
    const saved = readJson<string[]>(STORAGE.disabledCategories, []);
    return Array.isArray(saved) ? saved.filter((s) => typeof s === 'string') : [];
  });
  const toggleCategoryEnabled = useCallback((catName: string) => {
    const normalized = catName.trim().toLowerCase() || 'other';
    setDisabledCategories((prev) =>
      prev.includes(normalized) ? prev.filter((k) => k !== normalized) : [...prev, normalized]
    );
  }, []);
  const enableAllCategories = useCallback(() => {
    setDisabledCategories([]);
  }, []);
  const [sidebarPinned, setSidebarPinned] = useState<string[]>(() => {
    const saved = readJson<string[]>(STORAGE.sidebarPinned, []);
    return Array.isArray(saved) ? saved.filter((s) => typeof s === 'string' && s.length > 0) : [];
  });
  const toggleSidebarPinned = useCallback((token: string) => {
    if (!token) return;
    setSidebarPinned((prev) =>
      prev.includes(token) ? prev.filter((k) => k !== token) : [...prev, token]
    );
  }, []);
  const clearSidebarPinned = useCallback(() => {
    setSidebarPinned([]);
  }, []);
  const [errorSkipSeconds, setErrorSkipSecondsState] = useState<number>(() => {
    const saved = readJson<number>(STORAGE.errorSkipSeconds, 3);
    return [0, 1, 2, 3, 5, 8, 10].includes(saved) ? saved : 3;
  });
  const setErrorSkipSeconds = useCallback((sec: number) => {
    const clean = [0, 1, 2, 3, 5, 8, 10].includes(sec) ? sec : 3;
    setErrorSkipSecondsState(clean);
  }, []);
  const [showSkipNowButton, setShowSkipNowButton] = useState<boolean>(() =>
    readJson<boolean>(STORAGE.showSkipNowButton, true)
  );
  const [showStayHereButton, setShowStayHereButton] = useState<boolean>(() =>
    readJson<boolean>(STORAGE.showStayHereButton, true)
  );

  // Completely isolated Incognito storage
  const [incPlaylists, setIncPlaylists] = useState<IptvPlaylist[]>(() =>
    readJson<IptvPlaylist[]>(STORAGE.incPlaylists, [])
  );
  const [incChannels, setIncChannels] = useState<IptvChannel[]>(() =>
    readJson<IptvChannel[]>(STORAGE.incChannels, [])
  );
  const [incFavorites, setIncFavorites] = useState<string[]>(() =>
    readJson<string[]>(STORAGE.incFavorites, [])
  );
  const [incFavoriteSnapshots, setIncFavoriteSnapshots] = useState<Record<string, IptvChannel>>(() =>
    readJson<Record<string, IptvChannel>>(STORAGE.incFavoriteSnapshots, {})
  );
  const [incRecentIds, setIncRecentIds] = useState<string[]>(() =>
    readJson<string[]>(STORAGE.incRecent, [])
  );
  const [incWatchCounts, setIncWatchCounts] = useState<Record<string, number>>(() =>
    readJson<Record<string, number>>(STORAGE.incWatchCounts, {})
  );
  const [incChannelSyncOffsets, setIncChannelSyncOffsets] = useState<Record<string, number>>(() => {
    const raw = readJson<Record<string, number>>(STORAGE.incChannelSyncOffsets, {});
    const clean: Record<string, number> = {};
    if (raw && typeof raw === 'object') {
      for (const [k, v] of Object.entries(raw)) {
        if (typeof v === 'number' && Number.isFinite(v) && Math.round(v) !== 0) {
          clean[k] = Math.max(-2000, Math.min(2000, Math.round(v)));
        }
      }
    }
    return clean;
  });
  const [incHiddenIds, setIncHiddenIds] = useState<string[]>(() =>
    readJson<string[]>(STORAGE.incHidden, [])
  );
  const [incHiddenSnapshots, setIncHiddenSnapshots] = useState<Record<string, IptvChannel>>(() =>
    readJson<Record<string, IptvChannel>>(STORAGE.incHiddenSnapshots, {})
  );
  const [incEpgMap, setIncEpgMap] = useState<EpgMap>(() =>
    readJson<EpgMap>(STORAGE.incEpg, {})
  );
  const [incPinHash, setIncPinHash] = useState<string | null>(() =>
    readJson<string | null>(STORAGE.incPin, null)
  );
  const [incUnlocked, setIncUnlocked] = useState(false);

  // Optional separate 2nd profile (not shown until created in Settings)
  const [profile2Enabled, setProfile2Enabled] = useState<boolean>(() => {
    const saved = readJson<boolean | null>(STORAGE.profile2Enabled, null);
    if (saved !== null) return saved;
    // Preserve if user previously added playlists in the separate workspace
    const existing = readJson<IptvPlaylist[]>(STORAGE.incPlaylists, []);
    return Array.isArray(existing) && existing.length > 0;
  });
  const [profile2Name, setProfile2Name] = useState<string>(() => {
    const saved = readJson<string>(STORAGE.profile2Name, '');
    return saved.trim() || 'Profile 2';
  });
  const [profile2AutoDeleteDays, setProfile2AutoDeleteDays] = useState<AutoDeleteDays>(() => {
    const saved = readJson<number>(STORAGE.profile2AutoDeleteDays, 0);
    return saved === 7 || saved === 14 || saved === 30 || saved === 60 || saved === 90 ? saved : 0;
  });
  const [profile2LastUsedAt, setProfile2LastUsedAt] = useState<number>(() =>
    readJson<number>(STORAGE.profile2LastUsedAt, 0)
  );

  const [scanProgress, setScanProgress] = useState<ScanProgress>(IDLE_PROGRESS);
  const [incScanProgress, setIncScanProgress] = useState<ScanProgress>(IDLE_PROGRESS);
  const [nowTick, setNowTick] = useState(() => Date.now());

  const cancelScanRef = useRef<{ standard: boolean; incognito: boolean }>({
    standard: false,
    incognito: false,
  });
  const bootScannedRef = useRef(false);
  const favoritesRef = useRef(favorites);
  const incFavoritesRef = useRef(incFavorites);
  const favoriteSnapshotsRef = useRef(favoriteSnapshots);
  const incFavoriteSnapshotsRef = useRef(incFavoriteSnapshots);
  const hiddenSnapshotsRef = useRef(hiddenSnapshots);
  const incHiddenSnapshotsRef = useRef(incHiddenSnapshots);
  favoritesRef.current = favorites;
  incFavoritesRef.current = incFavorites;
  favoriteSnapshotsRef.current = favoriteSnapshots;
  incFavoriteSnapshotsRef.current = incFavoriteSnapshots;
  hiddenSnapshotsRef.current = hiddenSnapshots;
  incHiddenSnapshotsRef.current = incHiddenSnapshots;

  // Keep saved snapshots synced for every favorited channel currently present in the catalog
  useEffect(() => {
    const favSet = new Set(favorites);
    if (favSet.size === 0) return;
    setFavoriteSnapshots((prev) => {
      let changed = false;
      const next = { ...prev };
      for (const ch of channels) {
        if (favSet.has(ch.id)) {
          const cur = next[ch.id];
          if (!cur || cur.status !== ch.status || cur.latencyMs !== ch.latencyMs || cur.streamUrl !== ch.streamUrl || cur.logoUrl !== ch.logoUrl) {
            next[ch.id] = ch;
            changed = true;
          }
        }
      }
      return changed ? next : prev;
    });
  }, [channels, favorites]);

  useEffect(() => {
    const favSet = new Set(incFavorites);
    if (favSet.size === 0) return;
    setIncFavoriteSnapshots((prev) => {
      let changed = false;
      const next = { ...prev };
      for (const ch of incChannels) {
        if (favSet.has(ch.id)) {
          const cur = next[ch.id];
          if (!cur || cur.status !== ch.status || cur.latencyMs !== ch.latencyMs || cur.streamUrl !== ch.streamUrl || cur.logoUrl !== ch.logoUrl) {
            next[ch.id] = ch;
            changed = true;
          }
        }
      }
      return changed ? next : prev;
    });
  }, [incChannels, incFavorites]);

  // Keep saved snapshots synced for hidden channels so exports/re-imports survive playlist resets
  useEffect(() => {
    const hidSet = new Set(hiddenIds);
    if (hidSet.size === 0) return;
    setHiddenSnapshots((prev) => {
      let changed = false;
      const next = { ...prev };
      for (const ch of channels) {
        if (hidSet.has(ch.id) && !next[ch.id]) {
          next[ch.id] = ch;
          changed = true;
        }
      }
      return changed ? next : prev;
    });
  }, [channels, hiddenIds]);

  useEffect(() => {
    const hidSet = new Set(incHiddenIds);
    if (hidSet.size === 0) return;
    setIncHiddenSnapshots((prev) => {
      let changed = false;
      const next = { ...prev };
      for (const ch of incChannels) {
        if (hidSet.has(ch.id) && !next[ch.id]) {
          next[ch.id] = ch;
          changed = true;
        }
      }
      return changed ? next : prev;
    });
  }, [incChannels, incHiddenIds]);

  // Persist changes
  useEffect(() => writeJson(STORAGE.playlists, playlists), [playlists]);
  useEffect(() => {
    // Save full catalog asynchronously in IndexedDB + compact priority snapshot in localStorage for 0ms boot
    void idbSet('channels_std', channels);
    const favSet = new Set(favorites);
    const prioritized = [...channels].sort((a, b) => {
      const aFav = favSet.has(a.id) ? 0 : 1;
      const bFav = favSet.has(b.id) ? 0 : 1;
      if (aFav !== bFav) return aFav - bFav;
      const aWork = a.status === 'working' ? 0 : 1;
      const bWork = b.status === 'working' ? 0 : 1;
      return aWork - bWork;
    });
    const compactAll = prioritized
      .filter((c) => favSet.has(c.id) || c.status === 'working')
      .slice(0, 1500)
      .map(compactChannelForLocalStorage);
    const fallbackList = compactAll.length > 0 ? compactAll : prioritized.slice(0, 800).map(compactChannelForLocalStorage);
    try {
      localStorage.setItem(STORAGE.channels, JSON.stringify(fallbackList));
    } catch {
      try {
        localStorage.setItem(STORAGE.channels, JSON.stringify(fallbackList.slice(0, 600)));
      } catch {
        // IndexedDB still retains full catalog cleanly
      }
    }
  }, [channels, favorites]);
  useEffect(() => writeJson(STORAGE.favorites, favorites), [favorites]);
  useEffect(() => writeJson(STORAGE.favoriteSnapshots, favoriteSnapshots), [favoriteSnapshots]);
  useEffect(() => writeJson(STORAGE.recent, recentIds.slice(0, MAX_RECENT_DISPLAY)), [recentIds]);
  useEffect(() => writeJson(STORAGE.watchCounts, watchCounts), [watchCounts]);
  useEffect(() => writeJson(STORAGE.channelSyncOffsets, channelSyncOffsets), [channelSyncOffsets]);
  useEffect(() => writeJson(STORAGE.hidden, hiddenIds), [hiddenIds]);
  useEffect(() => writeJson(STORAGE.hiddenSnapshots, hiddenSnapshots), [hiddenSnapshots]);
  useEffect(() => writeJson(STORAGE.languages, selectedLanguages), [selectedLanguages]);
  useEffect(() => writeJson(STORAGE.scanMode, scanMode), [scanMode]);
  useEffect(() => writeJson(STORAGE.scanIntervalDays, scanIntervalDays), [scanIntervalDays]);
  useEffect(() => writeJson(STORAGE.lastScanAt, lastScanAt), [lastScanAt]);
  useEffect(() => writeJson(STORAGE.thumbnailSize, thumbnailSize), [thumbnailSize]);
  useEffect(() => writeJson(STORAGE.maxLatency, maxLatencyMs), [maxLatencyMs]);
  useEffect(() => writeJson(STORAGE.playerStep2Mode, playerStep2Mode), [playerStep2Mode]);
  useEffect(() => writeJson(STORAGE.playerStep3Mode, playerStep3Mode), [playerStep3Mode]);
  useEffect(() => writeJson(STORAGE.playerStep4Mode, playerStep4Mode), [playerStep4Mode]);
  useEffect(
    () => writeJson(STORAGE.playerControlsTimeoutSeconds, playerControlsTimeoutSeconds),
    [playerControlsTimeoutSeconds]
  );
  useEffect(() => writeJson(STORAGE.showHomeFavorites, showHomeFavorites), [showHomeFavorites]);
  useEffect(() => writeJson(STORAGE.showHomeFrequent, showHomeFrequent), [showHomeFrequent]);
  useEffect(() => writeJson(STORAGE.showHomeRecent, showHomeRecent), [showHomeRecent]);
  useEffect(() => writeJson(STORAGE.showHomeCategories, showHomeCategories), [showHomeCategories]);
  useEffect(() => writeJson(STORAGE.customBrandRowsEnabled, customBrandRowsEnabled), [customBrandRowsEnabled]);
  useEffect(() => writeJson(STORAGE.disabledBrandGroups, disabledBrandGroups), [disabledBrandGroups]);
  useEffect(() => writeJson(STORAGE.disabledCategories, disabledCategories), [disabledCategories]);
  useEffect(() => writeJson(STORAGE.sidebarPinned, sidebarPinned), [sidebarPinned]);
  useEffect(() => writeJson(STORAGE.errorSkipSeconds, errorSkipSeconds), [errorSkipSeconds]);
  useEffect(() => writeJson(STORAGE.showSkipNowButton, showSkipNowButton), [showSkipNowButton]);
  useEffect(() => writeJson(STORAGE.showStayHereButton, showStayHereButton), [showStayHereButton]);

  // Persist isolated Incognito storage
  useEffect(() => writeJson(STORAGE.incPlaylists, incPlaylists), [incPlaylists]);
  useEffect(() => {
    void idbSet('channels_inc', incChannels);
    const favSet = new Set(incFavorites);
    const prioritized = [...incChannels].sort((a, b) => {
      const aFav = favSet.has(a.id) ? 0 : 1;
      const bFav = favSet.has(b.id) ? 0 : 1;
      if (aFav !== bFav) return aFav - bFav;
      const aWork = a.status === 'working' ? 0 : 1;
      const bWork = b.status === 'working' ? 0 : 1;
      return aWork - bWork;
    });
    try {
      localStorage.setItem(
        STORAGE.incChannels,
        JSON.stringify(prioritized.slice(0, 900).map(compactChannelForLocalStorage))
      );
    } catch {
      // Ignore quota
    }
  }, [incChannels, incFavorites]);
  useEffect(() => writeJson(STORAGE.incFavoriteSnapshots, incFavoriteSnapshots), [incFavoriteSnapshots]);
  useEffect(() => writeJson(STORAGE.incFavorites, incFavorites), [incFavorites]);
  useEffect(() => writeJson(STORAGE.incRecent, incRecentIds.slice(0, 40)), [incRecentIds]);
  useEffect(() => writeJson(STORAGE.incWatchCounts, incWatchCounts), [incWatchCounts]);
  useEffect(() => writeJson(STORAGE.incChannelSyncOffsets, incChannelSyncOffsets), [incChannelSyncOffsets]);
  useEffect(() => writeJson(STORAGE.incHidden, incHiddenIds), [incHiddenIds]);
  useEffect(() => writeJson(STORAGE.incHiddenSnapshots, incHiddenSnapshots), [incHiddenSnapshots]);
  useEffect(() => writeJson(STORAGE.incPin, incPinHash), [incPinHash]);
  useEffect(() => writeJson(STORAGE.profile2Enabled, profile2Enabled), [profile2Enabled]);
  useEffect(() => writeJson(STORAGE.profile2Name, profile2Name), [profile2Name]);
  useEffect(() => writeJson(STORAGE.profile2AutoDeleteDays, profile2AutoDeleteDays), [profile2AutoDeleteDays]);
  useEffect(() => writeJson(STORAGE.profile2LastUsedAt, profile2LastUsedAt), [profile2LastUsedAt]);

  // Update clock every 60 seconds so EPG show progress bars stay live
  useEffect(() => {
    const id = window.setInterval(() => setNowTick(Date.now()), 60_000);
    return () => window.clearInterval(id);
  }, []);

  const fetchEpgUrls = useCallback(async (urls: string[], scope: PlaylistScope) => {
    const unique = Array.from(new Set(urls.filter(isValidHttpUrl))).slice(0, 3);
    if (!unique.length) return;
    const setter = scope === 'incognito' ? setIncEpgMap : setEpgMap;

    for (const url of unique) {
      try {
        const res = await fetch('/api/fetch-epg', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ url }),
        });
        if (!res.ok) continue;
        const data = (await res.json()) as { programsByKey?: EpgMap };
        if (data.programsByKey && Object.keys(data.programsByKey).length > 0) {
          setter((prev) => {
            const next: EpgMap = { ...prev };
            for (const [k, progs] of Object.entries(data.programsByKey!)) {
              const existing = next[k];
              if (!existing || progs.length >= existing.length) {
                next[k] = progs;
              }
            }
            // Persist full EPG in IndexedDB + tiny cache in localStorage so channel cache never hits quota
            void idbSet(scope === 'incognito' ? 'epg_inc' : 'epg_std', next);
            try {
              const storageKey = scope === 'incognito' ? STORAGE.incEpg : STORAGE.epg;
              const serialized = JSON.stringify(next);
              if (serialized.length < 300_000) {
                localStorage.setItem(storageKey, serialized);
              }
            } catch {
              // Ignore quota errors on large EPG caches
            }
            return next;
          });
        }
      } catch {
        // Silently skip unreachable EPG feeds — app works cleanly without EPG
      }
    }
  }, []);

  const probeChannels = useCallback(
    async (
      targetChannels: IptvChannel[],
      scope: PlaylistScope,
      onProgress: (p: ScanProgress) => void
    ) => {
      const setTargetChannels = scope === 'incognito' ? setIncChannels : setChannels;
      const setTargetPlaylists = scope === 'incognito' ? setIncPlaylists : setPlaylists;

      // Deduplicate by exact streamUrl so shared channels across playlists probe once
      const uniqueItemsMap = new Map<
        string,
        { url: string; httpReferrer?: string; userAgent?: string }
      >();
      for (const ch of targetChannels) {
        if (!uniqueItemsMap.has(ch.streamUrl)) {
          uniqueItemsMap.set(ch.streamUrl, {
            url: ch.streamUrl,
            httpReferrer: ch.httpReferrer,
            userAgent: ch.userAgent,
          });
        }
      }

      const uniqueList = Array.from(uniqueItemsMap.values());
      const total = uniqueList.length;
      if (total === 0) return;

      const batchSize = 20;
      const batches: (typeof uniqueList)[] = [];
      for (let i = 0; i < uniqueList.length; i += batchSize) {
        batches.push(uniqueList.slice(i, i + batchSize));
      }

      let checked = 0;
      let workingUnique = 0;
      const resultMap = new Map<
        string,
        { status: ChannelStatus; latencyMs: number | null; reason?: string }
      >();

      onProgress({
        active: true,
        phase: 'probing',
        label: `Checking live streams (${total} unique channels)...`,
        checked: 0,
        total,
        workingFound: 0,
      });

      const applyResults = (
        batchUpdates: Array<{
          url: string;
          status: ChannelStatus;
          latencyMs: number | null;
          reason?: string;
        }>
      ) => {
        const now = Date.now();
        for (const r of batchUpdates) {
          resultMap.set(r.url, r);
          if (r.status === 'working') workingUnique++;
        }
        checked += batchUpdates.length;

        const activeFavs = scope === 'incognito' ? incFavoritesRef.current : favoritesRef.current;
        setTargetChannels((prev) => {
          const updated = prev.map((ch) => {
            const match = resultMap.get(ch.streamUrl);
            if (!match) return ch;
            return {
              ...ch,
              status: match.status,
              latencyMs: match.latencyMs,
              statusReason: match.reason,
              lastCheckedAt: now,
            };
          });
          const { unique, removed } = dedupeChannels(updated, activeFavs);
          setTargetPlaylists((pls) => recomputePlaylistCounts(pls, unique));
          onProgress({
            active: true,
            phase: 'probing',
            label:
              removed > 0
                ? `Checking streams… ${workingUnique} working · ${removed} duplicates removed`
                : `Checking streams… ${workingUnique} working so far`,
            checked: Math.min(checked, total),
            total,
            workingFound: workingUnique,
          });
          return unique;
        });
      };

      // Run 2 batches in parallel for snappy first-launch scanning
      let cursor = 0;
      const worker = async () => {
        while (cursor < batches.length) {
          if (cancelScanRef.current[scope]) return;
          const idx = cursor++;
          const batch = batches[idx];
          try {
            const res = await fetch('/api/probe-batch', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({ items: batch }),
            });
            if (!res.ok) {
              applyResults(batch.map((b) => ({ url: b.url, status: 'offline', latencyMs: null, reason: 'Probe request failed' })));
              continue;
            }
            const data = (await res.json()) as {
              results?: Array<{
                url: string;
                status: 'working' | 'offline' | 'restricted';
                latencyMs: number | null;
                reason?: string;
              }>;
            };
            applyResults(data.results ?? []);
          } catch {
            applyResults(batch.map((b) => ({ url: b.url, status: 'offline', latencyMs: null, reason: 'Network error' })));
          }
        }
      };

      await Promise.all([worker(), worker()]);
    },
    [favorites, incFavorites]
  );

  const scanScopePlaylists = useCallback(
    async (scope: PlaylistScope, overridePlaylists?: IptvPlaylist[], onlyIds?: Set<string>) => {
      cancelScanRef.current[scope] = false;
      const setProgress = scope === 'incognito' ? setIncScanProgress : setScanProgress;
      const setTargetPlaylists = scope === 'incognito' ? setIncPlaylists : setPlaylists;
      const setTargetChannels = scope === 'incognito' ? setIncChannels : setChannels;
      const sourcePlaylists = overridePlaylists ?? (scope === 'incognito' ? incPlaylists : playlists);
      const targets = sourcePlaylists.filter((p) => p.enabled && (!onlyIds || onlyIds.has(p.id)));

      if (targets.length === 0) {
        setProgress(IDLE_PROGRESS);
        return;
      }

      setProgress({
        active: true,
        phase: 'playlists',
        label: `Loading ${targets.length} playlist${targets.length > 1 ? 's' : ''}...`,
        checked: 0,
        total: targets.length,
        workingFound: 0,
      });

      const currentChannels = scope === 'incognito' ? incChannels : channels;
      const newByPlaylist = new Map<string, IptvChannel[]>();
      const epgUrlsToFetch: string[] = [];

      let loadedCount = 0;
      await Promise.all(
        targets.map(async (pl) => {
          if (pl.sourceType === 'file' || !pl.url) {
            // Uploaded file playlists already store their channels locally
            const existing = currentChannels.filter((c) => c.playlistId === pl.id);
            newByPlaylist.set(pl.id, existing);
            if (pl.epgUrl) epgUrlsToFetch.push(pl.epgUrl);
            if (pl.detectedEpgUrls?.length) epgUrlsToFetch.push(...pl.detectedEpgUrls);
            loadedCount++;
            setProgress((p) => ({ ...p, checked: loadedCount }));
            return;
          }

          try {
            const res = await fetch('/api/parse-m3u', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({ url: pl.url }),
            });
            const data = (await res.json()) as {
              channels?: RawParsedChannel[];
              epgUrls?: string[];
              error?: string;
            };
            if (!res.ok || !Array.isArray(data.channels)) {
              setTargetPlaylists((prev) =>
                prev.map((item) =>
                  item.id === pl.id
                    ? { ...item, lastScannedAt: Date.now(), lastError: data.error ?? 'Could not load playlist.' }
                    : item
                )
              );
              return;
            }

            const detectedEpg = data.epgUrls ?? [];
            const mapped: IptvChannel[] = data.channels.map((raw) => ({
              id: makeChannelId(pl.id, raw.streamUrl, raw.name),
              playlistId: pl.id,
              playlistName: pl.name,
              scope,
              name: raw.name,
              category: raw.category || 'General',
              logoUrl: raw.logoUrl,
              tvgId: raw.tvgId,
              tvgName: raw.tvgName,
              language: raw.language,
              country: raw.country,
              streamUrl: raw.streamUrl,
              httpReferrer: raw.httpReferrer,
              userAgent: raw.userAgent,
              status: 'untested',
              latencyMs: null,
            }));

            newByPlaylist.set(pl.id, mapped);
            if (pl.epgUrl) epgUrlsToFetch.push(pl.epgUrl);
            if (detectedEpg.length) epgUrlsToFetch.push(...detectedEpg);

            setTargetPlaylists((prev) =>
              prev.map((item) =>
                item.id === pl.id
                  ? {
                      ...item,
                      detectedEpgUrls: detectedEpg.length ? detectedEpg : item.detectedEpgUrls,
                      lastScannedAt: Date.now(),
                      lastError: undefined,
                    }
                  : item
              )
            );
          } catch {
            setTargetPlaylists((prev) =>
              prev.map((item) =>
                item.id === pl.id
                  ? { ...item, lastScannedAt: Date.now(), lastError: 'Network error while fetching playlist.' }
                  : item
              )
            );
          } finally {
            loadedCount++;
            setProgress((p) => ({ ...p, checked: loadedCount }));
          }
        })
      );

      // Merge fresh playlist channels while preserving untouched playlists (and preserving previous status on file playlists)
      const replacedIds = new Set(newByPlaylist.keys());
      const mergedChannels = [
        ...currentChannels.filter((c) => !replacedIds.has(c.playlistId)),
        ...Array.from(newByPlaylist.values()).flat(),
      ];

      // Preserve prior status briefly while re-probing and NEVER drop favorited channels even if missing/offline
      const activeFavs = scope === 'incognito' ? incFavoritesRef.current : favoritesRef.current;
      const activeFavSet = new Set(activeFavs);
      const activeSnapshots = scope === 'incognito' ? incFavoriteSnapshotsRef.current : favoriteSnapshotsRef.current;
      const prevStatusByUrl = new Map(currentChannels.map((c) => [c.streamUrl, c]));
      const hydrated = mergedChannels.map((c) => {
        if (!replacedIds.has(c.playlistId)) return c;
        const old = prevStatusByUrl.get(c.streamUrl);
        return old && old.status === 'working'
          ? { ...c, status: old.status, latencyMs: old.latencyMs, lastCheckedAt: old.lastCheckedAt }
          : c;
      });
      const hydratedIds = new Set(hydrated.map((c) => c.id));
      const preservedFavs: IptvChannel[] = [];
      for (const favId of activeFavSet) {
        if (hydratedIds.has(favId)) continue;
        const fromPrev = currentChannels.find((c) => c.id === favId);
        const fromSnap = activeSnapshots[favId];
        const kept = fromPrev ?? fromSnap;
        if (kept) {
          preservedFavs.push(kept);
          hydratedIds.add(favId);
        }
      }
      const { unique: deduped } = dedupeChannels([...hydrated, ...preservedFavs], activeFavs);

      setTargetChannels(deduped);
      setTargetPlaylists((prev) => recomputePlaylistCounts(prev, deduped));

      // Fetch EPG feeds in the background so probing starts right away
      if (epgUrlsToFetch.length > 0) {
        void fetchEpgUrls(epgUrlsToFetch, scope);
      }

      const toProbe = deduped.filter((c) => replacedIds.has(c.playlistId));
      await probeChannels(toProbe, scope, setProgress);
      if (scope === 'standard' && !onlyIds) {
        setLastScanAt(Date.now());
      }
      setProgress(IDLE_PROGRESS);
    },
    [channels, favorites, fetchEpgUrls, incChannels, incFavorites, incPlaylists, playlists, probeChannels]
  );

  // Hydrate full channel/EPG cache from IndexedDB on boot & run scheduled auto-scan without false empty launch
  useEffect(() => {
    if (bootScannedRef.current) return;
    bootScannedRef.current = true;
    let cancelled = false;

    const finishBoot = async () => {
      // Phase 1: Hydrate standard catalog first so Home paints immediately
      const idbStd = await idbGet<IptvChannel[]>('channels_std');
      if (cancelled) return;

      let loadedChannels = channels;
      if (Array.isArray(idbStd) && idbStd.length > 0) {
        if (channels.length === 0) {
          loadedChannels = idbStd;
          setChannels(idbStd);
          setPlaylists((pls) => recomputePlaylistCounts(pls, idbStd));
        } else if (idbStd.length > channels.length) {
          const seen = new Set(channels.map((c) => c.id));
          const merged = [...channels, ...idbStd.filter((c) => !seen.has(c.id))];
          loadedChannels = merged;
          setChannels(merged);
          setPlaylists((pls) => recomputePlaylistCounts(pls, merged));
        }
      }

      setIsBootLoading(false);

      // Phase 2: Hydrate EPG and Profile 2 caches lazily in the background
      void (async () => {
        const [idbInc, idbEpgStd, idbEpgInc] = await Promise.all([
          idbGet<IptvChannel[]>('channels_inc'),
          idbGet<EpgMap>('epg_std'),
          idbGet<EpgMap>('epg_inc'),
        ]);
        if (cancelled) return;

        if (Array.isArray(idbInc) && idbInc.length > 0) {
          setIncChannels((prev) => {
            if (prev.length === 0) return idbInc;
            if (idbInc.length > prev.length) {
              const seen = new Set(prev.map((c) => c.id));
              return [...prev, ...idbInc.filter((c) => !seen.has(c.id))];
            }
            return prev;
          });
        }

        if (idbEpgStd && Object.keys(idbEpgStd).length > 0) {
          setEpgMap((prev) => (Object.keys(prev).length === 0 ? idbEpgStd : { ...idbEpgStd, ...prev }));
        }
        if (idbEpgInc && Object.keys(idbEpgInc).length > 0) {
          setIncEpgMap((prev) => (Object.keys(prev).length === 0 ? idbEpgInc : { ...idbEpgInc, ...prev }));
        }
      })();

      const hasEnabled = playlists.some((p) => p.enabled);
      const hasWorkingData = loadedChannels.some((c) => c.status === 'working');
      if (hasWorkingData && lastScanAt === 0) {
        setLastScanAt(Date.now());
      }
      if (!hasEnabled) return;

      const intervalMs = Math.max(1, scanIntervalDays) * 86_400_000;
      const shouldScan =
        scanMode === 'on_launch' ||
        (scanMode === 'first_time' && lastScanAt === 0 && !hasWorkingData) ||
        (scanMode === 'every_n_days' && (lastScanAt === 0 || Date.now() - lastScanAt >= intervalMs));

      if (shouldScan) {
        window.setTimeout(() => {
          if (!cancelled) void scanScopePlaylists('standard', playlists);
        }, 120);
      }
    };

    void finishBoot();
    return () => {
      cancelled = true;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const cancelScan = useCallback((scope: PlaylistScope) => {
    cancelScanRef.current[scope] = true;
    if (scope === 'incognito') setIncScanProgress(IDLE_PROGRESS);
    else setScanProgress(IDLE_PROGRESS);
  }, []);

  const addPlaylistUrl = useCallback(
    async (
      scope: PlaylistScope,
      payload: { name: string; url: string; epgUrl?: string }
    ): Promise<{ ok: boolean; error?: string; addedCount?: number; skippedCount?: number }> => {
      const extracted = extractPlaylistLinks(payload.url, payload.name);
      if (extracted.length === 0) {
        return { ok: false, error: 'Enter one or more valid http:// or https:// playlist links.' };
      }

      const setter = scope === 'incognito' ? setIncPlaylists : setPlaylists;
      const current = scope === 'incognito' ? incPlaylists : playlists;
      const existingUrlSet = new Set(
        current
          .filter((p) => p.sourceType === 'url' && p.url)
          .map((p) => normalizeStreamUrl(p.url))
      );

      const epgUrlClean =
        payload.epgUrl?.trim() && isValidHttpUrl(payload.epgUrl.trim())
          ? payload.epgUrl.trim()
          : undefined;
      const now = Date.now();
      const newPlaylists: IptvPlaylist[] = [];
      let skippedCount = 0;

      for (const item of extracted) {
        const norm = normalizeStreamUrl(item.url);
        if (existingUrlSet.has(norm)) {
          skippedCount++;
          continue;
        }
        existingUrlSet.add(norm);
        const idx = newPlaylists.length;
        newPlaylists.push({
          id: `pl-${scope}-${now}-${idx}`,
          name: item.name || `Custom Playlist ${idx + 1}`,
          url: item.url,
          sourceType: 'url',
          scope,
          enabled: true,
          epgUrl: epgUrlClean,
          detectedEpgUrls: [],
          channelCount: 0,
          workingCount: 0,
          offlineCount: 0,
          restrictedCount: 0,
        });
      }

      if (newPlaylists.length === 0) {
        return {
          ok: false,
          error: 'All pasted playlist links are already in your playlist list.',
        };
      }

      const next = [...newPlaylists, ...current];
      setter(next);
      void scanScopePlaylists(
        scope,
        next,
        new Set(newPlaylists.map((p) => p.id))
      );
      return { ok: true, addedCount: newPlaylists.length, skippedCount };
    },
    [incPlaylists, playlists, scanScopePlaylists]
  );

  const addPlaylistFiles = useCallback(
    async (
      scope: PlaylistScope,
      items: Array<{ name: string; fileName: string; rawText: string; epgUrl?: string }>
    ): Promise<{
      ok: boolean;
      error?: string;
      count?: number;
      filesAdded?: number;
      failedFiles?: string[];
    }> => {
      if (items.length === 0) {
        return { ok: false, error: 'Select one or more playlist files.' };
      }
      const now = Date.now();
      const parsedEntries = await Promise.all(
        items.map(async (payload, idx) => {
          try {
            const res = await fetch('/api/parse-m3u', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({ rawText: payload.rawText }),
            });
            const data = (await res.json()) as {
              channels?: RawParsedChannel[];
              epgUrls?: string[];
              error?: string;
            };
            if (!res.ok || !Array.isArray(data.channels) || data.channels.length === 0) {
              return { ok: false as const, fileName: payload.fileName, error: data.error };
            }
            const plId = `pl-${scope}-file-${now}-${idx}`;
            const defaultName = payload.fileName.replace(/\.(m3u8?|txt)$/i, '') || 'Uploaded Playlist';
            const custom = payload.name.trim();
            const plName =
              items.length === 1
                ? custom || defaultName
                : custom
                ? `${custom} · ${defaultName}`
                : defaultName;
            const epgUrlClean =
              payload.epgUrl?.trim() && isValidHttpUrl(payload.epgUrl.trim())
                ? payload.epgUrl.trim()
                : undefined;
            const playlist: IptvPlaylist = {
              id: plId,
              name: plName,
              url: '',
              sourceType: 'file',
              fileName: payload.fileName,
              scope,
              enabled: true,
              epgUrl: epgUrlClean,
              detectedEpgUrls: data.epgUrls ?? [],
              lastScannedAt: now,
              channelCount: data.channels.length,
              workingCount: 0,
              offlineCount: 0,
              restrictedCount: 0,
            };
            const mapped: IptvChannel[] = data.channels.map((raw) => ({
              id: makeChannelId(plId, raw.streamUrl, raw.name),
              playlistId: plId,
              playlistName: plName,
              scope,
              name: raw.name,
              category: raw.category || 'General',
              logoUrl: raw.logoUrl,
              tvgId: raw.tvgId,
              tvgName: raw.tvgName,
              language: raw.language,
              country: raw.country,
              streamUrl: raw.streamUrl,
              httpReferrer: raw.httpReferrer,
              userAgent: raw.userAgent,
              status: 'untested',
              latencyMs: null,
            }));
            return { ok: true as const, playlist, mapped };
          } catch {
            return { ok: false as const, fileName: payload.fileName, error: 'Failed to read playlist file.' };
          }
        })
      );

      const validPlaylists: IptvPlaylist[] = [];
      const allMapped: IptvChannel[] = [];
      const failedFiles: string[] = [];
      const epgUrlsToFetch: string[] = [];

      for (const entry of parsedEntries) {
        if (!entry.ok) {
          failedFiles.push(entry.fileName);
          continue;
        }
        validPlaylists.push(entry.playlist);
        allMapped.push(...entry.mapped);
        if (entry.playlist.epgUrl) epgUrlsToFetch.push(entry.playlist.epgUrl);
        if (entry.playlist.detectedEpgUrls.length) {
          epgUrlsToFetch.push(...entry.playlist.detectedEpgUrls);
        }
      }

      if (validPlaylists.length === 0) {
        return {
          ok: false,
          error:
            items.length === 1
              ? 'No valid IPTV stream URLs found in this file.'
              : 'No valid IPTV stream URLs found in the selected files.',
        };
      }

      if (scope === 'incognito') {
        setIncPlaylists((prev) => [...validPlaylists, ...prev]);
        setIncChannels((prev) => [...prev, ...allMapped]);
        if (epgUrlsToFetch.length > 0) {
          void fetchEpgUrls(epgUrlsToFetch, 'incognito');
        }
        void probeChannels(allMapped, 'incognito', setIncScanProgress).then(() =>
          setIncScanProgress(IDLE_PROGRESS)
        );
      } else {
        setPlaylists((prev) => [...validPlaylists, ...prev]);
        setChannels((prev) => [...prev, ...allMapped]);
        if (epgUrlsToFetch.length > 0) {
          void fetchEpgUrls(epgUrlsToFetch, 'standard');
        }
        void probeChannels(allMapped, 'standard', setScanProgress).then(() =>
          setScanProgress(IDLE_PROGRESS)
        );
      }

      return {
        ok: true,
        count: allMapped.length,
        filesAdded: validPlaylists.length,
        failedFiles,
      };
    },
    [fetchEpgUrls, probeChannels]
  );

  const addPlaylistFile = useCallback(
    async (
      scope: PlaylistScope,
      payload: { name: string; fileName: string; rawText: string; epgUrl?: string }
    ): Promise<{ ok: boolean; error?: string; count?: number }> => {
      const res = await addPlaylistFiles(scope, [payload]);
      return { ok: res.ok, error: res.error, count: res.count };
    },
    [addPlaylistFiles]
  );

  const updatePlaylist = useCallback(
    (scope: PlaylistScope, id: string, patch: { name?: string; url?: string; epgUrl?: string; enabled?: boolean }) => {
      const setTargetPlaylists = scope === 'incognito' ? setIncPlaylists : setPlaylists;
      const setTargetChannels = scope === 'incognito' ? setIncChannels : setChannels;
      setTargetPlaylists((prev) =>
        prev.map((p) => {
          if (p.id !== id) return p;
          return {
            ...p,
            name: patch.name !== undefined ? patch.name.trim() || p.name : p.name,
            url: patch.url !== undefined ? patch.url.trim() : p.url,
            epgUrl: patch.epgUrl !== undefined ? patch.epgUrl.trim() || undefined : p.epgUrl,
            enabled: patch.enabled !== undefined ? patch.enabled : p.enabled,
          };
        })
      );
      if (patch.name !== undefined) {
        const cleanName = patch.name.trim();
        if (cleanName) {
          setTargetChannels((prev) =>
            prev.map((c) => (c.playlistId === id ? { ...c, playlistName: cleanName } : c))
          );
        }
      }
    },
    []
  );

  const deletePlaylist = useCallback((scope: PlaylistScope, id: string) => {
    if (scope === 'incognito') {
      setIncPlaylists((prev) => prev.filter((p) => p.id !== id));
      setIncChannels((prev) => prev.filter((c) => c.playlistId !== id));
    } else {
      setPlaylists((prev) => prev.filter((p) => p.id !== id));
      setChannels((prev) => prev.filter((c) => c.playlistId !== id));
    }
  }, []);

  const retestSingleChannel = useCallback(async (scope: PlaylistScope, channel: IptvChannel) => {
    const setTargetChannels = scope === 'incognito' ? setIncChannels : setChannels;
    const setTargetPlaylists = scope === 'incognito' ? setIncPlaylists : setPlaylists;
    try {
      const res = await fetch('/api/probe-batch', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          items: [{ url: channel.streamUrl, httpReferrer: channel.httpReferrer, userAgent: channel.userAgent }],
        }),
      });
      if (!res.ok) return;
      const data = (await res.json()) as {
        results?: Array<{ url: string; status: 'working' | 'offline' | 'restricted'; latencyMs: number | null; reason?: string }>;
      };
      const match = data.results?.[0];
      if (!match) return;
      setTargetChannels((prev) => {
        const updated = prev.map((c) =>
          c.id === channel.id
            ? { ...c, status: match.status, latencyMs: match.latencyMs, statusReason: match.reason, lastCheckedAt: Date.now() }
            : c
        );
        setTargetPlaylists((pls) => recomputePlaylistCounts(pls, updated));
        return updated;
      });
    } catch {
      // Ignore
    }
  }, []);

  const toggleFavorite = useCallback(
    (scope: PlaylistScope, channelId: string) => {
      const setter = scope === 'incognito' ? setIncFavorites : setFavorites;
      const setSnapshots = scope === 'incognito' ? setIncFavoriteSnapshots : setFavoriteSnapshots;
      const sourceChannels = scope === 'incognito' ? incChannels : channels;
      const existingList = scope === 'incognito' ? incFavoritesRef.current : favoritesRef.current;
      const removing = existingList.includes(channelId);
      if (removing) {
        setter((prev) => prev.filter((id) => id !== channelId));
        setSnapshots((prev) => {
          if (!(channelId in prev)) return prev;
          const next = { ...prev };
          delete next[channelId];
          return next;
        });
      } else {
        const ch = sourceChannels.find((c) => c.id === channelId);
        if (ch) {
          setSnapshots((prev) => ({ ...prev, [channelId]: ch }));
        }
        setter((prev) => (prev.includes(channelId) ? prev : [channelId, ...prev]));
      }
    },
    [channels, incChannels]
  );

  const recordWatch = useCallback((scope: PlaylistScope, channelId: string) => {
    const setRecent = scope === 'incognito' ? setIncRecentIds : setRecentIds;
    const setCounts = scope === 'incognito' ? setIncWatchCounts : setWatchCounts;
    setRecent((prev) => [channelId, ...prev.filter((id) => id !== channelId)].slice(0, MAX_RECENT_DISPLAY));
    setCounts((prev) => ({ ...prev, [channelId]: (prev[channelId] ?? 0) + 1 }));
  }, []);

  const removeFromRecent = useCallback((scope: PlaylistScope, channelId: string) => {
    const setRecent = scope === 'incognito' ? setIncRecentIds : setRecentIds;
    setRecent((prev) => prev.filter((id) => id !== channelId));
  }, []);

  const removeFromFrequent = useCallback((scope: PlaylistScope, channelId: string) => {
    const setCounts = scope === 'incognito' ? setIncWatchCounts : setWatchCounts;
    setCounts((prev) => {
      if (!(channelId in prev)) return prev;
      const next = { ...prev };
      delete next[channelId];
      return next;
    });
  }, []);

  const hideChannel = useCallback(
    (scope: PlaylistScope, channelId: string) => {
      const sourceChannels = scope === 'incognito' ? incChannels : channels;
      const sourceFavSnaps =
        scope === 'incognito' ? incFavoriteSnapshotsRef.current : favoriteSnapshotsRef.current;
      const targetCh = sourceChannels.find((c) => c.id === channelId) ?? sourceFavSnaps[channelId];

      if (scope === 'incognito') {
        setIncHiddenIds((prev) => (prev.includes(channelId) ? prev : [channelId, ...prev]));
        if (targetCh) {
          setIncHiddenSnapshots((prev) => ({ ...prev, [channelId]: targetCh }));
        }
        setIncFavorites((prev) => prev.filter((id) => id !== channelId));
        setIncFavoriteSnapshots((prev) => {
          if (!(channelId in prev)) return prev;
          const next = { ...prev };
          delete next[channelId];
          return next;
        });
        setIncRecentIds((prev) => prev.filter((id) => id !== channelId));
        setIncWatchCounts((prev) => {
          if (!(channelId in prev)) return prev;
          const next = { ...prev };
          delete next[channelId];
          return next;
        });
      } else {
        setHiddenIds((prev) => (prev.includes(channelId) ? prev : [channelId, ...prev]));
        if (targetCh) {
          setHiddenSnapshots((prev) => ({ ...prev, [channelId]: targetCh }));
        }
        setFavorites((prev) => prev.filter((id) => id !== channelId));
        setFavoriteSnapshots((prev) => {
          if (!(channelId in prev)) return prev;
          const next = { ...prev };
          delete next[channelId];
          return next;
        });
        setRecentIds((prev) => prev.filter((id) => id !== channelId));
        setWatchCounts((prev) => {
          if (!(channelId in prev)) return prev;
          const next = { ...prev };
          delete next[channelId];
          return next;
        });
      }
    },
    [channels, incChannels]
  );

  const unhideChannel = useCallback(
    (scope: PlaylistScope, channelId: string) => {
      const sourceChannels = scope === 'incognito' ? incChannels : channels;
      const snaps = scope === 'incognito' ? incHiddenSnapshotsRef.current : hiddenSnapshotsRef.current;
      const target = sourceChannels.find((c) => c.id === channelId) ?? snaps[channelId];
      const normUrl = target ? normalizeStreamUrl(target.streamUrl) : '';

      const matchesRemoved = (id: string, snap?: IptvChannel) => {
        if (id === channelId) return true;
        if (normUrl && snap && normalizeStreamUrl(snap.streamUrl) === normUrl) return true;
        if (normUrl) {
          const ch = sourceChannels.find((c) => c.id === id);
          if (ch && normalizeStreamUrl(ch.streamUrl) === normUrl) return true;
        }
        return false;
      };

      if (scope === 'incognito') {
        setIncHiddenIds((prev) => prev.filter((id) => !matchesRemoved(id, incHiddenSnapshotsRef.current[id])));
        setIncHiddenSnapshots((prev) => {
          const next = { ...prev };
          for (const id of Object.keys(next)) {
            if (matchesRemoved(id, next[id])) delete next[id];
          }
          return next;
        });
      } else {
        setHiddenIds((prev) => prev.filter((id) => !matchesRemoved(id, hiddenSnapshotsRef.current[id])));
        setHiddenSnapshots((prev) => {
          const next = { ...prev };
          for (const id of Object.keys(next)) {
            if (matchesRemoved(id, next[id])) delete next[id];
          }
          return next;
        });
      }
    },
    [channels, incChannels]
  );

  const restoreAllHidden = useCallback((scope: PlaylistScope) => {
    if (scope === 'incognito') {
      setIncHiddenIds([]);
      setIncHiddenSnapshots({});
    } else {
      setHiddenIds([]);
      setHiddenSnapshots({});
    }
  }, []);

  const toggleLanguage = useCallback((lang: string) => {
    writeJson(STORAGE.languagesConfigured, true);
    writeJson(STORAGE.languagesSentinelV2, true);
    setSelectedLanguages((prev) => {
      if (prev.includes(ALL_LANGUAGES_SENTINEL)) {
        return [lang];
      }
      return prev.includes(lang) ? prev.filter((l) => l !== lang) : [...prev, lang];
    });
  }, []);

  const clearLanguages = useCallback(() => {
    writeJson(STORAGE.languagesConfigured, true);
    writeJson(STORAGE.languagesSentinelV2, true);
    setSelectedLanguages([ALL_LANGUAGES_SENTINEL]);
  }, []);

  const turnAllLanguagesOff = useCallback(() => {
    writeJson(STORAGE.languagesConfigured, true);
    writeJson(STORAGE.languagesSentinelV2, true);
    setSelectedLanguages([]);
  }, []);

  const refreshAllEpg = useCallback(
    async (scope: PlaylistScope) => {
      const pls = scope === 'incognito' ? incPlaylists : playlists;
      const urls = pls
        .filter((p) => p.enabled)
        .flatMap((p) => [p.epgUrl ?? '', ...(p.detectedEpgUrls ?? [])])
        .filter(Boolean);
      await fetchEpgUrls(urls, scope);
    },
    [fetchEpgUrls, incPlaylists, playlists]
  );

  const resetDefaultPlaylists = useCallback(() => {
    setPlaylists(DEFAULT_PLAYLISTS);
    setChannels([]);
    setEpgMap({});
    void scanScopePlaylists('standard', DEFAULT_PLAYLISTS);
  }, [scanScopePlaylists]);

  const setIncognitoPin = useCallback(async (pin: string | null) => {
    if (!pin || pin.trim().length === 0) {
      setIncPinHash(null);
      setIncUnlocked(true);
      return;
    }
    const hash = await sha256Hex(pin.trim());
    setIncPinHash(hash);
    setIncUnlocked(true);
  }, []);

  const verifyIncognitoPin = useCallback(
    async (pin: string): Promise<boolean> => {
      if (!incPinHash) {
        setIncUnlocked(true);
        return true;
      }
      const hash = await sha256Hex(pin.trim());
      const ok = hash === incPinHash;
      if (ok) setIncUnlocked(true);
      return ok;
    },
    [incPinHash]
  );

  const lockIncognito = useCallback(() => {
    setIncUnlocked(false);
  }, []);

  const clearIncognitoAll = useCallback(() => {
    setIncPlaylists([]);
    setIncChannels([]);
    setIncFavorites([]);
    setIncFavoriteSnapshots({});
    setIncRecentIds([]);
    setIncWatchCounts({});
    setIncChannelSyncOffsets({});
    setIncHiddenIds([]);
    setIncHiddenSnapshots({});
    setIncEpgMap({});
    setIncPinHash(null);
    setIncUnlocked(false);
    try {
      localStorage.removeItem(STORAGE.incEpg);
      localStorage.removeItem(STORAGE.incChannelSyncOffsets);
    } catch {
      // Ignore
    }
  }, []);

  const setChannelSyncOffset = useCallback((scope: PlaylistScope, channelId: string, offsetMs: number) => {
    if (!channelId) return;
    const clamped = Number.isFinite(offsetMs) ? Math.max(-2000, Math.min(2000, Math.round(offsetMs))) : 0;
    const setter = scope === 'incognito' ? setIncChannelSyncOffsets : setChannelSyncOffsets;
    setter((prev) => {
      const next = { ...prev };
      if (clamped === 0) {
        if (!(channelId in next)) return prev;
        delete next[channelId];
      } else {
        if (next[channelId] === clamped) return prev;
        next[channelId] = clamped;
      }
      return next;
    });
  }, []);

  const createProfile2 = useCallback((name: string) => {
    const clean = name.trim() || 'Profile 2';
    setProfile2Name(clean);
    setProfile2Enabled(true);
    setProfile2LastUsedAt(Date.now());
    setIncUnlocked(true);
  }, []);

  const renameProfile2 = useCallback((name: string) => {
    const clean = name.trim();
    if (clean) setProfile2Name(clean);
  }, []);

  const touchProfile2Used = useCallback(() => {
    setProfile2LastUsedAt(Date.now());
  }, []);

  const deleteProfile2 = useCallback(() => {
    clearIncognitoAll();
    setProfile2Enabled(false);
    setProfile2Name('Profile 2');
    setProfile2AutoDeleteDays(0);
    setProfile2LastUsedAt(0);
  }, [clearIncognitoAll]);

  // Automatically delete the 2nd profile if unused beyond the chosen number of days
  useEffect(() => {
    if (!profile2Enabled || profile2AutoDeleteDays <= 0 || profile2LastUsedAt <= 0) return;
    const maxIdleMs = profile2AutoDeleteDays * 24 * 60 * 60 * 1000;
    if (nowTick - profile2LastUsedAt >= maxIdleMs) {
      deleteProfile2();
    }
  }, [deleteProfile2, nowTick, profile2AutoDeleteDays, profile2Enabled, profile2LastUsedAt]);

  const hiddenSet = useMemo(() => new Set(hiddenIds), [hiddenIds]);
  const hiddenStreamUrlSet = useMemo(() => {
    const urls = new Set<string>();
    for (const id of hiddenIds) {
      const snap = hiddenSnapshots[id];
      if (snap?.streamUrl) urls.add(normalizeStreamUrl(snap.streamUrl));
    }
    for (const ch of channels) {
      if (hiddenSet.has(ch.id) && ch.streamUrl) {
        urls.add(normalizeStreamUrl(ch.streamUrl));
      }
    }
    return urls;
  }, [channels, hiddenIds, hiddenSet, hiddenSnapshots]);
  const incHiddenSet = useMemo(() => new Set(incHiddenIds), [incHiddenIds]);
  const incHiddenStreamUrlSet = useMemo(() => {
    const urls = new Set<string>();
    for (const id of incHiddenIds) {
      const snap = incHiddenSnapshots[id];
      if (snap?.streamUrl) urls.add(normalizeStreamUrl(snap.streamUrl));
    }
    for (const ch of incChannels) {
      if (incHiddenSet.has(ch.id) && ch.streamUrl) {
        urls.add(normalizeStreamUrl(ch.streamUrl));
      }
    }
    return urls;
  }, [incChannels, incHiddenIds, incHiddenSet, incHiddenSnapshots]);
  const selectedLangSet = useMemo(() => new Set(selectedLanguages), [selectedLanguages]);
  const disabledCategorySet = useMemo(
    () => new Set(disabledCategories.map((c) => c.trim().toLowerCase())),
    [disabledCategories]
  );

  const visibleStandard = useMemo(
    () => channels.filter((c) => !hiddenSet.has(c.id) && !hiddenStreamUrlSet.has(normalizeStreamUrl(c.streamUrl))),
    [channels, hiddenSet, hiddenStreamUrlSet]
  );

  const allWorkingStandard = useMemo(
    () =>
      visibleStandard
        .filter((c) => c.status === 'working')
        .sort((a, b) => (a.latencyMs ?? 99999) - (b.latencyMs ?? 99999)),
    [visibleStandard]
  );

  const catalogPool = useMemo(
    () => (allWorkingStandard.length > 0 ? allWorkingStandard : visibleStandard),
    [allWorkingStandard, visibleStandard]
  );

  const isAllLanguagesSelected = useMemo(
    () => selectedLangSet.has(ALL_LANGUAGES_SENTINEL),
    [selectedLangSet]
  );

  const matchesLanguage = useCallback(
    (ch: IptvChannel) => {
      if (selectedLangSet.has(ALL_LANGUAGES_SENTINEL)) return true;
      if (selectedLangSet.size === 0) return false;
      return selectedLangSet.has(inferChannelLanguage(ch));
    },
    [selectedLangSet]
  );

  const matchesCategoryFilter = useCallback(
    (ch: IptvChannel) => {
      if (disabledCategorySet.size === 0) return true;
      const key = (ch.category || '').trim().toLowerCase() || 'other';
      return !disabledCategorySet.has(key);
    },
    [disabledCategorySet]
  );

  const baseLanguages = useMemo(() => getAvailableLanguages(catalogPool), [catalogPool]);
  const baseCategories = useMemo(() => getAvailableCategories(catalogPool), [catalogPool]);

  const disableAllCategories = useCallback(() => {
    const allKeys = Array.from(
      new Set(baseCategories.map((c) => c.name.trim().toLowerCase() || 'other'))
    );
    setDisabledCategories(allKeys);
  }, [baseCategories]);

  // Language counts reflect active Categories (drop to 0 if all categories are OFF)
  const categoryFilteredCatalog = useMemo(
    () => catalogPool.filter(matchesCategoryFilter),
    [catalogPool, matchesCategoryFilter]
  );

  const availableLanguages = useMemo(() => {
    const counts = new Map<string, number>();
    for (const ch of categoryFilteredCatalog) {
      const lang = inferChannelLanguage(ch);
      counts.set(lang, (counts.get(lang) ?? 0) + 1);
    }
    return baseLanguages.map((item) => ({ name: item.name, count: counts.get(item.name) ?? 0 }));
  }, [baseLanguages, categoryFilteredCatalog]);

  // Category counts reflect active Languages (drop to 0 if all languages are OFF)
  const languageFilteredCatalog = useMemo(
    () => catalogPool.filter(matchesLanguage),
    [catalogPool, matchesLanguage]
  );

  const availableCategories = useMemo(() => {
    const counts = new Map<string, number>();
    for (const ch of languageFilteredCatalog) {
      const key = (ch.category || '').trim().toLowerCase() || 'other';
      counts.set(key, (counts.get(key) ?? 0) + 1);
    }
    return baseCategories.map((item) => {
      const key = item.name.trim().toLowerCase() || 'other';
      return { name: item.name, count: counts.get(key) ?? 0 };
    });
  }, [baseCategories, languageFilteredCatalog]);

  const otherLanguageBreakdown = useMemo(() => {
    const pool = categoryFilteredCatalog.filter((c) => inferChannelLanguage(c) === 'Other');
    return getAvailableCategories(pool).slice(0, 6);
  }, [categoryFilteredCatalog]);

  const workingChannels = useMemo(
    () => allWorkingStandard.filter((c) => matchesLanguage(c) && matchesCategoryFilter(c)),
    [allWorkingStandard, matchesCategoryFilter, matchesLanguage]
  );

  const filteredOutByLanguage = useMemo(
    () => allWorkingStandard.filter((c) => !matchesLanguage(c)).length,
    [allWorkingStandard, matchesLanguage]
  );
  const filteredOutByCategory = useMemo(
    () => allWorkingStandard.filter((c) => matchesLanguage(c) && !matchesCategoryFilter(c)).length,
    [allWorkingStandard, matchesCategoryFilter, matchesLanguage]
  );

  const nonWorkingChannels = useMemo(
    () => channels.filter((c) => c.status !== 'working'),
    [channels]
  );
  const hiddenChannels = useMemo(() => {
    const out: IptvChannel[] = [];
    const seenIds = new Set<string>();
    const seenUrls = new Set<string>();
    for (const ch of channels) {
      if (hiddenSet.has(ch.id) || hiddenStreamUrlSet.has(normalizeStreamUrl(ch.streamUrl))) {
        seenIds.add(ch.id);
        if (ch.streamUrl) seenUrls.add(normalizeStreamUrl(ch.streamUrl));
        out.push(ch);
      }
    }
    for (const id of hiddenIds) {
      if (seenIds.has(id)) continue;
      const snap = hiddenSnapshots[id];
      if (snap) {
        const norm = snap.streamUrl ? normalizeStreamUrl(snap.streamUrl) : '';
        if (norm && seenUrls.has(norm)) continue;
        seenIds.add(id);
        if (norm) seenUrls.add(norm);
        out.push(snap);
      }
    }
    return out;
  }, [channels, hiddenIds, hiddenSet, hiddenSnapshots, hiddenStreamUrlSet]);
  const favoriteChannels = useMemo(() => {
    const byId = new Map(channels.map((c) => [c.id, c]));
    const out: IptvChannel[] = [];
    const seen = new Set<string>();
    // Preserve Favorites order and include saved snapshots even if the server is offline or removed the channel
    for (const id of favorites) {
      if (hiddenSet.has(id) || seen.has(id)) continue;
      const ch = byId.get(id) ?? favoriteSnapshots[id];
      if (ch && !hiddenStreamUrlSet.has(normalizeStreamUrl(ch.streamUrl))) {
        out.push(ch);
        seen.add(id);
      }
    }
    return out;
  }, [channels, favoriteSnapshots, favorites, hiddenSet, hiddenStreamUrlSet]);

  const frequentChannels = useMemo(() => {
    const byId = new Map(channels.map((c) => [c.id, c]));
    return Object.entries(watchCounts)
      .filter(([, count]) => count > 0)
      .sort((a, b) => b[1] - a[1])
      .map(([id]) => byId.get(id))
      .filter(
        (c): c is IptvChannel =>
          c !== undefined &&
          c.status === 'working' &&
          !hiddenSet.has(c.id) &&
          !hiddenStreamUrlSet.has(normalizeStreamUrl(c.streamUrl)) &&
          matchesLanguage(c) &&
          matchesCategoryFilter(c)
      );
  }, [channels, hiddenSet, hiddenStreamUrlSet, matchesCategoryFilter, matchesLanguage, watchCounts]);

  const incWorkingChannels = useMemo(
    () =>
      incChannels
        .filter(
          (c) =>
            c.status === 'working' &&
            !incHiddenSet.has(c.id) &&
            !incHiddenStreamUrlSet.has(normalizeStreamUrl(c.streamUrl))
        )
        .sort((a, b) => (a.latencyMs ?? 99999) - (b.latencyMs ?? 99999)),
    [incChannels, incHiddenSet, incHiddenStreamUrlSet]
  );
  const incHiddenChannels = useMemo(() => {
    const out: IptvChannel[] = [];
    const seenIds = new Set<string>();
    const seenUrls = new Set<string>();
    for (const ch of incChannels) {
      if (incHiddenSet.has(ch.id) || incHiddenStreamUrlSet.has(normalizeStreamUrl(ch.streamUrl))) {
        seenIds.add(ch.id);
        if (ch.streamUrl) seenUrls.add(normalizeStreamUrl(ch.streamUrl));
        out.push(ch);
      }
    }
    for (const id of incHiddenIds) {
      if (seenIds.has(id)) continue;
      const snap = incHiddenSnapshots[id];
      if (snap) {
        const norm = snap.streamUrl ? normalizeStreamUrl(snap.streamUrl) : '';
        if (norm && seenUrls.has(norm)) continue;
        seenIds.add(id);
        if (norm) seenUrls.add(norm);
        out.push(snap);
      }
    }
    return out;
  }, [incChannels, incHiddenIds, incHiddenSet, incHiddenSnapshots, incHiddenStreamUrlSet]);
  const incFavoriteChannels = useMemo(() => {
    const byId = new Map(incChannels.map((c) => [c.id, c]));
    const out: IptvChannel[] = [];
    const seen = new Set<string>();
    for (const id of incFavorites) {
      if (incHiddenSet.has(id) || seen.has(id)) continue;
      const ch = byId.get(id) ?? incFavoriteSnapshots[id];
      if (ch && !incHiddenStreamUrlSet.has(normalizeStreamUrl(ch.streamUrl))) {
        out.push(ch);
        seen.add(id);
      }
    }
    return out;
  }, [incChannels, incFavoriteSnapshots, incFavorites, incHiddenSet, incHiddenStreamUrlSet]);

  const exportBackupData = useCallback(
    (scope: PlaylistScope = 'standard'): string => {
      if (scope === 'incognito') {
        return JSON.stringify(
          {
            app: 'IPTV',
            version: 1,
            exportedAt: Date.now(),
            favorites: incFavoriteChannels,
            hidden: incHiddenChannels,
          },
          null,
          2
        );
      }

      const filePlaylistIds = new Set(
        playlists.filter((p) => p.sourceType === 'file').map((p) => p.id)
      );
      const favSet = new Set(favorites);
      const stdChannelsForBackup = channels
        .filter((c) => c.status === 'working' || favSet.has(c.id) || filePlaylistIds.has(c.playlistId))
        .slice(0, 4000)
        .map(compactChannelForLocalStorage);

      const incFilePlaylistIds = new Set(
        incPlaylists.filter((p) => p.sourceType === 'file').map((p) => p.id)
      );
      const incFavSet = new Set(incFavorites);
      const incChannelsForBackup = incChannels
        .filter((c) => c.status === 'working' || incFavSet.has(c.id) || incFilePlaylistIds.has(c.playlistId))
        .slice(0, 2000)
        .map(compactChannelForLocalStorage);

      return JSON.stringify(
        {
          app: 'IPTV',
          version: 2,
          exportedAt: Date.now(),
          playlists,
          channels: stdChannelsForBackup,
          favorites: favoriteChannels,
          hidden: hiddenChannels,
          recentIds,
          watchCounts,
          channelSyncOffsets,
          lastScanAt,
          settings: {
            selectedLanguages,
            disabledCategories,
            disabledBrandGroups,
            sidebarPinned,
            scanMode,
            scanIntervalDays,
            thumbnailSize,
            maxLatencyMs,
            playerStep2Mode,
            playerStep3Mode,
            playerStep4Mode,
            playerControlsTimeoutSeconds,
            showHomeFavorites,
            showHomeFrequent,
            showHomeRecent,
            showHomeCategories,
            customBrandRowsEnabled,
            errorSkipSeconds,
            showSkipNowButton,
            showStayHereButton,
          },
          profile2: {
            enabled: profile2Enabled,
            name: profile2Name,
            autoDeleteDays: profile2AutoDeleteDays,
            lastUsedAt: profile2LastUsedAt,
            pinHash: incPinHash,
            playlists: incPlaylists,
            channels: incChannelsForBackup,
            favorites: incFavoriteChannels,
            hidden: incHiddenChannels,
            recentIds: incRecentIds,
            watchCounts: incWatchCounts,
            channelSyncOffsets: incChannelSyncOffsets,
          },
        },
        null,
        2
      );
    },
    [
      channelSyncOffsets,
      channels,
      customBrandRowsEnabled,
      disabledBrandGroups,
      disabledCategories,
      errorSkipSeconds,
      favoriteChannels,
      favorites,
      hiddenChannels,
      incChannelSyncOffsets,
      incChannels,
      incFavoriteChannels,
      incFavorites,
      incHiddenChannels,
      incPinHash,
      incPlaylists,
      incRecentIds,
      incWatchCounts,
      lastScanAt,
      maxLatencyMs,
      playerControlsTimeoutSeconds,
      playerStep2Mode,
      playerStep3Mode,
      playerStep4Mode,
      playlists,
      profile2AutoDeleteDays,
      profile2Enabled,
      profile2LastUsedAt,
      profile2Name,
      recentIds,
      scanIntervalDays,
      scanMode,
      selectedLanguages,
      showHomeCategories,
      showHomeFavorites,
      showHomeFrequent,
      showHomeRecent,
      showSkipNowButton,
      showStayHereButton,
      sidebarPinned,
      thumbnailSize,
      watchCounts,
    ]
  );

  const importBackupData = useCallback(
    (
      rawJson: string,
      scope: PlaylistScope = 'standard'
    ): {
      ok: boolean;
      favCount: number;
      hiddenCount: number;
      playlistCount: number;
      restoredProfile2: boolean;
      restoredSettings: boolean;
      error?: string;
    } => {
      const fail = (error: string) => ({
        ok: false,
        favCount: 0,
        hiddenCount: 0,
        playlistCount: 0,
        restoredProfile2: false,
        restoredSettings: false,
        error,
      });

      try {
        const parsed = JSON.parse(rawJson) as Record<string, unknown>;
        if (!parsed || typeof parsed !== 'object') {
          return fail('Invalid backup file format.');
        }

        const toValidChannel = (item: unknown, targetScope: PlaylistScope): IptvChannel | null => {
          if (!item || typeof item !== 'object') return null;
          const obj = item as Partial<IptvChannel>;
          if (!obj.streamUrl || !isValidHttpUrl(obj.streamUrl)) return null;
          const name = (obj.name ?? '').trim() || 'Channel';
          return {
            id: (obj.id ?? '').trim() || makeChannelId(`restored-${targetScope}`, obj.streamUrl, name),
            playlistId: (obj.playlistId ?? '').trim() || `restored-${targetScope}`,
            playlistName: (obj.playlistName ?? '').trim() || 'Restored Backup',
            scope: targetScope,
            name,
            category: (obj.category ?? '').trim() || 'General',
            logoUrl: obj.logoUrl || undefined,
            tvgId: obj.tvgId || undefined,
            tvgName: obj.tvgName || undefined,
            language: obj.language || undefined,
            country: obj.country || undefined,
            streamUrl: obj.streamUrl,
            httpReferrer: obj.httpReferrer || undefined,
            userAgent: obj.userAgent || undefined,
            status:
              obj.status === 'offline' || obj.status === 'restricted' || obj.status === 'untested'
                ? obj.status
                : 'working',
            latencyMs: typeof obj.latencyMs === 'number' ? obj.latencyMs : null,
            lastCheckedAt: typeof obj.lastCheckedAt === 'number' ? obj.lastCheckedAt : undefined,
          };
        };

        const toValidPlaylist = (item: unknown, targetScope: PlaylistScope): IptvPlaylist | null => {
          if (!item || typeof item !== 'object') return null;
          const p = item as Partial<IptvPlaylist>;
          const id = (p.id ?? '').trim();
          const name = (p.name ?? '').trim();
          if (!id || !name) return null;
          const sourceType = p.sourceType === 'file' ? 'file' : 'url';
          const url = (p.url ?? '').trim();
          if (sourceType === 'url' && !isValidHttpUrl(url)) return null;
          return {
            id,
            name,
            url: sourceType === 'file' ? '' : url,
            sourceType,
            fileName: p.fileName || undefined,
            scope: targetScope,
            enabled: p.enabled !== false,
            epgUrl: p.epgUrl && isValidHttpUrl(p.epgUrl) ? p.epgUrl : undefined,
            detectedEpgUrls: Array.isArray(p.detectedEpgUrls)
              ? p.detectedEpgUrls.filter((u): u is string => typeof u === 'string' && isValidHttpUrl(u))
              : [],
            lastScannedAt: typeof p.lastScannedAt === 'number' ? p.lastScannedAt : undefined,
            channelCount: typeof p.channelCount === 'number' ? p.channelCount : 0,
            workingCount: typeof p.workingCount === 'number' ? p.workingCount : 0,
            offlineCount: typeof p.offlineCount === 'number' ? p.offlineCount : 0,
            restrictedCount: typeof p.restrictedCount === 'number' ? p.restrictedCount : 0,
            isDefault: Boolean(p.isDefault),
          };
        };

        const parseScopeLists = (
          rawFavsInput: unknown,
          rawHiddenInput: unknown,
          baseChannels: IptvChannel[],
          targetScope: PlaylistScope
        ) => {
          const rawFavs = Array.isArray(rawFavsInput) ? rawFavsInput : [];
          const rawHidden = Array.isArray(rawHiddenInput) ? rawHiddenInput : [];
          const byId = new Map(baseChannels.map((c) => [c.id, c]));
          const byUrl = new Map<string, IptvChannel>();
          for (const ch of baseChannels) {
            if (ch.streamUrl) {
              const norm = normalizeStreamUrl(ch.streamUrl);
              if (!byUrl.has(norm)) byUrl.set(norm, ch);
            }
          }

          const importedHiddenIds: string[] = [];
          const importedHiddenSnaps: Record<string, IptvChannel> = {};
          const importedHiddenUrls = new Set<string>();

          for (const raw of rawHidden) {
            const fallback = toValidChannel(raw, targetScope);
            if (!fallback) continue;
            const normUrl = normalizeStreamUrl(fallback.streamUrl);
            const matched = byId.get(fallback.id) ?? byUrl.get(normUrl);
            const resolvedId = matched?.id ?? fallback.id;
            const resolvedSnap = matched ?? fallback;
            importedHiddenIds.push(resolvedId);
            importedHiddenSnaps[resolvedId] = resolvedSnap;
            importedHiddenUrls.add(normUrl);
          }

          const importedFavIds: string[] = [];
          const importedFavSnaps: Record<string, IptvChannel> = {};
          const importedHiddenIdSet = new Set(importedHiddenIds);

          for (const raw of rawFavs) {
            const fallback = toValidChannel(raw, targetScope);
            if (!fallback) continue;
            const normUrl = normalizeStreamUrl(fallback.streamUrl);
            if (importedHiddenIdSet.has(fallback.id) || importedHiddenUrls.has(normUrl)) continue;
            const matched = byId.get(fallback.id) ?? byUrl.get(normUrl);
            const resolvedId = matched?.id ?? fallback.id;
            if (importedHiddenIdSet.has(resolvedId)) continue;
            const resolvedSnap = matched ?? fallback;
            importedFavIds.push(resolvedId);
            importedFavSnaps[resolvedId] = resolvedSnap;
          }

          return {
            importedHiddenIds,
            importedHiddenSnaps,
            importedHiddenIdSet,
            importedFavIds,
            importedFavSnaps,
          };
        };

        const rawPlaylists = Array.isArray(parsed.playlists)
          ? parsed.playlists
              .map((p) => toValidPlaylist(p, 'standard'))
              .filter((p): p is IptvPlaylist => p !== null)
          : [];
        const rawChannels = Array.isArray(parsed.channels)
          ? parsed.channels
              .map((c) => toValidChannel(c, 'standard'))
              .filter((c): c is IptvChannel => c !== null)
          : [];
        const rawSettings =
          parsed.settings && typeof parsed.settings === 'object'
            ? (parsed.settings as Record<string, unknown>)
            : null;
        const rawProfile2 =
          parsed.profile2 && typeof parsed.profile2 === 'object'
            ? (parsed.profile2 as Record<string, unknown>)
            : null;

        const hasFullData =
          scope === 'standard' &&
          (rawPlaylists.length > 0 || rawChannels.length > 0 || rawSettings !== null || rawProfile2 !== null);

        if (!hasFullData) {
          const rawFavs = Array.isArray(parsed.favorites) ? parsed.favorites : [];
          const rawHidden = Array.isArray(parsed.hidden) ? parsed.hidden : [];
          if (rawFavs.length === 0 && rawHidden.length === 0) {
            return fail('Backup file has no valid playlists, settings, or channel data.');
          }
          const currentChannels = scope === 'incognito' ? incChannels : channels;
          const res = parseScopeLists(rawFavs, rawHidden, currentChannels, scope);

          if (scope === 'incognito') {
            setIncHiddenIds((prev) => Array.from(new Set([...res.importedHiddenIds, ...prev])));
            setIncHiddenSnapshots((prev) => ({ ...prev, ...res.importedHiddenSnaps }));
            setIncFavorites((prev) =>
              Array.from(
                new Set([
                  ...res.importedFavIds,
                  ...prev.filter((id) => !res.importedHiddenIdSet.has(id)),
                ])
              )
            );
            setIncFavoriteSnapshots((prev) => {
              const next = { ...prev, ...res.importedFavSnaps };
              for (const hid of res.importedHiddenIdSet) delete next[hid];
              return next;
            });
          } else {
            setHiddenIds((prev) => Array.from(new Set([...res.importedHiddenIds, ...prev])));
            setHiddenSnapshots((prev) => ({ ...prev, ...res.importedHiddenSnaps }));
            setFavorites((prev) =>
              Array.from(
                new Set([
                  ...res.importedFavIds,
                  ...prev.filter((id) => !res.importedHiddenIdSet.has(id)),
                ])
              )
            );
            setFavoriteSnapshots((prev) => {
              const next = { ...prev, ...res.importedFavSnaps };
              for (const hid of res.importedHiddenIdSet) delete next[hid];
              return next;
            });
          }
          return {
            ok: true,
            favCount: res.importedFavIds.length,
            hiddenCount: res.importedHiddenIds.length,
            playlistCount: 0,
            restoredProfile2: false,
            restoredSettings: false,
          };
        }

        // Full v2 restore
        let nextStdChannels = channels;
        if (rawChannels.length > 0) {
          nextStdChannels = rawChannels;
          setChannels(rawChannels);
        }
        let playlistCount = 0;
        if (rawPlaylists.length > 0) {
          const counted = recomputePlaylistCounts(rawPlaylists, nextStdChannels);
          setPlaylists(counted);
          playlistCount = counted.length;
        } else if (rawChannels.length > 0) {
          setPlaylists((prev) => recomputePlaylistCounts(prev, nextStdChannels));
        }

        const stdLists = parseScopeLists(parsed.favorites, parsed.hidden, nextStdChannels, 'standard');
        setHiddenIds((prev) => Array.from(new Set([...stdLists.importedHiddenIds, ...prev])));
        setHiddenSnapshots((prev) => ({ ...prev, ...stdLists.importedHiddenSnaps }));
        setFavorites((prev) =>
          Array.from(
            new Set([
              ...stdLists.importedFavIds,
              ...prev.filter((id) => !stdLists.importedHiddenIdSet.has(id)),
            ])
          )
        );
        setFavoriteSnapshots((prev) => {
          const next = { ...prev, ...stdLists.importedFavSnaps };
          for (const hid of stdLists.importedHiddenIdSet) delete next[hid];
          return next;
        });

        if (Array.isArray(parsed.recentIds)) {
          const validRecent = parsed.recentIds
            .filter((x): x is string => typeof x === 'string' && x.length > 0)
            .slice(0, MAX_RECENT_DISPLAY);
          setRecentIds(validRecent);
        }
        if (parsed.watchCounts && typeof parsed.watchCounts === 'object') {
          const cleanCounts: Record<string, number> = {};
          for (const [k, v] of Object.entries(parsed.watchCounts as Record<string, unknown>)) {
            if (typeof v === 'number' && v > 0) cleanCounts[k] = v;
          }
          setWatchCounts(cleanCounts);
        }
        if (parsed.channelSyncOffsets && typeof parsed.channelSyncOffsets === 'object') {
          const cleanSync: Record<string, number> = {};
          for (const [k, v] of Object.entries(parsed.channelSyncOffsets as Record<string, unknown>)) {
            if (typeof v === 'number' && Number.isFinite(v) && Math.round(v) !== 0) {
              cleanSync[k] = Math.max(-2000, Math.min(2000, Math.round(v)));
            }
          }
          setChannelSyncOffsets(cleanSync);
        }
        if (typeof parsed.lastScanAt === 'number' && parsed.lastScanAt > 0) {
          setLastScanAt(parsed.lastScanAt);
        } else if (nextStdChannels.some((c) => c.status === 'working')) {
          setLastScanAt(Date.now());
        }

        let restoredSettings = false;
        if (rawSettings) {
          restoredSettings = true;
          if (Array.isArray(rawSettings.selectedLanguages)) {
            const langs = rawSettings.selectedLanguages.filter((s): s is string => typeof s === 'string');
            writeJson(STORAGE.languagesConfigured, true);
            writeJson(STORAGE.languagesSentinelV2, true);
            setSelectedLanguages(langs);
          }
          if (Array.isArray(rawSettings.disabledCategories)) {
            setDisabledCategories(
              rawSettings.disabledCategories
                .filter((s): s is string => typeof s === 'string')
                .map((s) => s.trim().toLowerCase())
            );
          }
          if (Array.isArray(rawSettings.disabledBrandGroups)) {
            setDisabledBrandGroups(
              rawSettings.disabledBrandGroups
                .filter((s): s is string => typeof s === 'string')
                .map((s) => s.trim().toLowerCase())
            );
          }
          if (Array.isArray(rawSettings.sidebarPinned)) {
            setSidebarPinned(
              Array.from(
                new Set(rawSettings.sidebarPinned.filter((s): s is string => typeof s === 'string' && s.length > 0))
              )
            );
          }
          if (
            rawSettings.scanMode === 'first_time' ||
            rawSettings.scanMode === 'on_launch' ||
            rawSettings.scanMode === 'every_n_days'
          ) {
            setScanMode(rawSettings.scanMode);
          }
          if (typeof rawSettings.scanIntervalDays === 'number') {
            setScanIntervalDays(rawSettings.scanIntervalDays);
          }
          if (
            rawSettings.thumbnailSize === 'small' ||
            rawSettings.thumbnailSize === 'medium' ||
            rawSettings.thumbnailSize === 'large'
          ) {
            setThumbnailSize(rawSettings.thumbnailSize);
          }
          if (
            rawSettings.maxLatencyMs === 0 ||
            rawSettings.maxLatencyMs === 200 ||
            rawSettings.maxLatencyMs === 400 ||
            rawSettings.maxLatencyMs === 800
          ) {
            setMaxLatencyMs(rawSettings.maxLatencyMs);
          }
          if (
            rawSettings.playerStep2Mode === 'recent' ||
            rawSettings.playerStep2Mode === 'frequent' ||
            rawSettings.playerStep2Mode === 'favorite'
          ) {
            setPlayerStep2Mode(rawSettings.playerStep2Mode);
          }
          if (
            typeof rawSettings.playerStep3Mode === 'string' &&
            ['none', 'recent', 'frequent', 'favorite', 'category', 'all'].includes(rawSettings.playerStep3Mode)
          ) {
            setPlayerStep3Mode(rawSettings.playerStep3Mode as PlayerStepMode);
          }
          if (
            typeof rawSettings.playerStep4Mode === 'string' &&
            ['none', 'recent', 'frequent', 'favorite', 'category', 'all'].includes(rawSettings.playerStep4Mode)
          ) {
            setPlayerStep4Mode(rawSettings.playerStep4Mode as PlayerStepMode);
          }
          if (typeof rawSettings.playerControlsTimeoutSeconds === 'number') {
            setPlayerControlsTimeoutSeconds(rawSettings.playerControlsTimeoutSeconds);
          }
          if (typeof rawSettings.showHomeFavorites === 'boolean') {
            setShowHomeFavorites(rawSettings.showHomeFavorites);
          }
          if (typeof rawSettings.showHomeFrequent === 'boolean') {
            setShowHomeFrequent(rawSettings.showHomeFrequent);
          }
          if (typeof rawSettings.showHomeRecent === 'boolean') {
            setShowHomeRecent(rawSettings.showHomeRecent);
          }
          if (typeof rawSettings.showHomeCategories === 'boolean') {
            setShowHomeCategories(rawSettings.showHomeCategories);
          }
          if (typeof rawSettings.customBrandRowsEnabled === 'boolean') {
            setCustomBrandRowsEnabled(rawSettings.customBrandRowsEnabled);
          }
          if (typeof rawSettings.errorSkipSeconds === 'number') {
            setErrorSkipSeconds(rawSettings.errorSkipSeconds);
          }
          if (typeof rawSettings.showSkipNowButton === 'boolean') {
            setShowSkipNowButton(rawSettings.showSkipNowButton);
          }
          if (typeof rawSettings.showStayHereButton === 'boolean') {
            setShowStayHereButton(rawSettings.showStayHereButton);
          }
        }

        let restoredProfile2 = false;
        if (rawProfile2) {
          const p2Playlists = Array.isArray(rawProfile2.playlists)
            ? rawProfile2.playlists
                .map((p) => toValidPlaylist(p, 'incognito'))
                .filter((p): p is IptvPlaylist => p !== null)
            : [];
          const p2Channels = Array.isArray(rawProfile2.channels)
            ? rawProfile2.channels
                .map((c) => toValidChannel(c, 'incognito'))
                .filter((c): c is IptvChannel => c !== null)
            : [];
          const p2Enabled = Boolean(rawProfile2.enabled) || p2Playlists.length > 0;
          if (p2Enabled || p2Playlists.length > 0 || p2Channels.length > 0) {
            restoredProfile2 = true;
            setProfile2Enabled(p2Enabled);
            if (typeof rawProfile2.name === 'string' && rawProfile2.name.trim()) {
              setProfile2Name(rawProfile2.name.trim());
            }
            if (
              rawProfile2.autoDeleteDays === 0 ||
              rawProfile2.autoDeleteDays === 7 ||
              rawProfile2.autoDeleteDays === 14 ||
              rawProfile2.autoDeleteDays === 30 ||
              rawProfile2.autoDeleteDays === 60 ||
              rawProfile2.autoDeleteDays === 90
            ) {
              setProfile2AutoDeleteDays(rawProfile2.autoDeleteDays);
            }
            setProfile2LastUsedAt(
              typeof rawProfile2.lastUsedAt === 'number' && rawProfile2.lastUsedAt > 0
                ? rawProfile2.lastUsedAt
                : Date.now()
            );
            setIncPinHash(typeof rawProfile2.pinHash === 'string' && rawProfile2.pinHash ? rawProfile2.pinHash : null);
            const nextIncCh = p2Channels.length > 0 ? p2Channels : incChannels;
            if (p2Channels.length > 0) setIncChannels(p2Channels);
            if (p2Playlists.length > 0) {
              setIncPlaylists(recomputePlaylistCounts(p2Playlists, nextIncCh));
            }
            const incLists = parseScopeLists(rawProfile2.favorites, rawProfile2.hidden, nextIncCh, 'incognito');
            setIncHiddenIds(incLists.importedHiddenIds);
            setIncHiddenSnapshots(incLists.importedHiddenSnaps);
            setIncFavorites(incLists.importedFavIds);
            setIncFavoriteSnapshots(incLists.importedFavSnaps);
            if (Array.isArray(rawProfile2.recentIds)) {
              setIncRecentIds(
                rawProfile2.recentIds.filter((x): x is string => typeof x === 'string' && x.length > 0).slice(0, 40)
              );
            }
            if (rawProfile2.watchCounts && typeof rawProfile2.watchCounts === 'object') {
              const cleanCounts: Record<string, number> = {};
              for (const [k, v] of Object.entries(rawProfile2.watchCounts as Record<string, unknown>)) {
                if (typeof v === 'number' && v > 0) cleanCounts[k] = v;
              }
              setIncWatchCounts(cleanCounts);
            }
            if (rawProfile2.channelSyncOffsets && typeof rawProfile2.channelSyncOffsets === 'object') {
              const cleanSync: Record<string, number> = {};
              for (const [k, v] of Object.entries(rawProfile2.channelSyncOffsets as Record<string, unknown>)) {
                if (typeof v === 'number' && Number.isFinite(v) && Math.round(v) !== 0) {
                  cleanSync[k] = Math.max(-2000, Math.min(2000, Math.round(v)));
                }
              }
              setIncChannelSyncOffsets(cleanSync);
            }
          }
        }

        return {
          ok: true,
          favCount: stdLists.importedFavIds.length,
          hiddenCount: stdLists.importedHiddenIds.length,
          playlistCount,
          restoredProfile2,
          restoredSettings,
        };
      } catch {
        return fail('Could not read JSON backup file.');
      }
    },
    [channels, incChannels, setErrorSkipSeconds, setPlayerControlsTimeoutSeconds, setScanIntervalDays]
  );

  return {
    isBootLoading,
    playlists,
    channels,
    workingChannels,
    nonWorkingChannels,
    hiddenIds,
    hiddenChannels,
    favorites,
    favoriteChannels,
    recentIds,
    watchCounts,
    channelSyncOffsets,
    frequentChannels,
    selectedLanguages,
    isAllLanguagesSelected,
    availableLanguages,
    otherLanguageBreakdown,
    availableCategories,
    disabledCategories,
    toggleCategoryEnabled,
    enableAllCategories,
    disableAllCategories,
    sidebarPinned,
    toggleSidebarPinned,
    clearSidebarPinned,
    filteredOutByLanguage,
    filteredOutByCategory,
    epgMap,
    scanProgress,
    scanMode,
    setScanMode,
    scanIntervalDays,
    setScanIntervalDays,
    lastScanAt,
    thumbnailSize,
    setThumbnailSize,
    maxLatencyMs,
    setMaxLatencyMs,
    playerStep2Mode,
    setPlayerStep2Mode,
    playerStep3Mode,
    setPlayerStep3Mode,
    playerStep4Mode,
    setPlayerStep4Mode,
    playerControlsTimeoutSeconds,
    setPlayerControlsTimeoutSeconds,
    showHomeFavorites,
    setShowHomeFavorites,
    showHomeFrequent,
    setShowHomeFrequent,
    showHomeRecent,
    setShowHomeRecent,
    showHomeCategories,
    setShowHomeCategories,
    customBrandRowsEnabled,
    setCustomBrandRowsEnabled,
    disabledBrandGroups,
    toggleBrandGroup,
    enableAllBrandGroups,
    errorSkipSeconds,
    setErrorSkipSeconds,
    showSkipNowButton,
    setShowSkipNowButton,
    showStayHereButton,
    setShowStayHereButton,
    nowTick,

    // Separate Profile 2 (optional, user-named)
    profile2Enabled,
    profile2Name,
    profile2AutoDeleteDays,
    profile2LastUsedAt,
    createProfile2,
    renameProfile2,
    setProfile2AutoDeleteDays,
    touchProfile2Used,
    deleteProfile2,
    incPlaylists,
    incChannels,
    incWorkingChannels,
    incHiddenIds,
    incHiddenChannels,
    incFavorites,
    incFavoriteChannels,
    incRecentIds,
    incWatchCounts,
    incChannelSyncOffsets,
    incEpgMap,
    incScanProgress,
    incPinSet: Boolean(incPinHash),
    incUnlocked,
    setIncognitoPin,
    verifyIncognitoPin,
    lockIncognito,
    clearIncognitoAll,

    // Actions
    scanScopePlaylists,
    cancelScan,
    addPlaylistUrl,
    addPlaylistFile,
    addPlaylistFiles,
    updatePlaylist,
    deletePlaylist,
    retestSingleChannel,
    toggleFavorite,
    recordWatch,
    removeFromRecent,
    removeFromFrequent,
    hideChannel,
    unhideChannel,
    restoreAllHidden,
    setChannelSyncOffset,
    exportBackupData,
    importBackupData,
    toggleLanguage,
    clearLanguages,
    turnAllLanguagesOff,
    refreshAllEpg,
    resetDefaultPlaylists,
  };
}
