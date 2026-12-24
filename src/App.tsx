import { useEffect, useMemo, useState } from 'react';
import {
  Download,
  ExternalLink,
  FolderArchive,
  Home,
  ListVideo,
  Mail,
  Menu,
  Mic,
  RefreshCw,
  RotateCcw,
  Search,
  Settings,
  Star,
  Trash2,
  Tv,
  User,
  UserPlus,
  X,
} from 'lucide-react';
import { ChannelCard } from './components/ChannelCard';
import { ChannelShelf, HOME_ROW_INITIAL } from './components/ChannelShelf';
import { IncognitoView } from './components/IncognitoView';
import { PlaylistsView } from './components/PlaylistsView';
import { WatchView } from './components/WatchView';
import {
  APK_DOWNLOAD_URL,
  MAX_RECENT_DISPLAY,
  REPO_URL,
  buildDisplayCategories,
  detectBrandGroups,
  getDisplayCategory,
} from './data/defaultPlaylists';
import { useIptvStore } from './hooks/useIptvStore';
import type { AutoDeleteDays, IptvChannel, MaxLatencyOption, NavSection, ScanMode, ThumbnailSize } from './types/iptv';

const LATENCY_OPTIONS: Array<{ value: MaxLatencyOption; label: string; desc: string }> = [
  { value: 0, label: 'Any', desc: 'All working channels' },
  { value: 800, label: '≤ 800ms', desc: 'Good quality' },
  { value: 400, label: '≤ 400ms', desc: 'Fast & smooth' },
  { value: 200, label: '≤ 200ms', desc: 'Lowest latency' },
];

export default function App() {
  const store = useIptvStore();

  const [nav, setNav] = useState<NavSection>('home');
  const [sidebarOpen, setSidebarOpen] = useState(true);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  const [searchQuery, setSearchQuery] = useState('');
  const [selectedCategory, setSelectedCategory] = useState('All');
  const [activeWatch, setActiveWatch] = useState<{
    channel: IptvChannel;
    scope: 'standard' | 'incognito';
  } | null>(null);
  const [voiceActive, setVoiceActive] = useState(false);
  const [newProfileName, setNewProfileName] = useState('');
  const [settingsConfirmDeleteProfile, setSettingsConfirmDeleteProfile] = useState(false);

  const AUTO_DELETE_OPTIONS: Array<{ value: AutoDeleteDays; label: string }> = [
    { value: 0, label: 'Off' },
    { value: 7, label: '7d' },
    { value: 14, label: '14d' },
    { value: 30, label: '30d' },
    { value: 60, label: '60d' },
    { value: 90, label: '90d' },
  ];

  const isSmall = store.thumbnailSize === 'small';
  const gridClass = isSmall
    ? 'grid grid-cols-2 gap-x-3 gap-y-4 sm:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5 2xl:grid-cols-6'
    : 'grid grid-cols-1 gap-x-4 gap-y-6 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4';

  const pageBatchSize = isSmall ? 36 : 24;
  const [visibleLimit, setVisibleLimit] = useState(pageBatchSize);

  useEffect(() => {
    setVisibleLimit(pageBatchSize);
  }, [selectedCategory, store.maxLatencyMs, pageBatchSize, searchQuery]);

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

  const categories = useMemo(() => ['All', ...displayCategories], [displayCategories]);

  const activeCategory = 'All';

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
    return latencyFilteredWorking.filter((ch) => {
      if (activeCategory !== 'All' && getDisplayCategory(ch, categoryMap) !== activeCategory) return false;
      if (!q) return true;
      return (
        ch.name.toLowerCase().includes(q) ||
        ch.category.toLowerCase().includes(q) ||
        ch.playlistName.toLowerCase().includes(q)
      );
    });
  }, [latencyFilteredWorking, searchQuery, activeCategory, categoryMap]);

  const searchResults = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    // Standard search ONLY searches working standard channels (never Incognito)
    if (!q) return latencyFilteredWorking.slice(0, pageBatchSize);
    return latencyFilteredWorking.filter(
      (ch) =>
        ch.name.toLowerCase().includes(q) ||
        ch.category.toLowerCase().includes(q) ||
        ch.playlistName.toLowerCase().includes(q)
    );
  }, [latencyFilteredWorking, pageBatchSize, searchQuery]);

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

  const visibleCategoryNames = useMemo(() => {
    if (activeCategory === 'All') {
      return displayCategories.filter((cat) => (channelsByCategory.get(cat)?.length ?? 0) > 0);
    }
    return (channelsByCategory.get(activeCategory)?.length ?? 0) > 0 ? [activeCategory] : [];
  }, [activeCategory, displayCategories, channelsByCategory]);

  const workingById = useMemo(() => new Map(store.workingChannels.map((c) => [c.id, c])), [store.workingChannels]);

  const recentWorking = useMemo(() => {
    return store.recentIds
      .map((id) => workingById.get(id))
      .filter((c): c is IptvChannel => c !== undefined)
      .slice(0, MAX_RECENT_DISPLAY);
  }, [store.recentIds, workingById]);

  const frequentWorking = useMemo(() => {
    return store.frequentChannels.filter((ch) => workingById.has(ch.id));
  }, [store.frequentChannels, workingById]);

  const handleHideFromWatch = (scope: 'standard' | 'incognito', channelId: string) => {
    const rawPool = scope === 'incognito' ? store.incWorkingChannels : latencyFilteredWorking;
    // Match category-ordered zapping order so Not Favorite continues from the NEXT channel
    const grouped = new Map<string, IptvChannel[]>();
    for (const c of rawPool) {
      const cat = c.category?.trim() || 'General';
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
    setMobileMenuOpen(false);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  const handleNavigate = (section: NavSection) => {
    if (section === 'incognito') {
      if (!store.profile2Enabled) {
        setNav('settings');
        setMobileMenuOpen(false);
        return;
      }
      store.touchProfile2Used();
    }
    setActiveWatch(null);
    setNav(section);
    setMobileMenuOpen(false);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  useEffect(() => {
    if (!store.profile2Enabled && nav === 'incognito') {
      setActiveWatch(null);
      setNav('home');
    }
  }, [nav, store.profile2Enabled]);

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

  const watchQueue = useMemo(() => {
    if (!activeWatch) return [];
    if (activeWatch.scope === 'incognito') {
      return store.incWorkingChannels.length > 0 ? store.incWorkingChannels : store.incChannels;
    }
    const sameCat = latencyFilteredWorking.filter((c) => c.category === activeWatch.channel.category);
    const others = latencyFilteredWorking.filter((c) => c.category !== activeWatch.channel.category);
    return sameCat.length > 0 ? [...sameCat, ...others] : latencyFilteredWorking;
  }, [activeWatch, latencyFilteredWorking, store.incChannels, store.incWorkingChannels]);

  const navItems: Array<{ id: NavSection; label: string; icon: typeof Home; count?: number }> = [
    { id: 'home', label: 'Home', icon: Home },
    { id: 'favorites', label: 'Favorites', icon: Star, count: store.favoriteChannels.length || undefined },
    { id: 'playlists', label: 'Playlists', icon: ListVideo, count: store.playlists.length || undefined },
    { id: 'search', label: 'Search', icon: Search },
  ];

  const isIncognitoScreen = nav === 'incognito' || activeWatch?.scope === 'incognito';

  const scanPct =
    store.scanProgress.total > 0
      ? Math.min(100, Math.round((store.scanProgress.checked / store.scanProgress.total) * 100))
      : 0;

  return (
    <div
      className={`min-h-screen transition-colors ${
        isIncognitoScreen ? 'bg-[#0b0b12] text-[#f5f5f7]' : 'bg-[#0a0a0c] text-[#f5f5f7]'
      }`}
    >
      {/* YouTube-style 3-zone top bar */}
      <header
        className={`sticky top-0 z-40 flex h-14 items-center justify-between gap-3 border-b px-3 backdrop-blur-md lg:px-4 ${
          isIncognitoScreen
            ? 'border-indigo-400/20 bg-[#0d0d16]/95'
            : 'border-white/8 bg-[#0a0a0c]/95'
        }`}
      >
        {/* Left: menu toggle + brand */}
        <div className="flex shrink-0 items-center gap-2">
          <button
            type="button"
            onClick={() => {
              if (window.innerWidth < 1024) setMobileMenuOpen((v) => !v);
              else setSidebarOpen((v) => !v);
            }}
            aria-label="Toggle navigation"
            className="flex h-9 w-9 items-center justify-center rounded-full text-white/85 hover:bg-white/10 hover:text-white"
          >
            <Menu className="h-5 w-5" />
          </button>

          <button
            type="button"
            onClick={() => handleNavigate('home')}
            className="flex items-center gap-2 whitespace-nowrap pr-2"
          >
            <span
              className={`flex h-7 w-7 items-center justify-center rounded-full ${
                isIncognitoScreen ? 'bg-indigo-500' : 'bg-[#e50914]'
              }`}
            >
              <Tv className="h-4 w-4 text-white" />
            </span>
            <span className="font-display text-[17px] font-bold tracking-tight text-white">
              IPTV
            </span>
          </button>
        </div>

        {/* Center: YouTube search bar */}
        {!isIncognitoScreen && (
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (document.activeElement instanceof HTMLElement) {
                document.activeElement.blur();
              }
              setActiveWatch(null);
              setNav('search');
            }}
            className="hidden max-w-xl flex-1 items-center gap-2 md:flex"
          >
            <div className="flex flex-1 items-center overflow-hidden rounded-full bg-[#141418] ring-1 ring-white/12 focus-within:ring-white/30">
              <input
                type="search"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                placeholder="Search working IPTV channels, categories, playlists..."
                className="w-full bg-transparent px-4 py-1.5 text-sm text-white placeholder-[#8e8e9a] outline-none"
              />
              {searchQuery && (
                <button
                  type="button"
                  onClick={() => setSearchQuery('')}
                  aria-label="Clear search"
                  className="px-2 text-[#9b9ba8] hover:text-white"
                >
                  <X className="h-4 w-4" />
                </button>
              )}
              <button
                type="submit"
                aria-label="Search"
                className="border-l border-white/10 bg-white/6 px-4 py-1.5 text-white/85 hover:bg-white/12 hover:text-white"
              >
                <Search className="h-4 w-4" />
              </button>
            </div>
            <button
              type="button"
              onClick={handleVoiceSearch}
              title="Voice search"
              aria-label="Voice search"
              className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-full transition-colors ${
                voiceActive ? 'bg-[#e50914] text-white' : 'bg-[#141418] text-white/80 hover:bg-white/12 hover:text-white'
              }`}
            >
              <Mic className="h-4 w-4" />
            </button>
          </form>
        )}

        {/* Right: compact utility controls */}
        <div className="flex shrink-0 items-center gap-2">
          {!isIncognitoScreen && (
            <button
              type="button"
              onClick={() => void store.scanScopePlaylists('standard')}
              disabled={store.scanProgress.active}
              title="Rescan all enabled playlists"
              className="inline-flex h-9 items-center gap-1.5 whitespace-nowrap rounded-full bg-white/8 px-3 text-xs font-medium text-white hover:bg-white/14 disabled:opacity-60"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${store.scanProgress.active ? 'animate-spin' : ''}`} />
              <span className="hidden sm:inline">
                {store.scanProgress.active ? `${scanPct}%` : 'Scan'}
              </span>
            </button>
          )}
          <a
            href={APK_DOWNLOAD_URL}
            target="_blank"
            rel="noreferrer"
            className="hidden h-9 items-center gap-1.5 whitespace-nowrap rounded-full bg-[#e50914] px-3.5 text-xs font-semibold text-white hover:bg-[#cc0812] sm:inline-flex"
          >
            <Download className="h-3.5 w-3.5" />
            TV APK
          </a>
        </div>
      </header>

      {/* Mobile slide-over drawer */}
      {mobileMenuOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden">
          <div className="fixed inset-0 bg-black/70" onClick={() => setMobileMenuOpen(false)} />
          <aside className="relative z-10 flex w-64 flex-col bg-[#0e0e13] p-3 ring-1 ring-white/10">
            <div className="mb-3 flex items-center justify-between px-2">
              <span className="flex items-center gap-2">
                <span className="flex h-6 w-6 items-center justify-center rounded-md bg-[#e50914]">
                  <Tv className="h-3.5 w-3.5 text-white" />
                </span>
                <span className="font-display text-base font-bold text-white">IPTV</span>
              </span>
              <button
                type="button"
                onClick={() => setMobileMenuOpen(false)}
                aria-label="Close menu"
                className="rounded-lg p-1.5 text-white/80 hover:bg-white/10"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            <nav className="flex flex-col gap-1">
              {navItems.map((item) => {
                const Icon = item.icon;
                const active = !activeWatch && nav === item.id;
                return (
                  <button
                    key={item.id}
                    type="button"
                    onClick={() => handleNavigate(item.id)}
                    className={`flex items-center justify-between rounded-lg px-3 py-2.5 text-sm font-medium whitespace-nowrap ${
                      active ? 'bg-white/12 text-white' : 'text-[#c8c8d2] hover:bg-white/8'
                    }`}
                  >
                    <span className="flex items-center gap-3">
                      <Icon className="h-4 w-4" />
                      {item.label}
                    </span>
                    {item.count !== undefined && (
                      <span className="text-xs text-[#9b9ba8] tabular-nums">{item.count}</span>
                    )}
                  </button>
                );
              })}
              <div className="my-2 border-t border-white/10" />
              {store.profile2Enabled && (
                <button
                  type="button"
                  onClick={() => handleNavigate('incognito')}
                  className={`flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium whitespace-nowrap ${
                    nav === 'incognito' ? 'bg-indigo-500/20 text-indigo-200' : 'text-[#c8c8d2] hover:bg-white/8'
                  }`}
                >
                  <User className="h-4 w-4" />
                  <span className="truncate">{store.profile2Name}</span>
                </button>
              )}
              <button
                type="button"
                onClick={() => handleNavigate('settings')}
                className={`flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium whitespace-nowrap ${
                  nav === 'settings' ? 'bg-white/12 text-white' : 'text-[#c8c8d2] hover:bg-white/8'
                }`}
              >
                <Settings className="h-4 w-4" />
                Settings
              </button>
            </nav>
          </aside>
        </div>
      )}

      {/* Main layout with YouTube collapsible left rail */}
      <div className="flex min-h-[calc(100vh-56px)]">
        <aside
          className={`hidden shrink-0 flex-col border-r border-white/8 py-3 transition-[width] duration-200 lg:flex ${
            sidebarOpen ? 'w-56 px-2.5' : 'w-[72px] px-1.5'
          } ${isIncognitoScreen ? 'bg-[#0d0d16]' : 'bg-[#0a0a0c]'}`}
        >
          <nav className="sticky top-[68px] flex flex-col gap-1">
            {navItems.map((item) => {
              const Icon = item.icon;
              const active = !activeWatch && nav === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => handleNavigate(item.id)}
                  title={item.label}
                  className={`flex items-center whitespace-nowrap rounded-lg text-sm font-medium transition-all duration-150 ${
                    sidebarOpen ? 'justify-between px-3 py-2.5' : 'flex-col justify-center gap-1 py-2.5 text-[10px]'
                  } ${
                    active
                      ? 'bg-[#e50914]/20 text-white shadow-[0_0_16px_rgba(229,9,20,0.32)] ring-1 ring-[#e50914]/65'
                      : 'text-[#b4b4be] hover:bg-white/8 hover:text-white'
                  }`}
                >
                  <span className={`flex items-center ${sidebarOpen ? 'gap-3' : 'flex-col gap-1'}`}>
                    <Icon className="h-[18px] w-[18px] shrink-0" />
                    <span>{item.label}</span>
                  </span>
                  {sidebarOpen && item.count !== undefined && (
                    <span className="text-xs text-[#9b9ba8] tabular-nums">{item.count}</span>
                  )}
                </button>
              );
            })}

            <div className="my-2 border-t border-white/10" />

            {store.profile2Enabled && (
              <button
                type="button"
                onClick={() => handleNavigate('incognito')}
                title={store.profile2Name}
                className={`flex items-center whitespace-nowrap rounded-lg text-sm font-medium transition-colors ${
                  sidebarOpen ? 'justify-between px-3 py-2.5' : 'flex-col justify-center gap-1 py-2.5 text-[10px]'
                } ${
                  nav === 'incognito'
                    ? 'bg-indigo-500/20 text-indigo-200'
                    : 'text-[#b4b4be] hover:bg-white/7 hover:text-white'
                }`}
              >
                <span className={`flex min-w-0 items-center ${sidebarOpen ? 'gap-3' : 'flex-col gap-1'}`}>
                  <User className="h-[18px] w-[18px] shrink-0" />
                  <span className="truncate">{store.profile2Name}</span>
                </span>
              </button>
            )}

            <button
              type="button"
              onClick={() => handleNavigate('settings')}
              title="Settings"
              className={`flex items-center whitespace-nowrap rounded-lg text-sm font-medium transition-all duration-150 ${
                sidebarOpen ? 'gap-3 px-3 py-2.5' : 'flex-col justify-center gap-1 py-2.5 text-[10px]'
              } ${
                !activeWatch && nav === 'settings'
                  ? 'bg-[#e50914]/22 text-white shadow-[0_0_18px_rgba(229,9,20,0.45)] ring-1 ring-[#e50914]/75'
                  : 'text-[#b4b4be] hover:bg-white/8 hover:text-white'
              }`}
            >
              <Settings className="h-[18px] w-[18px] shrink-0" />
              <span>Settings</span>
            </button>
          </nav>
        </aside>

        {/* Content Area */}
        <main className="min-w-0 flex-1">
          {activeWatch ? (
            <WatchView
              channel={activeWatch.channel}
              queue={watchQueue}
              recentIds={activeWatch.scope === 'incognito' ? store.incRecentIds : store.recentIds}
              watchCounts={activeWatch.scope === 'incognito' ? store.incWatchCounts : store.watchCounts}
              favorites={activeWatch.scope === 'incognito' ? incFavSet : standardFavSet}
              step2Mode={store.playerStep2Mode}
              step3Mode={store.playerStep3Mode}
              step4Mode={store.playerStep4Mode}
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
          ) : (
            <div className="mx-auto w-full max-w-[1680px] px-4 py-4 lg:px-6 lg:py-5">
              {/* Non-blocking live scan bar */}
              {!isIncognitoScreen && store.scanProgress.active && (
                <div className="mb-4 rounded-xl bg-[#141418] px-4 py-2.5 ring-1 ring-white/8">
                  <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
                    <span className="font-medium text-white">{store.scanProgress.label}</span>
                    <div className="flex items-center gap-3 text-[#b4b4be] tabular-nums">
                      <span>
                        {store.scanProgress.checked} / {store.scanProgress.total} ({scanPct}%)
                      </span>
                      <button
                        type="button"
                        onClick={() => store.cancelScan('standard')}
                        className="text-white/75 underline hover:text-white"
                      >
                        Stop
                      </button>
                    </div>
                  </div>
                  <div className="mt-2 h-1 overflow-hidden rounded-full bg-white/10">
                    <div
                      className="h-full bg-[#e50914] transition-all duration-200"
                      style={{ width: `${Math.max(4, scanPct)}%` }}
                    />
                  </div>
                </div>
              )}

              {/* HOME (YouTube TV-style working-only front page with row caps & direct EPG on thumbnails) */}
              {nav === 'home' && (
                <div className="space-y-6">
                  {/* Active search query results grid */}
                  {searchQuery.trim() ? (
                    <section className="space-y-3">
                      <div className="flex flex-wrap items-baseline justify-between gap-2">
                        <h2 className="font-display text-lg font-bold text-white">
                          Search Results ({filteredHomeWorking.length})
                        </h2>
                        <button
                          type="button"
                          onClick={() => setSearchQuery('')}
                          className="text-xs font-medium text-[#a6a6b2] hover:text-white"
                        >
                          Clear search
                        </button>
                      </div>
                      {filteredHomeWorking.length === 0 ? (
                        <div className="rounded-xl bg-[#141418] px-6 py-12 text-center ring-1 ring-white/5">
                          <Search className="mx-auto h-8 w-8 text-white/30" />
                          <p className="mt-3 text-sm font-semibold text-white">
                            No live channels match &ldquo;{searchQuery}&rdquo;
                          </p>
                          <p className="mt-1 text-xs text-[#9b9ba8]">
                            Search inside Playlists to also find offline or hidden channels.
                          </p>
                        </div>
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
                                onHide={() => store.hideChannel('standard', ch.id)}
                                onWatch={(c) => openWatch(c, 'standard')}
                                onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
                              />
                            ))}
                          </div>
                          {filteredHomeWorking.length > visibleLimit && (
                            <div className="flex justify-center pt-2">
                              <button
                                type="button"
                                onClick={() => setVisibleLimit((n) => n + pageBatchSize)}
                                className="rounded-lg bg-white/10 px-5 py-2.5 text-xs font-semibold text-white transition-colors hover:bg-white/16"
                              >
                                Show more ({filteredHomeWorking.length - visibleLimit} remaining)
                              </button>
                            </div>
                          )}
                        </>
                      )}
                    </section>
                  ) : (
                    <>
                      {/* 1. Favorites horizontal shelf */}
                      {activeCategory === 'All' && store.showHomeFavorites && store.favoriteChannels.length > 0 && (
                        <ChannelShelf
                          title="Favorites"
                          channels={store.favoriteChannels}
                          favorites={standardFavSet}
                          epgMap={store.epgMap}
                          nowTick={store.nowTick}
                          size={store.thumbnailSize}
                          headerActionLabel={
                            store.favoriteChannels.length > HOME_ROW_INITIAL
                              ? `View all (${store.favoriteChannels.length})`
                              : undefined
                          }
                          onHeaderAction={
                            store.favoriteChannels.length > HOME_ROW_INITIAL
                              ? () => handleNavigate('favorites')
                              : undefined
                          }
                          onHide={(id) => store.hideChannel('standard', id)}
                          onWatch={(c) => openWatch(c, 'standard')}
                          onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
                        />
                      )}

                      {/* 2. Frequently watched horizontal shelf */}
                      {activeCategory === 'All' && store.showHomeFrequent && frequentWorking.length > 0 && (
                        <ChannelShelf
                          title="Frequently watched"
                          channels={frequentWorking}
                          favorites={standardFavSet}
                          epgMap={store.epgMap}
                          nowTick={store.nowTick}
                          size={store.thumbnailSize}
                          getSubtitleExtra={(ch) => {
                            const count = store.watchCounts[ch.id] ?? 0;
                            return count > 0 ? `${count}× watched` : undefined;
                          }}
                          removeTitle="Remove from Frequently watched"
                          onRemove={(id) => store.removeFromFrequent('standard', id)}
                          onHide={(id) => store.hideChannel('standard', id)}
                          onWatch={(c) => openWatch(c, 'standard')}
                          onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
                        />
                      )}

                      {/* 3. Recently watched horizontal shelf (capped at 10) */}
                      {activeCategory === 'All' && store.showHomeRecent && recentWorking.length > 0 && (
                        <ChannelShelf
                          title="Recently watched"
                          channels={recentWorking}
                          favorites={standardFavSet}
                          epgMap={store.epgMap}
                          nowTick={store.nowTick}
                          size={store.thumbnailSize}
                          initialLimit={MAX_RECENT_DISPLAY}
                          removeTitle="Remove from Recently watched"
                          onRemove={(id) => store.removeFromRecent('standard', id)}
                          onHide={(id) => store.hideChannel('standard', id)}
                          onWatch={(c) => openWatch(c, 'standard')}
                          onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
                        />
                      )}

                      {/* 3.5. Custom brand-name horizontal shelves (> 5 channels sharing the same leading name) */}
                      {activeCategory === 'All' &&
                        visibleBrandGroups.map((group) => (
                          <ChannelShelf
                            key={`shelf-brand-${group.key}`}
                            title={group.name}
                            channels={group.channels}
                            favorites={standardFavSet}
                            epgMap={store.epgMap}
                            nowTick={store.nowTick}
                            size={store.thumbnailSize}
                            onHide={(id) => store.hideChannel('standard', id)}
                            onWatch={(c) => openWatch(c, 'standard')}
                            onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
                          />
                        ))}

                      {/* 4. Category horizontal shelves (one scrollable row per category; > 10 channels else Other) */}
                      {store.showHomeCategories && visibleCategoryNames.length > 0 ? (
                        visibleCategoryNames.map((cat) => {
                          const catChannels = channelsByCategory.get(cat) ?? [];
                          return (
                            <ChannelShelf
                              key={`shelf-cat-${cat}`}
                              title={cat}
                              channels={catChannels}
                              favorites={standardFavSet}
                              epgMap={store.epgMap}
                              nowTick={store.nowTick}
                              size={store.thumbnailSize}
                              onHide={(id) => store.hideChannel('standard', id)}
                              onWatch={(c) => openWatch(c, 'standard')}
                              onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
                            />
                          );
                        })
                      ) : !(
                          activeCategory === 'All' &&
                          ((store.showHomeFavorites && store.favoriteChannels.length > 0) ||
                            (store.showHomeFrequent && frequentWorking.length > 0) ||
                            (store.showHomeRecent && recentWorking.length > 0) ||
                            visibleBrandGroups.length > 0)
                        ) ? (
                        <div className="rounded-xl bg-[#141418] px-6 py-14 text-center ring-1 ring-white/5">
                          <Tv className="mx-auto h-9 w-9 text-white/35" />
                          <p className="mt-3 text-sm font-semibold text-white">
                            {!store.showHomeFavorites &&
                            !store.showHomeFrequent &&
                            !store.showHomeRecent &&
                            !store.showHomeCategories &&
                            !store.customBrandRowsEnabled
                              ? 'All Home rows are turned off'
                              : store.scanProgress.active
                              ? 'Scanning your playlists for live channels...'
                              : store.filteredOutByLanguage > 0
                              ? 'No channels match your selected languages'
                              : filteredOutByLatency > 0
                              ? 'No channels meet your current latency limit'
                              : 'No working channels ready yet'}
                          </p>
                          <p className="mx-auto mt-1 max-w-md text-xs leading-relaxed text-[#9b9ba8]">
                            {!store.showHomeFavorites &&
                            !store.showHomeFrequent &&
                            !store.showHomeRecent &&
                            !store.showHomeCategories &&
                            !store.customBrandRowsEnabled
                              ? 'Turn on Favorites, Frequently watched, Recently watched, Brand rows, or Category rows in Settings.'
                              : store.scanProgress.active
                              ? 'Fastest working channels appear here first. Live show info shows directly on each thumbnail when guide data is available.'
                              : store.filteredOutByLanguage > 0
                              ? 'Open Settings → Languages to include more languages or show all languages.'
                              : filteredOutByLatency > 0
                              ? 'Increase your maximum latency limit in Settings to show more working streams.'
                              : 'Run a scan or check Playlists to inspect offline and BDIX/LAN-only streams.'}
                          </p>
                          <div className="mt-4 flex flex-wrap justify-center gap-2">
                            {!store.showHomeFavorites &&
                            !store.showHomeFrequent &&
                            !store.showHomeRecent &&
                            !store.showHomeCategories &&
                            !store.customBrandRowsEnabled ? (
                              <button
                                type="button"
                                onClick={() => handleNavigate('settings')}
                                className="rounded-lg bg-[#e50914] px-4 py-2 text-xs font-semibold text-white hover:bg-[#cc0812]"
                              >
                                Open Settings
                              </button>
                            ) : !store.scanProgress.active ? (
                              <>
                                {store.filteredOutByLanguage > 0 ? (
                                  <button
                                    type="button"
                                    onClick={() => handleNavigate('settings')}
                                    className="rounded-lg bg-[#e50914] px-4 py-2 text-xs font-semibold text-white hover:bg-[#cc0812]"
                                  >
                                    Open Settings
                                  </button>
                                ) : filteredOutByLatency > 0 ? (
                                  <button
                                    type="button"
                                    onClick={() => store.setMaxLatencyMs(0)}
                                    className="rounded-lg bg-[#e50914] px-4 py-2 text-xs font-semibold text-white hover:bg-[#cc0812]"
                                  >
                                    Show all working speeds
                                  </button>
                                ) : (
                                  <button
                                    type="button"
                                    onClick={() => void store.scanScopePlaylists('standard')}
                                    className="rounded-lg bg-[#e50914] px-4 py-2 text-xs font-semibold text-white hover:bg-[#cc0812]"
                                  >
                                    Scan playlists now
                                  </button>
                                )}
                                <button
                                  type="button"
                                  onClick={() => handleNavigate('playlists')}
                                  className="rounded-lg bg-white/10 px-4 py-2 text-xs font-semibold text-white hover:bg-white/15"
                                >
                                  Open Playlists
                                </button>
                              </>
                            ) : null}
                          </div>
                        </div>
                      ) : null}

                      {/* Subtle status summary for language, latency & offline channels */}
                      {latencyFilteredWorking.length > 0 &&
                        (store.filteredOutByLanguage > 0 ||
                          filteredOutByLatency > 0 ||
                          store.nonWorkingChannels.length > 0) && (
                          <p className="pt-1 text-xs text-[#9b9ba8] tabular-nums">
                            {latencyFilteredWorking.length} live across {displayCategories.length} categories
                            {store.selectedLanguages.length > 0 && store.filteredOutByLanguage > 0 && (
                              <>
                                {' · '}
                                <button
                                  type="button"
                                  onClick={() => handleNavigate('settings')}
                                  className="underline hover:text-white"
                                >
                                  {store.filteredOutByLanguage} filtered by language
                                </button>
                              </>
                            )}
                            {store.maxLatencyMs > 0 && (
                              <>
                                {' · '}≤ {store.maxLatencyMs}ms
                                {filteredOutByLatency > 0 && (
                                  <>
                                    {' '}
                                    (
                                    <button
                                      type="button"
                                      onClick={() => handleNavigate('settings')}
                                      className="underline hover:text-white"
                                    >
                                      {filteredOutByLatency} slower hidden
                                    </button>
                                    )
                                  </>
                                )}
                              </>
                            )}
                            {store.nonWorkingChannels.length > 0 && (
                              <>
                                {' · '}
                                <button
                                  type="button"
                                  onClick={() => handleNavigate('playlists')}
                                  className="underline hover:text-white"
                                >
                                  {store.nonWorkingChannels.length} offline in Playlists
                                </button>
                              </>
                            )}
                          </p>
                        )}
                    </>
                  )}
                </div>
              )}

              {/* FAVORITES */}
              {nav === 'favorites' && (
                <div className="space-y-5">
                  <div>
                    <h1 className="font-display text-2xl font-bold text-white">Favorites</h1>
                    <p className="mt-1 text-sm text-[#a6a6b2]">
                      Starred channels from any standard playlist (up to 2 rows show pinned on Home).
                    </p>
                  </div>
                  {store.favoriteChannels.length === 0 ? (
                    <div className="rounded-xl bg-[#141418] px-6 py-12 text-center ring-1 ring-white/5">
                      <Star className="mx-auto h-9 w-9 text-white/30" />
                      <p className="mt-3 text-sm font-semibold text-white">No starred channels yet</p>
                      <p className="mt-1 text-xs text-[#9b9ba8]">
                        Tap the star icon on any channel card to keep it on your front page.
                      </p>
                    </div>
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
                          onWatch={(c) => openWatch(c, 'standard')}
                          onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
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

              {/* SEARCH */}
              {nav === 'search' && (
                <div className="space-y-5">
                  <div className="flex items-center gap-2 md:hidden">
                    <input
                      type="search"
                      value={searchQuery}
                      onChange={(e) => setSearchQuery(e.target.value)}
                      placeholder="Search channels..."
                      className="flex-1 rounded-lg bg-[#141418] px-3 py-2 text-sm text-white outline-none ring-1 ring-white/12"
                    />
                  </div>
                  <div className="flex flex-wrap items-baseline justify-between gap-2">
                    <h1 className="font-display text-2xl font-bold text-white">
                      {searchQuery.trim() ? `Results for "${searchQuery.trim()}"` : 'Browse fastest channels'}
                    </h1>
                    <span className="text-xs text-[#9b9ba8] tabular-nums">{searchResults.length} channels</span>
                  </div>
                  {searchResults.length === 0 ? (
                    <p className="py-12 text-center text-sm text-[#9b9ba8]">
                      No working channels match your search.
                    </p>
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
                          onWatch={(c) => openWatch(c, 'standard')}
                          onToggleFavorite={(id) => store.toggleFavorite('standard', id)}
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
                    handleNavigate('home');
                  }}
                  onClearAll={store.clearIncognitoAll}
                  onRenameProfile={store.renameProfile2}
                  onSetAutoDeleteDays={store.setProfile2AutoDeleteDays}
                  onDeleteProfile={() => {
                    store.deleteProfile2();
                    handleNavigate('home');
                  }}
                  onAddUrl={(p) => store.addPlaylistUrl('incognito', p)}
                  onAddFile={(p) => store.addPlaylistFile('incognito', p)}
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

              {/* SETTINGS */}
              {nav === 'settings' && (
                <div className="max-w-3xl space-y-5">
                  <div className="flex flex-wrap items-center gap-3">
                    <h1 className="font-display text-2xl font-bold text-white">Settings</h1>
                  </div>
                  <p className="mt-1 text-sm text-[#a6a6b2]">
                    Customize Home rows, custom brand shelves, player controls, error auto-skip, and playlist scanning.
                  </p>

                  <div className="divide-y divide-white/8 overflow-hidden rounded-xl bg-[#141418] ring-1 ring-white/5">
                    {/* Thumbnail Size */}
                    <div className="flex flex-wrap items-center justify-between gap-4 p-4">
                      <div>
                        <p className="text-sm font-semibold text-white">Thumbnail size</p>
                        <p className="text-xs text-[#9b9ba8]">
                          Choose Medium (default) or Small to fit more channels on screen.
                        </p>
                      </div>
                      <div className="flex items-center gap-1.5 rounded-lg bg-[#0a0a0c] p-1 ring-1 ring-white/10">
                        {(['medium', 'small'] as ThumbnailSize[]).map((opt) => (
                          <button
                            key={opt}
                            type="button"
                            onClick={() => store.setThumbnailSize(opt)}
                            className={`whitespace-nowrap rounded-md px-3 py-1.5 text-xs font-semibold capitalize transition-colors ${
                              store.thumbnailSize === opt
                                ? 'bg-[#e50914] text-white'
                                : 'text-[#b4b4be] hover:text-white'
                            }`}
                          >
                            {opt}
                          </button>
                        ))}
                      </div>
                    </div>

                    {/* Latency / Stream Quality Limit */}
                    <div className="flex flex-col gap-3 p-4">
                      <div>
                        <p className="text-sm font-semibold text-white">Channel latency filter</p>
                        <p className="text-xs text-[#9b9ba8]">
                          Working channels are sorted fastest-first. Pick a latency cap to keep only the best-responding streams on Home.
                        </p>
                      </div>
                      <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
                        {LATENCY_OPTIONS.map((opt) => {
                          const active = store.maxLatencyMs === opt.value;
                          return (
                            <button
                              key={opt.value}
                              type="button"
                              onClick={() => store.setMaxLatencyMs(opt.value)}
                              className={`rounded-lg px-3 py-2 text-left transition-colors ring-1 ${
                                active
                                  ? 'bg-[#e50914] text-white ring-[#e50914]'
                                  : 'bg-[#0a0a0c] text-[#d4d4dc] ring-white/10 hover:bg-white/8'
                              }`}
                            >
                              <span className="block text-xs font-semibold tabular-nums">{opt.label}</span>
                              <span className={`block text-[11px] ${active ? 'text-white/85' : 'text-[#9b9ba8]'}`}>
                                {opt.desc}
                              </span>
                            </button>
                          );
                        })}
                      </div>
                    </div>

                    {/* Home screen horizontal rows ON/OFF */}
                    <div className="flex flex-col gap-3 p-4">
                      <div>
                        <p className="text-sm font-semibold text-white">Home screen rows</p>
                        <p className="text-xs text-[#9b9ba8]">
                          Turn each horizontal shelf on or off. Rows show up to 20 channels initially and load 10 more as you scroll right.
                        </p>
                      </div>
                      <div className="flex flex-wrap gap-2">
                        {(
                          [
                            {
                              label: 'Favorites',
                              active: store.showHomeFavorites,
                              toggle: () => store.setShowHomeFavorites(!store.showHomeFavorites),
                            },
                            {
                              label: 'Frequently watched',
                              active: store.showHomeFrequent,
                              toggle: () => store.setShowHomeFrequent(!store.showHomeFrequent),
                            },
                            {
                              label: 'Recently watched',
                              active: store.showHomeRecent,
                              toggle: () => store.setShowHomeRecent(!store.showHomeRecent),
                            },
                            {
                              label: 'Category rows',
                              active: store.showHomeCategories,
                              toggle: () => store.setShowHomeCategories(!store.showHomeCategories),
                            },
                          ] as const
                        ).map((item) => (
                          <button
                            key={item.label}
                            type="button"
                            onClick={item.toggle}
                            className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ring-1 focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:ring-white focus-visible:outline-none ${
                              item.active
                                ? 'bg-[#e50914] text-white ring-[#e50914]'
                                : 'bg-[#212128] text-[#e4e4ec] ring-white/10 hover:bg-white/14'
                            }`}
                          >
                            {item.label}: {item.active ? 'ON' : 'OFF'}
                          </button>
                        ))}
                      </div>
                    </div>

                    {/* Custom brand categories (> 5 channels sharing the same leading name) */}
                    <div className="flex flex-col gap-3 p-4">
                      <div>
                        <p className="text-sm font-semibold text-white">Custom brand categories (&gt; 5 channels)</p>
                        <p className="text-xs text-[#9b9ba8]">
                          Automatically groups channels with the same leading brand name (e.g. Sony Sab, Sony Mix, Colors HD) into their own Home shelf. Toggle each brand on or off individually.
                        </p>
                      </div>
                      <div className="flex flex-wrap gap-2">
                        <button
                          type="button"
                          onClick={() => store.setCustomBrandRowsEnabled(!store.customBrandRowsEnabled)}
                          className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ring-1 focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:ring-white focus-visible:outline-none ${
                            store.customBrandRowsEnabled
                              ? 'bg-[#e50914] text-white ring-[#e50914]'
                              : 'bg-[#212128] text-[#e4e4ec] ring-white/10 hover:bg-white/14'
                          }`}
                        >
                          Brand rows: {store.customBrandRowsEnabled ? 'ON' : 'OFF'}
                        </button>
                        {store.customBrandRowsEnabled && disabledBrandSet.size > 0 && (
                          <button
                            type="button"
                            onClick={store.enableAllBrandGroups}
                            className="rounded-lg bg-[#212128] px-3 py-1.5 text-xs font-semibold text-[#e4e4ec] ring-1 ring-white/10 transition-colors hover:bg-white/14 focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:outline-none"
                          >
                            Turn all ON
                          </button>
                        )}
                      </div>
                      {store.customBrandRowsEnabled && (
                        detectedBrandGroups.length === 0 ? (
                          <p className="text-xs text-[#8f8f9e]">
                            Scan playlists first to detect brand groups with more than 5 matching channels.
                          </p>
                        ) : (
                          <div className="space-y-1.5">
                            <p className="text-[11px] font-semibold uppercase tracking-wide text-[#9b9ba8]">
                              Detected brands ({detectedBrandGroups.length})
                            </p>
                            <div className="flex flex-wrap gap-2">
                              {detectedBrandGroups.map((group) => {
                                const enabled = !disabledBrandSet.has(group.key);
                                return (
                                  <button
                                    key={group.key}
                                    type="button"
                                    onClick={() => store.toggleBrandGroup(group.key)}
                                    className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ring-1 focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:ring-white focus-visible:outline-none ${
                                      enabled
                                        ? 'bg-[#e50914] text-white ring-[#e50914]'
                                        : 'bg-[#212128] text-[#c8c8d4] ring-white/10 hover:bg-white/14'
                                    }`}
                                  >
                                    {group.name} ({group.channels.length}): {enabled ? 'ON' : 'OFF'}
                                  </button>
                                );
                              })}
                            </div>
                          </div>
                        )
                      )}
                    </div>

                    {/* Player Down 4-Step Control Settings */}
                    <div className="flex flex-col gap-3 p-4">
                      <div>
                        <p className="text-sm font-semibold text-white">Player Down-button controls (4 steps)</p>
                        <p className="text-xs text-[#9b9ba8]">
                          Step 1 is fixed to Menu. Choose what Step 2 opens, and optionally configure or turn off Step 3 and Step 4.
                        </p>
                      </div>
                      <p className="text-xs font-medium text-[#d4d4dc]">Step 1: Menu (Fixed)</p>

                      <div className="space-y-1.5">
                        <p className="text-[11px] font-semibold uppercase tracking-wide text-[#9b9ba8]">Step 2</p>
                        <div className="flex flex-wrap gap-2">
                          {(
                            [
                              { value: 'recent', label: 'Recently Watched' },
                              { value: 'frequent', label: 'Most Frequent' },
                              { value: 'favorite', label: 'Favorites' },
                            ] as const
                          ).map((opt) => {
                            const active = store.playerStep2Mode === opt.value;
                            return (
                              <button
                                key={opt.value}
                                type="button"
                                onClick={() => store.setPlayerStep2Mode(opt.value)}
                                className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ring-1 ${
                                  active
                                    ? 'bg-[#e50914] text-white ring-[#e50914]'
                                    : 'bg-[#0a0a0c] text-[#d4d4dc] ring-white/10 hover:bg-white/8'
                                }`}
                              >
                                {opt.label}
                              </button>
                            );
                          })}
                        </div>
                      </div>

                      <p className="text-xs font-semibold text-[#ffb4b8]">
                        Active order:{' '}
                        {[
                          'Menu',
                          store.playerStep2Mode === 'frequent'
                            ? 'Most Frequent'
                            : store.playerStep2Mode === 'favorite'
                            ? 'Favorites'
                            : 'Recently Watched',
                          ...(store.playerStep3Mode !== 'none'
                            ? [
                                {
                                  recent: 'Recent',
                                  frequent: 'Most Frequent',
                                  favorite: 'Favorites',
                                  category: 'Category',
                                  all: 'All Channels',
                                }[store.playerStep3Mode],
                              ]
                            : []),
                          ...(store.playerStep4Mode !== 'none'
                            ? [
                                {
                                  recent: 'Recent',
                                  frequent: 'Most Frequent',
                                  favorite: 'Favorites',
                                  category: 'Category',
                                  all: 'All Channels',
                                }[store.playerStep4Mode],
                              ]
                            : []),
                        ].join(' → ')}
                      </p>

                      <div className="space-y-1.5">
                        <p className="text-[11px] font-semibold uppercase tracking-wide text-[#9b9ba8]">
                          Step 3 (Optional):{' '}
                          <span className="text-white">
                            {store.playerStep3Mode === 'none'
                              ? 'Off (Skip)'
                              : {
                                  recent: 'Recent',
                                  frequent: 'Most Frequent',
                                  favorite: 'Favorites',
                                  category: 'Category',
                                  all: 'All Channels',
                                }[store.playerStep3Mode]}
                          </span>
                        </p>
                        <div className="flex flex-wrap gap-2">
                          {(
                            [
                              { value: 'recent', label: 'Recent' },
                              { value: 'frequent', label: 'Most Frequent' },
                              { value: 'favorite', label: 'Favorites' },
                              { value: 'category', label: 'Category' },
                              { value: 'all', label: 'All Channels' },
                              { value: 'none', label: 'Off (Skip)' },
                            ] as const
                          ).map((opt) => {
                            const active = store.playerStep3Mode === opt.value;
                            return (
                              <button
                                key={opt.value}
                                type="button"
                                onClick={() => store.setPlayerStep3Mode(opt.value)}
                                className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ring-1 focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:ring-white focus-visible:outline-none ${
                                  active
                                    ? 'bg-[#e50914] text-white ring-[#e50914]'
                                    : 'bg-[#212128] text-[#e4e4ec] ring-white/10 hover:bg-white/14'
                                }`}
                              >
                                {opt.label}
                              </button>
                            );
                          })}
                        </div>
                      </div>

                      <div className="space-y-1.5">
                        <p className="text-[11px] font-semibold uppercase tracking-wide text-[#9b9ba8]">
                          Step 4 (Optional):{' '}
                          <span className="text-white">
                            {store.playerStep4Mode === 'none'
                              ? 'Off (Skip)'
                              : {
                                  recent: 'Recent',
                                  frequent: 'Most Frequent',
                                  favorite: 'Favorites',
                                  category: 'Category',
                                  all: 'All Channels',
                                }[store.playerStep4Mode]}
                          </span>
                        </p>
                        <div className="flex flex-wrap gap-2">
                          {(
                            [
                              { value: 'recent', label: 'Recent' },
                              { value: 'frequent', label: 'Most Frequent' },
                              { value: 'favorite', label: 'Favorites' },
                              { value: 'category', label: 'Category' },
                              { value: 'all', label: 'All Channels' },
                              { value: 'none', label: 'Off (Skip)' },
                            ] as const
                          ).map((opt) => {
                            const active = store.playerStep4Mode === opt.value;
                            return (
                              <button
                                key={opt.value}
                                type="button"
                                onClick={() => store.setPlayerStep4Mode(opt.value)}
                                className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ring-1 focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:ring-white focus-visible:outline-none ${
                                  active
                                    ? 'bg-[#e50914] text-white ring-[#e50914]'
                                    : 'bg-[#212128] text-[#e4e4ec] ring-white/10 hover:bg-white/14'
                                }`}
                              >
                                {opt.label}
                              </button>
                            );
                          })}
                        </div>
                      </div>
                    </div>

                    {/* Stream Error Auto-Skip Delay & Overlay Buttons */}
                    <div className="flex flex-col gap-3 p-4">
                      <div>
                        <p className="text-sm font-semibold text-white">Stream error auto-skip</p>
                        <p className="text-xs text-[#9b9ba8]">
                          Choose how long to wait before skipping an unavailable channel, and which buttons appear on the transparent error card.
                        </p>
                      </div>
                      <div className="space-y-1.5">
                        <p className="text-[11px] font-semibold uppercase tracking-wide text-[#9b9ba8]">Skip delay</p>
                        <div className="flex flex-wrap gap-2">
                          {([0, 1, 2, 3, 5, 8, 10] as const).map((sec) => {
                            const active = store.errorSkipSeconds === sec;
                            return (
                              <button
                                key={sec}
                                type="button"
                                onClick={() => store.setErrorSkipSeconds(sec)}
                                className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ring-1 ${
                                  active
                                    ? 'bg-[#e50914] text-white ring-[#e50914]'
                                    : 'bg-[#0a0a0c] text-[#d4d4dc] ring-white/10 hover:bg-white/8'
                                }`}
                              >
                                {sec === 0 ? 'Off' : `${sec}s`}
                              </button>
                            );
                          })}
                        </div>
                      </div>
                      <div className="space-y-1.5">
                        <p className="text-[11px] font-semibold uppercase tracking-wide text-[#9b9ba8]">Overlay buttons</p>
                        <div className="flex flex-wrap gap-2">
                          <button
                            type="button"
                            onClick={() => store.setShowSkipNowButton((v) => !v)}
                            className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ring-1 ${
                              store.showSkipNowButton
                                ? 'bg-[#e50914] text-white ring-[#e50914]'
                                : 'bg-[#0a0a0c] text-[#d4d4dc] ring-white/10 hover:bg-white/8'
                            }`}
                          >
                            &ldquo;Skip now&rdquo;: {store.showSkipNowButton ? 'On' : 'Off'}
                          </button>
                          <button
                            type="button"
                            onClick={() => store.setShowStayHereButton((v) => !v)}
                            className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ring-1 ${
                              store.showStayHereButton
                                ? 'bg-[#e50914] text-white ring-[#e50914]'
                                : 'bg-[#0a0a0c] text-[#d4d4dc] ring-white/10 hover:bg-white/8'
                            }`}
                          >
                            &ldquo;Stay here&rdquo;: {store.showStayHereButton ? 'On' : 'Off'}
                          </button>
                        </div>
                      </div>
                    </div>

                    {/* Channel Language Filter (dynamic from loaded playlists) */}
                    <div className="flex flex-col gap-3 p-4">
                      <div className="flex flex-wrap items-start justify-between gap-2">
                        <div>
                          <p className="text-sm font-semibold text-white">Languages</p>
                          <p className="text-xs text-[#9b9ba8]">
                            Active:{' '}
                            <span className="font-semibold text-white">
                              {store.selectedLanguages.length === 0
                                ? 'All languages'
                                : store.selectedLanguages.join(', ')}
                            </span>{' '}
                            · Default: Bangla, Hindi. Unselected languages are hidden on Home, Search, and watch lists.
                          </p>
                        </div>
                        {store.selectedLanguages.length > 0 && (
                          <button
                            type="button"
                            onClick={() => store.clearLanguages()}
                            className="whitespace-nowrap text-xs font-medium text-[#e50914] hover:underline"
                          >
                            Show all languages
                          </button>
                        )}
                      </div>
                      {store.availableLanguages.length === 0 && (
                        <p className="text-xs text-[#8e8e9a]">
                          Scan playlists to detect all available channel languages. Your defaults are preselected below:
                        </p>
                      )}
                      <div className="flex flex-wrap gap-2">
                        <button
                          type="button"
                          onClick={() => store.clearLanguages()}
                          className={`whitespace-nowrap rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ring-1 ${
                            store.selectedLanguages.length === 0
                              ? 'bg-[#e50914] text-white ring-[#e50914]'
                              : 'bg-[#0a0a0c] text-[#d4d4dc] ring-white/10 hover:bg-white/8'
                          }`}
                        >
                          All languages
                        </button>
                        {(store.availableLanguages.length > 0
                          ? store.availableLanguages
                          : [{ name: 'Bangla', count: 0 }, { name: 'Hindi', count: 0 }]
                        ).map((lang) => {
                          const active = store.selectedLanguages.includes(lang.name);
                          return (
                            <button
                              key={lang.name}
                              type="button"
                              onClick={() => store.toggleLanguage(lang.name)}
                              className={`whitespace-nowrap rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ring-1 tabular-nums ${
                                active
                                  ? 'bg-[#e50914] text-white ring-[#e50914]'
                                  : 'bg-[#0a0a0c] text-[#d4d4dc] ring-white/10 hover:bg-white/8'
                              }`}
                            >
                              {lang.count > 0 ? `${lang.name} · ${lang.count}` : lang.name}
                            </button>
                          );
                        })}
                      </div>
                    </div>

                    {/* Restore hidden ("Not favorite") channels */}
                    {store.hiddenChannels.length > 0 && (
                      <div className="flex flex-wrap items-center justify-between gap-4 p-4">
                        <div>
                          <p className="text-sm font-semibold text-white">Hidden channels</p>
                          <p className="text-xs text-[#9b9ba8]">
                            {store.hiddenChannels.length} channel{store.hiddenChannels.length === 1 ? '' : 's'} marked Not favorite and hidden from Home.
                          </p>
                        </div>
                        <button
                          type="button"
                          onClick={() => store.restoreAllHidden('standard')}
                          className="inline-flex items-center gap-1.5 rounded-lg bg-white/10 px-3.5 py-2 text-xs font-semibold text-white hover:bg-white/15"
                        >
                          <RotateCcw className="h-3.5 w-3.5" />
                          Restore all ({store.hiddenChannels.length})
                        </button>
                      </div>
                    )}

                    {/* Optional Separate 2nd Profile */}
                    <div className="flex flex-col gap-3 p-4">
                      <div>
                        <p className="text-sm font-semibold text-white">Separate profile (optional)</p>
                        <p className="text-xs text-[#9b9ba8]">
                          Create a 2nd profile with your own name and separate playlists, favorites, and watch lists. It stays hidden from the sidebar unless you create it.
                        </p>
                      </div>

                      {!store.profile2Enabled ? (
                        <form
                          onSubmit={(e) => {
                            e.preventDefault();
                            store.createProfile2(newProfileName || 'Profile 2');
                            setNewProfileName('');
                          }}
                          className="flex flex-wrap items-center gap-2"
                        >
                          <input
                            type="text"
                            value={newProfileName}
                            onChange={(e) => setNewProfileName(e.target.value)}
                            placeholder="Profile name (e.g. Profile 2)"
                            maxLength={28}
                            className="min-w-[200px] flex-1 rounded-lg bg-[#0a0a0c] px-3 py-2 text-sm text-white outline-none ring-1 ring-white/10 focus:ring-white/30"
                          />
                          <button
                            type="submit"
                            className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-indigo-500 px-4 py-2 text-xs font-semibold text-white hover:bg-indigo-400"
                          >
                            <UserPlus className="h-3.5 w-3.5" />
                            Create profile
                          </button>
                        </form>
                      ) : (
                        <div className="space-y-3 rounded-lg bg-[#0a0a0c] p-3.5 ring-1 ring-white/8">
                          <div className="flex flex-wrap items-center justify-between gap-2">
                            <div className="flex items-center gap-2">
                              <User className="h-4 w-4 text-indigo-300" />
                              <span className="text-sm font-semibold text-white">{store.profile2Name}</span>
                              <span className="text-xs text-[#9b9ba8]">
                                · {store.incPlaylists.length} playlist{store.incPlaylists.length === 1 ? '' : 's'}
                              </span>
                            </div>
                            <div className="flex flex-wrap items-center gap-2">
                              <button
                                type="button"
                                onClick={() => handleNavigate('incognito')}
                                className="whitespace-nowrap rounded-lg bg-indigo-500 px-3 py-1.5 text-xs font-semibold text-white hover:bg-indigo-400"
                              >
                                Open
                              </button>
                              {settingsConfirmDeleteProfile ? (
                                <>
                                  <button
                                    type="button"
                                    onClick={() => {
                                      store.deleteProfile2();
                                      setSettingsConfirmDeleteProfile(false);
                                    }}
                                    className="whitespace-nowrap rounded-lg bg-red-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-red-500"
                                  >
                                    Confirm delete
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => setSettingsConfirmDeleteProfile(false)}
                                    className="whitespace-nowrap rounded-lg bg-white/10 px-2.5 py-1.5 text-xs text-[#d4d4dc] hover:bg-white/15"
                                  >
                                    Cancel
                                  </button>
                                </>
                              ) : (
                                <button
                                  type="button"
                                  onClick={() => setSettingsConfirmDeleteProfile(true)}
                                  className="inline-flex items-center gap-1 whitespace-nowrap rounded-lg bg-red-500/15 px-3 py-1.5 text-xs font-semibold text-red-300 ring-1 ring-red-500/30 hover:bg-red-500/25"
                                >
                                  <Trash2 className="h-3.5 w-3.5" />
                                  Delete
                                </button>
                              )}
                            </div>
                          </div>

                          <div className="flex flex-wrap items-center gap-2">
                            <span className="text-xs text-[#a6a6b2]">Auto-delete if unused for:</span>
                            <div className="flex flex-wrap gap-1.5">
                              {AUTO_DELETE_OPTIONS.map((opt) => {
                                const active = store.profile2AutoDeleteDays === opt.value;
                                return (
                                  <button
                                    key={opt.value}
                                    type="button"
                                    onClick={() => store.setProfile2AutoDeleteDays(opt.value)}
                                    className={`whitespace-nowrap rounded-md px-2.5 py-1 text-[11px] font-semibold transition-colors ${
                                      active
                                        ? 'bg-indigo-500 text-white'
                                        : 'bg-white/8 text-[#c8c8d2] hover:bg-white/14'
                                    }`}
                                  >
                                    {opt.label}
                                  </button>
                                );
                              })}
                            </div>
                          </div>
                        </div>
                      )}
                    </div>

                    {/* Channel scan schedule */}
                    <div className="space-y-3 p-4">
                      <div className="flex flex-wrap items-start justify-between gap-3">
                        <div>
                          <p className="text-sm font-semibold text-white">Channel scan schedule</p>
                          <p className="text-xs text-[#9b9ba8]">
                            Choose when playlists automatically check for working channels.
                            {store.lastScanAt > 0
                              ? ` Last scanned ${new Date(store.lastScanAt).toLocaleString(undefined, {
                                  month: 'short',
                                  day: 'numeric',
                                  hour: 'numeric',
                                  minute: '2-digit',
                                })}.`
                              : ' Not scanned yet.'}
                          </p>
                        </div>
                        <button
                          type="button"
                          onClick={() => void store.scanScopePlaylists('standard')}
                          disabled={store.scanProgress.active}
                          className="inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-lg bg-[#e50914] px-3.5 py-2 text-xs font-semibold text-white hover:bg-[#cc0812] disabled:opacity-60"
                        >
                          <RefreshCw className={`h-3.5 w-3.5 ${store.scanProgress.active ? 'animate-spin' : ''}`} />
                          {store.scanProgress.active ? 'Scanning...' : 'Re-scan now'}
                        </button>
                      </div>

                      <div className="flex flex-wrap gap-2">
                        {(
                          [
                            { id: 'first_time', label: 'First time only', desc: 'Default · reuse saved list on launch' },
                            { id: 'on_launch', label: 'Every launch', desc: 'Auto-scan each time app opens' },
                            { id: 'every_n_days', label: `Every ${store.scanIntervalDays} day${store.scanIntervalDays === 1 ? '' : 's'}`, desc: 'Auto-scan when due' },
                          ] as Array<{ id: ScanMode; label: string; desc: string }>
                        ).map((opt) => {
                          const active = store.scanMode === opt.id;
                          return (
                            <button
                              key={opt.id}
                              type="button"
                              onClick={() => store.setScanMode(opt.id)}
                              className={`flex flex-col items-start rounded-lg px-3.5 py-2 text-left transition-colors ${
                                active
                                  ? 'bg-[#e50914] text-white'
                                  : 'bg-white/8 text-[#c8c8d2] hover:bg-white/14'
                              }`}
                            >
                              <span className="whitespace-nowrap text-xs font-semibold">{opt.label}</span>
                              <span className={`text-[10px] ${active ? 'text-white/85' : 'text-[#8a8a98]'}`}>
                                {opt.desc}
                              </span>
                            </button>
                          );
                        })}
                      </div>

                      {store.scanMode === 'every_n_days' && (
                        <div className="flex flex-wrap items-center gap-2 pt-1">
                          <span className="text-xs text-[#9b9ba8]">Scan every:</span>
                          {[1, 3, 7, 14, 30].map((d) => {
                            const active = store.scanIntervalDays === d;
                            return (
                              <button
                                key={d}
                                type="button"
                                onClick={() => store.setScanIntervalDays(d)}
                                className={`whitespace-nowrap rounded-md px-2.5 py-1 text-[11px] font-semibold transition-colors ${
                                  active
                                    ? 'bg-white text-black'
                                    : 'bg-white/8 text-[#c8c8d2] hover:bg-white/14'
                                }`}
                              >
                                {d}d
                              </button>
                            );
                          })}
                          <label className="ml-1 inline-flex items-center gap-1.5 text-xs text-[#9b9ba8]">
                            <input
                              type="number"
                              min={1}
                              max={365}
                              value={store.scanIntervalDays}
                              onChange={(e) => {
                                const v = Number(e.target.value);
                                if (Number.isFinite(v) && v >= 1) store.setScanIntervalDays(v);
                              }}
                              className="w-16 rounded-md bg-black/50 px-2 py-1 text-xs text-white outline-none ring-1 ring-white/12 focus:ring-white/35"
                            />
                            <span>days</span>
                          </label>
                          {store.lastScanAt > 0 && (() => {
                            const nextMs = store.lastScanAt + store.scanIntervalDays * 86_400_000;
                            const daysLeft = Math.ceil((nextMs - store.nowTick) / 86_400_000);
                            return (
                              <span className="text-[11px] text-[#8a8a98]">
                                {daysLeft <= 0
                                  ? '· Due on next launch'
                                  : `· Next scan in ${daysLeft} day${daysLeft === 1 ? '' : 's'}`}
                              </span>
                            );
                          })()}
                        </div>
                      )}
                    </div>

                    {/* EPG refresh */}
                    <div className="flex flex-wrap items-center justify-between gap-4 p-4">
                      <div>
                        <p className="text-sm font-semibold text-white">Refresh program guide (EPG)</p>
                        <p className="text-xs text-[#9b9ba8]">
                          Updates the running show and time range displayed directly on channel thumbnails.
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => void store.refreshAllEpg('standard')}
                        className="inline-flex items-center gap-1.5 rounded-lg bg-white/10 px-3.5 py-2 text-xs font-semibold text-white hover:bg-white/15"
                      >
                        <RefreshCw className="h-3.5 w-3.5" />
                        Refresh EPG
                      </button>
                    </div>

                    {/* Reset defaults */}
                    <div className="flex flex-wrap items-center justify-between gap-4 p-4">
                      <div>
                        <p className="text-sm font-semibold text-white">Restore default 3 M3U playlists</p>
                        <p className="text-xs text-[#9b9ba8]">
                          Re-loads BDIX IPTV, Mrgify BDIX IPTV, and Rokon IPTV links and rescans.
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => store.resetDefaultPlaylists()}
                        className="inline-flex items-center gap-1.5 rounded-lg bg-white/10 px-3.5 py-2 text-xs font-semibold text-white hover:bg-white/15"
                      >
                        <RotateCcw className="h-3.5 w-3.5" />
                        Reset defaults
                      </button>
                    </div>
                  </div>

                  <div className="rounded-xl bg-[#141418] p-5 ring-1 ring-white/5">
                    <h2 className="text-sm font-semibold text-white">Android TV App</h2>
                    <p className="mt-1 text-xs leading-relaxed text-[#a6a6b2]">
                      Many BDIX / LAN / HTTP-only IPTV channels play directly on the native Android TV ExoPlayer APK with Google TV voice search and the TV default keyboard.
                    </p>
                    <div className="mt-4 flex flex-wrap items-center gap-2.5">
                      <a
                        href={APK_DOWNLOAD_URL}
                        target="_blank"
                        rel="noreferrer"
                        className="inline-flex items-center gap-2 whitespace-nowrap rounded-lg bg-[#e50914] px-4 py-2 text-xs font-semibold text-white hover:bg-[#cc0812]"
                      >
                        <Download className="h-4 w-4" />
                        Download IPTV APK
                      </a>
                      <a
                        href="/api/export-android-project"
                        download="IPTV-AndroidTV-Project.zip"
                        className="inline-flex items-center gap-2 whitespace-nowrap rounded-lg bg-white/10 px-4 py-2 text-xs font-semibold text-white hover:bg-white/15"
                      >
                        <FolderArchive className="h-4 w-4" />
                        Download source ZIP
                      </a>
                      <a
                        href={REPO_URL}
                        target="_blank"
                        rel="noreferrer"
                        className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg px-3 py-2 text-xs text-[#b4b4be] hover:text-white"
                      >
                        <ExternalLink className="h-3.5 w-3.5" />
                        GitHub Repo (iptv)
                      </a>
                    </div>
                  </div>

                  {/* About & Developer */}
                  <div className="rounded-xl bg-[#141418] p-5 ring-1 ring-white/5">
                    <h2 className="text-sm font-semibold text-white">About &amp; Developer</h2>
                    <p className="mt-1 text-xs text-[#a6a6b2]">
                      Credit: <span className="font-semibold text-white">Shahidul Islam</span>
                    </p>
                    <div className="mt-3 flex flex-wrap items-center gap-3">
                      <a
                        href="mailto:sirony15@gmail.com"
                        className="inline-flex items-center gap-2 whitespace-nowrap rounded-lg bg-white/10 px-3.5 py-2 text-xs font-semibold text-white hover:bg-white/15"
                      >
                        <Mail className="h-3.5 w-3.5" />
                        sirony15@gmail.com
                      </a>
                    </div>
                  </div>
                </div>
              )}
            </div>
          )}
        </main>
      </div>
    </div>
  );
}
