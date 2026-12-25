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
  incPin: 'cinemahub_incognito_pin_v1',
  incEpg: 'cinemahub_incognito_epg_v1',
  profile2Enabled: 'iptv_profile2_enabled_v1',
  profile2Name: 'iptv_profile2_name_v1',
  profile2AutoDeleteDays: 'iptv_profile2_autodelete_days_v1',
  profile2LastUsedAt: 'iptv_profile2_last_used_v1',
};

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
  const [hiddenIds, setHiddenIds] = useState<string[]>(() =>
    readJson<string[]>(STORAGE.hidden, [])
  );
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
  const [incHiddenIds, setIncHiddenIds] = useState<string[]>(() =>
    readJson<string[]>(STORAGE.incHidden, [])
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
  favoritesRef.current = favorites;
  incFavoritesRef.current = incFavorites;
  favoriteSnapshotsRef.current = favoriteSnapshots;
  incFavoriteSnapshotsRef.current = incFavoriteSnapshots;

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

  // Persist changes
  useEffect(() => writeJson(STORAGE.playlists, playlists), [playlists]);
  useEffect(() => {
    // Store compact snapshot (prioritize favorited and working channels so favorites are never truncated)
    const favSet = new Set(favorites);
    const prioritized = [...channels].sort((a, b) => {
      const aFav = favSet.has(a.id) ? 0 : 1;
      const bFav = favSet.has(b.id) ? 0 : 1;
      if (aFav !== bFav) return aFav - bFav;
      const aWork = a.status === 'working' ? 0 : 1;
      const bWork = b.status === 'working' ? 0 : 1;
      return aWork - bWork;
    });
    try {
      const compact = prioritized.slice(0, 2500);
      localStorage.setItem(STORAGE.channels, JSON.stringify(compact));
    } catch {
      try {
        const keepOnly = prioritized.filter((c) => favSet.has(c.id) || c.status === 'working').slice(0, 1200);
        localStorage.setItem(STORAGE.channels, JSON.stringify(keepOnly));
      } catch {
        // Ignore
      }
    }
  }, [channels, favorites]);
  useEffect(() => writeJson(STORAGE.favorites, favorites), [favorites]);
  useEffect(() => writeJson(STORAGE.favoriteSnapshots, favoriteSnapshots), [favoriteSnapshots]);
  useEffect(() => writeJson(STORAGE.recent, recentIds.slice(0, MAX_RECENT_DISPLAY)), [recentIds]);
  useEffect(() => writeJson(STORAGE.watchCounts, watchCounts), [watchCounts]);
  useEffect(() => writeJson(STORAGE.hidden, hiddenIds), [hiddenIds]);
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
      localStorage.setItem(STORAGE.incChannels, JSON.stringify(prioritized.slice(0, 1500)));
    } catch {
      // Ignore quota
    }
  }, [incChannels, incFavorites]);
  useEffect(() => writeJson(STORAGE.incFavoriteSnapshots, incFavoriteSnapshots), [incFavoriteSnapshots]);
  useEffect(() => writeJson(STORAGE.incFavorites, incFavorites), [incFavorites]);
  useEffect(() => writeJson(STORAGE.incRecent, incRecentIds.slice(0, 40)), [incRecentIds]);
  useEffect(() => writeJson(STORAGE.incWatchCounts, incWatchCounts), [incWatchCounts]);
  useEffect(() => writeJson(STORAGE.incHidden, incHiddenIds), [incHiddenIds]);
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
            // Cache lightly in localStorage
            try {
              const storageKey = scope === 'incognito' ? STORAGE.incEpg : STORAGE.epg;
              const serialized = JSON.stringify(next);
              if (serialized.length < 1_200_000) {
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
      if (scope === 'standard' && !onlyIds && !cancelScanRef.current.standard) {
        setLastScanAt(Date.now());
      }
      setProgress(IDLE_PROGRESS);
    },
    [channels, favorites, fetchEpgUrls, incChannels, incFavorites, incPlaylists, playlists, probeChannels]
  );

  // Scheduled auto-scan on boot (default: first time only; subsequent launches show saved channels)
  useEffect(() => {
    if (bootScannedRef.current) return;
    bootScannedRef.current = true;
    const hasEnabled = playlists.some((p) => p.enabled);
    const hasWorkingData = channels.some((c) => c.status === 'working');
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
      void scanScopePlaylists('standard', playlists);
    }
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

  const hideChannel = useCallback((scope: PlaylistScope, channelId: string) => {
    if (scope === 'incognito') {
      setIncHiddenIds((prev) => (prev.includes(channelId) ? prev : [channelId, ...prev]));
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
  }, []);

  const unhideChannel = useCallback((scope: PlaylistScope, channelId: string) => {
    const setter = scope === 'incognito' ? setIncHiddenIds : setHiddenIds;
    setter((prev) => prev.filter((id) => id !== channelId));
  }, []);

  const restoreAllHidden = useCallback((scope: PlaylistScope) => {
    const setter = scope === 'incognito' ? setIncHiddenIds : setHiddenIds;
    setter([]);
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
    setIncHiddenIds([]);
    setIncEpgMap({});
    setIncPinHash(null);
    setIncUnlocked(false);
    try {
      localStorage.removeItem(STORAGE.incEpg);
    } catch {
      // Ignore
    }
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
  const incHiddenSet = useMemo(() => new Set(incHiddenIds), [incHiddenIds]);
  const selectedLangSet = useMemo(() => new Set(selectedLanguages), [selectedLanguages]);
  const disabledCategorySet = useMemo(
    () => new Set(disabledCategories.map((c) => c.trim().toLowerCase())),
    [disabledCategories]
  );

  const visibleStandard = useMemo(
    () => channels.filter((c) => !hiddenSet.has(c.id)),
    [channels, hiddenSet]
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
    return baseLanguages
      .map((item) => ({ name: item.name, count: counts.get(item.name) ?? 0 }))
      .sort((a, b) => {
        if (a.name === 'Other') return 1;
        if (b.name === 'Other') return -1;
        if (b.count !== a.count) return b.count - a.count;
        return a.name.localeCompare(b.name);
      });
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
    return baseCategories
      .map((item) => {
        const key = item.name.trim().toLowerCase() || 'other';
        return { name: item.name, count: counts.get(key) ?? 0 };
      })
      .sort((a, b) => {
        if (a.name.toLowerCase() === 'other') return 1;
        if (b.name.toLowerCase() === 'other') return -1;
        if (b.count !== a.count) return b.count - a.count;
        return a.name.localeCompare(b.name);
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
  const hiddenChannels = useMemo(
    () => channels.filter((c) => hiddenSet.has(c.id)),
    [channels, hiddenSet]
  );
  const favoriteChannels = useMemo(() => {
    const byId = new Map(channels.map((c) => [c.id, c]));
    const out: IptvChannel[] = [];
    const seen = new Set<string>();
    // Preserve Favorites order and include saved snapshots even if the server is offline or removed the channel
    for (const id of favorites) {
      if (hiddenSet.has(id) || seen.has(id)) continue;
      const ch = byId.get(id) ?? favoriteSnapshots[id];
      if (ch) {
        out.push(ch);
        seen.add(id);
      }
    }
    return out;
  }, [channels, favoriteSnapshots, favorites, hiddenSet]);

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
          matchesLanguage(c) &&
          matchesCategoryFilter(c)
      );
  }, [channels, hiddenSet, matchesCategoryFilter, matchesLanguage, watchCounts]);

  const incWorkingChannels = useMemo(
    () =>
      incChannels
        .filter((c) => c.status === 'working' && !incHiddenSet.has(c.id))
        .sort((a, b) => (a.latencyMs ?? 99999) - (b.latencyMs ?? 99999)),
    [incChannels, incHiddenSet]
  );
  const incHiddenChannels = useMemo(
    () => incChannels.filter((c) => incHiddenSet.has(c.id)),
    [incChannels, incHiddenSet]
  );
  const incFavoriteChannels = useMemo(() => {
    const byId = new Map(incChannels.map((c) => [c.id, c]));
    const out: IptvChannel[] = [];
    const seen = new Set<string>();
    for (const id of incFavorites) {
      if (incHiddenSet.has(id) || seen.has(id)) continue;
      const ch = byId.get(id) ?? incFavoriteSnapshots[id];
      if (ch) {
        out.push(ch);
        seen.add(id);
      }
    }
    return out;
  }, [incChannels, incFavoriteSnapshots, incFavorites, incHiddenSet]);

  return {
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
    toggleLanguage,
    clearLanguages,
    turnAllLanguagesOff,
    refreshAllEpg,
    resetDefaultPlaylists,
  };
}
