import { useCallback, useEffect, useMemo, useRef, useState, type KeyboardEvent } from 'react';
import {
  ChevronDown,
  ChevronUp,
  Download,
  ExternalLink,
  FolderArchive,
  Home,
  ListVideo,
  Mail,
  Search,
  Settings,
  Star,
  Tv,
  User,
} from 'lucide-react';
import { ChannelCard } from './components/ChannelCard';
import { ChannelShelf, HOME_ROW_INITIAL } from './components/ChannelShelf';
import { IncognitoView } from './components/IncognitoView';
import { PlaylistsView } from './components/PlaylistsView';
import {
  ChannelActionDialog,
  EmptyNoticeCard,
  ScanProgressBanner,
  TvActionButton,
  TvFixedGridTile,
  TvTextField,
} from './components/TvControls';
import { WatchView } from './components/WatchView';
import {
  ALL_LANGUAGES_SENTINEL,
  APK_DOWNLOAD_URL,
  MAX_RECENT_DISPLAY,
  REPO_URL,
  buildDisplayCategories,
  detectBrandGroups,
  extractChannelBrandKey,
  getChannelInitials,
  getDisplayCategory,
} from './data/defaultPlaylists';
import { useIptvStore } from './hooks/useIptvStore';
import type {
  AutoDeleteDays,
  IptvChannel,
  MaxLatencyOption,
  NavSection,
  PlayerStep2Mode,
  PlayerStepMode,
  ScanMode,
} from './types/iptv';

const LATENCY_OPTIONS: Array<{ value: MaxLatencyOption; label: string }> = [
  { value: 0, label: 'Any' },
  { value: 800, label: '≤ 800ms' },
  { value: 400, label: '≤ 400ms' },
  { value: 200, label: '≤ 200ms' },
];

const STEP2_OPTIONS: Array<{ value: PlayerStep2Mode; label: string }> = [
  { value: 'recent', label: 'Recently Watched' },
  { value: 'frequent', label: 'Most Frequent' },
  { value: 'favorite', label: 'Favorites' },
];

const OPTIONAL_STEP_OPTIONS: Array<{ value: PlayerStepMode; label: string }> = [
  { value: 'recent', label: 'Recent' },
  { value: 'frequent', label: 'Most Frequent' },
  { value: 'favorite', label: 'Favorites' },
  { value: 'category', label: 'Category' },
  { value: 'all', label: 'All Channels' },
  { value: 'none', label: 'Off (Skip)' },
];

const AUTO_DELETE_OPTIONS: Array<{ value: AutoDeleteDays; label: string }> = [
  { value: 0, label: 'Off' },
  { value: 7, label: '7d' },
  { value: 14, label: '14d' },
  { value: 30, label: '30d' },
  { value: 60, label: '60d' },
  { value: 90, label: '90d' },
];

function stepLabel(mode: PlayerStepMode): string {
  return (
    [...STEP2_OPTIONS, ...OPTIONAL_STEP_OPTIONS].find((o) => o.value === mode)?.label ?? 'Off (Skip)'
  );
}

type ChannelMenuState = {
  channel: IptvChannel;
  source: 'fav' | 'frequent' | 'recent' | 'working' | 'favpage' | 'searchpage' | 'pinned';
  shelfKey: string;
  orderedIds: string[];
};

type SidebarFilterState = {
  type: 'brand' | 'cat';
  key: string;
  label: string;
} | null;

export default function App() {
  const store = useIptvStore();

  const [nav, setNav] = useState<NavSection>('home');
  const [sidebarExpanded, setSidebarExpanded] = useState(false);
  const [sidebarMoreOpen, setSidebarMoreOpen] = useState(false);
  const [activeSidebarFilter, setActiveSidebarFilter] = useState<SidebarFilterState>(null);

  const [searchQuery, setSearchQuery] = useState('');
  const [activeWatch, setActiveWatch] = useState<{
    channel: IptvChannel;
    scope: 'standard' | 'incognito';
  } | null>(null);
  const [voiceActive, setVoiceActive] = useState(false);
  const [newProfileName, setNewProfileName] = useState('');
  const [settingsConfirmDeleteProfile, setSettingsConfirmDeleteProfile] = useState(false);
  const [backupMessage, setBackupMessage] = useState<string | null>(null);
  const [backupError, setBackupError] = useState<string | null>(null);
  const [backExitToast, setBackExitToast] = useState<string | null>(null);
  const [channelMenu, setChannelMenu] = useState<ChannelMenuState | null>(null);

  const railRef = useRef<HTMLElement | null>(null);
  const mainRef = useRef<HTMLElement | null>(null);
  const railItemRefs = useRef<Record<string, HTMLButtonElement | null>>({});
  const overflowPinnedFirstRef = useRef<HTMLButtonElement | null>(null);
  const backupInputRef = useRef<HTMLInputElement | null>(null);
  const sidebarFocusGuardRef = useRef(false);
  const focusTimerRef = useRef<number | null>(null);
  const menuActionHandledRef = useRef(false);
  const backExitAtRef = useRef(0);
  const backExitTimerRef = useRef<number | null>(null);

  useEffect(() => {
    if (!sidebarExpanded) setSidebarMoreOpen(false);
  }, [sidebarExpanded]);

  const isSmall = store.thumbnailSize === 'small';
  const isLarge = store.thumbnailSize === 'large';
  const gridClass = isSmall
    ? 'grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4'
    : isLarge
    ? 'grid grid-cols-1 gap-5 sm:grid-cols-2'
    : 'grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3';

  const pageBatchSize = isSmall ? 24 : isLarge ? 12 : 18;
  const [visibleLimit, setVisibleLimit] = useState(pageBatchSize);

  useEffect(() => {
    setVisibleLimit(pageBatchSize);
  }, [store.maxLatencyMs, pageBatchSize, searchQuery, activeSidebarFilter]);

  const standardFavSet = useMemo(() => new Set(store.favorites), [store.favorites]);
  const incFavSet = useMemo(() => new Set(store.incFavorites), [store.incFavorites]);

  // Apply user-selected maximum latency threshold to working channels
  const latencyFilteredWorking = useMemo(() => {
    if (store.maxLatencyMs === 0) return store.workingChannels;
    return store.workingChannels.filter(
      (ch) => ch.latencyMs === null || ch.latencyMs <= store.maxLatencyMs
    );
  }, [store.maxLatencyMs, store.workingChannels]);

  const filteredOutByLatency = Math.max(0, store.workingChannels.length - latencyFilteredWorking.length);

  // Categories with > 10 channels stay named; smaller categories (<= 10) group into "Other"
  const { categories: displayCategories, categoryMap } = useMemo(
    () => buildDisplayCategories(latencyFilteredWorking),
    [latencyFilteredWorking]
  );

  const detectedBrandGroups = useMemo(
    () => detectBrandGroups(latencyFilteredWorking),
    [latencyFilteredWorking]
  );
  const disabledBrandSet = useMemo(
    () => new Set(store.disabledBrandGroups.map((k) => k.toLowerCase())),
    [store.disabledBrandGroups]
  );
  const visibleBrandGroups = useMemo(() => {
    if (!store.customBrandRowsEnabled) return [];
    return detectedBrandGroups.filter((g) => !disabledBrandSet.has(g.key));
  }, [detectedBrandGroups, disabledBrandSet, store.customBrandRowsEnabled]);

  const filteredHomeWorking = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return latencyFilteredWorking;
    return latencyFilteredWorking.filter(
      (ch) =>
        ch.name.toLowerCase().includes(q) ||
        ch.category.toLowerCase().includes(q) ||
        ch.playlistName.toLowerCase().includes(q)
    );
  }, [latencyFilteredWorking, searchQuery]);

  const searchResults = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return latencyFilteredWorking.slice(0, 36);
    return latencyFilteredWorking.filter(
      (ch) =>
        ch.name.toLowerCase().includes(q) ||
        ch.category.toLowerCase().includes(q) ||
        ch.playlistName.toLowerCase().includes(q)
    );
  }, [latencyFilteredWorking, searchQuery]);

  const channelsByCategory = useMemo(() => {
    const map = new Map<string, IptvChannel[]>();
    for (const cat of displayCategories) map.set(cat, []);
    for (const ch of latencyFilteredWorking) {
      const cat = getDisplayCategory(ch, categoryMap);
      const list = map.get(cat);
      if (list) list.push(ch);
      else map.set(cat, [ch]);
    }
    return map;
  }, [displayCategories, latencyFilteredWorking, categoryMap]);

  const visibleCategoryNames = useMemo(
    () => displayCategories.filter((cat) => (channelsByCategory.get(cat)?.length ?? 0) > 0),
    [displayCategories, channelsByCategory]
  );

  const workingById = useMemo(
    () => new Map(store.workingChannels.map((c) => [c.id, c])),
    [store.workingChannels]
  );

  const recentWorking = useMemo(
    () =>
      store.recentIds
        .map((id) => workingById.get(id))
        .filter((c): c is IptvChannel => c !== undefined)
        .slice(0, MAX_RECENT_DISPLAY),
    [store.recentIds, workingById]
  );

  const frequentWorking = useMemo(
    () => store.frequentChannels.filter((ch) => workingById.has(ch.id)),
    [store.frequentChannels, workingById]
  );

  const settingsBrandGroups = useMemo(() => {
    const hidden = new Set(store.hiddenIds);
    const visible = store.channels.filter((c) => !hidden.has(c.id));
    const working = visible.filter((c) => c.status === 'working');
    return detectBrandGroups(working.length > 0 ? working : visible);
  }, [store.channels, store.hiddenIds]);

  const sidebarBrandCounts = useMemo(() => {
    const counts = new Map<string, number>();
    for (const ch of latencyFilteredWorking) {
      const key = extractChannelBrandKey(ch.name);
      if (key) counts.set(key, (counts.get(key) ?? 0) + 1);
    }
    return counts;
  }, [latencyFilteredWorking]);

  const sidebarBrandOptions = useMemo(
    () =>
      settingsBrandGroups.map((g) => ({
        key: g.key,
        name: g.name,
        count: sidebarBrandCounts.get(g.key) ?? 0,
      })),
    [settingsBrandGroups, sidebarBrandCounts]
  );

  const sidebarCategoryCounts = useMemo(() => {
    const counts = new Map<string, number>();
    for (const ch of latencyFilteredWorking) {
      const key = (ch.category || '').trim().toLowerCase() || 'other';
      counts.set(key, (counts.get(key) ?? 0) + 1);
    }
    return counts;
  }, [latencyFilteredWorking]);

  const sidebarCategoryOptions = useMemo(
    () =>
      store.availableCategories.map((cat) => {
        const key = cat.name.trim().toLowerCase() || 'other';
        return {
          name: cat.name,
          key,
          count: sidebarCategoryCounts.get(key) ?? 0,
        };
      }),
    [sidebarCategoryCounts, store.availableCategories]
  );

  const pinnedSidebarItems = useMemo(() => {
    const brandMap = new Map<string, string>();
    for (const g of settingsBrandGroups) brandMap.set(g.key.toLowerCase(), g.name);
    for (const g of detectedBrandGroups) brandMap.set(g.key.toLowerCase(), g.name);
    const catMap = new Map<string, string>();
    for (const c of store.availableCategories) {
      catMap.set(c.name.trim().toLowerCase() || 'other', c.name);
    }
    return store.sidebarPinned
      .map((token) => {
        if (token.startsWith('brand:')) {
          const key = token.slice(6).toLowerCase();
          const raw = brandMap.get(key) ?? key.charAt(0).toUpperCase() + key.slice(1);
          return { token, type: 'brand' as const, key, label: raw };
        }
        if (token.startsWith('cat:')) {
          const key = token.slice(4).trim().toLowerCase() || 'other';
          const raw = catMap.get(key) ?? key.charAt(0).toUpperCase() + key.slice(1);
          return { token, type: 'cat' as const, key, label: raw };
        }
        return null;
      })
      .filter((x): x is NonNullable<typeof x> => x !== null);
  }, [detectedBrandGroups, settingsBrandGroups, store.availableCategories, store.sidebarPinned]);

  const pinnedFilteredChannels = useMemo(() => {
    if (!activeSidebarFilter) return [];
    if (activeSidebarFilter.type === 'brand') {
      const targetBrand = activeSidebarFilter.key.toLowerCase();
      return latencyFilteredWorking.filter((ch) => extractChannelBrandKey(ch.name) === targetBrand);
    }
    const targetKey = activeSidebarFilter.key.trim().toLowerCase() || 'other';
    return latencyFilteredWorking.filter(
      (ch) => (ch.category.trim().toLowerCase() || 'other') === targetKey
    );
  }, [activeSidebarFilter, latencyFilteredWorking]);

  const orderedShelves = useMemo(() => {
    const out: Array<{ key: string; ids: string[] }> = [];
    if (store.showHomeFavorites && store.favoriteChannels.length > 0) {
      out.push({ key: 'fav', ids: store.favoriteChannels.map((c) => c.id) });
    }
    if (store.showHomeFrequent && frequentWorking.length > 0) {
      out.push({ key: 'freq', ids: frequentWorking.map((c) => c.id) });
    }
    if (store.showHomeRecent && recentWorking.length > 0) {
      out.push({ key: 'recent', ids: recentWorking.map((c) => c.id) });
    }
    for (const g of visibleBrandGroups) {
      if (g.channels.length > 0) {
        out.push({ key: `brand_${g.key}`, ids: g.channels.map((c) => c.id) });
      }
    }
    if (store.showHomeCategories) {
      for (const cat of visibleCategoryNames) {
        const list = channelsByCategory.get(cat) ?? [];
        if (list.length > 0) {
          out.push({ key: `cat_${cat}`, ids: list.map((c) => c.id) });
        }
      }
    }
    return out;
  }, [
    channelsByCategory,
    frequentWorking,
    recentWorking,
    store.favoriteChannels,
    store.showHomeCategories,
    store.showHomeFavorites,
    store.showHomeFrequent,
    store.showHomeRecent,
    visibleBrandGroups,
    visibleCategoryNames,
  ]);

  const scheduleFocusByKey = useCallback(
    (focusKey: string | null | string[], fallbackKey?: string) => {
      sidebarFocusGuardRef.current = true;
      setSidebarExpanded(false);
      if (focusTimerRef.current !== null) window.clearTimeout(focusTimerRef.current);

      const candidates = Array.isArray(focusKey)
        ? [...focusKey, fallbackKey]
        : [focusKey, fallbackKey];

      const tryFocusCandidates = () => {
        for (const k of candidates) {
          if (!k) continue;
          const el = document.querySelector<HTMLElement>(`[data-focus-key="${CSS.escape(k)}"]`);
          if (el) {
            el.focus({ preventScroll: false });
            el.scrollIntoView({ behavior: 'smooth', block: 'nearest', inline: 'nearest' });
            return true;
          }
        }
        return false;
      };

      window.requestAnimationFrame(() => {
        tryFocusCandidates();
      });

      focusTimerRef.current = window.setTimeout(() => {
        if (!tryFocusCandidates()) {
          const firstInMain = mainRef.current?.querySelector<HTMLElement>(
            'button:not([disabled]):not([tabindex="-1"]), [tabindex="0"], a[href]'
          );
          firstInMain?.focus();
        }
        window.setTimeout(() => {
          sidebarFocusGuardRef.current = false;
        }, 120);
      }, 45);
    },
    []
  );

  const pickNeighborId = (ids: string[], targetId: string): string | null => {
    const idx = ids.indexOf(targetId);
    if (idx < 0) return ids[0] ?? null;
    return ids[idx + 1] ?? ids[idx - 1] ?? null;
  };

  const buildRemovalFocusCandidates = useCallback(
    (
      shelfKey: string,
      removedId: string,
      orderedIds: string[],
      source: ChannelMenuState['source']
    ): string[] => {
      const candidates: string[] = [];
      const neighbor = pickNeighborId(orderedIds, removedId);
      if (neighbor) {
        candidates.push(`${shelfKey}_${neighbor}`);
      } else if (
        source === 'fav' ||
        source === 'recent' ||
        source === 'frequent' ||
        source === 'working'
      ) {
        const shelfIdx = orderedShelves.findIndex((s) => s.key === shelfKey);
        if (shelfIdx >= 0) {
          for (let i = shelfIdx + 1; i < orderedShelves.length; i++) {
            const nextId = orderedShelves[i].ids.find((id) => id !== removedId);
            if (nextId) {
              candidates.push(`${orderedShelves[i].key}_${nextId}`);
              break;
            }
          }
          for (let i = shelfIdx - 1; i >= 0; i--) {
            const prevId = orderedShelves[i].ids.find((id) => id !== removedId);
            if (prevId) {
              candidates.push(`${orderedShelves[i].key}_${prevId}`);
              break;
            }
          }
        }
      }
      if (source === 'favpage') candidates.push('favpage_browse_home');
      if (source === 'searchpage') candidates.push('search_input');
      if (source === 'pinned') candidates.push('home_clear_pinned');
      candidates.push('home_voice');
      return candidates;
    },
    [orderedShelves]
  );

  const focusMainPaneFirst = useCallback(() => {
    window.setTimeout(() => {
      const first = mainRef.current?.querySelector<HTMLElement>(
        'button:not([disabled]):not([tabindex="-1"]), [tabindex="0"], a[href]'
      );
      first?.focus();
    }, 30);
  }, []);

  const handleHideFromWatch = (scope: 'standard' | 'incognito', channelId: string) => {
    const rawPool = scope === 'incognito' ? store.incWorkingChannels : latencyFilteredWorking;
    const brandsForScope = scope === 'incognito' ? [] : visibleBrandGroups;
    const { categories: orderedCats, categoryMap: catMap, brandByChannelId } = buildDisplayCategories(
      rawPool,
      brandsForScope
    );
    const grouped = new Map<string, IptvChannel[]>();
    for (const cat of orderedCats) grouped.set(cat, []);
    for (const c of rawPool) {
      const cat = getDisplayCategory(c, catMap, brandByChannelId);
      const arr = grouped.get(cat);
      if (arr) arr.push(c);
      else grouped.set(cat, [c]);
    }
    const ordered = Array.from(grouped.values()).flat();
    const curIdx = ordered.findIndex((c) => c.id === channelId);
    let nextChannel: IptvChannel | null = null;
    if (curIdx >= 0 && ordered.length > 1) {
      for (let offset = 1; offset < ordered.length; offset++) {
        const candidate = ordered[(curIdx + offset) % ordered.length];
        if (candidate && candidate.id !== channelId) {
          nextChannel = candidate;
          break;
        }
      }
    } else {
      nextChannel = ordered.find((c) => c.id !== channelId) ?? null;
    }

    store.hideChannel(scope, channelId);
    if (nextChannel) {
      setActiveWatch({ channel: nextChannel, scope });
    } else {
      setActiveWatch(null);
    }
  };

  const openWatch = (channel: IptvChannel, scope: 'standard' | 'incognito') => {
    store.recordWatch(scope, channel.id);
    if (scope === 'incognito') store.touchProfile2Used();
    setActiveWatch({ channel, scope });
    setSidebarExpanded(false);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  const handleNavigate = (section: NavSection, moveFocusRight = false) => {
    if (section === 'incognito') {
      if (!store.profile2Enabled) {
        setNav('settings');
        setSidebarExpanded(false);
        if (moveFocusRight) focusMainPaneFirst();
        return;
      }
      store.touchProfile2Used();
    }
    setActiveWatch(null);
    setNav(section);
    setSidebarExpanded(false);
    window.scrollTo({ top: 0, behavior: 'smooth' });
    if (moveFocusRight) focusMainPaneFirst();
  };

  useEffect(() => {
    if (!store.profile2Enabled && nav === 'incognito') {
      setActiveWatch(null);
      setNav('home');
    }
  }, [nav, store.profile2Enabled]);

  // Global Back / Escape handling with double-press exit confirmation at root Home
  useEffect(() => {
    const onGlobalKey = (e: globalThis.KeyboardEvent) => {
      if (activeWatch || channelMenu) return;
      const target = e.target as HTMLElement | null;
      if (
        target instanceof HTMLInputElement ||
        target instanceof HTMLTextAreaElement ||
        target instanceof HTMLSelectElement
      ) {
        return;
      }
      if (e.key !== 'Escape' && e.key !== 'Backspace' && e.key !== 'BrowserBack') return;
      e.preventDefault();

      if (sidebarExpanded) {
        if (sidebarMoreOpen) setSidebarMoreOpen(false);
        else {
          setSidebarExpanded(false);
          focusMainPaneFirst();
        }
        return;
      }
      if (nav === 'home' && activeSidebarFilter) {
        setActiveSidebarFilter(null);
        return;
      }
      if (nav === 'home' && searchQuery.trim().length > 0) {
        setSearchQuery('');
        return;
      }
      if (nav !== 'home') {
        setNav('home');
        return;
      }

      const now = Date.now();
      if (now - backExitAtRef.current <= 2500) {
        backExitAtRef.current = 0;
        if (backExitTimerRef.current !== null) window.clearTimeout(backExitTimerRef.current);
        setBackExitToast('Exiting session…');
        backExitTimerRef.current = window.setTimeout(() => setBackExitToast(null), 1200);
        try {
          window.history.back();
        } catch {
          // Ignore
        }
      } else {
        backExitAtRef.current = now;
        setBackExitToast('Press Back again to exit');
        if (backExitTimerRef.current !== null) window.clearTimeout(backExitTimerRef.current);
        backExitTimerRef.current = window.setTimeout(() => {
          backExitAtRef.current = 0;
          setBackExitToast(null);
        }, 2500);
      }
    };

    window.addEventListener('keydown', onGlobalKey);
    return () => window.removeEventListener('keydown', onGlobalKey);
  }, [
    activeSidebarFilter,
    activeWatch,
    channelMenu,
    focusMainPaneFirst,
    nav,
    searchQuery,
    sidebarExpanded,
    sidebarMoreOpen,
  ]);

  const handleVoiceSearch = () => {
    const win = window as unknown as {
      SpeechRecognition?: new () => {
        lang: string;
        interimResults: boolean;
        onresult: (ev: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void;
        onend: () => void;
        onerror: () => void;
        start: () => void;
      };
      webkitSpeechRecognition?: new () => {
        lang: string;
        interimResults: boolean;
        onresult: (ev: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void;
        onend: () => void;
        onerror: () => void;
        start: () => void;
      };
    };
    const Rec = win.SpeechRecognition || win.webkitSpeechRecognition;
    if (!Rec) return;
    try {
      const recognition = new Rec();
      recognition.lang = 'en-US';
      recognition.interimResults = false;
      setVoiceActive(true);
      recognition.onresult = (ev) => {
        const transcript = ev.results?.[0]?.[0]?.transcript ?? '';
        if (transcript) {
          setSearchQuery(transcript);
          setActiveWatch(null);
          setNav('search');
        }
      };
      recognition.onend = () => setVoiceActive(false);
      recognition.onerror = () => setVoiceActive(false);
      recognition.start();
    } catch {
      setVoiceActive(false);
    }
  };

  // Spatial D-pad arrow key navigation inside main content so keyboard arrow keys behave just like the APK TV remote
  const handleMainKeyDown = (e: KeyboardEvent<HTMLElement>) => {
    if (activeWatch || channelMenu) return;
    const active = document.activeElement as HTMLElement | null;
    if (
      active instanceof HTMLInputElement ||
      active instanceof HTMLTextAreaElement ||
      active instanceof HTMLSelectElement
    ) {
      return;
    }
    if (!['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown'].includes(e.key)) return;

    const mainEl = mainRef.current;
    if (!mainEl) return;

    const candidates = Array.from(
      mainEl.querySelectorAll<HTMLElement>(
        'button:not([disabled]):not([tabindex="-1"]), [tabindex="0"], a[href], select:not([disabled])'
      )
    ).filter((el) => el.offsetParent !== null);

    if (candidates.length === 0) return;

    if (!active || !mainEl.contains(active)) {
      if (e.key === 'ArrowRight') {
        e.preventDefault();
        setSidebarExpanded(false);
        candidates[0]?.focus();
      }
      return;
    }

    const curRect = active.getBoundingClientRect();
    const curCx = curRect.left + curRect.width / 2;
    const curCy = curRect.top + curRect.height / 2;

    let best: HTMLElement | null = null;
    let bestScore = Infinity;

    for (const el of candidates) {
      if (el === active) continue;
      const r = el.getBoundingClientRect();
      const cx = r.left + r.width / 2;
      const cy = r.top + r.height / 2;
      const dx = cx - curCx;
      const dy = cy - curCy;

      let match = false;
      let score = Infinity;
      if (e.key === 'ArrowRight' && dx > 10 && Math.abs(dy) < Math.max(curRect.height, r.height) * 1.15) {
        match = true;
        score = dx + Math.abs(dy) * 2.2;
      } else if (e.key === 'ArrowLeft' && dx < -10 && Math.abs(dy) < Math.max(curRect.height, r.height) * 1.15) {
        match = true;
        score = -dx + Math.abs(dy) * 2.2;
      } else if (e.key === 'ArrowDown' && dy > 10) {
        match = true;
        score = dy * 2 + Math.abs(dx) * 0.55;
      } else if (e.key === 'ArrowUp' && dy < -10) {
        match = true;
        score = -dy * 2 + Math.abs(dx) * 0.55;
      }
      if (match && score < bestScore) {
        bestScore = score;
        best = el;
      }
    }

    if (best) {
      e.preventDefault();
      best.focus();
      best.scrollIntoView({ behavior: 'smooth', block: 'nearest', inline: 'nearest' });
    } else if (e.key === 'ArrowLeft') {
      // Pressing Left at the leftmost item expands the left rail just like the Android TV APK
      e.preventDefault();
      setSidebarExpanded(true);
      window.setTimeout(() => {
        (railItemRefs.current[nav] ?? railItemRefs.current.home)?.focus();
      }, 30);
    }
  };

  const handleRailKeyDown = (e: KeyboardEvent<HTMLElement>) => {
    if (e.key === 'Escape') {
      e.preventDefault();
      if (sidebarMoreOpen) {
        setSidebarMoreOpen(false);
      } else {
        setSidebarExpanded(false);
        focusMainPaneFirst();
      }
      return;
    }
    if (e.key === 'ArrowRight') {
      e.preventDefault();
      setSidebarExpanded(false);
      focusMainPaneFirst();
      return;
    }
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault();
      const items = Array.from(
        railRef.current?.querySelectorAll<HTMLElement>('button:not([disabled]), a[href]') ?? []
      );
      if (items.length === 0) return;
      const idx = items.indexOf(document.activeElement as HTMLElement);
      const next =
        e.key === 'ArrowDown'
          ? (idx + 1 + items.length) % items.length
          : (idx - 1 + items.length) % items.length;
      const target = items[next];
      target?.focus();
      target?.scrollIntoView({ block: 'nearest' });
    }
  };

  const watchQueue = useMemo(() => {
    if (!activeWatch) return [];
    if (activeWatch.scope === 'incognito') {
      return store.incWorkingChannels.length > 0 ? store.incWorkingChannels : store.incChannels;
    }
    return latencyFilteredWorking;
  }, [activeWatch, latencyFilteredWorking, store.incChannels, store.incWorkingChannels]);

  const isIncognitoScreen = nav === 'incognito' || activeWatch?.scope === 'incognito';
  const scanPct =
    store.scanProgress.total > 0
      ? Math.min(100, Math.round((store.scanProgress.checked / store.scanProgress.total) * 100))
      : 0;

  // Fullscreen Player Mode (no left rail, matches APK IptvPlayerScreen)
  if (activeWatch) {
    return (
      <div className={isIncognitoScreen ? 'min-h-screen bg-[#0b0b12] text-[#f5f5f7]' : 'min-h-screen bg-[#0a0a0c] text-[#f5f5f7]'}>
        <WatchView
          channel={activeWatch.channel}
          queue={watchQueue}
          brandGroups={activeWatch.scope === 'incognito' ? [] : visibleBrandGroups}
          recentIds={activeWatch.scope === 'incognito' ? store.incRecentIds : store.recentIds}
          watchCounts={activeWatch.scope === 'incognito' ? store.incWatchCounts : store.watchCounts}
          favorites={activeWatch.scope === 'incognito' ? incFavSet : standardFavSet}
          step2Mode={store.playerStep2Mode}
          step3Mode={store.playerStep3Mode}
          step4Mode={store.playerStep4Mode}
          controlsTimeoutSeconds={store.playerControlsTimeoutSeconds}
          errorSkipSeconds={store.errorSkipSeconds}
          showSkipNowButton={store.showSkipNowButton}
          showStayHereButton={store.showStayHereButton}
          epgMap={activeWatch.scope === 'incognito' ? store.incEpgMap : store.epgMap}
          nowTick={store.nowTick}
          incognito={activeWatch.scope === 'incognito'}
          onBack={() => setActiveWatch(null)}
          onSelectChannel={(ch) => openWatch(ch, activeWatch.scope)}
          onToggleFavorite={(id) => store.toggleFavorite(activeWatch.scope, id)}
          onHideChannel={(id) => handleHideFromWatch(activeWatch.scope, id)}
        />
      </div>
    );
  }

  const anyPersonalRowVisible =
    (store.showHomeFavorites && store.favoriteChannels.length > 0) ||
    (store.showHomeFrequent && frequentWorking.length > 0) ||
    (store.showHomeRecent && recentWorking.length > 0) ||
    visibleBrandGroups.length > 0;
  const anyCategoryRowVisible = store.showHomeCategories && visibleCategoryNames.length > 0;
  const allRowsDisabled =
    !store.showHomeFavorites &&
    !store.showHomeFrequent &&
    !store.showHomeRecent &&
    !store.showHomeCategories &&
    !store.customBrandRowsEnabled;

  const trimmedQuery = searchQuery.trim();
  const activeStepOrderText = [
    'Menu',
    stepLabel(store.playerStep2Mode),
    ...(store.playerStep3Mode !== 'none' ? [stepLabel(store.playerStep3Mode)] : []),
    ...(store.playerStep4Mode !== 'none' ? [stepLabel(store.playerStep4Mode)] : []),
  ].join(' → ');

  return (
    <div
      className={`relative min-h-screen w-full transition-colors ${
        isIncognitoScreen ? 'bg-[#0b0b12] text-[#f5f5f7]' : 'bg-[#0a0a0c] text-[#f5f5f7]'
      }`}
    >
      {/* Main content pane sits in fixed 64px-offset slot so thumbnails never go behind the collapsed rail */}
      <main
        ref={mainRef}
        onKeyDown={handleMainKeyDown}
        className="min-h-screen w-full min-w-0 overflow-x-clip pl-16"
      >
        {/* HOME — exact APK HomeIptvScreen structure */}
        {nav === 'home' && (
          <div className="space-y-4 pt-[18px] pb-7">
            {/* Inline YouTube TV-style Home top bar (NO global app header bar & NO category filter bar below search) */}
            <header className="space-y-3 pl-6 pr-7">
              <div className="flex flex-wrap items-center gap-2.5">
                <div className="shrink-0 pr-1">
                  <h1 className="font-display text-xl font-bold leading-tight text-[#f5f5f7]">IPTV</h1>
                  <p className="text-[11px] text-[#b4b4be] tabular-nums">
                    {latencyFilteredWorking.length} live
                    {store.maxLatencyMs > 0 ? ` · ≤${store.maxLatencyMs}ms` : ''}
                  </p>
                </div>

                <TvTextField
                  value={searchQuery}
                  onValueChange={setSearchQuery}
                  placeholder="Press OK to search live channels..."
                  type="search"
                  ariaLabel="Search live channels"
                  className="min-w-[190px] flex-1"
                  dataFocusKey="home_search"
                />

                {searchQuery.length > 0 && (
                  <TvActionButton label="Clear" compact onClick={() => setSearchQuery('')} />
                )}

                <TvActionButton
                  label={voiceActive ? 'Listening...' : 'Voice'}
                  primary
                  compact
                  onClick={handleVoiceSearch}
                  dataFocusKey="home_voice"
                />
                <TvActionButton
                  label={store.scanProgress.active ? `${scanPct}%` : 'Scan'}
                  compact
                  disabled={store.scanProgress.active}
                  onClick={() => void store.scanScopePlaylists('standard')}
                />
                <TvActionButton
                  label="Playlists"
                  compact
                  onClick={() => handleNavigate('playlists')}
                />
                <a
                  href={APK_DOWNLOAD_URL}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-lg border border-white/10 bg-[#24242c] px-3 py-1.5 text-[11.5px] font-medium text-[#e6e6ee] outline-none transition-all duration-150 hover:scale-[1.03] hover:border-white hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f] focus-visible:scale-[1.03] focus-visible:border-white focus-visible:bg-[#f1f1f1] focus-visible:font-bold focus-visible:text-[#0f0f0f]"
                >
                  <Download className="h-3.5 w-3.5" />
                  TV APK
                </a>
              </div>

              {store.scanProgress.active && (
                <ScanProgressBanner
                  label={store.scanProgress.label}
                  checked={store.scanProgress.checked}
                  total={store.scanProgress.total}
                  onCancel={() => store.cancelScan('standard')}
                />
              )}
            </header>

            {trimmedQuery ? (
              <section className="space-y-3 pl-6 pr-7">
                <h2 className="font-display text-base font-bold text-[#f5f5f7]">
                  Search Results ({filteredHomeWorking.length})
                </h2>

                {filteredHomeWorking.length === 0 ? (
                  <EmptyNoticeCard
                    title={`No live channels match "${searchQuery}"`}
                    message="Try searching inside Playlists to also find offline or hidden channels."
                    actionLabel="Open Playlists"
                    onAction={() => handleNavigate('playlists')}
                  />
                ) : (
                  <>
                    <div className={gridClass}>
                      {filteredHomeWorking.slice(0, visibleLimit).map((ch) => (
                        <ChannelCard
                          key={ch.id}
                          channel={ch}
                          isFavorite={standardFavSet.has(ch.id)}
                          epgMap={store.epgMap}
                          nowTick={store.nowTick}
                          size={store.thumbnailSize}
                          focusKey={`search_${ch.id}`}
                          onWatch={(c) => openWatch(c, 'standard')}
                          onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
                          onOpenMenu={(target) => {
                            menuActionHandledRef.current = false;
                            setChannelMenu({
                              channel: target,
                              source: 'working',
                              shelfKey: 'search',
                              orderedIds: filteredHomeWorking.slice(0, visibleLimit).map((c) => c.id),
                            });
                          }}
                        />
                      ))}
                    </div>
                    {filteredHomeWorking.length > visibleLimit && (
                      <div className="flex justify-center pt-1.5">
                        <TvActionButton
                          label={`Show More (${filteredHomeWorking.length - visibleLimit} left)`}
                          onClick={() => setVisibleLimit((n) => n + pageBatchSize)}
                        />
                      </div>
                    )}
                  </>
                )}
              </section>
            ) : activeSidebarFilter ? (
              <section className="space-y-3 pl-6 pr-7">
                <div className="flex flex-wrap items-center justify-between gap-2.5">
                  <div>
                    <h2 className="font-display text-lg font-bold text-[#f5f5f7]">
                      {activeSidebarFilter.label}
                    </h2>
                    <p className="text-xs text-[#b4b4be] tabular-nums">
                      {pinnedFilteredChannels.length} channel(s) · Selected from sidebar
                    </p>
                  </div>
                  <TvActionButton
                    label="Show All Home"
                    compact
                    dataFocusKey="home_clear_pinned"
                    onClick={() => setActiveSidebarFilter(null)}
                  />
                </div>

                {pinnedFilteredChannels.length === 0 ? (
                  <EmptyNoticeCard
                    title={`No live channels in ${activeSidebarFilter.label}`}
                    message="Check Languages or Categories in Settings, or return to all Home channels."
                    actionLabel="Show All Home"
                    onAction={() => setActiveSidebarFilter(null)}
                  />
                ) : (
                  <div className={gridClass}>
                    {pinnedFilteredChannels.map((ch) => (
                      <ChannelCard
                        key={ch.id}
                        channel={ch}
                        isFavorite={standardFavSet.has(ch.id)}
                        epgMap={store.epgMap}
                        nowTick={store.nowTick}
                        size={store.thumbnailSize}
                        focusKey={`pinned_${ch.id}`}
                        onWatch={(c) => openWatch(c, 'standard')}
                        onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
                        onOpenMenu={(target) => {
                          menuActionHandledRef.current = false;
                          setChannelMenu({
                            channel: target,
                            source: 'pinned',
                            shelfKey: 'pinned',
                            orderedIds: pinnedFilteredChannels.map((c) => c.id),
                          });
                        }}
                      />
                    ))}
                  </div>
                )}
              </section>
            ) : (
              <>
                {/* 1. Favorites horizontal shelf */}
                {store.showHomeFavorites && store.favoriteChannels.length > 0 && (
                  <ChannelShelf
                    shelfKey="fav"
                    title="Favorites"
                    channels={store.favoriteChannels}
                    favorites={standardFavSet}
                    epgMap={store.epgMap}
                    nowTick={store.nowTick}
                    size={store.thumbnailSize}
                    headerActionLabel={
                      store.favoriteChannels.length > HOME_ROW_INITIAL
                        ? `View All (${store.favoriteChannels.length})`
                        : undefined
                    }
                    onHeaderAction={
                      store.favoriteChannels.length > HOME_ROW_INITIAL
                        ? () => handleNavigate('favorites')
                        : undefined
                    }
                    onWatch={(c) => openWatch(c, 'standard')}
                    onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
                    onOpenMenu={(target) => {
                      menuActionHandledRef.current = false;
                      setChannelMenu({
                        channel: target,
                        source: 'fav',
                        shelfKey: 'fav',
                        orderedIds: store.favoriteChannels.map((c) => c.id),
                      });
                    }}
                  />
                )}

                {/* 2. Frequently Watched horizontal shelf */}
                {store.showHomeFrequent && frequentWorking.length > 0 && (
                  <ChannelShelf
                    shelfKey="freq"
                    title="Frequently Watched"
                    subtitle="Hold OK / Right-click for options"
                    channels={frequentWorking}
                    favorites={standardFavSet}
                    epgMap={store.epgMap}
                    nowTick={store.nowTick}
                    size={store.thumbnailSize}
                    getSubtitleExtra={(ch) => {
                      const count = store.watchCounts[ch.id] ?? 0;
                      return count > 0 ? `${count}× watched` : undefined;
                    }}
                    onWatch={(c) => openWatch(c, 'standard')}
                    onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
                    onOpenMenu={(target) => {
                      menuActionHandledRef.current = false;
                      setChannelMenu({
                        channel: target,
                        source: 'frequent',
                        shelfKey: 'freq',
                        orderedIds: frequentWorking.map((c) => c.id),
                      });
                    }}
                  />
                )}

                {/* 3. Recently Watched horizontal shelf (max 10) */}
                {store.showHomeRecent && recentWorking.length > 0 && (
                  <ChannelShelf
                    shelfKey="recent"
                    title="Recently Watched"
                    subtitle="Hold OK / Right-click for options"
                    channels={recentWorking}
                    favorites={standardFavSet}
                    epgMap={store.epgMap}
                    nowTick={store.nowTick}
                    size={store.thumbnailSize}
                    initialLimit={MAX_RECENT_DISPLAY}
                    onWatch={(c) => openWatch(c, 'standard')}
                    onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
                    onOpenMenu={(target) => {
                      menuActionHandledRef.current = false;
                      setChannelMenu({
                        channel: target,
                        source: 'recent',
                        shelfKey: 'recent',
                        orderedIds: recentWorking.map((c) => c.id),
                      });
                    }}
                  />
                )}

                {/* 3.5. Custom brand shelves (> 5 channels sharing leading brand name) */}
                {visibleBrandGroups.map((group) => (
                  <ChannelShelf
                    key={`shelf_brand_${group.key}`}
                    shelfKey={`brand_${group.key}`}
                    title={group.name}
                    subtitle="Brand group"
                    channels={group.channels}
                    favorites={standardFavSet}
                    epgMap={store.epgMap}
                    nowTick={store.nowTick}
                    size={store.thumbnailSize}
                    onWatch={(c) => openWatch(c, 'standard')}
                    onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
                    onOpenMenu={(target) => {
                      menuActionHandledRef.current = false;
                      setChannelMenu({
                        channel: target,
                        source: 'working',
                        shelfKey: `brand_${group.key}`,
                        orderedIds: group.channels.map((c) => c.id),
                      });
                    }}
                  />
                ))}

                {/* 4. Category horizontal shelves */}
                {store.showHomeCategories && visibleCategoryNames.length > 0 ? (
                  visibleCategoryNames.map((cat) => {
                    const catChannels = channelsByCategory.get(cat) ?? [];
                    return (
                      <ChannelShelf
                        key={`shelf_cat_${cat}`}
                        shelfKey={`cat_${cat}`}
                        title={cat}
                        channels={catChannels}
                        favorites={standardFavSet}
                        epgMap={store.epgMap}
                        nowTick={store.nowTick}
                        size={store.thumbnailSize}
                        onWatch={(c) => openWatch(c, 'standard')}
                        onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
                        onOpenMenu={(target) => {
                          menuActionHandledRef.current = false;
                          setChannelMenu({
                            channel: target,
                            source: 'working',
                            shelfKey: `cat_${cat}`,
                            orderedIds: catChannels.map((c) => c.id),
                          });
                        }}
                      />
                    );
                  })
                ) : !anyPersonalRowVisible && (!store.showHomeCategories || !anyCategoryRowVisible) ? (
                  <div className="pl-6 pr-7">
                    <EmptyNoticeCard
                      title={
                        allRowsDisabled
                          ? 'All Home rows are turned off'
                          : store.isBootLoading
                          ? 'Loading your saved channels...'
                          : store.scanProgress.active
                          ? 'Scanning playlists for live channels...'
                          : store.filteredOutByLanguage > 0
                          ? 'No channels match your selected languages'
                          : store.filteredOutByCategory > 0
                          ? 'Selected categories are turned off'
                          : filteredOutByLatency > 0
                          ? 'No channels meet your latency limit'
                          : 'No working channels ready yet'
                      }
                      message={
                        allRowsDisabled
                          ? 'Turn on Favorites, Frequently Watched, Recently Watched, Brand Rows, or Category Rows in Settings.'
                          : store.isBootLoading
                          ? 'Restoring cached playlists and live stream statuses.'
                          : store.scanProgress.active
                          ? 'Fastest working channels appear here first. Live show schedules appear directly on each thumbnail.'
                          : store.filteredOutByLanguage > 0
                          ? 'Open Settings → Languages to include more languages or show All Languages.'
                          : store.filteredOutByCategory > 0
                          ? 'Open Settings → Categories & areas to turn categories back on.'
                          : filteredOutByLatency > 0
                          ? 'Adjust your channel latency limit in Settings to display more working channels.'
                          : 'Scan your playlists or open Playlists to inspect offline streams.'
                      }
                      actionLabel={
                        store.isBootLoading || store.scanProgress.active
                          ? undefined
                          : allRowsDisabled || store.filteredOutByLanguage > 0 || store.filteredOutByCategory > 0
                          ? 'Open Settings'
                          : filteredOutByLatency > 0
                          ? 'Show all speeds'
                          : 'Scan playlists'
                      }
                      onAction={
                        store.isBootLoading || store.scanProgress.active
                          ? undefined
                          : allRowsDisabled || store.filteredOutByLanguage > 0 || store.filteredOutByCategory > 0
                          ? () => handleNavigate('settings')
                          : filteredOutByLatency > 0
                          ? () => store.setMaxLatencyMs(0)
                          : () => void store.scanScopePlaylists('standard')
                      }
                    />
                  </div>
                ) : null}

                {/* Compact footer meta matching APK */}
                {latencyFilteredWorking.length > 0 &&
                  (store.filteredOutByLanguage > 0 ||
                    store.filteredOutByCategory > 0 ||
                    filteredOutByLatency > 0 ||
                    store.nonWorkingChannels.length > 0) && (
                    <p className="pl-6 pr-7 pt-1 text-[11px] text-[#b4b4be] tabular-nums">
                      {[
                        store.filteredOutByLanguage > 0
                          ? `${store.filteredOutByLanguage} filtered by language`
                          : null,
                        store.filteredOutByCategory > 0
                          ? `${store.filteredOutByCategory} hidden by category`
                          : null,
                        filteredOutByLatency > 0
                          ? `${filteredOutByLatency} slower hidden`
                          : null,
                        store.nonWorkingChannels.length > 0
                          ? `${store.nonWorkingChannels.length} offline in Playlists`
                          : null,
                      ]
                        .filter(Boolean)
                        .join(' · ')}
                    </p>
                  )}
              </>
            )}
          </div>
        )}

        {/* FAVORITES — exact APK FavoritesIptvScreen */}
        {nav === 'favorites' && (
          <div className="space-y-4 pl-6 pr-7 pt-[18px] pb-7">
            <div>
              <h1 className="font-display text-[22px] font-bold text-[#f5f5f7]">Favorites</h1>
              <p className="mt-0.5 text-xs text-[#b4b4be]">
                Starred channels from any standard playlist. Hold OK or right-click on any channel to manage it.
              </p>
            </div>

            {store.favoriteChannels.length === 0 ? (
              <EmptyNoticeCard
                title="No favorites yet"
                message="Hold OK or right-click on any channel on Home to add it to Favorites."
                actionLabel="Browse Home"
                actionFocusKey="favpage_browse_home"
                onAction={() => handleNavigate('home', true)}
              />
            ) : (
              <div className={gridClass}>
                {store.favoriteChannels.map((ch) => (
                  <ChannelCard
                    key={ch.id}
                    channel={ch}
                    isFavorite
                    epgMap={store.epgMap}
                    nowTick={store.nowTick}
                    size={store.thumbnailSize}
                    focusKey={`favpage_${ch.id}`}
                    onWatch={(c) => openWatch(c, 'standard')}
                    onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
                    onOpenMenu={(target) => {
                      menuActionHandledRef.current = false;
                      setChannelMenu({
                        channel: target,
                        source: 'favpage',
                        shelfKey: 'favpage',
                        orderedIds: store.favoriteChannels.map((c) => c.id),
                      });
                    }}
                  />
                ))}
              </div>
            )}
          </div>
        )}

        {/* PLAYLISTS */}
        {nav === 'playlists' && (
          <PlaylistsView
            scope="standard"
            playlists={store.playlists}
            channels={store.channels}
            hiddenChannels={store.hiddenChannels}
            favorites={standardFavSet}
            scanProgress={store.scanProgress}
            onAddUrl={(p) => store.addPlaylistUrl('standard', p)}
            onAddFile={(p) => store.addPlaylistFile('standard', p)}
            onAddFiles={(items) => store.addPlaylistFiles('standard', items)}
            onUpdatePlaylist={(id, patch) => store.updatePlaylist('standard', id, patch)}
            onDeletePlaylist={(id) => store.deletePlaylist('standard', id)}
            onScanPlaylist={(id) =>
              void store.scanScopePlaylists('standard', undefined, id ? new Set([id]) : undefined)
            }
            onCancelScan={() => store.cancelScan('standard')}
            onRetestChannel={(ch) => store.retestSingleChannel('standard', ch)}
            onWatchChannel={(c) => openWatch(c, 'standard')}
            onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
            onUnhideChannel={(id) => store.unhideChannel('standard', id)}
            onResetDefaults={() => store.resetDefaultPlaylists()}
          />
        )}

        {/* SEARCH — exact APK SearchIptvScreen */}
        {nav === 'search' && (
          <div className="space-y-4 pl-6 pr-7 pt-[18px] pb-7">
            <div className="space-y-2.5">
              <h1 className="font-display text-[22px] font-bold text-[#f5f5f7]">
                Search Working Channels
              </h1>
              <div className="flex flex-wrap items-center gap-2.5">
                <TvTextField
                  value={searchQuery}
                  onValueChange={setSearchQuery}
                  placeholder="Press OK to search live channels..."
                  type="search"
                  ariaLabel="Search working channels"
                  className="min-w-[210px] flex-1"
                  dataFocusKey="search_input"
                />
                {searchQuery && (
                  <TvActionButton label="Clear" onClick={() => setSearchQuery('')} />
                )}
                <TvActionButton
                  label={voiceActive ? 'Listening...' : 'Voice Search'}
                  primary
                  onClick={handleVoiceSearch}
                />
              </div>
              <p className="text-xs text-[#b4b4be] tabular-nums">
                {searchResults.length} matching channels · Uses voice search &amp; default keyboard
              </p>
            </div>

            {searchResults.length === 0 ? (
              <EmptyNoticeCard
                title={`No working channels match "${searchQuery}"`}
                message="Try checking Playlists to find offline, LAN/BDIX, or hidden channels."
                actionLabel="Open Playlists"
                onAction={() => handleNavigate('playlists', true)}
              />
            ) : (
              <div className={gridClass}>
                {searchResults.slice(0, 60).map((ch) => (
                  <ChannelCard
                    key={ch.id}
                    channel={ch}
                    isFavorite={standardFavSet.has(ch.id)}
                    epgMap={store.epgMap}
                    nowTick={store.nowTick}
                    size={store.thumbnailSize}
                    focusKey={`searchpage_${ch.id}`}
                    onWatch={(c) => openWatch(c, 'standard')}
                    onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
                    onOpenMenu={(target) => {
                      menuActionHandledRef.current = false;
                      setChannelMenu({
                        channel: target,
                        source: 'searchpage',
                        shelfKey: 'searchpage',
                        orderedIds: searchResults.slice(0, 60).map((c) => c.id),
                      });
                    }}
                  />
                ))}
              </div>
            )}
          </div>
        )}

        {/* SEPARATE 2ND PROFILE */}
        {nav === 'incognito' && store.profile2Enabled && (
          <IncognitoView
            profileName={store.profile2Name}
            autoDeleteDays={store.profile2AutoDeleteDays}
            lastUsedAt={store.profile2LastUsedAt}
            playlists={store.incPlaylists}
            channels={store.incChannels}
            workingChannels={store.incWorkingChannels}
            favoriteChannels={store.incFavoriteChannels}
            hiddenChannels={store.incHiddenChannels}
            favorites={incFavSet}
            epgMap={store.incEpgMap}
            scanProgress={store.incScanProgress}
            nowTick={store.nowTick}
            thumbnailSize={store.thumbnailSize}
            pinSet={store.incPinSet}
            unlocked={store.incUnlocked}
            onVerifyPin={store.verifyIncognitoPin}
            onSetPin={store.setIncognitoPin}
            onLock={store.lockIncognito}
            onExit={() => {
              store.lockIncognito();
              handleNavigate('home', true);
            }}
            onClearAll={store.clearIncognitoAll}
            onRenameProfile={store.renameProfile2}
            onSetAutoDeleteDays={store.setProfile2AutoDeleteDays}
            onDeleteProfile={() => {
              store.deleteProfile2();
              handleNavigate('home', true);
            }}
            onAddUrl={(p) => store.addPlaylistUrl('incognito', p)}
            onAddFile={(p) => store.addPlaylistFile('incognito', p)}
            onAddFiles={(items) => store.addPlaylistFiles('incognito', items)}
            onUpdatePlaylist={(id, patch) => store.updatePlaylist('incognito', id, patch)}
            onDeletePlaylist={(id) => store.deletePlaylist('incognito', id)}
            onScanPlaylist={(id) =>
              void store.scanScopePlaylists('incognito', undefined, id ? new Set([id]) : undefined)
            }
            onCancelScan={() => store.cancelScan('incognito')}
            onRetestChannel={(ch) => store.retestSingleChannel('incognito', ch)}
            onWatchChannel={(c) => openWatch(c, 'incognito')}
            onToggleFavorite={(id) => store.toggleFavorite('incognito', id)}
            onUnhideChannel={(id) => store.unhideChannel('incognito', id)}
          />
        )}

        {/* SETTINGS — exact APK SettingsScreen card structure & order */}
        {nav === 'settings' && (
          <div className="space-y-3 pl-6 pr-7 pt-[18px] pb-7">
            <div>
              <h1 className="font-display text-[22px] font-bold text-[#f5f5f7]">Settings</h1>
              <p className="mt-0.5 text-xs text-[#b4b4be]">
                Customize Home rows, custom brand shelves, player controls, error auto-skip, and playlist scanning.
              </p>
            </div>

            {/* Thumbnail size */}
            <section className="space-y-2 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <h2 className="text-sm font-semibold text-[#f5f5f7]">Thumbnail size</h2>
              <p className="text-xs text-[#b4b4be]">
                Small shows 4 cards per row, Medium shows 3, and Large shows 2 big cards per row.
              </p>
              <div className="flex flex-wrap gap-2">
                <TvActionButton
                  label="Small"
                  primary={store.thumbnailSize === 'small'}
                  compact
                  onClick={() => store.setThumbnailSize('small')}
                />
                <TvActionButton
                  label="Medium"
                  primary={store.thumbnailSize === 'medium'}
                  compact
                  onClick={() => store.setThumbnailSize('medium')}
                />
                <TvActionButton
                  label="Large"
                  primary={store.thumbnailSize === 'large'}
                  compact
                  onClick={() => store.setThumbnailSize('large')}
                />
              </div>
            </section>

            {/* Home screen rows ON/OFF */}
            <section className="space-y-2 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <h2 className="text-sm font-semibold text-[#f5f5f7]">Home screen rows</h2>
              <p className="text-xs text-[#b4b4be]">
                Turn Home screen horizontal shelves on or off. Rows show up to 20 channels and load 10 more as you scroll right.
              </p>
              <div className="flex flex-wrap gap-2">
                <TvActionButton
                  label={`Favorites: ${store.showHomeFavorites ? 'ON' : 'OFF'}`}
                  primary={store.showHomeFavorites}
                  compact
                  onClick={() => store.setShowHomeFavorites(!store.showHomeFavorites)}
                />
                <TvActionButton
                  label={`Frequently Watched: ${store.showHomeFrequent ? 'ON' : 'OFF'}`}
                  primary={store.showHomeFrequent}
                  compact
                  onClick={() => store.setShowHomeFrequent(!store.showHomeFrequent)}
                />
                <TvActionButton
                  label={`Recently Watched: ${store.showHomeRecent ? 'ON' : 'OFF'}`}
                  primary={store.showHomeRecent}
                  compact
                  onClick={() => store.setShowHomeRecent(!store.showHomeRecent)}
                />
                <TvActionButton
                  label={`Category Rows: ${store.showHomeCategories ? 'ON' : 'OFF'}`}
                  primary={store.showHomeCategories}
                  compact
                  onClick={() => store.setShowHomeCategories(!store.showHomeCategories)}
                />
              </div>
            </section>

            {/* Custom brand categories (> 5 channels sharing the same leading name) */}
            <section className="space-y-2 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <h2 className="text-sm font-semibold text-[#f5f5f7]">
                Custom brand categories (&gt; 5 channels)
              </h2>
              <p className="text-xs text-[#b4b4be]">
                Automatically groups channels with the same leading brand name (e.g. Sony Sab, Sony Mix, Colors HD) into their own Home shelf. Toggle individual brands on or off below.
              </p>
              <div className="flex flex-wrap gap-2">
                <TvActionButton
                  label={`Brand Rows: ${store.customBrandRowsEnabled ? 'ON' : 'OFF'}`}
                  primary={store.customBrandRowsEnabled}
                  compact
                  onClick={() => store.setCustomBrandRowsEnabled(!store.customBrandRowsEnabled)}
                />
                {store.customBrandRowsEnabled && disabledBrandSet.size > 0 && (
                  <TvActionButton label="Turn All ON" compact onClick={store.enableAllBrandGroups} />
                )}
              </div>
              {store.customBrandRowsEnabled && (
                detectedBrandGroups.length === 0 ? (
                  <p className="text-[11px] text-[#b4b4be]">
                    Scan playlists first to detect brand groups with more than 5 matching channels.
                  </p>
                ) : (
                  <div className="space-y-1.5 pt-0.5">
                    <p className="text-[11px] font-semibold text-[#b4b4be]">
                      Detected brands ({detectedBrandGroups.length}):
                    </p>
                    <div className="flex flex-wrap gap-2">
                      {detectedBrandGroups.map((group) => {
                        const enabled = !disabledBrandSet.has(group.key);
                        return (
                          <TvActionButton
                            key={group.key}
                            label={`${group.name} (${group.channels.length}): ${enabled ? 'ON' : 'OFF'}`}
                            primary={enabled}
                            compact
                            onClick={() => store.toggleBrandGroup(group.key)}
                          />
                        );
                      })}
                    </div>
                  </div>
                )
              )}
            </section>

            {/* Channel latency filter */}
            <section className="space-y-2 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <h2 className="text-sm font-semibold text-[#f5f5f7]">Channel latency filter</h2>
              <p className="text-xs text-[#b4b4be]">
                Working channels are sorted fastest-first. Limit latency to keep only the best-responding streams on Home.
              </p>
              <div className="flex flex-wrap gap-2">
                {LATENCY_OPTIONS.map((opt) => (
                  <TvActionButton
                    key={opt.value}
                    label={opt.label}
                    primary={store.maxLatencyMs === opt.value}
                    compact
                    onClick={() => store.setMaxLatencyMs(opt.value)}
                  />
                ))}
              </div>
            </section>

            {/* Player Down 4-Step Control Settings */}
            <section className="space-y-2 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <h2 className="text-sm font-semibold text-[#f5f5f7]">
                Player Down-button controls (4 steps)
              </h2>
              <p className="text-xs text-[#b4b4be]">
                Step 1 is fixed to Menu. Choose Step 2, and optionally enable or skip Step 3 and Step 4.
              </p>
              <p className="text-[11px] font-semibold text-[#ffb4b8]">
                Active order: {activeStepOrderText}
              </p>
              <p className="text-xs font-medium text-[#f5f5f7]">Step 1: Menu (Fixed)</p>

              <p className="text-[11px] font-semibold text-[#b4b4be]">
                Step 2: {stepLabel(store.playerStep2Mode)}
              </p>
              <div className="flex flex-wrap gap-2">
                {STEP2_OPTIONS.map((opt) => (
                  <TvActionButton
                    key={opt.value}
                    label={opt.label}
                    primary={store.playerStep2Mode === opt.value}
                    compact
                    onClick={() => store.setPlayerStep2Mode(opt.value)}
                  />
                ))}
              </div>

              <p className="pt-0.5 text-[11px] font-semibold text-[#b4b4be]">
                Step 3 (optional): {stepLabel(store.playerStep3Mode)}
              </p>
              <div className="flex flex-wrap gap-2">
                {OPTIONAL_STEP_OPTIONS.map((opt) => (
                  <TvActionButton
                    key={opt.value}
                    label={opt.label}
                    primary={store.playerStep3Mode === opt.value}
                    compact
                    onClick={() => store.setPlayerStep3Mode(opt.value)}
                  />
                ))}
              </div>

              <p className="pt-0.5 text-[11px] font-semibold text-[#b4b4be]">
                Step 4 (optional): {stepLabel(store.playerStep4Mode)}
              </p>
              <div className="flex flex-wrap gap-2">
                {OPTIONAL_STEP_OPTIONS.map((opt) => (
                  <TvActionButton
                    key={opt.value}
                    label={opt.label}
                    primary={store.playerStep4Mode === opt.value}
                    compact
                    onClick={() => store.setPlayerStep4Mode(opt.value)}
                  />
                ))}
              </div>

              <p className="pt-1 text-[11px] font-semibold text-[#b4b4be]">
                Controls active duration: {store.playerControlsTimeoutSeconds}s
              </p>
              <div className="flex flex-wrap gap-2">
                {([5, 8, 10, 15, 20, 30, 45, 60] as const).map((sec) => (
                  <TvActionButton
                    key={sec}
                    label={`${sec}s`}
                    primary={store.playerControlsTimeoutSeconds === sec}
                    compact
                    onClick={() => store.setPlayerControlsTimeoutSeconds(sec)}
                  />
                ))}
              </div>
            </section>

            {/* Stream Error Auto-Skip */}
            <section className="space-y-2 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <h2 className="text-sm font-semibold text-[#f5f5f7]">Stream error auto-skip</h2>
              <p className="text-xs text-[#b4b4be]">
                Choose how long to wait before skipping an unavailable channel, and which buttons appear on the transparent error card.
              </p>
              <p className="text-[11px] font-semibold text-[#b4b4be]">Skip delay:</p>
              <div className="flex flex-wrap gap-2">
                {([0, 1, 2, 3, 5, 8, 10] as const).map((sec) => (
                  <TvActionButton
                    key={sec}
                    label={sec === 0 ? 'Off' : `${sec}s`}
                    primary={store.errorSkipSeconds === sec}
                    compact
                    onClick={() => store.setErrorSkipSeconds(sec)}
                  />
                ))}
              </div>
              <p className="pt-0.5 text-[11px] font-semibold text-[#b4b4be]">Overlay buttons:</p>
              <div className="flex flex-wrap gap-2">
                <TvActionButton
                  label={`Skip now: ${store.showSkipNowButton ? 'ON' : 'OFF'}`}
                  primary={store.showSkipNowButton}
                  compact
                  onClick={() => store.setShowSkipNowButton((v) => !v)}
                />
                <TvActionButton
                  label={`Stay here: ${store.showStayHereButton ? 'ON' : 'OFF'}`}
                  primary={store.showStayHereButton}
                  compact
                  onClick={() => store.setShowStayHereButton((v) => !v)}
                />
              </div>
            </section>

            {/* Languages (fixed multi-column grid; counts dynamically reflect active Categories) */}
            <section className="space-y-2.5 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <h2 className="text-sm font-semibold text-[#f5f5f7]">Languages</h2>
                  <p className="mt-0.5 text-xs text-[#b4b4be]">
                    Active:{' '}
                    <span className="font-semibold text-white">
                      {store.isAllLanguagesSelected
                        ? 'All Languages'
                        : store.selectedLanguages.length === 0
                        ? 'None (All OFF)'
                        : store.selectedLanguages
                            .filter((l) => l !== ALL_LANGUAGES_SENTINEL)
                            .slice()
                            .sort()
                            .join(', ')}
                    </span>{' '}
                    · Default: Bangla, Hindi. Counts update based on enabled categories.
                  </p>
                </div>
                <div className="flex shrink-0 items-center gap-2">
                  <TvActionButton
                    label="All Languages"
                    primary={store.isAllLanguagesSelected}
                    compact
                    dataFocusKey="settings_all_langs"
                    onClick={() => store.clearLanguages()}
                  />
                  <TvActionButton
                    label="Turn All OFF"
                    compact
                    disabled={store.selectedLanguages.length === 0}
                    onClick={() => store.turnAllLanguagesOff()}
                  />
                </div>
              </div>
              {store.availableLanguages.length === 0 && (
                <p className="text-[11px] text-[#b4b4be]">
                  Scan playlists to detect all channel languages. Your defaults are already selected below:
                </p>
              )}
              <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 lg:grid-cols-4">
                {(store.availableLanguages.length > 0
                  ? store.availableLanguages
                  : [
                      { name: 'Bangla', count: 0 },
                      { name: 'Hindi', count: 0 },
                    ]
                ).map((lang) => {
                  const enabled =
                    !store.isAllLanguagesSelected && store.selectedLanguages.includes(lang.name);
                  return (
                    <TvFixedGridTile
                      key={lang.name}
                      title={lang.name}
                      subtitle={store.availableLanguages.length > 0 ? `${lang.count} ch` : 'Default'}
                      statusText={enabled ? 'ON' : 'OFF'}
                      active={enabled}
                      onClick={() => store.toggleLanguage(lang.name)}
                    />
                  );
                })}
              </div>
              {store.otherLanguageBreakdown.length > 0 && (
                <p className="text-[11px] text-[#b4b4be]">
                  Inside Other:{' '}
                  {store.otherLanguageBreakdown.map((c) => `${c.name} (${c.count})`).join(', ')} — turn
                  any category on or off below.
                </p>
              )}
            </section>

            {/* Categories & small areas filter (fixed multi-column grid; counts dynamically reflect active Languages) */}
            <section className="space-y-2.5 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <h2 className="text-sm font-semibold text-[#f5f5f7]">
                    Categories &amp; areas ({store.availableCategories.length})
                  </h2>
                  <p className="mt-0.5 text-xs text-[#b4b4be]">
                    Every playlist category and small area (e.g. Tamil, Marathi, Kids, Sports) stays fixed in place. Counts update live when you change Languages above.
                  </p>
                </div>
                {store.availableCategories.length > 0 && (
                  <div className="flex shrink-0 items-center gap-2">
                    <TvActionButton
                      label={
                        store.disabledCategories.length > 0
                          ? `Turn All ON (${store.disabledCategories.length} off)`
                          : 'Turn All ON'
                      }
                      compact
                      disabled={store.disabledCategories.length === 0}
                      onClick={store.enableAllCategories}
                    />
                    <TvActionButton
                      label="Turn All OFF"
                      compact
                      disabled={
                        !store.availableCategories.some(
                          (c) =>
                            !store.disabledCategories.includes(
                              c.name.trim().toLowerCase() || 'other'
                            )
                        )
                      }
                      onClick={store.disableAllCategories}
                    />
                  </div>
                )}
              </div>
              {store.availableCategories.length === 0 ? (
                <p className="text-[11px] text-[#b4b4be]">
                  Scan playlists to detect all categories and regional areas.
                </p>
              ) : (
                <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 lg:grid-cols-4">
                  {store.availableCategories.map((cat) => {
                    const key = cat.name.trim().toLowerCase() || 'other';
                    const enabled = !store.disabledCategories.includes(key);
                    return (
                      <TvFixedGridTile
                        key={cat.name}
                        title={cat.name}
                        subtitle={`${cat.count} ch`}
                        statusText={enabled ? 'ON' : 'OFF'}
                        active={enabled}
                        onClick={() => store.toggleCategoryEnabled(cat.name)}
                      />
                    );
                  })}
                </div>
              )}
            </section>

            {/* Sidebar brand & category shortcuts (fixed multi-column grid + live available counts) */}
            <section className="space-y-2.5 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <h2 className="text-sm font-semibold text-[#f5f5f7]">
                    Sidebar brand &amp; category shortcuts ({store.sidebarPinned.length} pinned)
                  </h2>
                  <p className="mt-0.5 text-xs text-[#b4b4be]">
                    Choose which brands or categories appear in the left sidebar. Up to 5 show directly; extra pinned items open under &ldquo;More&rdquo;. Channel numbers reflect available channels matching active filters.
                  </p>
                </div>
                {(sidebarBrandOptions.length > 0 || sidebarCategoryOptions.length > 0) && (
                  <TvActionButton
                    label={`Clear all (${store.sidebarPinned.length})`}
                    compact
                    disabled={store.sidebarPinned.length === 0}
                    onClick={() => {
                      store.clearSidebarPinned();
                      setActiveSidebarFilter(null);
                    }}
                  />
                )}
              </div>
              {sidebarBrandOptions.length === 0 && sidebarCategoryOptions.length === 0 ? (
                <p className="text-[11px] text-[#b4b4be]">
                  Scan playlists first to pick brands and categories for your sidebar.
                </p>
              ) : (
                <div className="space-y-3 pt-0.5">
                  {sidebarBrandOptions.length > 0 && (
                    <div className="space-y-1.5">
                      <p className="text-[11px] font-semibold text-[#b4b4be]">
                        Brands ({sidebarBrandOptions.length}):
                      </p>
                      <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 lg:grid-cols-4">
                        {sidebarBrandOptions.map((group) => {
                          const token = `brand:${group.key}`;
                          const pinned = store.sidebarPinned.includes(token);
                          return (
                            <TvFixedGridTile
                              key={token}
                              title={group.name}
                              subtitle={`${group.count} ch`}
                              statusText={pinned ? 'PINNED' : 'PIN'}
                              active={pinned}
                              onClick={() => store.toggleSidebarPinned(token)}
                            />
                          );
                        })}
                      </div>
                    </div>
                  )}
                  {sidebarCategoryOptions.length > 0 && (
                    <div className="space-y-1.5">
                      <p className="text-[11px] font-semibold text-[#b4b4be]">
                        Categories ({sidebarCategoryOptions.length}):
                      </p>
                      <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 lg:grid-cols-4">
                        {sidebarCategoryOptions.map((cat) => {
                          const token = `cat:${cat.key}`;
                          const pinned = store.sidebarPinned.includes(token);
                          return (
                            <TvFixedGridTile
                              key={token}
                              title={cat.name}
                              subtitle={`${cat.count} ch`}
                              statusText={pinned ? 'PINNED' : 'PIN'}
                              active={pinned}
                              onClick={() => store.toggleSidebarPinned(token)}
                            />
                          );
                        })}
                      </div>
                    </div>
                  )}
                </div>
              )}
            </section>

            {/* Hidden channels */}
            {store.hiddenChannels.length > 0 && (
              <section className="flex flex-wrap items-center justify-between gap-3.5 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
                <div className="min-w-0 flex-1">
                  <h2 className="text-sm font-semibold text-[#f5f5f7]">
                    Hidden channels
                  </h2>
                  <p className="mt-0.5 text-xs text-[#b4b4be]">
                    {store.hiddenChannels.length} channel(s) hidden from Home, Search, Favorites, and watch lists.
                  </p>
                </div>
                <TvActionButton
                  label="Restore All"
                  compact
                  onClick={() => {
                    store.restoreAllHidden('standard');
                    scheduleFocusByKey('settings_all_langs');
                  }}
                />
              </section>
            )}

            {/* Separate profile (optional) */}
            <section className="space-y-2 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <h2 className="text-sm font-semibold text-[#f5f5f7]">Separate profile (optional)</h2>
              <p className="text-xs text-[#b4b4be]">
                Create a 2nd profile with your own name and separate playlists, favorites, and watch lists. Hidden from the sidebar until created.
              </p>
              {!store.profile2Enabled ? (
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    store.createProfile2(newProfileName.trim() || 'Profile 2');
                    setNewProfileName('');
                    scheduleFocusByKey('settings_profile_action');
                  }}
                  className="flex flex-wrap items-center gap-2.5"
                >
                  <TvTextField
                    value={newProfileName}
                    onValueChange={setNewProfileName}
                    placeholder="Profile name (e.g. Profile 2)"
                    maxLength={28}
                    accent="indigo"
                    className="min-w-[200px] flex-1"
                  />
                  <TvActionButton
                    type="submit"
                    label="Create Profile"
                    primary
                    compact
                    accent="indigo"
                    dataFocusKey="settings_profile_action"
                  />
                </form>
              ) : (
                <div className="space-y-2">
                  <div className="flex flex-wrap gap-2">
                    <TvActionButton
                      label={`Open ${store.profile2Name}`}
                      primary
                      compact
                      accent="indigo"
                      dataFocusKey="settings_profile_action"
                      onClick={() => handleNavigate('incognito', true)}
                    />
                    {settingsConfirmDeleteProfile ? (
                      <>
                        <TvActionButton
                          label="Confirm Delete"
                          primary
                          compact
                          accent="danger"
                          onClick={() => {
                            setSettingsConfirmDeleteProfile(false);
                            store.deleteProfile2();
                            scheduleFocusByKey('settings_profile_action');
                          }}
                        />
                        <TvActionButton
                          label="Cancel"
                          compact
                          onClick={() => {
                            setSettingsConfirmDeleteProfile(false);
                            scheduleFocusByKey('settings_profile_action');
                          }}
                        />
                      </>
                    ) : (
                      <TvActionButton
                        label="Delete Profile"
                        compact
                        onClick={() => setSettingsConfirmDeleteProfile(true)}
                      />
                    )}
                  </div>
                  <p className="text-[11px] text-[#b4b4be]">Auto-delete if unused for:</p>
                  <div className="flex flex-wrap gap-2">
                    {AUTO_DELETE_OPTIONS.map((opt) => (
                      <TvActionButton
                        key={opt.value}
                        label={opt.label}
                        primary={store.profile2AutoDeleteDays === opt.value}
                        compact
                        accent="indigo"
                        onClick={() => store.setProfile2AutoDeleteDays(opt.value)}
                      />
                    ))}
                  </div>
                </div>
              )}
            </section>

            {/* Channel scan schedule */}
            <section className="space-y-2 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <h2 className="text-sm font-semibold text-[#f5f5f7]">Channel scan schedule</h2>
              <p className="text-xs text-[#b4b4be]">
                Choose when playlists verify live channels.{' '}
                {store.lastScanAt > 0
                  ? `Last scanned ${new Date(store.lastScanAt).toLocaleString(undefined, {
                      month: 'short',
                      day: 'numeric',
                      hour: 'numeric',
                      minute: '2-digit',
                    })}.`
                  : 'Not scanned yet.'}
              </p>
              <div className="flex flex-wrap gap-2">
                <TvActionButton
                  label={store.scanProgress.active ? 'Scanning...' : 'Re-scan now'}
                  primary
                  compact
                  disabled={store.scanProgress.active}
                  onClick={() => void store.scanScopePlaylists('standard')}
                />
                {(
                  [
                    { id: 'first_time', label: 'First time only' },
                    { id: 'on_launch', label: 'Every launch' },
                    { id: 'every_n_days', label: `Every ${store.scanIntervalDays}d` },
                  ] as Array<{ id: ScanMode; label: string }>
                ).map((opt) => (
                  <TvActionButton
                    key={opt.id}
                    label={opt.label}
                    primary={store.scanMode === opt.id}
                    compact
                    onClick={() => store.setScanMode(opt.id)}
                  />
                ))}
              </div>

              {store.scanMode === 'every_n_days' && (
                <div className="space-y-1.5 pt-1">
                  <p className="text-[11px] text-[#b4b4be]">Choose interval (days):</p>
                  <div className="flex flex-wrap items-center gap-2">
                    {[1, 2, 3, 7, 14, 30].map((d) => (
                      <TvActionButton
                        key={d}
                        label={`${d}d`}
                        primary={store.scanIntervalDays === d}
                        compact
                        onClick={() => store.setScanIntervalDays(d)}
                      />
                    ))}
                    <TvActionButton
                      label="-1d"
                      compact
                      onClick={() => store.setScanIntervalDays(Math.max(1, store.scanIntervalDays - 1))}
                    />
                    <TvActionButton
                      label="+1d"
                      compact
                      onClick={() => store.setScanIntervalDays(Math.min(365, store.scanIntervalDays + 1))}
                    />
                  </div>
                </div>
              )}
            </section>

            {/* Refresh EPG */}
            <section className="flex flex-wrap items-center justify-between gap-3.5 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <div className="min-w-0 flex-1">
                <h2 className="text-sm font-semibold text-[#f5f5f7]">
                  Refresh program guide (EPG)
                </h2>
                <p className="mt-0.5 text-xs text-[#b4b4be]">
                  Updates the running show and time range displayed directly on channel thumbnails.
                </p>
              </div>
              <TvActionButton
                label="Refresh EPG"
                compact
                onClick={() => void store.refreshAllEpg('standard')}
              />
            </section>

            {/* Backup & Restore Full App Data */}
            <section className="space-y-2.5 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <div>
                <h2 className="text-sm font-semibold text-[#f5f5f7]">
                  Backup &amp; Restore Data
                </h2>
                <p className="mt-0.5 text-xs text-[#b4b4be]">
                  Export playlists ({store.playlists.length}), channels, favorites ({store.favoriteChannels.length}), hidden list ({store.hiddenChannels.length}), settings{store.profile2Enabled ? `, and ${store.profile2Name} data` : ''} into one JSON file (`iptv-data-backup-...`) so everything runs smoothly after reset.
                </p>
              </div>
              <input
                ref={backupInputRef}
                type="file"
                accept=".json,application/json"
                className="hidden"
                onChange={async (e) => {
                  const file = e.target.files?.[0];
                  e.target.value = '';
                  if (!file) return;
                  try {
                    const text = await file.text();
                    const res = store.importBackupData(text, 'standard');
                    if (res.ok) {
                      setBackupError(null);
                      const parts = [
                        res.playlistCount > 0 ? `${res.playlistCount} playlist(s)` : '',
                        `${res.favCount} favorite(s)`,
                        `${res.hiddenCount} hidden`,
                        res.restoredSettings ? 'settings' : '',
                        res.restoredProfile2 ? '2nd profile' : '',
                      ].filter(Boolean);
                      setBackupMessage(`Imported ${parts.join(', ')}.`);
                    } else {
                      setBackupMessage(null);
                      setBackupError(res.error ?? 'Could not import backup file.');
                    }
                  } catch {
                    setBackupMessage(null);
                    setBackupError('Failed to read the selected backup file.');
                  }
                }}
              />
              <div className="flex flex-wrap gap-2">
                <TvActionButton
                  label={`Export Data (${store.playlists.length} pl · ${store.favoriteChannels.length} fav)`}
                  primary
                  compact
                  onClick={() => {
                    const json = store.exportBackupData('standard');
                    const blob = new Blob([json], { type: 'application/json' });
                    const url = URL.createObjectURL(blob);
                    const a = document.createElement('a');
                    a.href = url;
                    a.download = `iptv-data-backup-${new Date().toISOString().slice(0, 10)}.json`;
                    document.body.appendChild(a);
                    a.click();
                    document.body.removeChild(a);
                    URL.revokeObjectURL(url);
                    setBackupError(null);
                    setBackupMessage(
                      `Exported ${store.playlists.length} playlist(s), ${store.favoriteChannels.length} favorite(s), ${store.hiddenChannels.length} hidden, settings${store.profile2Enabled ? `, and ${store.profile2Name}` : ''}.`
                    );
                  }}
                />
                <TvActionButton
                  label="Import Data"
                  compact
                  onClick={() => backupInputRef.current?.click()}
                />
              </div>
              {backupMessage && (
                <p className="rounded-lg border border-emerald-500/30 bg-emerald-950/30 px-3 py-1.5 text-xs text-emerald-300">
                  {backupMessage}
                </p>
              )}
              {backupError && (
                <p className="rounded-lg border border-[#e50914]/35 bg-[#e50914]/15 px-3 py-1.5 text-xs text-red-200">
                  {backupError}
                </p>
              )}
            </section>

            {/* Reset defaults */}
            <section className="flex flex-wrap items-center justify-between gap-3.5 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <div className="min-w-0 flex-1">
                <h2 className="text-sm font-semibold text-[#f5f5f7]">Restore default 3 playlists</h2>
                <p className="mt-0.5 text-xs text-[#b4b4be]">
                  Resets to BDIX IPTV, Mrgify BDIX IPTV, and Rokon IPTV and rescans.
                </p>
              </div>
              <TvActionButton
                label="Reset Defaults"
                compact
                onClick={() => store.resetDefaultPlaylists()}
              />
            </section>

            {/* Tips */}
            <section className="space-y-1.5 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <h2 className="text-sm font-semibold text-[#f5f5f7]">Google TV Remote &amp; Voice Tips</h2>
              <p className="text-xs text-[#b4b4be]">
                Press Left from the edge (or hover the rail) to expand navigation; press Right or Escape to collapse it.
              </p>
              <p className="text-xs text-[#b4b4be]">
                Search boxes stay inactive until clicked or pressed OK/Enter, and Hold OK / Right-click on any channel card opens channel options.
              </p>
              <p className="text-xs text-[#b4b4be]">
                Full screen: Left / Right switches channels in your active list; Down steps through Menu, Step 2, Step 3, and Step 4.
              </p>
            </section>

            {/* Android TV App & Source */}
            <section className="space-y-2 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <h2 className="text-sm font-semibold text-[#f5f5f7]">Android TV App &amp; Source</h2>
              <p className="text-xs text-[#b4b4be]">
                Many BDIX / LAN / HTTP-only IPTV channels play directly on the native Android TV ExoPlayer APK with Google TV voice search and the TV default keyboard.
              </p>
              <div className="flex flex-wrap items-center gap-2 pt-0.5">
                <a
                  href={APK_DOWNLOAD_URL}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-[#e50914] px-3.5 py-1.5 text-xs font-bold text-white transition-all hover:scale-[1.03] hover:bg-[#f1f1f1] hover:text-[#0f0f0f]"
                >
                  <Download className="h-3.5 w-3.5" />
                  Download IPTV APK
                </a>
                <a
                  href="/api/export-android-project"
                  download="IPTV-AndroidTV-Project.zip"
                  className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg border border-white/10 bg-[#24242c] px-3.5 py-1.5 text-xs font-medium text-[#e6e6ee] transition-all hover:scale-[1.03] hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f]"
                >
                  <FolderArchive className="h-3.5 w-3.5" />
                  Download Source ZIP
                </a>
                <a
                  href={REPO_URL}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg border border-white/10 bg-[#24242c] px-3 py-1.5 text-xs font-medium text-[#e6e6ee] transition-all hover:scale-[1.03] hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f]"
                >
                  <ExternalLink className="h-3.5 w-3.5" />
                  GitHub Repo
                </a>
              </div>
            </section>

            {/* About & Developer */}
            <section className="space-y-1.5 rounded-[10px] border border-white/6 bg-[#141418] p-3.5">
              <h2 className="text-sm font-semibold text-[#f5f5f7]">About &amp; Developer</h2>
              <p className="text-xs text-[#b4b4be]">
                Credit: <span className="font-semibold text-[#f5f5f7]">Shahidul Islam</span>
              </p>
              <a
                href="mailto:sirony15@gmail.com"
                className="inline-flex items-center gap-1.5 rounded-lg border border-white/10 bg-[#24242c] px-3 py-1.5 text-xs font-medium text-[#f5f5f7] transition-all hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f]"
              >
                <Mail className="h-3.5 w-3.5" />
                sirony15@gmail.com
              </a>
            </section>
          </div>
        )}
      </main>

      {/* Dimming scrim behind expanded overlay rail (never reflows or pushes content) */}
      {sidebarExpanded && (
        <div
          aria-hidden="true"
          onClick={() => {
            setSidebarExpanded(false);
            focusMainPaneFirst();
          }}
          className="fixed inset-y-0 left-16 right-0 z-20 bg-black/56 transition-opacity duration-170"
        />
      )}

      {/* YouTube TV-style fixed 64px left rail that expands to 220px */}
      <aside
        ref={railRef}
        aria-label="Primary navigation"
        onMouseEnter={() => {
          if (!sidebarFocusGuardRef.current) setSidebarExpanded(true);
        }}
        onMouseLeave={() => setSidebarExpanded(false)}
        onFocus={() => {
          if (!sidebarFocusGuardRef.current && !channelMenu) setSidebarExpanded(true);
        }}
        onBlur={(e) => {
          if (!e.currentTarget.contains(e.relatedTarget as Node | null)) {
            setSidebarExpanded(false);
          }
        }}
        onKeyDown={handleRailKeyDown}
        className={`fixed inset-y-0 left-0 z-30 flex flex-col border-r transition-[width,border-color] duration-170 ease-out ${
          sidebarExpanded ? 'w-[220px] border-white/16 px-2.5' : 'w-16 border-white/8 px-2'
        } ${isIncognitoScreen ? 'bg-[#0e0e17]' : 'bg-[#111116]'} py-3`}
      >
          {/* Top brand mark matching APK */}
          <div
            className={`flex shrink-0 items-center gap-2 py-1.5 ${
              sidebarExpanded ? 'px-2' : 'justify-center'
            }`}
          >
            <span
              className={`flex h-7 w-7 shrink-0 items-center justify-center rounded-full ${
                isIncognitoScreen ? 'bg-[#818cf8] text-[#0f0f0f]' : 'bg-[#e50914] text-white'
              }`}
            >
              <Tv className="h-4 w-4" />
            </span>
            {sidebarExpanded && (
              <span className="truncate font-display text-base font-bold text-[#f5f5f7]">
                IPTV
              </span>
            )}
          </div>

          <nav className="tv-row-scroll mt-1 flex flex-1 flex-col gap-0.5 overflow-y-auto overflow-x-hidden">
            {(
              [
                { id: 'home', label: 'Home', icon: Home },
                { id: 'favorites', label: 'Favorites', icon: Star },
                { id: 'playlists', label: 'Playlists', icon: ListVideo },
                { id: 'search', label: 'Search', icon: Search },
              ] as const
            ).map((item) => {
              const Icon = item.icon;
              const selected =
                item.id === 'home' ? nav === 'home' && !activeSidebarFilter : nav === item.id;
              return (
                <button
                  key={item.id}
                  ref={(el) => {
                    railItemRefs.current[item.id] = el;
                  }}
                  type="button"
                  title={item.label}
                  aria-label={item.label}
                  onClick={() => {
                    if (item.id === 'home') setActiveSidebarFilter(null);
                    handleNavigate(item.id, true);
                  }}
                  className={`group flex w-full shrink-0 items-center rounded-lg py-2 text-[13px] outline-none transition-colors duration-140 ${
                    sidebarExpanded ? 'justify-start gap-3 px-2.5' : 'justify-center px-0'
                  } ${
                    selected
                      ? 'bg-[#23232b] font-bold text-white'
                      : 'bg-transparent font-medium text-[#b4b4be]'
                  } hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f] focus-visible:bg-[#f1f1f1] focus-visible:font-bold focus-visible:text-[#0f0f0f]`}
                >
                  {sidebarExpanded && selected && (
                    <span
                      className={`h-4 w-[3px] shrink-0 rounded-full group-hover:bg-[#0f0f0f] group-focus-visible:bg-[#0f0f0f] ${
                        isIncognitoScreen ? 'bg-[#818cf8]' : 'bg-[#e50914]'
                      }`}
                    />
                  )}
                  <Icon className="h-[18px] w-[18px] shrink-0" />
                  {sidebarExpanded && <span className="truncate">{item.label}</span>}
                </button>
              );
            })}

            {pinnedSidebarItems.length > 0 && (
              <>
                <div
                  className={`my-1.5 h-px shrink-0 bg-white/10 ${sidebarExpanded ? 'mx-2' : 'mx-1'}`}
                />
                {pinnedSidebarItems.slice(0, 5).map((item) => {
                  const selected =
                    nav === 'home' &&
                    activeSidebarFilter?.type === item.type &&
                    activeSidebarFilter?.key === item.key;
                  const monogram = getChannelInitials(item.label);
                  return (
                    <button
                      key={item.token}
                      type="button"
                      title={item.label}
                      aria-label={item.label}
                      onClick={() => {
                        setActiveSidebarFilter({
                          type: item.type,
                          key: item.key,
                          label: item.label,
                        });
                        handleNavigate('home', true);
                      }}
                      className={`group flex w-full shrink-0 items-center rounded-lg py-1.5 text-[12.5px] outline-none transition-colors duration-140 ${
                        sidebarExpanded ? 'justify-start gap-3 px-2.5' : 'justify-center px-0'
                      } ${
                        selected
                          ? 'bg-[#23232b] font-bold text-white'
                          : 'bg-transparent font-medium text-[#b4b4be]'
                      } hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f] focus-visible:bg-[#f1f1f1] focus-visible:font-bold focus-visible:text-[#0f0f0f]`}
                    >
                      {sidebarExpanded && selected && (
                        <span className="h-3.5 w-[3px] shrink-0 rounded-full bg-[#e50914] group-hover:bg-[#0f0f0f] group-focus-visible:bg-[#0f0f0f]" />
                      )}
                      <span
                        className={`flex h-5 w-5 shrink-0 items-center justify-center rounded-md text-[9.5px] font-bold ${
                          selected
                            ? 'bg-[#e50914]/25 text-white group-hover:bg-[#0f0f0f]/15 group-hover:text-[#0f0f0f] group-focus-visible:bg-[#0f0f0f]/15 group-focus-visible:text-[#0f0f0f]'
                            : 'bg-white/8 text-current group-hover:bg-[#0f0f0f]/15 group-focus-visible:bg-[#0f0f0f]/15'
                        }`}
                      >
                        {monogram}
                      </span>
                      {sidebarExpanded && <span className="truncate">{item.label}</span>}
                    </button>
                  );
                })}

                {pinnedSidebarItems.length > 5 && (
                  <>
                    <button
                      type="button"
                      title={sidebarMoreOpen ? 'Show less' : `More (${pinnedSidebarItems.length - 5})`}
                      aria-label={sidebarMoreOpen ? 'Show less' : `More (${pinnedSidebarItems.length - 5})`}
                      aria-expanded={sidebarMoreOpen}
                      onClick={() => {
                        const next = !sidebarMoreOpen;
                        setSidebarMoreOpen(next);
                        if (next) {
                          window.setTimeout(() => overflowPinnedFirstRef.current?.focus(), 30);
                        }
                      }}
                      className={`group flex w-full shrink-0 items-center rounded-lg py-1.5 text-[12.5px] outline-none transition-colors duration-140 ${
                        sidebarExpanded ? 'justify-start gap-3 px-2.5' : 'justify-center px-0'
                      } ${
                        sidebarMoreOpen
                          ? 'bg-[#23232b] font-bold text-white'
                          : 'bg-transparent font-medium text-[#b4b4be]'
                      } hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f] focus-visible:bg-[#f1f1f1] focus-visible:font-bold focus-visible:text-[#0f0f0f]`}
                    >
                      {sidebarMoreOpen ? (
                        <ChevronUp className="h-[18px] w-[18px] shrink-0" />
                      ) : (
                        <ChevronDown className="h-[18px] w-[18px] shrink-0" />
                      )}
                      {sidebarExpanded && (
                        <span className="truncate">
                          {sidebarMoreOpen ? 'Show less' : `More (${pinnedSidebarItems.length - 5})`}
                        </span>
                      )}
                    </button>

                    {sidebarExpanded && sidebarMoreOpen && (
                      <>
                        {pinnedSidebarItems.slice(5).map((item, idx) => {
                          const selected =
                            nav === 'home' &&
                            activeSidebarFilter?.type === item.type &&
                            activeSidebarFilter?.key === item.key;
                          const monogram = getChannelInitials(item.label);
                          return (
                            <button
                              key={item.token}
                              ref={idx === 0 ? overflowPinnedFirstRef : undefined}
                              type="button"
                              title={item.label}
                              aria-label={item.label}
                              onClick={() => {
                                setActiveSidebarFilter({
                                  type: item.type,
                                  key: item.key,
                                  label: item.label,
                                });
                                handleNavigate('home', true);
                              }}
                              className={`group flex w-full shrink-0 items-center justify-start gap-3 rounded-lg px-2.5 py-1.5 text-[12.5px] outline-none transition-colors duration-140 ${
                                selected
                                  ? 'bg-[#23232b] font-bold text-white'
                                  : 'bg-transparent font-medium text-[#b4b4be]'
                              } hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f] focus-visible:bg-[#f1f1f1] focus-visible:font-bold focus-visible:text-[#0f0f0f]`}
                            >
                              {selected && (
                                <span className="h-3.5 w-[3px] shrink-0 rounded-full bg-[#e50914] group-hover:bg-[#0f0f0f] group-focus-visible:bg-[#0f0f0f]" />
                              )}
                              <span
                                className={`flex h-5 w-5 shrink-0 items-center justify-center rounded-md text-[9.5px] font-bold ${
                                  selected
                                    ? 'bg-[#e50914]/25 text-white group-hover:bg-[#0f0f0f]/15 group-hover:text-[#0f0f0f] group-focus-visible:bg-[#0f0f0f]/15 group-focus-visible:text-[#0f0f0f]'
                                    : 'bg-white/8 text-current group-hover:bg-[#0f0f0f]/15 group-focus-visible:bg-[#0f0f0f]/15'
                                }`}
                              >
                                {monogram}
                              </span>
                              <span className="truncate">{item.label}</span>
                            </button>
                          );
                        })}
                      </>
                    )}
                  </>
                )}
              </>
            )}

            <div
              className={`my-1.5 h-px shrink-0 bg-white/10 ${sidebarExpanded ? 'mx-2' : 'mx-1'}`}
            />

            {store.profile2Enabled && (
              <button
                ref={(el) => {
                  railItemRefs.current.incognito = el;
                }}
                type="button"
                title={store.profile2Name}
                aria-label={store.profile2Name}
                onClick={() => handleNavigate('incognito', true)}
                className={`group flex w-full shrink-0 items-center rounded-lg py-2 text-[13px] outline-none transition-colors duration-140 ${
                  sidebarExpanded ? 'justify-start gap-3 px-2.5' : 'justify-center px-0'
                } ${
                  nav === 'incognito'
                    ? 'bg-[#23232b] font-bold text-white'
                    : 'bg-transparent font-medium text-[#b4b4be]'
                } hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f] focus-visible:bg-[#f1f1f1] focus-visible:font-bold focus-visible:text-[#0f0f0f]`}
              >
                {sidebarExpanded && nav === 'incognito' && (
                  <span className="h-4 w-[3px] shrink-0 rounded-full bg-[#818cf8] group-hover:bg-[#0f0f0f] group-focus-visible:bg-[#0f0f0f]" />
                )}
                <User className="h-[18px] w-[18px] shrink-0" />
                {sidebarExpanded && <span className="truncate">{store.profile2Name}</span>}
              </button>
            )}

            <button
              ref={(el) => {
                railItemRefs.current.settings = el;
              }}
              type="button"
              title="Settings"
              aria-label="Settings"
              onClick={() => handleNavigate('settings', true)}
              className={`group flex w-full shrink-0 items-center rounded-lg py-2 text-[13px] outline-none transition-colors duration-140 ${
                sidebarExpanded ? 'justify-start gap-3 px-2.5' : 'justify-center px-0'
              } ${
                nav === 'settings'
                  ? 'bg-[#23232b] font-bold text-white'
                  : 'bg-transparent font-medium text-[#b4b4be]'
              } hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f] focus-visible:bg-[#f1f1f1] focus-visible:font-bold focus-visible:text-[#0f0f0f]`}
            >
              {sidebarExpanded && nav === 'settings' && (
                <span
                  className={`h-4 w-[3px] shrink-0 rounded-full group-hover:bg-[#0f0f0f] group-focus-visible:bg-[#0f0f0f] ${
                    isIncognitoScreen ? 'bg-[#818cf8]' : 'bg-[#e50914]'
                  }`}
                />
              )}
              <Settings className="h-[18px] w-[18px] shrink-0" />
              {sidebarExpanded && <span className="truncate">Settings</span>}
            </button>

            <div className="mt-auto shrink-0 pt-1">
              <a
                href={APK_DOWNLOAD_URL}
                target="_blank"
                rel="noreferrer"
                title="Download Android TV APK"
                aria-label="Download Android TV APK"
                className={`flex w-full items-center rounded-lg py-2 text-[13px] font-medium text-[#b4b4be] outline-none transition-colors duration-140 hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f] focus-visible:bg-[#f1f1f1] focus-visible:font-bold focus-visible:text-[#0f0f0f] ${
                  sidebarExpanded ? 'justify-start gap-3 px-2.5' : 'justify-center px-0'
                }`}
              >
                <Download className="h-[18px] w-[18px] shrink-0" />
                {sidebarExpanded && <span className="truncate">TV APK</span>}
              </a>
            </div>
          </nav>
      </aside>

      {/* Shared Hold-OK / Right-click Channel Action Dialog matching APK ChannelActionDialog */}
      {channelMenu && (
        <ChannelActionDialog
          channel={channelMenu.channel}
          isFavorite={standardFavSet.has(channelMenu.channel.id)}
          onPlay={() => {
            menuActionHandledRef.current = true;
            openWatch(channelMenu.channel, 'standard');
          }}
          onToggleFavorite={() => {
            menuActionHandledRef.current = true;
            const { channel: ch, source, shelfKey, orderedIds } = channelMenu;
            const wasFav = standardFavSet.has(ch.id);
            store.toggleFavorite('standard', ch.id);
            if ((source === 'fav' || source === 'favpage') && wasFav) {
              scheduleFocusByKey(buildRemovalFocusCandidates(shelfKey, ch.id, orderedIds, source));
            } else {
              scheduleFocusByKey(`${shelfKey}_${ch.id}`);
            }
          }}
          onRemoveRecent={
            channelMenu.source === 'recent'
              ? () => {
                  menuActionHandledRef.current = true;
                  const { channel: ch, shelfKey, orderedIds } = channelMenu;
                  store.removeFromRecent('standard', ch.id);
                  scheduleFocusByKey(
                    buildRemovalFocusCandidates(shelfKey, ch.id, orderedIds, 'recent')
                  );
                }
              : undefined
          }
          onRemoveFrequent={
            channelMenu.source === 'frequent'
              ? () => {
                  menuActionHandledRef.current = true;
                  const { channel: ch, shelfKey, orderedIds } = channelMenu;
                  store.removeFromFrequent('standard', ch.id);
                  scheduleFocusByKey(
                    buildRemovalFocusCandidates(shelfKey, ch.id, orderedIds, 'frequent')
                  );
                }
              : undefined
          }
          onHide={() => {
            menuActionHandledRef.current = true;
            const { channel: ch, shelfKey, orderedIds, source } = channelMenu;
            store.hideChannel('standard', ch.id);
            scheduleFocusByKey(buildRemovalFocusCandidates(shelfKey, ch.id, orderedIds, source));
          }}
          onDismiss={() => {
            const { channel: ch, shelfKey } = channelMenu;
            const handled = menuActionHandledRef.current;
            menuActionHandledRef.current = false;
            setChannelMenu(null);
            if (!handled) {
              scheduleFocusByKey(`${shelfKey}_${ch.id}`);
            }
          }}
        />
      )}

      {backExitToast && (
        <div
          role="status"
          aria-live="polite"
          className="pointer-events-none fixed bottom-6 left-1/2 z-50 -translate-x-1/2 rounded-full border border-white/15 bg-black/75 px-4 py-2 text-xs font-medium text-[#f5f5f7] backdrop-blur-md"
        >
          {backExitToast}
        </div>
      )}
    </div>
  );
}
