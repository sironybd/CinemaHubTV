/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Bookmark,
  ChevronLeft,
  ChevronRight,
  Clapperboard,
  Film,
  Globe,
  Home,
  Info,
  Play,
  Plus,
  Check,
  Search,
  Settings,
  Tv,
} from 'lucide-react';
import {
  ActivePlayback,
  ActiveTab,
  EpisodeItem,
  LANGUAGE_LABELS,
  LanguageCode,
  LiveChannel,
  MediaItem,
  MediaSource,
} from './types/cinema';
import {
  ALL_GENRES,
  formatRuntime,
  mergeDuplicateCatalog,
  sortByLanguagePriority,
} from './data/catalog';
import { useCinemaStore } from './hooks/useCinemaStore';
import { PosterCard } from './components/PosterCard';
import { DetailsModal } from './components/DetailsModal';
import { VideoPlayerOverlay } from './components/VideoPlayerOverlay';
import { LiveTvView } from './components/LiveTvView';
import { SearchView } from './components/SearchView';
import { SettingsView } from './components/SettingsView';
import { OverviewPage } from './components/OverviewPage';
import { LanguageOnboarding } from './components/LanguageOnboarding';

function HorizontalRow({
  title,
  subtitle,
  children,
}: {
  title: string;
  subtitle?: string;
  children: React.ReactNode;
}) {
  const scrollRef = useRef<HTMLDivElement | null>(null);

  const slide = (dir: -1 | 1) => {
    scrollRef.current?.scrollBy({ left: dir * 640, behavior: 'smooth' });
  };

  return (
    <section className="space-y-3">
      <div className="flex items-end justify-between gap-4 px-6 sm:px-8">
        <div>
          <h2 className="font-display text-lg font-semibold tracking-tight text-[#f5f5f7]">
            {title}
          </h2>
          {subtitle && <p className="text-xs text-[#b4b4be]">{subtitle}</p>}
        </div>
        <div className="hidden items-center gap-1.5 sm:flex">
          <button
            type="button"
            onClick={() => slide(-1)}
            aria-label={`Scroll ${title} left`}
            className="flex h-8 w-8 items-center justify-center rounded-full border border-white/10 bg-[#141418] text-[#b4b4be] transition-colors hover:border-white/30 hover:text-white"
          >
            <ChevronLeft className="h-4 w-4" />
          </button>
          <button
            type="button"
            onClick={() => slide(1)}
            aria-label={`Scroll ${title} right`}
            className="flex h-8 w-8 items-center justify-center rounded-full border border-white/10 bg-[#141418] text-[#b4b4be] transition-colors hover:border-white/30 hover:text-white"
          >
            <ChevronRight className="h-4 w-4" />
          </button>
        </div>
      </div>

      <div
        ref={scrollRef}
        className="tv-row-scroll flex gap-4 overflow-x-auto px-6 py-2 sm:px-8"
      >
        {children}
      </div>
    </section>
  );
}

const HOME_CHIPS = [
  'All',
  'Hindi',
  'Bangla',
  'English',
  'Chinese',
  'Movies',
  'Series',
  'Thriller',
  'Drama',
  'Sci-Fi',
  'Action',
] as const;

export default function App() {
  const store = useCinemaStore();
  const [activeTab, setActiveTab] = useState<ActiveTab>('home');
  const [settingsSection, setSettingsSection] = useState<'servers' | 'preferences' | 'export'>('servers');
  const [activeChip, setActiveChip] = useState<string>('All');
  const [selectedItem, setSelectedItem] = useState<MediaItem | null>(null);
  const [playback, setPlayback] = useState<ActivePlayback | null>(null);
  const [searchSeed, setSearchSeed] = useState<{ query: string; genre: string }>({
    query: '',
    genre: 'All',
  });
  const [voiceNotice, setVoiceNotice] = useState<string | null>(null);
  const [showLangModal, setShowLangModal] = useState(false);
  const autoCheckedRef = useRef(false);

  // Automatically check every untested server on launch so ONLY playable items appear.
  useEffect(() => {
    if (autoCheckedRef.current) return;
    autoCheckedRef.current = true;
    const untested = store.servers.filter((s) => s.status === 'untested');
    untested.forEach((srv) => {
      void store.probeServerById(srv);
    });
  }, [store]);

  // Deduplicate across all servers, then STRICTLY keep ONLY titles playable on the current network.
  const allMerged = useMemo(
    () => mergeDuplicateCatalog(store.rawCatalog, store.servers),
    [store.rawCatalog, store.servers]
  );

  const playableCatalog = useMemo(
    () => allMerged.filter((item) => item.playable !== false && item.sources.some((s) => s.reachable)),
    [allMerged]
  );

  const prioritizedCatalog = useMemo(
    () => sortByLanguagePriority(playableCatalog, store.prefs.languageOrder),
    [playableCatalog, store.prefs.languageOrder]
  );

  // Apply YouTube-style top filter chip on Home
  const chipFiltered = useMemo(() => {
    if (activeChip === 'All') return prioritizedCatalog;
    const langMap: Record<string, LanguageCode> = {
      Hindi: 'hi',
      Bangla: 'bn',
      English: 'en',
      Chinese: 'zh',
    };
    if (langMap[activeChip]) {
      return prioritizedCatalog.filter((m) => m.originalLanguage === langMap[activeChip]);
    }
    if (activeChip === 'Movies') return prioritizedCatalog.filter((m) => m.type === 'movie');
    if (activeChip === 'Series') return prioritizedCatalog.filter((m) => m.type === 'series');
    return prioritizedCatalog.filter((m) => m.genres.includes(activeChip));
  }, [prioritizedCatalog, activeChip]);

  const movies = useMemo(
    () => prioritizedCatalog.filter((m) => m.type === 'movie'),
    [prioritizedCatalog]
  );
  const series = useMemo(
    () => prioritizedCatalog.filter((m) => m.type === 'series'),
    [prioritizedCatalog]
  );

  const bdFeaturedChannels = useMemo(
    () => store.channels.filter((c) => c.isBangladeshFeatured !== false),
    [store.channels]
  );

  const continueWatchingItems = useMemo(() => {
    const entries = Object.values(store.progressMap).sort((a, b) => b.updatedAt - a.updatedAt);
    const items: MediaItem[] = [];
    for (const p of entries) {
      const found = chipFiltered.find((m) => m.id === p.mediaId);
      if (found) items.push(found);
    }
    return items;
  }, [store.progressMap, chipFiltered]);

  const trendingMovies = useMemo(
    () => chipFiltered.filter((m) => m.type === 'movie').sort((a, b) => b.trendingScore - a.trendingScore),
    [chipFiltered]
  );
  const trendingSeries = useMemo(
    () => chipFiltered.filter((m) => m.type === 'series').sort((a, b) => b.trendingScore - a.trendingScore),
    [chipFiltered]
  );
  const mostWatchedMovies = useMemo(
    () => chipFiltered.filter((m) => m.type === 'movie').sort((a, b) => b.watchCount - a.watchCount),
    [chipFiltered]
  );
  const mostWatchedSeries = useMemo(
    () => chipFiltered.filter((m) => m.type === 'series').sort((a, b) => b.watchCount - a.watchCount),
    [chipFiltered]
  );
  const recentlyAdded = useMemo(
    () => [...chipFiltered].sort((a, b) => b.addedAt.localeCompare(a.addedAt)),
    [chipFiltered]
  );
  const recommendedItems = useMemo(() => {
    const savedLangs = new Set(
      store.myList
        .map((id) => playableCatalog.find((m) => m.id === id)?.originalLanguage)
        .filter(Boolean)
    );
    return [...chipFiltered].sort((a, b) => {
      const aMatch = savedLangs.has(a.originalLanguage) ? 1 : 0;
      const bMatch = savedLangs.has(b.originalLanguage) ? 1 : 0;
      if (aMatch !== bMatch) return bMatch - aMatch;
      return b.rating - a.rating;
    });
  }, [chipFiltered, store.myList, playableCatalog]);

  const myListItems = useMemo(
    () => playableCatalog.filter((m) => store.myList.includes(m.id)),
    [playableCatalog, store.myList]
  );

  const featuredItem = useMemo(
    () =>
      chipFiltered.find((m) => m.featured) ??
      chipFiltered[0] ??
      prioritizedCatalog[0],
    [chipFiltered, prioritizedCatalog]
  );

  const reachableServerCount = useMemo(
    () => store.servers.filter((s) => s.enabled && s.status === 'available').length,
    [store.servers]
  );

  const startPlayback = useCallback(
    (item: MediaItem, source?: MediaSource, episode?: EpisodeItem) => {
      const chosenSource =
        source ??
        episode?.sources.find((s) => s.reachable) ??
        item.sources.find((s) => s.reachable) ??
        item.sources[0];
      if (!chosenSource) return;
      setSelectedItem(null);
      setPlayback({ media: item, source: chosenSource, episode });
    },
    []
  );

  const playLiveChannel = useCallback((channel: LiveChannel) => {
    const syntheticMedia: MediaItem = {
      id: `live-${channel.id}`,
      title: channel.name,
      type: 'movie',
      originalLanguage: channel.language,
      availableAudio: [channel.language],
      availableSubtitles: [],
      genres: [channel.category],
      year: 2026,
      rating: 0,
      runtimeMinutes: 0,
      cast: [],
      synopsis: 'Live TV channel',
      posterTheme: { from: '#141418', via: '#1f1f26', to: '#0a0a0c', accent: channel.accent, motif: 'pulse' },
      sources: [
        {
          id: channel.id,
          serverId: channel.serverId,
          serverName: 'Live TV',
          protocol: 'hls',
          streamUrl: channel.streamUrl,
          quality: '1080p',
          reachable: true,
          latencyMs: 50,
        },
      ],
      trendingScore: 0,
      watchCount: 0,
      addedAt: '',
      playable: true,
    };
    setPlayback({
      media: syntheticMedia,
      source: syntheticMedia.sources[0],
      liveChannel: channel,
    });
  }, []);

  const handleNextEpisode = useMemo(() => {
    if (!playback?.episode || !playback.media.seasons) return undefined;
    const flat: EpisodeItem[] = playback.media.seasons.flatMap((s) => s.episodes);
    const idx = flat.findIndex((e) => e.id === playback.episode?.id);
    if (idx < 0 || idx >= flat.length - 1) return undefined;
    const nextEp = flat[idx + 1];
    return () => {
      startPlayback(playback.media, nextEp.sources[0] ?? playback.media.sources[0], nextEp);
    };
  }, [playback, startPlayback]);

  const handleBack = useCallback(() => {
    if (playback) { setPlayback(null); return; }
    if (selectedItem) { setSelectedItem(null); return; }
    if (showLangModal) { setShowLangModal(false); return; }
    if (activeTab !== 'home') { setActiveTab('home'); }
  }, [playback, selectedItem, showLangModal, activeTab]);

  // Spatial D-pad arrow navigation matching Xiaomi TV Box remote behavior.
  // Never intercepts Home, Volume +/-, Netflix, Prime Video, YouTube, or Apps.
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (playback) return;
      const target = e.target as HTMLElement | null;
      const isTyping =
        target?.tagName === 'INPUT' ||
        target?.tagName === 'TEXTAREA' ||
        target?.tagName === 'SELECT';

      if ((e.key === 'Escape' || e.key === 'Backspace' || e.key === 'BrowserBack') && !isTyping) {
        if (selectedItem || showLangModal || activeTab !== 'home') {
          e.preventDefault();
          handleBack();
        }
        return;
      }

      if (e.key === 'NumpadEnter' && !isTyping) {
        const active = document.activeElement as HTMLElement | null;
        if (active && active !== document.body) {
          e.preventDefault();
          active.click();
        }
        return;
      }

      if (isTyping) return;
      if (!['ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight'].includes(e.key)) return;

      const focusables = Array.from(
        document.querySelectorAll<HTMLElement>('[data-tv-focusable="true"]')
      ).filter((el) => {
        const rect = el.getBoundingClientRect();
        return rect.width > 0 && rect.height > 0;
      });
      if (focusables.length === 0) return;

      const current = document.activeElement as HTMLElement | null;
      if (!current || !focusables.includes(current)) {
        e.preventDefault();
        focusables[0].focus();
        focusables[0].scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'center' });
        return;
      }

      const cRect = current.getBoundingClientRect();
      const cx = cRect.left + cRect.width / 2;
      const cy = cRect.top + cRect.height / 2;

      let best: HTMLElement | null = null;
      let bestScore = Infinity;

      for (const el of focusables) {
        if (el === current) continue;
        const r = el.getBoundingClientRect();
        const ex = r.left + r.width / 2;
        const ey = r.top + r.height / 2;
        const dx = ex - cx;
        const dy = ey - cy;

        if (e.key === 'ArrowRight' && dx <= 10) continue;
        if (e.key === 'ArrowLeft' && dx >= -10) continue;
        if (e.key === 'ArrowDown' && dy <= 10) continue;
        if (e.key === 'ArrowUp' && dy >= -10) continue;

        const isHorizontal = e.key === 'ArrowLeft' || e.key === 'ArrowRight';
        const primary = isHorizontal ? Math.abs(dx) : Math.abs(dy);
        const secondary = isHorizontal ? Math.abs(dy) : Math.abs(dx);
        const score = primary + secondary * 2.5;

        if (score < bestScore) {
          bestScore = score;
          best = el;
        }
      }

      if (best) {
        e.preventDefault();
        best.focus();
        best.scrollIntoView({ behavior: 'smooth', block: 'nearest', inline: 'center' });
      }
    };

    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [playback, selectedItem, showLangModal, activeTab, handleBack]);

  const triggerVoiceSearch = (onResult?: (text: string) => void) => {
    const win = window as unknown as {
      SpeechRecognition?: new () => {
        lang: string;
        interimResults: boolean;
        onresult: ((ev: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null;
        onerror: (() => void) | null;
        start: () => void;
      };
      webkitSpeechRecognition?: new () => {
        lang: string;
        interimResults: boolean;
        onresult: ((ev: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null;
        onerror: (() => void) | null;
        start: () => void;
      };
    };
    const SpeechRec = win.SpeechRecognition ?? win.webkitSpeechRecognition;
    if (!SpeechRec) {
      setVoiceNotice('Voice search is unavailable in this browser. Opening TV keyboard.');
      setActiveTab('search');
      window.setTimeout(() => setVoiceNotice(null), 3500);
      return;
    }
    try {
      const rec = new SpeechRec();
      rec.lang = 'en-US';
      rec.interimResults = false;
      rec.onresult = (ev) => {
        const transcript = ev.results?.[0]?.[0]?.transcript ?? '';
        if (onResult) onResult(transcript);
        else {
          setSearchSeed({ query: transcript, genre: 'All' });
          setActiveTab('search');
        }
      };
      rec.onerror = () => {
        setVoiceNotice('Could not capture voice. Use the on-screen keyboard instead.');
        window.setTimeout(() => setVoiceNotice(null), 3000);
      };
      rec.start();
    } catch {
      setActiveTab('search');
    }
  };

  const navItems: Array<{ id: ActiveTab; label: string; icon: React.ComponentType<{ className?: string }> }> = [
    { id: 'search', label: 'Search', icon: Search },
    { id: 'home', label: 'Home', icon: Home },
    { id: 'live', label: 'Live TV', icon: Tv },
    { id: 'movies', label: 'Movies', icon: Film },
    { id: 'series', label: 'Series', icon: Clapperboard },
    { id: 'mylist', label: 'My List', icon: Bookmark },
    { id: 'overview', label: 'Download', icon: Globe },
    { id: 'settings', label: 'Settings', icon: Settings },
  ];

  return (
    <div className="min-h-screen bg-[#0a0a0c] text-[#f5f5f7]">
      {/* YouTube TV Left Navigation Sidebar Rail */}
      <aside
        aria-label="Primary navigation"
        className="fixed inset-y-0 left-0 z-30 hidden w-[76px] flex-col items-center border-r border-white/8 bg-[#0e0e12] py-5 transition-[width] duration-200 hover:w-[196px] md:flex group/rail overflow-hidden"
      >
        <button
          type="button"
          onClick={() => setActiveTab('home')}
          className="mb-6 flex w-full items-center gap-3 px-5 text-left outline-none"
        >
          <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-[#e50914] font-display text-sm font-bold text-white">
            C
          </span>
          <span className="whitespace-nowrap font-display text-lg font-bold tracking-tight text-[#f5f5f7] opacity-0 transition-opacity duration-150 group-hover/rail:opacity-100">
            CinemaHub
          </span>
        </button>

        <nav className="flex w-full flex-1 flex-col gap-1.5 px-3">
          {navItems.map((nav) => {
            const Icon = nav.icon;
            const active = activeTab === nav.id;
            return (
              <button
                key={nav.id}
                type="button"
                data-tv-focusable="true"
                onClick={() => {
                  if (nav.id === 'settings') setSettingsSection('servers');
                  setActiveTab(nav.id);
                }}
                title={nav.label}
                className={`flex h-11 w-full items-center gap-3.5 rounded-lg px-3.5 text-sm font-medium outline-none transition-colors focus:ring-2 focus:ring-white ${
                  active
                    ? 'bg-white/15 text-[#f5f5f7]'
                    : 'text-[#b4b4be] hover:bg-white/8 hover:text-white'
                }`}
              >
                <Icon className={`h-5 w-5 shrink-0 ${active ? 'text-[#e50914]' : ''}`} />
                <span className="whitespace-nowrap opacity-0 transition-opacity duration-150 group-hover/rail:opacity-100">
                  {nav.label}
                </span>
              </button>
            );
          })}
        </nav>

        <div className="w-full px-3 pt-4 border-t border-white/8 text-center">
          <span className="font-mono text-[10px] text-[#71717a] opacity-0 transition-opacity duration-150 group-hover/rail:opacity-100">
            Mi Remote Ready
          </span>
        </div>
      </aside>

      {/* Mobile Bottom Nav */}
      <nav className="fixed inset-x-0 bottom-0 z-30 flex items-center justify-around border-t border-white/10 bg-[#0e0e12]/95 py-2 text-[11px] md:hidden">
        {navItems.slice(0, 5).map((nav) => {
          const Icon = nav.icon;
          const active = activeTab === nav.id;
          return (
            <button
              key={nav.id}
              type="button"
              onClick={() => setActiveTab(nav.id)}
              className={`flex flex-col items-center gap-0.5 ${active ? 'text-[#e50914]' : 'text-[#b4b4be]'}`}
            >
              <Icon className="h-4 w-4" />
              <span>{nav.label}</span>
            </button>
          );
        })}
        <button
          type="button"
          onClick={() => setActiveTab('settings')}
          className={`flex flex-col items-center gap-0.5 ${activeTab === 'settings' ? 'text-[#e50914]' : 'text-[#b4b4be]'}`}
        >
          <Settings className="h-4 w-4" />
          <span>Settings</span>
        </button>
      </nav>

      {voiceNotice && (
        <div className="fixed left-1/2 top-6 z-50 -translate-x-1/2 rounded-lg border border-white/15 bg-[#141418] px-4 py-2 text-xs text-[#f5f5f7] shadow-xl">
          {voiceNotice}
        </div>
      )}

      {/* Main Content Area shifted beside the YouTube TV left rail */}
      <div className="md:pl-[76px]">
        <main className="pb-20">
          {activeTab === 'home' && (
            <>
              {/* YouTube TV Top Filter Chip Strip */}
              <div className="sticky top-0 z-20 flex items-center justify-between gap-4 border-b border-white/8 bg-[#0a0a0c]/95 px-6 py-3 backdrop-blur-sm sm:px-8">
                <div className="tv-row-scroll flex items-center gap-2 overflow-x-auto">
                  {HOME_CHIPS.map((chip) => (
                    <button
                      key={chip}
                      type="button"
                      data-tv-focusable="true"
                      onClick={() => setActiveChip(chip)}
                      className={`whitespace-nowrap shrink-0 rounded-lg px-3.5 py-1.5 text-xs font-medium outline-none transition-colors focus:ring-2 focus:ring-white ${
                        activeChip === chip
                          ? 'bg-[#f5f5f7] text-[#0a0a0c]'
                          : 'bg-[#1a1a20] text-[#b4b4be] hover:bg-white/15 hover:text-white'
                      }`}
                    >
                      {chip}
                    </button>
                  ))}
                </div>
                <button
                  type="button"
                  onClick={() => {
                    setSettingsSection('servers');
                    setActiveTab('settings');
                  }}
                  className="hidden shrink-0 whitespace-nowrap font-mono text-[11px] tabular-nums text-[#b4b4be] hover:text-white lg:inline"
                >
                  {reachableServerCount}/{store.servers.length} servers playable
                </button>
              </div>

              {/* Compact YouTube TV Widescreen Hero Banner */}
              {featuredItem && (
                <section className="px-6 pt-5 sm:px-8">
                  <div className="relative overflow-hidden rounded-2xl border border-white/10 bg-[#141418]">
                    <img
                      src={featuredItem.backdropUrl ?? featuredItem.posterUrl}
                      alt={featuredItem.title}
                      referrerPolicy="no-referrer"
                      className="h-[320px] w-full object-cover sm:h-[380px]"
                    />
                    <div className="absolute inset-0 bg-gradient-to-t from-[#0a0a0c] via-[#0a0a0c]/45 to-transparent" />
                    <div className="absolute inset-0 bg-gradient-to-r from-[#0a0a0c]/90 via-[#0a0a0c]/45 to-transparent" />

                    <div className="absolute inset-x-0 bottom-0 p-6 sm:p-8">
                      <div className="max-w-xl">
                        <p className="font-mono text-xs tabular-nums text-[#f5f5f7]/80">
                          {LANGUAGE_LABELS[featuredItem.originalLanguage]} · {featuredItem.year} ·{' '}
                          {formatRuntime(featuredItem.runtimeMinutes)} · Rating {featuredItem.rating.toFixed(1)}
                        </p>
                        <h1 className="mt-1.5 font-display text-3xl font-bold tracking-tight text-[#f5f5f7] sm:text-4xl text-balance">
                          {featuredItem.title}
                        </h1>
                        <p className="mt-2 line-clamp-2 text-sm text-[#d4d4d8]">
                          {featuredItem.synopsis}
                        </p>

                        <div className="mt-4 flex flex-wrap items-center gap-2.5">
                          <button
                            type="button"
                            data-tv-focusable="true"
                            onClick={() => startPlayback(featuredItem)}
                            className="inline-flex items-center gap-2 whitespace-nowrap rounded-lg bg-[#e50914] px-5 py-2.5 text-sm font-semibold text-white outline-none hover:bg-[#c80812] focus:ring-2 focus:ring-white"
                          >
                            <Play className="h-4 w-4 fill-current" />
                            <span>Play Now</span>
                          </button>
                          <button
                            type="button"
                            data-tv-focusable="true"
                            onClick={() => setSelectedItem(featuredItem)}
                            className="inline-flex items-center gap-2 whitespace-nowrap rounded-lg border border-white/25 bg-black/50 px-4 py-2.5 text-sm font-medium text-[#f5f5f7] outline-none hover:bg-white/20 focus:ring-2 focus:ring-white"
                          >
                            <Info className="h-4 w-4" />
                            <span>Details</span>
                          </button>
                          <button
                            type="button"
                            data-tv-focusable="true"
                            onClick={() => store.toggleMyList(featuredItem.id)}
                            className="inline-flex items-center gap-2 whitespace-nowrap rounded-lg border border-white/15 bg-black/50 px-4 py-2.5 text-sm font-medium text-[#f5f5f7] outline-none hover:bg-white/15 focus:ring-2 focus:ring-white"
                          >
                            {store.myList.includes(featuredItem.id) ? (
                              <Check className="h-4 w-4" />
                            ) : (
                              <Plus className="h-4 w-4" />
                            )}
                            <span>{store.myList.includes(featuredItem.id) ? 'Saved' : 'My List'}</span>
                          </button>
                        </div>
                      </div>
                    </div>
                  </div>
                </section>
              )}

              {/* Exact 10 Home Screen Sections in User-Requested Order */}
              <div className="space-y-9 pt-8">
                {/* 1. Continue Watching */}
                <HorizontalRow title="Continue Watching">
                  {continueWatchingItems.length === 0 ? (
                    <p className="py-3 text-sm text-[#b4b4be]">
                      Start watching any playable movie or episode to resume it here.
                    </p>
                  ) : (
                    continueWatchingItems.map((item) => (
                      <PosterCard
                        key={`cw-${item.id}`}
                        item={item}
                        progress={store.progressMap[item.id]}
                        onSelect={setSelectedItem}
                        onQuickPlay={(m) => startPlayback(m)}
                      />
                    ))
                  )}
                </HorizontalRow>

                {/* 2. Trending Movies */}
                {trendingMovies.length > 0 && (
                  <HorizontalRow title="Trending Movies">
                    {trendingMovies.map((item) => (
                      <PosterCard key={`tm-${item.id}`} item={item} onSelect={setSelectedItem} />
                    ))}
                  </HorizontalRow>
                )}

                {/* 3. Trending TV Series */}
                {trendingSeries.length > 0 && (
                  <HorizontalRow title="Trending TV Series">
                    {trendingSeries.map((item) => (
                      <PosterCard key={`ts-${item.id}`} item={item} onSelect={setSelectedItem} />
                    ))}
                  </HorizontalRow>
                )}

                {/* 4. Live TV (Popular Bangladesh Channels First) */}
                <HorizontalRow
                  title="Live TV — Bangladesh Top Picks"
                  subtitle={`Showing popular Bangladeshi channels (${bdFeaturedChannels.length} total in Live TV)`}
                >
                  {bdFeaturedChannels.slice(0, 14).map((ch) => (
                    <div
                      key={ch.id}
                      role="button"
                      tabIndex={0}
                      data-tv-focusable="true"
                      onClick={() => playLiveChannel(ch)}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter' || e.key === ' ') {
                          e.preventDefault();
                          playLiveChannel(ch);
                        }
                      }}
                      className="flex w-[224px] shrink-0 cursor-pointer items-center gap-3 rounded-xl border border-white/10 bg-[#141418] p-3.5 outline-none transition-transform duration-150 hover:scale-[1.03] hover:border-white/25 focus:scale-[1.04] focus:ring-2 focus:ring-[#f5f5f7]"
                    >
                      <div
                        className="flex h-11 w-11 shrink-0 items-center justify-center rounded-lg font-display text-sm font-bold text-white"
                        style={{ backgroundColor: ch.accent }}
                      >
                        {ch.logoText}
                      </div>
                      <div className="min-w-0">
                        <p className="truncate font-display text-sm font-semibold text-[#f5f5f7]">
                          {ch.name}
                        </p>
                        <p className="mt-0.5 font-mono text-[11px] text-[#b4b4be]">
                          {ch.category} · LIVE
                        </p>
                      </div>
                    </div>
                  ))}
                  <button
                    type="button"
                    data-tv-focusable="true"
                    onClick={() => setActiveTab('live')}
                    className="flex w-[180px] shrink-0 items-center justify-center rounded-xl border border-white/15 bg-[#1a1a20] p-4 text-sm font-semibold text-[#f5f5f7] outline-none hover:bg-white/15 focus:ring-2 focus:ring-white"
                  >
                    View All 50 BD &rarr;
                  </button>
                </HorizontalRow>

                {/* 5. Most Watched Movies */}
                {mostWatchedMovies.length > 0 && (
                  <HorizontalRow title="Most Watched Movies">
                    {mostWatchedMovies.map((item) => (
                      <PosterCard key={`mwm-${item.id}`} item={item} onSelect={setSelectedItem} />
                    ))}
                  </HorizontalRow>
                )}

                {/* 6. Most Watched Series */}
                {mostWatchedSeries.length > 0 && (
                  <HorizontalRow title="Most Watched Series">
                    {mostWatchedSeries.map((item) => (
                      <PosterCard key={`mws-${item.id}`} item={item} onSelect={setSelectedItem} />
                    ))}
                  </HorizontalRow>
                )}

                {/* 7. Recently Added */}
                {recentlyAdded.length > 0 && (
                  <HorizontalRow title="Recently Added">
                    {recentlyAdded.map((item) => (
                      <PosterCard key={`ra-${item.id}`} item={item} onSelect={setSelectedItem} />
                    ))}
                  </HorizontalRow>
                )}

                {/* 8. Recommended for You */}
                {recommendedItems.length > 0 && (
                  <HorizontalRow
                    title="Recommended for You"
                    subtitle={`Language priority: ${store.prefs.languageOrder
                      .map((c) => LANGUAGE_LABELS[c].split(' ')[0])
                      .join(' → ')}`}
                  >
                    {recommendedItems.map((item) => (
                      <PosterCard key={`rec-${item.id}`} item={item} onSelect={setSelectedItem} />
                    ))}
                  </HorizontalRow>
                )}

                {/* 9. Browse by Genre */}
                <HorizontalRow title="Browse by Genre">
                  {ALL_GENRES.map((genre) => (
                    <button
                      key={genre}
                      type="button"
                      data-tv-focusable="true"
                      onClick={() => {
                        setSearchSeed({ query: '', genre });
                        setActiveTab('search');
                      }}
                      className="flex h-[82px] w-[176px] shrink-0 items-end rounded-xl border border-white/10 bg-[#141418] p-4 text-left outline-none transition-transform duration-150 hover:scale-[1.03] hover:border-white/30 focus:scale-[1.04] focus:ring-2 focus:ring-[#f5f5f7]"
                    >
                      <span className="font-display text-base font-semibold text-[#f5f5f7]">
                        {genre}
                      </span>
                    </button>
                  ))}
                </HorizontalRow>

                {/* 10. My List */}
                <HorizontalRow title="My List">
                  {myListItems.length === 0 ? (
                    <p className="py-3 text-sm text-[#b4b4be]">
                      Save any movie or series to keep it inside My List.
                    </p>
                  ) : (
                    myListItems.map((item) => (
                      <PosterCard key={`ml-${item.id}`} item={item} onSelect={setSelectedItem} />
                    ))
                  )}
                </HorizontalRow>
              </div>
            </>
          )}

          {activeTab === 'movies' && (
            <div className="space-y-9 pt-8">
              <div className="px-6 sm:px-8">
                <h1 className="font-display text-3xl font-bold tracking-tight text-[#f5f5f7]">
                  Movies by Language
                </h1>
                <p className="mt-1 text-sm text-[#b4b4be]">
                  Showing only movies playable on your current network.
                </p>
              </div>
              {store.prefs.languageOrder.map((code) => {
                const langMovies = movies.filter((m) => m.originalLanguage === code);
                if (langMovies.length === 0) return null;
                return (
                  <HorizontalRow key={`mov-${code}`} title={`${LANGUAGE_LABELS[code]} Movies`}>
                    {langMovies.map((item) => (
                      <PosterCard key={item.id} item={item} onSelect={setSelectedItem} />
                    ))}
                  </HorizontalRow>
                );
              })}
            </div>
          )}

          {activeTab === 'series' && (
            <div className="space-y-9 pt-8">
              <div className="px-6 sm:px-8">
                <h1 className="font-display text-3xl font-bold tracking-tight text-[#f5f5f7]">
                  TV Series by Language
                </h1>
                <p className="mt-1 text-sm text-[#b4b4be]">
                  Showing only series playable on your current network.
                </p>
              </div>
              {store.prefs.languageOrder.map((code) => {
                const langSeries = series.filter((s) => s.originalLanguage === code);
                if (langSeries.length === 0) return null;
                return (
                  <HorizontalRow key={`ser-${code}`} title={`${LANGUAGE_LABELS[code]} Series`}>
                    {langSeries.map((item) => (
                      <PosterCard key={item.id} item={item} onSelect={setSelectedItem} />
                    ))}
                  </HorizontalRow>
                );
              })}
            </div>
          )}

          {activeTab === 'mylist' && (
            <section className="mx-auto max-w-[1440px] px-6 pt-8 sm:px-8">
              <h1 className="font-display text-3xl font-bold tracking-tight text-[#f5f5f7]">
                My List
              </h1>
              <p className="mt-1 text-sm text-[#b4b4be]">Your saved playable movies and TV series.</p>
              {myListItems.length === 0 ? (
                <div className="mt-8 rounded-xl border border-white/10 bg-[#141418] p-10 text-center">
                  <p className="font-display text-lg font-semibold">Nothing saved yet</p>
                </div>
              ) : (
                <div className="mt-6 grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
                  {myListItems.map((item) => (
                    <PosterCard key={item.id} item={item} variant="grid" onSelect={setSelectedItem} />
                  ))}
                </div>
              )}
            </section>
          )}

          {activeTab === 'live' && (
            <LiveTvView
              channels={store.channels}
              favoriteIds={store.favoriteChannelIds}
              onPlayChannel={playLiveChannel}
              onToggleFavorite={store.toggleFavoriteChannel}
              onOpenM3uSettings={() => {
                setSettingsSection('servers');
                setActiveTab('settings');
              }}
            />
          )}

          {activeTab === 'search' && (
            <SearchView
              key={`${searchSeed.query}-${searchSeed.genre}`}
              catalog={prioritizedCatalog}
              channels={store.channels}
              languageOrder={store.prefs.languageOrder}
              initialQuery={searchSeed.query}
              initialGenre={searchSeed.genre}
              onSelectItem={setSelectedItem}
              onPlayChannel={playLiveChannel}
              onVoiceSearch={triggerVoiceSearch}
            />
          )}

          {activeTab === 'overview' && (
            <OverviewPage
              playableCount={playableCatalog.length}
              reachableServerCount={reachableServerCount}
              totalServerCount={store.servers.length}
              bdChannelCount={bdFeaturedChannels.length}
              onLaunchHome={() => setActiveTab('home')}
              onOpenExport={() => {
                setSettingsSection('export');
                setActiveTab('settings');
              }}
            />
          )}

          {activeTab === 'settings' && (
            <SettingsView
              prefs={store.prefs}
              servers={store.servers}
              initialSection={settingsSection}
              onUpdatePrefs={store.updatePrefs}
              onAddServer={store.addServer}
              onUpdateServer={store.updateServer}
              onRemoveServer={store.removeServer}
              onProbeServer={store.probeServerById}
              onImportChannels={store.importChannels}
              onImportMedia={store.importMediaItems}
              onClearHistory={store.clearHistoryAndCache}
              onOpenOnboarding={() => setShowLangModal(true)}
            />
          )}
        </main>

        <footer className="border-t border-white/8 px-6 py-6 text-xs text-[#b4b4be] sm:px-8">
          <div className="flex flex-wrap items-center justify-between gap-4">
            <span>CinemaHub · International Mode · English UI · {reachableServerCount} active servers</span>
            <div className="flex items-center gap-5">
              <button type="button" onClick={() => setActiveTab('overview')} className="hover:text-white">
                Feature Page &amp; APK Download
              </button>
              <a
                href="https://github.com/sironybd/CinemaHubTV"
                target="_blank"
                rel="noopener noreferrer"
                className="hover:text-white"
              >
                GitHub Repository
              </a>
            </div>
          </div>
        </footer>
      </div>

      {showLangModal && (
        <LanguageOnboarding
          prefs={store.prefs}
          onChangePrefs={store.updatePrefs}
          onFinish={() => setShowLangModal(false)}
        />
      )}

      {selectedItem && (
        <DetailsModal
          item={selectedItem}
          inMyList={store.myList.includes(selectedItem.id)}
          progress={store.progressMap[selectedItem.id]}
          onClose={() => setSelectedItem(null)}
          onPlay={(item, source, ep) => startPlayback(item, source, ep)}
          onToggleMyList={store.toggleMyList}
        />
      )}

      {playback && (
        <VideoPlayerOverlay
          playback={playback}
          prefs={store.prefs}
          initialProgress={store.progressMap[playback.media.id]}
          allChannels={store.channels}
          onSaveProgress={store.saveProgress}
          onUpdatePrefs={store.updatePrefs}
          onPlayNextEpisode={handleNextEpisode}
          onSwitchChannel={playLiveChannel}
          onSwitchSource={(idx) => {
            const next = playback.media.sources[idx];
            if (next) setPlayback({ ...playback, source: next });
          }}
          onClose={() => setPlayback(null)}
        />
      )}
    </div>
  );
}
