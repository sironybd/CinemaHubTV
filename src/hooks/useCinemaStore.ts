import { useCallback, useEffect, useState } from 'react';
import {
  DEFAULT_LANGUAGE_ORDER,
  LiveChannel,
  MediaItem,
  ServerConfig,
  UserPreferences,
  WatchProgress,
} from '../types/cinema';
import {
  DEFAULT_LIVE_CHANNELS,
  DEFAULT_SERVERS,
  INITIAL_MY_LIST,
  INITIAL_WATCH_PROGRESS,
  RAW_CATALOG,
} from '../data/catalog';

const STORAGE_KEYS = {
  prefs: 'cinemahub_prefs_v2',
  myList: 'cinemahub_mylist_v2',
  progress: 'cinemahub_progress_v2',
  servers: 'cinemahub_servers_v2',
  channels: 'cinemahub_channels_v2',
  favorites: 'cinemahub_fav_channels_v2',
  customMedia: 'cinemahub_custom_media_v2',
};

// Always English UI, default content priority: Hindi -> Bangla -> English -> Chinese
// Launches straight into CinemaHub without blocking onboarding.
const DEFAULT_PREFS: UserPreferences = {
  languageOrder: DEFAULT_LANGUAGE_ORDER,
  defaultSubtitleLang: 'en',
  subtitleSyncMs: 0,
  autoNextEpisode: true,
  onboardingCompleted: true,
  externalPlayer: 'browser',
};

function readStorage<T>(key: string, fallback: T): T {
  try {
    const raw = window.localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

export function useCinemaStore() {
  const [prefs, setPrefs] = useState<UserPreferences>(() => readStorage(STORAGE_KEYS.prefs, DEFAULT_PREFS));
  const [myList, setMyList] = useState<string[]>(() => readStorage(STORAGE_KEYS.myList, INITIAL_MY_LIST));
  const [progressMap, setProgressMap] = useState<Record<string, WatchProgress>>(() =>
    readStorage(STORAGE_KEYS.progress, INITIAL_WATCH_PROGRESS)
  );
  const [servers, setServers] = useState<ServerConfig[]>(() => readStorage(STORAGE_KEYS.servers, DEFAULT_SERVERS));
  const [channels, setChannels] = useState<LiveChannel[]>(() =>
    readStorage(STORAGE_KEYS.channels, DEFAULT_LIVE_CHANNELS)
  );
  const [favoriteChannelIds, setFavoriteChannelIds] = useState<string[]>(() =>
    readStorage(STORAGE_KEYS.favorites, ['bd-1', 'bd-2', 'bd-3', 'bd-8'])
  );
  const [customMedia, setCustomMedia] = useState<MediaItem[]>(() =>
    readStorage(STORAGE_KEYS.customMedia, [])
  );

  useEffect(() => {
    try { window.localStorage.setItem(STORAGE_KEYS.prefs, JSON.stringify(prefs)); } catch { /* ignore */ }
  }, [prefs]);
  useEffect(() => {
    try { window.localStorage.setItem(STORAGE_KEYS.myList, JSON.stringify(myList)); } catch { /* ignore */ }
  }, [myList]);
  useEffect(() => {
    try { window.localStorage.setItem(STORAGE_KEYS.progress, JSON.stringify(progressMap)); } catch { /* ignore */ }
  }, [progressMap]);
  useEffect(() => {
    try { window.localStorage.setItem(STORAGE_KEYS.servers, JSON.stringify(servers)); } catch { /* ignore */ }
  }, [servers]);
  useEffect(() => {
    try { window.localStorage.setItem(STORAGE_KEYS.channels, JSON.stringify(channels)); } catch { /* ignore */ }
  }, [channels]);
  useEffect(() => {
    try { window.localStorage.setItem(STORAGE_KEYS.favorites, JSON.stringify(favoriteChannelIds)); } catch { /* ignore */ }
  }, [favoriteChannelIds]);
  useEffect(() => {
    try { window.localStorage.setItem(STORAGE_KEYS.customMedia, JSON.stringify(customMedia)); } catch { /* ignore */ }
  }, [customMedia]);

  const updatePrefs = useCallback((patch: Partial<UserPreferences>) => {
    setPrefs((prev) => ({ ...prev, ...patch }));
  }, []);

  const toggleMyList = useCallback((mediaId: string) => {
    setMyList((prev) =>
      prev.includes(mediaId) ? prev.filter((id) => id !== mediaId) : [mediaId, ...prev]
    );
  }, []);

  const toggleFavoriteChannel = useCallback((channelId: string) => {
    setFavoriteChannelIds((prev) =>
      prev.includes(channelId) ? prev.filter((id) => id !== channelId) : [channelId, ...prev]
    );
  }, []);

  const saveProgress = useCallback((entry: WatchProgress) => {
    setProgressMap((prev) => ({
      ...prev,
      [entry.mediaId]: { ...entry, updatedAt: Date.now() },
    }));
  }, []);

  const addServer = useCallback((server: ServerConfig) => {
    setServers((prev) => [...prev, server]);
  }, []);

  const updateServer = useCallback((id: string, patch: Partial<ServerConfig>) => {
    setServers((prev) => prev.map((s) => (s.id === id ? { ...s, ...patch } : s)));
  }, []);

  const removeServer = useCallback((id: string) => {
    setServers((prev) => prev.filter((s) => s.id !== id));
  }, []);

  const probeServerById = useCallback(async (srv: ServerConfig) => {
    try {
      const res = await fetch('/api/probe-server', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ url: srv.baseUrl }),
      });
      const data = await res.json();
      setServers((prev) =>
        prev.map((s) =>
          s.id === srv.id
            ? {
                ...s,
                status: data.status ?? 'unavailable',
                latencyMs: typeof data.latencyMs === 'number' ? data.latencyMs : null,
                note: data.message ?? s.note,
              }
            : s
        )
      );
    } catch {
      setServers((prev) =>
        prev.map((s) =>
          s.id === srv.id
            ? { ...s, status: 'unavailable', latencyMs: null, note: 'Could not reach server on this network.' }
            : s
        )
      );
    }
  }, []);

  const importChannels = useCallback((newChannels: LiveChannel[]) => {
    setChannels((prev) => {
      const existing = new Set(prev.map((c) => c.streamUrl + c.name));
      const additions = newChannels.filter((c) => !existing.has(c.streamUrl + c.name));
      return [...additions, ...prev];
    });
  }, []);

  const importMediaItems = useCallback((items: MediaItem[]) => {
    setCustomMedia((prev) => {
      const existing = new Set(prev.map((i) => i.id));
      return [...items.filter((i) => !existing.has(i.id)), ...prev];
    });
  }, []);

  const clearHistoryAndCache = useCallback(() => {
    setProgressMap({});
    setCustomMedia([]);
    try {
      window.localStorage.removeItem(STORAGE_KEYS.progress);
      window.localStorage.removeItem(STORAGE_KEYS.customMedia);
    } catch { /* ignore */ }
  }, []);

  return {
    prefs,
    updatePrefs,
    myList,
    toggleMyList,
    progressMap,
    saveProgress,
    servers,
    addServer,
    updateServer,
    removeServer,
    probeServerById,
    channels,
    importChannels,
    favoriteChannelIds,
    toggleFavoriteChannel,
    rawCatalog: [...RAW_CATALOG, ...customMedia],
    importMediaItems,
    clearHistoryAndCache,
  };
}
