import { useEffect, useMemo, useRef, useState } from 'react';
import Hls from 'hls.js';
import {
  ArrowLeft,
  Check,
  ChevronDown,
  Copy,
  ExternalLink,
  EyeOff,
  Maximize,
  Minimize,
  Pause,
  Play,
  RotateCw,
  SkipBack,
  SkipForward,
  SlidersHorizontal,
  Star,
  Tv,
  Volume2,
  VolumeX,
  X,
} from 'lucide-react';
import {
  MAX_RECENT_DISPLAY,
  type BrandGroup,
  buildDisplayCategories,
  formatTimeRange,
  getChannelColor,
  getChannelEpgSnapshot,
  getChannelInitials,
  getChannelUpcomingEpg,
  getDisplayCategory,
  rankRelatedChannels,
} from '../data/defaultPlaylists';
import type { EpgMap, IptvChannel, PlayerStep2Mode, PlayerStepMode } from '../types/iptv';

function stepModeTitle(mode: PlayerStepMode | 'menu'): string {
  switch (mode) {
    case 'menu':
      return 'Menu';
    case 'recent':
      return 'Recent';
    case 'frequent':
      return 'Frequent';
    case 'favorite':
      return 'Favorites';
    case 'category':
      return 'Category';
    case 'all':
      return 'All';
    default:
      return 'Off';
  }
}

interface WatchViewProps {
  channel: IptvChannel;
  queue: IptvChannel[];
  brandGroups?: BrandGroup[];
  recentIds?: string[];
  watchCounts?: Record<string, number>;
  favorites: Set<string>;
  step2Mode?: PlayerStep2Mode;
  step3Mode?: PlayerStepMode;
  step4Mode?: PlayerStepMode;
  controlsTimeoutSeconds?: number;
  errorSkipSeconds?: number;
  showSkipNowButton?: boolean;
  showStayHereButton?: boolean;
  epgMap: EpgMap;
  syncOffsets?: Record<string, number>;
  onSetSyncOffset?: (channelId: string, offsetMs: number) => void;
  nowTick: number;
  incognito?: boolean;
  onBack: () => void;
  onSelectChannel: (channel: IptvChannel) => void;
  onToggleFavorite: (channelId: string) => void;
  onHideChannel?: (channelId: string) => void;
}

export function WatchView({
  channel,
  queue,
  brandGroups = [],
  recentIds = [],
  watchCounts = {},
  favorites,
  step2Mode = 'recent',
  step3Mode = 'category',
  step4Mode = 'all',
  controlsTimeoutSeconds = 10,
  errorSkipSeconds = 3,
  showSkipNowButton = true,
  showStayHereButton = true,
  epgMap,
  syncOffsets = {},
  onSetSyncOffset,
  nowTick,
  incognito = false,
  onBack,
  onSelectChannel,
  onToggleFavorite,
  onHideChannel,
}: WatchViewProps) {
  const slotVideo0Ref = useRef<HTMLVideoElement | null>(null);
  const slotVideo1Ref = useRef<HTMLVideoElement | null>(null);
  const slotHls0Ref = useRef<Hls | null>(null);
  const slotHls1Ref = useRef<Hls | null>(null);
  const playerBoxRef = useRef<HTMLDivElement | null>(null);
  const activeCardRef = useRef<HTMLButtonElement | null>(null);
  const activeSlotRef = useRef<0 | 1>(0);
  const [activeSlot, setActiveSlot] = useState<0 | 1>(0);
  const loadedChannelIdsRef = useRef<[string, string]>(['', '']);
  const skipEffectForChannelIdRef = useRef<string | null>(null);
  const preloadTokenRef = useRef(0);
  const preloadTimeoutRef = useRef<number | null>(null);
  const hasPlayedOnceRef = useRef(false);
  const mutedRef = useRef(false);
  const volumeRef = useRef(0.9);
  const lastDirRef = useRef<-1 | 1>(1);
  const lastSourceRef = useRef<{
    mode: 'recent' | 'frequent' | 'favorite' | 'category' | 'all';
    category: string;
    step: 0 | 1 | 2 | 3 | 4;
  }>({ mode: 'all', category: channel.category || 'Other', step: 0 });

  const getSlotVideo = (slot: 0 | 1) => (slot === 0 ? slotVideo0Ref.current : slotVideo1Ref.current);
  const getSlotHls = (slot: 0 | 1) => (slot === 0 ? slotHls0Ref.current : slotHls1Ref.current);
  const setSlotHls = (slot: 0 | 1, instance: Hls | null) => {
    if (slot === 0) slotHls0Ref.current = instance;
    else slotHls1Ref.current = instance;
  };
  const getActiveVideo = () => getSlotVideo(activeSlotRef.current);

  const [playing, setPlaying] = useState(false);
  const [muted, setMuted] = useState(false);
  const [volume, setVolume] = useState(0.9);
  const [buffering, setBuffering] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [errorSkipCountdown, setErrorSkipCountdown] = useState<number | null>(null);
  const [autoSkipCancelled, setAutoSkipCancelled] = useState(false);
  const [pendingSwitch, setPendingSwitch] = useState<{
    channel: IptvChannel;
    dir: -1 | 1;
    step: 0 | 1 | 2 | 3 | 4;
    fromTape: boolean;
    mode: 'recent' | 'frequent' | 'favorite' | 'category' | 'all';
    category: string;
    error: string | null;
    countdown: number | null;
  } | null>(null);
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [copied, setCopied] = useState(false);
  const [reloadNonce, setReloadNonce] = useState(0);
  // 0=fullscreen (clean), 1=menu only, 2=recent strip, 3=category strip, 4=all channels strip
  const [downStep, setDownStep] = useState<0 | 1 | 2 | 3 | 4>(0);
  const [stripCategory, setStripCategory] = useState<string>(channel.category || 'General');
  const [zapToastVisible, setZapToastVisible] = useState(false);
  const [syncPanelOpen, setSyncPanelOpen] = useState(false);
  const [syncStatusMsg, setSyncStatusMsg] = useState<string | null>(null);
  const [relatedOpen, setRelatedOpen] = useState(true);
  const [relatedLimit, setRelatedLimit] = useState(16);
  const relatedShelfRef = useRef<HTMLDivElement | null>(null);
  const hideTimerRef = useRef<number | null>(null);
  const toastTimerRef = useRef<number | null>(null);
  const syncStatusTimerRef = useRef<number | null>(null);
  const audioCtxRef = useRef<AudioContext | null>(null);
  const audioGraphMapRef = useRef<Map<HTMLVideoElement, { source: MediaElementAudioSourceNode; delay: DelayNode }>>(
    new Map()
  );
  const videoDelayCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const videoDelayFramesRef = useRef<Array<{ canvas: HTMLCanvasElement; ts: number }>>([]);
  const overlayTimeoutMs = Math.max(1000, controlsTimeoutSeconds * 1000);
  const overlayTimeoutMsRef = useRef<number>(overlayTimeoutMs);
  overlayTimeoutMsRef.current = overlayTimeoutMs;

  const currentSyncMs = Math.max(-2000, Math.min(2000, Math.round(syncOffsets[channel.id] ?? 0)));

  const showSyncToast = (msg: string) => {
    setSyncStatusMsg(msg);
    if (syncStatusTimerRef.current !== null) window.clearTimeout(syncStatusTimerRef.current);
    syncStatusTimerRef.current = window.setTimeout(() => setSyncStatusMsg(null), 2600);
  };

  const applyAudioDelayToVideo = (video: HTMLVideoElement | null, delayMs: number) => {
    if (!video) return;
    const clampedSec = Math.max(0, Math.min(2, delayMs / 1000));
    const existing = audioGraphMapRef.current.get(video);
    // Only create Web Audio graph lazily when delaying audio (>0ms), keeping 0ms channels untouched
    if (!existing && clampedSec <= 0) return;

    try {
      const AudioCtor =
        window.AudioContext ||
        (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
      if (!AudioCtor) return;
      if (!audioCtxRef.current) {
        audioCtxRef.current = new AudioCtor();
      }
      const ctx = audioCtxRef.current;
      if (ctx.state === 'suspended') {
        void ctx.resume().catch(() => {});
      }
      let graph = existing;
      if (!graph) {
        const source = ctx.createMediaElementSource(video);
        const delay = ctx.createDelay(2.5);
        delay.delayTime.value = clampedSec;
        source.connect(delay);
        delay.connect(ctx.destination);
        graph = { source, delay };
        audioGraphMapRef.current.set(video, graph);
      } else {
        graph.delay.delayTime.setTargetAtTime(clampedSec, ctx.currentTime, 0.02);
      }
    } catch {
      if (clampedSec > 0) {
        showSyncToast('Audio delay blocked by browser CORS policy on this stream.');
      }
    }
  };

  useEffect(() => {
    const activeVideo = getSlotVideo(activeSlotRef.current);
    const standbyVideo = getSlotVideo(activeSlotRef.current === 0 ? 1 : 0);
    applyAudioDelayToVideo(activeVideo, currentSyncMs > 0 ? currentSyncMs : 0);
    applyAudioDelayToVideo(standbyVideo, 0);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [currentSyncMs, activeSlot, channel.id]);

  // Clear buffered video delay frames when switching channels or disabling negative delay
  useEffect(() => {
    videoDelayFramesRef.current = [];
    if (currentSyncMs >= 0) {
      const overlay = videoDelayCanvasRef.current;
      if (overlay) {
        const ctx = overlay.getContext('2d');
        ctx?.clearRect(0, 0, overlay.width, overlay.height);
      }
      return;
    }

    const targetDelayMs = Math.min(2000, Math.abs(currentSyncMs));
    let rafId = 0;
    let lastCaptureTs = 0;
    let failedDraw = false;

    const tick = (now: number) => {
      const video = getSlotVideo(activeSlotRef.current);
      const overlay = videoDelayCanvasRef.current;
      if (video && overlay && video.readyState >= 2 && video.videoWidth > 0 && video.videoHeight > 0) {
        const maxW = 960;
        const scale = video.videoWidth > maxW ? maxW / video.videoWidth : 1;
        const frameW = Math.max(160, Math.round(video.videoWidth * scale));
        const frameH = Math.max(90, Math.round(video.videoHeight * scale));
        if (overlay.width !== frameW || overlay.height !== frameH) {
          overlay.width = frameW;
          overlay.height = frameH;
        }

        if (!video.paused && now - lastCaptureTs >= 40) {
          lastCaptureTs = now;
          try {
            const snap = document.createElement('canvas');
            snap.width = frameW;
            snap.height = frameH;
            const snapCtx = snap.getContext('2d');
            if (snapCtx) {
              snapCtx.drawImage(video, 0, 0, frameW, frameH);
              videoDelayFramesRef.current.push({ canvas: snap, ts: now });
            }
          } catch {
            if (!failedDraw) {
              failedDraw = true;
              showSyncToast('Video delay unavailable for this protected stream.');
            }
          }
        }

        const frames = videoDelayFramesRef.current;
        let chosen = frames[0];
        while (frames.length > 1 && now - frames[1].ts >= targetDelayMs) {
          frames.shift();
          chosen = frames[0];
        }
        // Keep queue bounded tightly to targetDelayMs + 600ms
        while (frames.length > 65 || (frames.length > 2 && now - frames[0].ts > targetDelayMs + 600)) {
          frames.shift();
          chosen = frames[0];
        }

        const outCtx = overlay.getContext('2d');
        if (outCtx && chosen) {
          outCtx.clearRect(0, 0, overlay.width, overlay.height);
          outCtx.drawImage(chosen.canvas, 0, 0, overlay.width, overlay.height);
        }
      }
      rafId = window.requestAnimationFrame(tick);
    };

    rafId = window.requestAnimationFrame(tick);
    return () => {
      window.cancelAnimationFrame(rafId);
      videoDelayFramesRef.current = [];
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [currentSyncMs, activeSlot, channel.id]);

  useEffect(() => {
    if (downStep === 0) setSyncPanelOpen(false);
  }, [downStep]);

  const handleAdjustSync = (nextMs: number) => {
    const clamped = Math.max(-2000, Math.min(2000, Math.round(nextMs)));
    onSetSyncOffset?.(channel.id, clamped);
    bumpControlsTimer(false, Math.max(overlayTimeoutMsRef.current, 15000));
    if (clamped === 0) showSyncToast('Reset sync to 0ms for this channel.');
    else if (clamped > 0) showSyncToast(`Audio delayed +${clamped}ms for this channel.`);
    else showSyncToast(`Video delayed +${Math.abs(clamped)}ms for this channel.`);
  };

  const handleAutoSync = () => {
    onSetSyncOffset?.(channel.id, 0);
    videoDelayFramesRef.current = [];
    applyAudioDelayToVideo(getActiveVideo(), 0);
    const hls = getSlotHls(activeSlotRef.current);
    const video = getActiveVideo();
    try {
      if (hls && typeof hls.liveSyncPosition === 'number' && Number.isFinite(hls.liveSyncPosition) && hls.liveSyncPosition > 0 && video) {
        video.currentTime = hls.liveSyncPosition;
        hls.startLoad();
      } else if (video && video.seekable && video.seekable.length > 0) {
        const edge = video.seekable.end(video.seekable.length - 1);
        if (Number.isFinite(edge) && edge > 0) {
          video.currentTime = Math.max(0, edge - 1);
        }
      }
      if (video) void video.play().catch(() => {});
    } catch {
      // Ignore seek restrictions on non-seekable live streams
    }
    bumpControlsTimer(false, Math.max(overlayTimeoutMsRef.current, 15000));
    showSyncToast('Auto-synced live stream. Fine-tune below if still off.');
  };

  useEffect(() => {
    mutedRef.current = muted;
  }, [muted]);
  useEffect(() => {
    volumeRef.current = volume;
  }, [volume]);

  const epg = getChannelEpgSnapshot(channel, epgMap, nowTick);
  const upcoming = useMemo(
    () => getChannelUpcomingEpg(channel, epgMap, nowTick),
    [channel, epgMap, nowTick]
  );

  const relatedItems = useMemo(
    () => rankRelatedChannels(channel, queue),
    [channel, queue]
  );

  // Group channels contiguously by effective category (enabled Brand Groups + categories >10 channels, else "Other")
  const {
    groupedByCategory,
    categoryNames,
    orderedByCategory,
    channelById,
    categoryMap,
    brandByChannelId,
  } = useMemo(() => {
    const { categories: orderedCats, categoryMap: catMap, brandByChannelId: brandMap } =
      buildDisplayCategories(queue, brandGroups);
    const map = new Map<string, IptvChannel[]>();
    for (const cat of orderedCats) map.set(cat, []);
    for (const c of queue) {
      const cat = getDisplayCategory(c, catMap, brandMap);
      const arr = map.get(cat);
      if (arr) arr.push(c);
      else map.set(cat, [c]);
    }
    const names = Array.from(map.keys()).filter((k) => (map.get(k)?.length ?? 0) > 0);
    const ordered = names.flatMap((name) => map.get(name) ?? []);
    const byId = new Map<string, IptvChannel>(ordered.map((c) => [c.id, c]));
    return {
      groupedByCategory: map,
      categoryNames: names,
      orderedByCategory: ordered,
      channelById: byId,
      categoryMap: catMap,
      brandByChannelId: brandMap,
    };
  }, [queue, brandGroups]);

  const currentEffectiveCategory = getDisplayCategory(channel, categoryMap, brandByChannelId);
  const currentCategoryChannels = groupedByCategory.get(currentEffectiveCategory) ?? [channel];
  const inCategoryIdx = Math.max(
    0,
    currentCategoryChannels.findIndex((c) => c.id === channel.id)
  );

  // Session tape for Recent mode: strictly capped to 10 recently watched channels (no full-catalog padding)
  const [sessionTape, setSessionTape] = useState<string[]>(() => {
    const set = new Set<string>();
    set.add(channel.id);
    for (const id of recentIds) {
      if (set.size >= MAX_RECENT_DISPLAY) break;
      set.add(id);
    }
    return Array.from(set);
  });
  const prevChannelIdRef = useRef<string>(channel.id);
  const keepStepOnSwitchRef = useRef<{ step: 0 | 1 | 2 | 3 | 4; fromTape: boolean } | null>(null);

  const enabledSteps = useMemo(() => {
    const steps: Array<1 | 2 | 3 | 4> = [1, 2];
    if (step3Mode !== 'none') steps.push(3);
    if (step4Mode !== 'none') steps.push(4);
    return steps;
  }, [step3Mode, step4Mode]);

  const modeForStep = (step: number): PlayerStepMode | 'menu' => {
    if (step === 1) return 'menu';
    if (step === 2) return step2Mode;
    if (step === 3) return step3Mode;
    if (step === 4) return step4Mode;
    return 'none';
  };

  const activeMode = modeForStep(downStep);

  const recentStripChannels = useMemo(
    () =>
      sessionTape
        .map((id) => channelById.get(id))
        .filter((c): c is IptvChannel => Boolean(c))
        .slice(0, MAX_RECENT_DISPLAY),
    [sessionTape, channelById]
  );
  const activeRecentIdx = useMemo(() => {
    const idx = recentStripChannels.findIndex((c) => c.id === channel.id);
    return idx >= 0 ? idx : 0;
  }, [recentStripChannels, channel.id]);

  const frequentBaseChannels = useMemo(
    () =>
      Object.entries(watchCounts)
        .filter(([id, count]) => count > 0 && channelById.has(id))
        .sort((a, b) => b[1] - a[1])
        .map(([id]) => channelById.get(id)!)
        .filter(Boolean),
    [watchCounts, channelById]
  );

  const frequentStripChannels = useMemo(() => {
    if (frequentBaseChannels.some((c) => c.id === channel.id)) return frequentBaseChannels;
    return [channel, ...frequentBaseChannels];
  }, [frequentBaseChannels, channel]);

  const favoriteBaseChannels = useMemo(
    () => orderedByCategory.filter((c) => favorites.has(c.id)),
    [orderedByCategory, favorites]
  );

  const favoriteStripChannels = useMemo(() => {
    if (favoriteBaseChannels.some((c) => c.id === channel.id)) return favoriteBaseChannels;
    return [channel, ...favoriteBaseChannels];
  }, [favoriteBaseChannels, channel]);

  const categoryChannels = useMemo(
    () => groupedByCategory.get(stripCategory) ?? [channel],
    [groupedByCategory, stripCategory, channel]
  );

  const activeStripChannels = useMemo(() => {
    switch (activeMode) {
      case 'recent':
        return recentStripChannels.length > 0 ? recentStripChannels : [channel];
      case 'frequent':
        return frequentStripChannels.length > 0 ? frequentStripChannels : [channel];
      case 'favorite':
        return favoriteStripChannels.length > 0 ? favoriteStripChannels : [channel];
      case 'category':
        return categoryChannels.length > 0 ? categoryChannels : [channel];
      case 'all':
        return orderedByCategory.length > 0 ? orderedByCategory : [channel];
      default:
        return [];
    }
  }, [activeMode, recentStripChannels, frequentStripChannels, favoriteStripChannels, categoryChannels, orderedByCategory, channel]);

  const activeStripIdx = useMemo(() => {
    if (activeMode === 'recent') return activeRecentIdx;
    const idx = activeStripChannels.findIndex((c) => c.id === channel.id);
    return idx >= 0 ? idx : 0;
  }, [activeMode, activeRecentIdx, activeStripChannels, channel.id]);

  // Centered sliding window (max 33 rendered items) so Favorites & All Channels open instantly
  const STRIP_WINDOW_RADIUS = 16;
  const STRIP_WINDOW_SIZE = STRIP_WINDOW_RADIUS * 2 + 1;
  const windowStart = useMemo(() => {
    const total = activeStripChannels.length;
    if (total <= STRIP_WINDOW_SIZE) return 0;
    return Math.max(0, Math.min(activeStripIdx - STRIP_WINDOW_RADIUS, total - STRIP_WINDOW_SIZE));
  }, [activeStripChannels.length, activeStripIdx, STRIP_WINDOW_SIZE]);
  const windowedStripChannels = useMemo(
    () => activeStripChannels.slice(windowStart, windowStart + STRIP_WINDOW_SIZE),
    [activeStripChannels, windowStart, STRIP_WINDOW_SIZE]
  );

  const activeAllIdx = useMemo(() => {
    const idx = orderedByCategory.findIndex((c) => c.id === channel.id);
    return idx >= 0 ? idx : 0;
  }, [orderedByCategory, channel.id]);

  const showZapToast = () => {
    setZapToastVisible(true);
    if (toastTimerRef.current !== null) window.clearTimeout(toastTimerRef.current);
    toastTimerRef.current = window.setTimeout(() => setZapToastVisible(false), 2200);
  };

  useEffect(() => {
    const prevId = prevChannelIdRef.current;
    prevChannelIdRef.current = channel.id;
    setRelatedLimit(16);

    const switchInfo = keepStepOnSwitchRef.current;
    keepStepOnSwitchRef.current = null;

    if (prevId !== channel.id && !switchInfo?.fromTape) {
      setSessionTape((prev) => {
        const next = prev.slice();
        const prevPos = next.indexOf(prevId);
        const insertAt = prevPos >= 0 ? prevPos + 1 : 0;
        const existing = next.indexOf(channel.id);
        let targetIdx: number;
        if (existing >= 0) {
          next.splice(existing, 1);
          const adjusted = existing < insertAt ? insertAt - 1 : insertAt;
          targetIdx = Math.max(0, Math.min(adjusted, next.length));
          next.splice(targetIdx, 0, channel.id);
        } else {
          targetIdx = Math.max(0, Math.min(insertAt, next.length));
          next.splice(targetIdx, 0, channel.id);
        }
        // Keep Recent strictly capped to 10 channels while preserving the active channel
        while (next.length > MAX_RECENT_DISPLAY) {
          const removeIdx = targetIdx >= next.length - 1 ? 0 : next.length - 1;
          next.splice(removeIdx, 1);
          if (removeIdx < targetIdx) targetIdx--;
        }
        return next;
      });
    } else if (prevId === channel.id) {
      setSessionTape((prev) => {
        const merged = new Set<string>(prev.length ? prev : [channel.id]);
        for (const id of recentIds) {
          if (merged.size >= MAX_RECENT_DISPLAY) break;
          merged.add(id);
        }
        return Array.from(merged).slice(0, MAX_RECENT_DISPLAY);
      });
    }

    if (switchInfo) {
      setDownStep(switchInfo.step);
      if (modeForStep(switchInfo.step) !== 'category') {
        setStripCategory(getDisplayCategory(channel, categoryMap, brandByChannelId));
      }
      if (switchInfo.step === 0) showZapToast();
    } else {
      setStripCategory(getDisplayCategory(channel, categoryMap, brandByChannelId));
      setDownStep(0);
    }
  }, [channel.id, channel.category, categoryMap, brandByChannelId]);

  const prevScrollMetaRef = useRef<{ mode: string; idx: number }>({ mode: '', idx: -1 });
  useEffect(() => {
    if (downStep >= 2) {
      const prev = prevScrollMetaRef.current;
      const modeChanged = prev.mode !== activeMode;
      const jumpDist = prev.idx < 0 ? 999 : Math.abs(activeStripIdx - prev.idx);
      activeCardRef.current?.scrollIntoView({
        behavior: modeChanged || jumpDist > 2 ? 'auto' : 'smooth',
        inline: 'center',
        block: 'nearest',
      });
      prevScrollMetaRef.current = { mode: activeMode, idx: activeStripIdx };
    } else {
      prevScrollMetaRef.current = { mode: '', idx: -1 };
    }
  }, [downStep, activeStripIdx, activeMode, stripCategory]);

  const bumpControlsTimer = (forceShow = true, customMs?: number) => {
    if (forceShow) setDownStep((prev) => (prev === 0 ? 1 : prev));
    if (hideTimerRef.current !== null) window.clearTimeout(hideTimerRef.current);
    const ms = customMs ?? overlayTimeoutMsRef.current;
    hideTimerRef.current = window.setTimeout(() => {
      setDownStep(0);
    }, ms);
  };

  const teardownSlot = (slot: 0 | 1) => {
    const hls = getSlotHls(slot);
    if (hls) {
      try {
        hls.destroy();
      } catch {
        // Ignore cleanup errors
      }
      setSlotHls(slot, null);
    }
    const video = getSlotVideo(slot);
    if (video) {
      try {
        video.pause();
        video.removeAttribute('src');
        video.load();
      } catch {
        // Ignore cleanup errors
      }
    }
    loadedChannelIdsRef.current[slot] = '';
  };

  const clearPreloadTimer = () => {
    if (preloadTimeoutRef.current !== null) {
      window.clearTimeout(preloadTimeoutRef.current);
      preloadTimeoutRef.current = null;
    }
  };

  const cancelPendingSwitch = () => {
    preloadTokenRef.current++;
    clearPreloadTimer();
    const standby: 0 | 1 = activeSlotRef.current === 0 ? 1 : 0;
    teardownSlot(standby);
    setPendingSwitch(null);
  };

  const attachSourceToSlot = (
    slot: 0 | 1,
    target: IptvChannel,
    options: {
      mutedMode: boolean;
      onReady?: () => void;
      onError?: (message: string) => void;
    }
  ) => {
    teardownSlot(slot);
    const video = getSlotVideo(slot);
    if (!video) return;

    loadedChannelIdsRef.current[slot] = target.id;
    video.muted = options.mutedMode;
    video.volume = volumeRef.current;

    const src = target.streamUrl;
    const isMixedContent =
      typeof window !== 'undefined' &&
      window.location.protocol === 'https:' &&
      src.toLowerCase().startsWith('http://');
    const looksLikeHls = /\.m3u8(\?|$)/i.test(src) || src.includes('/hls/') || src.includes('index.m3u8');

    const startNative = () => {
      video.src = src;
      video.play().catch(() => {
        if (!options.mutedMode) setBuffering(false);
      });
    };

    if (Hls.isSupported() && (looksLikeHls || !/\.(mp4|mkv|webm|ts)(\?|$)/i.test(src))) {
      const hls = new Hls({
        enableWorker: true,
        lowLatencyMode: false,
        backBufferLength: 30,
        maxBufferLength: 30,
      });
      setSlotHls(slot, hls);
      hls.loadSource(src);
      hls.attachMedia(video);

      hls.on(Hls.Events.MANIFEST_PARSED, () => {
        if (!options.mutedMode) setBuffering(false);
        video.play().catch(() => {});
        // For native active playback we clear spinner right away; preload waits for canplay/playing
      });

      hls.on(Hls.Events.ERROR, (_event, data) => {
        if (!data.fatal) return;
        if (data.type === Hls.ErrorTypes.NETWORK_ERROR) {
          teardownSlot(slot);
          const msg = isMixedContent
            ? 'This stream uses plain HTTP while the preview is HTTPS. Open it directly in the Android TV app or VLC.'
            : 'Your browser blocked this stream (CORS, geo-restriction, or BDIX network). It plays directly on the Android TV APK.';
          options.onError?.(msg);
        } else if (data.type === Hls.ErrorTypes.MEDIA_ERROR) {
          hls.recoverMediaError();
        } else {
          teardownSlot(slot);
          options.onError?.('Stream format could not be decoded in this browser. Try opening it in the Android TV app.');
        }
      });
    } else if (video.canPlayType('application/vnd.apple.mpegurl') || !looksLikeHls) {
      startNative();
    } else {
      options.onError?.('This browser cannot play this stream type directly. Open it on Android TV or an external player.');
    }
  };

  useEffect(() => {
    return () => {
      if (hideTimerRef.current !== null) window.clearTimeout(hideTimerRef.current);
      if (toastTimerRef.current !== null) window.clearTimeout(toastTimerRef.current);
      if (syncStatusTimerRef.current !== null) window.clearTimeout(syncStatusTimerRef.current);
      clearPreloadTimer();
      videoDelayFramesRef.current = [];
      teardownSlot(0);
      teardownSlot(1);
      if (audioCtxRef.current) {
        void audioCtxRef.current.close().catch(() => {});
        audioCtxRef.current = null;
      }
      audioGraphMapRef.current.clear();
    };
  }, []);

  const listLabelFor = (
    mode: 'recent' | 'frequent' | 'favorite' | 'category' | 'all',
    catName: string
  ): string => {
    switch (mode) {
      case 'recent':
        return 'Recent';
      case 'frequent':
        return 'Frequent';
      case 'favorite':
        return 'Favorites';
      case 'category':
        return catName || 'Category';
      default:
        return 'All Channels';
    }
  };

  const resolveErrorContext = () => {
    if (
      downStep >= 2 &&
      (activeMode === 'recent' ||
        activeMode === 'frequent' ||
        activeMode === 'favorite' ||
        activeMode === 'category' ||
        activeMode === 'all')
    ) {
      return { mode: activeMode, category: stripCategory, step: downStep };
    }
    return lastSourceRef.current;
  };

  const getNextInMode = (
    from: IptvChannel,
    dir: -1 | 1,
    mode: 'recent' | 'frequent' | 'favorite' | 'category' | 'all',
    catName: string
  ): { channel: IptvChannel; nextCategory: string; fromTape: boolean } | undefined => {
    if (mode === 'recent') {
      if (recentStripChannels.length <= 1) return undefined;
      const idx = recentStripChannels.findIndex((c) => c.id === from.id);
      const base = idx >= 0 ? idx : activeRecentIdx;
      const next = recentStripChannels[(base + dir + recentStripChannels.length) % recentStripChannels.length];
      return next ? { channel: next, nextCategory: catName, fromTape: true } : undefined;
    }
    if (mode === 'frequent') {
      if (frequentStripChannels.length <= 1) return undefined;
      const idx = frequentStripChannels.findIndex((c) => c.id === from.id);
      const base = idx >= 0 ? idx : 0;
      const next = frequentStripChannels[(base + dir + frequentStripChannels.length) % frequentStripChannels.length];
      return next ? { channel: next, nextCategory: catName, fromTape: false } : undefined;
    }
    if (mode === 'favorite') {
      if (favoriteStripChannels.length <= 1) return undefined;
      const idx = favoriteStripChannels.findIndex((c) => c.id === from.id);
      const base = idx >= 0 ? idx : 0;
      const next = favoriteStripChannels[(base + dir + favoriteStripChannels.length) % favoriteStripChannels.length];
      return next ? { channel: next, nextCategory: catName, fromTape: false } : undefined;
    }
    if (mode === 'category') {
      const catList = groupedByCategory.get(catName) ?? [];
      if (catList.length > 0) {
        const idx = catList.findIndex((c) => c.id === from.id);
        const base = idx >= 0 ? idx : 0;
        const targetIdx = base + dir;
        if (targetIdx >= 0 && targetIdx < catList.length) {
          return { channel: catList[targetIdx], nextCategory: catName, fromTape: false };
        }
        if (categoryNames.length > 1) {
          const catPos = Math.max(0, categoryNames.indexOf(catName));
          const nextCatPos = (catPos + (dir < 0 ? -1 : 1) + categoryNames.length) % categoryNames.length;
          const nextCat = categoryNames[nextCatPos];
          const nextList = groupedByCategory.get(nextCat) ?? [];
          const nextCh = dir < 0 ? nextList[nextList.length - 1] : nextList[0];
          if (nextCh) return { channel: nextCh, nextCategory: nextCat, fromTape: false };
        }
      }
      return undefined;
    }
    if (orderedByCategory.length <= 1) return undefined;
    const idx = orderedByCategory.findIndex((c) => c.id === from.id);
    const base = idx >= 0 ? idx : activeAllIdx;
    const next = orderedByCategory[(base + dir + orderedByCategory.length) % orderedByCategory.length];
    return next
      ? {
          channel: next,
          nextCategory: getDisplayCategory(next, categoryMap, brandByChannelId),
          fromTape: false,
        }
      : undefined;
  };

  const errorContext = resolveErrorContext();
  const errorSkipInfo = getNextInMode(channel, lastDirRef.current, errorContext.mode, errorContext.category);
  const autoSkipTarget = errorSkipInfo?.channel;
  const autoSkipModeLabel = listLabelFor(errorContext.mode, errorContext.category);

  const prevChannel =
    orderedByCategory.length > 0
      ? orderedByCategory[(activeAllIdx - 1 + orderedByCategory.length) % orderedByCategory.length]
      : undefined;
  const nextChannel =
    orderedByCategory.length > 0
      ? orderedByCategory[(activeAllIdx + 1) % orderedByCategory.length]
      : undefined;

  const inferDirection = (target: IptvChannel): -1 | 1 => {
    if (downStep >= 2 && activeStripChannels.length > 1) {
      const targetIdx = activeStripChannels.findIndex((c) => c.id === target.id);
      if (targetIdx >= 0 && targetIdx !== activeStripIdx) return targetIdx < activeStripIdx ? -1 : 1;
    }
    const targetAllIdx = orderedByCategory.findIndex((c) => c.id === target.id);
    if (targetAllIdx >= 0 && targetAllIdx !== activeAllIdx) return targetAllIdx < activeAllIdx ? -1 : 1;
    return 1;
  };

  const startSeamlessSwitch = (
    target: IptvChannel,
    step: 0 | 1 | 2 | 3 | 4,
    fromTape: boolean,
    dir: -1 | 1,
    sourceMode?: 'recent' | 'frequent' | 'favorite' | 'category' | 'all',
    sourceCategory?: string
  ) => {
    if (target.id === channel.id && !pendingSwitch) return;
    const resolvedMode: 'recent' | 'frequent' | 'favorite' | 'category' | 'all' =
      sourceMode ??
      (step >= 2 &&
      (activeMode === 'recent' ||
        activeMode === 'frequent' ||
        activeMode === 'favorite' ||
        activeMode === 'category' ||
        activeMode === 'all')
        ? activeMode
        : 'all');
    const resolvedCategory = sourceCategory ?? stripCategory;

    lastDirRef.current = dir;
    lastSourceRef.current = { mode: resolvedMode, category: resolvedCategory, step };
    setErrorSkipCountdown(null);
    setAutoSkipCancelled(false);

    // If current channel is healthy and actively playing, keep Channel A on screen
    // and preload Channel X in the muted standby video slot first.
    const canPreload =
      !errorMsg &&
      (playing || hasPlayedOnceRef.current) &&
      target.id !== channel.id &&
      loadedChannelIdsRef.current[activeSlotRef.current] === channel.id;

    if (!canPreload) {
      cancelPendingSwitch();
      if (resolvedMode === 'category') setStripCategory(resolvedCategory);
      keepStepOnSwitchRef.current = { step, fromTape };
      if (step > 0) bumpControlsTimer(false);
      onSelectChannel(target);
      return;
    }

    const token = ++preloadTokenRef.current;
    clearPreloadTimer();
    const standby: 0 | 1 = activeSlotRef.current === 0 ? 1 : 0;

    if (step > 0) bumpControlsTimer(false);
    setPendingSwitch({
      channel: target,
      dir,
      step,
      fromTape,
      mode: resolvedMode,
      category: resolvedCategory,
      error: null,
      countdown: null,
    });

    // Safety timeout so an unresponsive stream falls through to the error overlay
    preloadTimeoutRef.current = window.setTimeout(() => {
      if (preloadTokenRef.current !== token) return;
      teardownSlot(standby);
      setPendingSwitch({
        channel: target,
        dir,
        step,
        fromTape,
        mode: resolvedMode,
        category: resolvedCategory,
        error: 'Timed out loading stream',
        countdown: errorSkipSeconds > 0 ? errorSkipSeconds : null,
      });
    }, 9000);

    attachSourceToSlot(standby, target, {
      mutedMode: true,
      onError: (msg) => {
        if (preloadTokenRef.current !== token) return;
        clearPreloadTimer();
        teardownSlot(standby);
        setPendingSwitch({
          channel: target,
          dir,
          step,
          fromTape,
          mode: resolvedMode,
          category: resolvedCategory,
          error: msg,
          countdown: errorSkipSeconds > 0 ? errorSkipSeconds : null,
        });
      },
    });
  };

  const commitStandbySlot = (slot: 0 | 1) => {
    if (slot === activeSlotRef.current) return;
    if (!pendingSwitch || pendingSwitch.channel.id !== loadedChannelIdsRef.current[slot]) return;
    if (pendingSwitch.error) return;

    clearPreloadTimer();
    const oldSlot = activeSlotRef.current;
    const target = pendingSwitch.channel;
    const keepStep = pendingSwitch.step;
    const fromTape = pendingSwitch.fromTape;
    const nextMode = pendingSwitch.mode;
    const nextCat = pendingSwitch.category;
    const newVideo = getSlotVideo(slot);

    activeSlotRef.current = slot;
    setActiveSlot(slot);

    if (newVideo) {
      newVideo.muted = mutedRef.current;
      newVideo.volume = volumeRef.current;
      newVideo.play().catch(() => {});
    }

    teardownSlot(oldSlot);
    hasPlayedOnceRef.current = true;
    setPlaying(true);
    setBuffering(false);
    setErrorMsg(null);
    setErrorSkipCountdown(null);
    setAutoSkipCancelled(false);
    setPendingSwitch(null);

    if (nextMode === 'category') setStripCategory(nextCat);
    lastSourceRef.current = { mode: nextMode, category: nextCat, step: keepStep };
    skipEffectForChannelIdRef.current = target.id;
    keepStepOnSwitchRef.current = { step: keepStep, fromTape };
    if (keepStep > 0) bumpControlsTimer(false);
    onSelectChannel(target);
  };

  const switchChannelKeepStep = (
    target: IptvChannel,
    step: 0 | 1 | 2 | 3 | 4,
    fromTape = false,
    dir?: -1 | 1,
    sourceMode?: 'recent' | 'frequent' | 'favorite' | 'category' | 'all',
    sourceCategory?: string
  ) => {
    startSeamlessSwitch(target, step, fromTape, dir ?? inferDirection(target), sourceMode, sourceCategory);
  };

  const zapAll = (delta: number, step: 0 | 1 | 2 | 3 | 4) => {
    if (orderedByCategory.length === 0) return;
    const dir: -1 | 1 = delta < 0 ? -1 : 1;
    const anchor = pendingSwitch?.channel ?? channel;
    const baseIdx = orderedByCategory.findIndex((c) => c.id === anchor.id);
    const cur = baseIdx >= 0 ? baseIdx : activeAllIdx;
    const nextIdx = (cur + delta + orderedByCategory.length) % orderedByCategory.length;
    const target = orderedByCategory[nextIdx];
    if (target) {
      switchChannelKeepStep(
        target,
        step,
        false,
        dir,
        'all',
        getDisplayCategory(target, categoryMap, brandByChannelId)
      );
    }
  };

  const stepInActiveStrip = (delta: number) => {
    const dir: -1 | 1 = delta < 0 ? -1 : 1;
    const anchor = pendingSwitch?.channel ?? channel;
    if (activeMode === 'recent') {
      const anchorIdx = recentStripChannels.findIndex((c) => c.id === anchor.id);
      const base = anchorIdx >= 0 ? anchorIdx : activeRecentIdx;
      const targetIdx = base + delta;
      if (targetIdx < 0 || targetIdx >= recentStripChannels.length) return;
      const target = recentStripChannels[targetIdx];
      if (target) switchChannelKeepStep(target, downStep, true, dir, 'recent', stripCategory);
    } else if (activeMode === 'category') {
      if (categoryChannels.length === 0) return;
      const anchorIdx = categoryChannels.findIndex((c) => c.id === anchor.id);
      const base = anchorIdx >= 0 ? anchorIdx : activeStripIdx;
      if (delta < 0) {
        if (base <= 0) {
          if (categoryNames.length > 1) {
            const catPos = Math.max(0, categoryNames.indexOf(stripCategory));
            const prevCat = categoryNames[(catPos - 1 + categoryNames.length) % categoryNames.length];
            const prevList = groupedByCategory.get(prevCat) ?? [];
            const prevTarget = prevList[prevList.length - 1];
            if (prevTarget) {
              setStripCategory(prevCat);
              switchChannelKeepStep(prevTarget, downStep, false, -1, 'category', prevCat);
            }
          }
          return;
        }
        const target = categoryChannels[base - 1];
        if (target) switchChannelKeepStep(target, downStep, false, -1, 'category', stripCategory);
      } else {
        const targetIdx = base + 1;
        if (targetIdx < categoryChannels.length) {
          const target = categoryChannels[targetIdx];
          if (target) switchChannelKeepStep(target, downStep, false, 1, 'category', stripCategory);
        } else if (categoryNames.length > 1) {
          const catPos = Math.max(0, categoryNames.indexOf(stripCategory));
          const nextCat = categoryNames[(catPos + 1) % categoryNames.length];
          const nextTarget = groupedByCategory.get(nextCat)?.[0];
          if (nextTarget) {
            setStripCategory(nextCat);
            switchChannelKeepStep(nextTarget, downStep, false, 1, 'category', nextCat);
          }
        }
      }
    } else if (activeMode === 'frequent' || activeMode === 'favorite' || activeMode === 'all') {
      if (activeStripChannels.length <= 1) return;
      const anchorIdx = activeStripChannels.findIndex((c) => c.id === anchor.id);
      const base = anchorIdx >= 0 ? anchorIdx : activeStripIdx;
      const nextIdx = (base + delta + activeStripChannels.length) % activeStripChannels.length;
      const target = activeStripChannels[nextIdx];
      if (target) switchChannelKeepStep(target, downStep, false, dir, activeMode, stripCategory);
    }
  };

  // Load directly onto active slot on initial mount, retry, or non-preloaded channel change
  useEffect(() => {
    if (skipEffectForChannelIdRef.current === channel.id && reloadNonce === 0) {
      skipEffectForChannelIdRef.current = null;
      return;
    }
    skipEffectForChannelIdRef.current = null;

    cancelPendingSwitch();
    setErrorMsg(null);
    setErrorSkipCountdown(null);
    setAutoSkipCancelled(false);
    setBuffering(true);
    setPlaying(false);
    hasPlayedOnceRef.current = false;

    const slot = activeSlotRef.current;
    attachSourceToSlot(slot, channel, {
      mutedMode: mutedRef.current,
      onError: (msg) => {
        if (activeSlotRef.current !== slot || loadedChannelIdsRef.current[slot] !== channel.id) return;
        setBuffering(false);
        setErrorMsg(msg);
      },
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [channel.id, channel.streamUrl, reloadNonce]);

  // Configurable auto-skip countdown when the active stream shows an error card (follows same active list!)
  useEffect(() => {
    if (!errorMsg || autoSkipCancelled || errorSkipSeconds <= 0 || !autoSkipTarget || autoSkipTarget.id === channel.id) {
      setErrorSkipCountdown(null);
      return;
    }
    setErrorSkipCountdown(errorSkipSeconds);
    const id = window.setInterval(() => {
      setErrorSkipCountdown((prev) => {
        if (prev === null) return null;
        if (prev <= 1) {
          window.clearInterval(id);
          return 0;
        }
        return prev - 1;
      });
    }, 1000);
    return () => window.clearInterval(id);
  }, [errorMsg, autoSkipCancelled, errorSkipSeconds, channel.id, autoSkipTarget?.id]);

  useEffect(() => {
    if (errorSkipCountdown === 0 && errorMsg && !autoSkipCancelled) {
      setErrorSkipCountdown(null);
      const ctx = resolveErrorContext();
      const nextInfo = getNextInMode(channel, lastDirRef.current, ctx.mode, ctx.category);
      if (nextInfo && nextInfo.channel.id !== channel.id) {
        if (ctx.mode === 'category') setStripCategory(nextInfo.nextCategory);
        lastSourceRef.current = {
          mode: ctx.mode,
          category: nextInfo.nextCategory,
          step: ctx.step,
        };
        keepStepOnSwitchRef.current = { step: ctx.step, fromTape: nextInfo.fromTape };
        if (ctx.step > 0) bumpControlsTimer(false);
        onSelectChannel(nextInfo.channel);
      }
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [errorSkipCountdown, errorMsg, autoSkipCancelled]);

  // 3-second auto-skip countdown when a preloaded channel fails (keeps Channel A running & stays in same list!)
  useEffect(() => {
    if (!pendingSwitch?.error || pendingSwitch.countdown === null) return;
    if (pendingSwitch.countdown <= 0) {
      const nextInfo = getNextInMode(
        pendingSwitch.channel,
        pendingSwitch.dir,
        pendingSwitch.mode,
        pendingSwitch.category
      );
      if (nextInfo && nextInfo.channel.id !== channel.id) {
        if (pendingSwitch.mode === 'category') setStripCategory(nextInfo.nextCategory);
        startSeamlessSwitch(
          nextInfo.channel,
          pendingSwitch.step,
          nextInfo.fromTape,
          pendingSwitch.dir,
          pendingSwitch.mode,
          nextInfo.nextCategory
        );
      } else {
        setPendingSwitch(null);
      }
      return;
    }
    const timer = window.setTimeout(() => {
      setPendingSwitch((prev) =>
        prev && prev.error && prev.countdown !== null
          ? { ...prev, countdown: prev.countdown - 1 }
          : prev
      );
    }, 1000);
    return () => window.clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [pendingSwitch?.channel.id, pendingSwitch?.error, pendingSwitch?.countdown]);

  useEffect(() => {
    const onFs = () => setIsFullscreen(Boolean(document.fullscreenElement));
    document.addEventListener('fullscreenchange', onFs);
    return () => document.removeEventListener('fullscreenchange', onFs);
  }, []);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.target instanceof HTMLInputElement || e.target instanceof HTMLTextAreaElement) return;
      if (e.key === 'Escape' && !document.fullscreenElement) {
        if (syncPanelOpen) setSyncPanelOpen(false);
        else if (downStep > 0) setDownStep(0);
        else onBack();
      } else if (e.key === ' ' && getActiveVideo()) {
        e.preventDefault();
        const video = getActiveVideo()!;
        if (video.paused) void video.play();
        else video.pause();
        bumpControlsTimer(true);
      } else if (e.key.toLowerCase() === 'm' && getActiveVideo()) {
        const video = getActiveVideo()!;
        video.muted = !video.muted;
        setMuted(video.muted);
        bumpControlsTimer(true);
      } else if (e.key.toLowerCase() === 'f') {
        toggleFullscreen();
      } else if (e.key === 'ArrowUp') {
        e.preventDefault();
        if (downStep === 0 || downStep === 1) {
          setDownStep(0);
          setPendingSwitch((prev) => (prev ? { ...prev, step: 0 } : prev));
        } else {
          const pos = enabledSteps.indexOf(downStep);
          const next = pos > 0 ? enabledSteps[pos - 1] : 0;
          setDownStep(next);
          setPendingSwitch((prev) => (prev ? { ...prev, step: next } : prev));
          if (next > 0) bumpControlsTimer(false);
        }
      } else if (e.key === 'ArrowDown') {
        e.preventDefault();
        setZapToastVisible(false);
        if (downStep === 0) {
          setDownStep(1);
          setPendingSwitch((prev) => (prev ? { ...prev, step: 1 } : prev));
          bumpControlsTimer(false);
        } else {
          const pos = enabledSteps.indexOf(downStep);
          if (pos >= 0 && pos < enabledSteps.length - 1) {
            const next = enabledSteps[pos + 1];
            if (modeForStep(next) === 'category') {
              setStripCategory(getDisplayCategory(channel, categoryMap, brandByChannelId));
            }
            setDownStep(next);
            setPendingSwitch((prev) => (prev ? { ...prev, step: next } : prev));
          }
          bumpControlsTimer(false);
        }
      } else if (e.key === 'ArrowLeft') {
        e.preventDefault();
        if (downStep === 0) zapAll(-1, 0);
        else if (downStep >= 2) {
          bumpControlsTimer(false);
          stepInActiveStrip(-1);
        }
      } else if (e.key === 'ArrowRight') {
        e.preventDefault();
        if (downStep === 0) zapAll(1, 0);
        else if (downStep >= 2) {
          bumpControlsTimer(false);
          stepInActiveStrip(1);
        }
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [
    activeAllIdx,
    activeMode,
    activeRecentIdx,
    activeStripChannels,
    activeStripIdx,
    categoryChannels,
    categoryNames,
    channel.category,
    channel.id,
    downStep,
    enabledSteps,
    errorMsg,
    groupedByCategory,
    onBack,
    orderedByCategory,
    pendingSwitch,
    playing,
    recentStripChannels,
    step2Mode,
    step3Mode,
    step4Mode,
    stripCategory,
    syncPanelOpen,
  ]);

  const togglePlay = () => {
    const video = getActiveVideo();
    if (!video) return;
    if (video.paused) void video.play().catch(() => {});
    else video.pause();
  };

  const toggleMute = () => {
    const video = getActiveVideo();
    if (!video) return;
    video.muted = !video.muted;
    setMuted(video.muted);
  };

  const handleVolumeChange = (next: number) => {
    const video = getActiveVideo();
    setVolume(next);
    if (video) {
      video.volume = next;
      video.muted = next === 0;
      setMuted(next === 0);
    }
  };

  const toggleFullscreen = () => {
    const box = playerBoxRef.current;
    if (!box) return;
    if (document.fullscreenElement) void document.exitFullscreen();
    else void box.requestFullscreen?.().catch(() => {});
  };

  const copyStreamUrl = async () => {
    try {
      await navigator.clipboard.writeText(channel.streamUrl);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 2000);
    } catch {
      // Clipboard unavailable
    }
  };

  const accentClass = incognito ? 'bg-indigo-500' : 'bg-[#e50914]';
  const isFav = favorites.has(channel.id);

  return (
    <div className="mx-auto w-full max-w-[1600px] px-4 py-4 lg:px-6">
      <div className="mb-3 flex items-center justify-between gap-3">
        <button
          type="button"
          onClick={onBack}
          className="inline-flex items-center gap-2 whitespace-nowrap rounded-lg bg-[#24242c] px-3.5 py-2 text-xs font-semibold text-[#f5f5f7] transition-all hover:scale-[1.03] hover:bg-[#f1f1f1] hover:text-[#0f0f0f] focus-visible:scale-[1.03] focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:outline-none"
        >
          <ArrowLeft className="h-4 w-4" />
          Back to channels
        </button>
        <p className="hidden truncate text-xs text-[#9b9ba8] sm:block">
          {channel.playlistName} · {channel.category}
        </p>
      </div>

      {/* YouTube Watch two-column layout */}
      <div className="grid grid-cols-1 gap-6 xl:grid-cols-[minmax(0,1fr)_380px]">
        {/* Left: Player + Channel details + EPG */}
        <div className="min-w-0">
          <div
            ref={playerBoxRef}
            onMouseMove={() => bumpControlsTimer(true)}
            onMouseLeave={() => {
              if (downStep === 1 && !syncPanelOpen) setDownStep(0);
            }}
            className="group relative aspect-video w-full overflow-hidden rounded-xl bg-black ring-1 ring-white/10"
          >
            {([0, 1] as const).map((slot) => {
              const isActive = activeSlot === slot;
              return (
                <video
                  key={slot}
                  ref={slot === 0 ? slotVideo0Ref : slotVideo1Ref}
                  playsInline
                  muted={isActive ? muted : true}
                  className={`absolute inset-0 h-full w-full object-contain transition-opacity duration-150 ${
                    isActive ? 'z-10 opacity-100' : 'pointer-events-none z-0 opacity-0'
                  }`}
                  onCanPlay={() => {
                    if (activeSlotRef.current !== slot && loadedChannelIdsRef.current[slot]) {
                      commitStandbySlot(slot);
                    }
                  }}
                  onPlaying={() => {
                    if (activeSlotRef.current === slot) {
                      hasPlayedOnceRef.current = true;
                      setPlaying(true);
                      setBuffering(false);
                      setErrorMsg(null);
                      setErrorSkipCountdown(null);
                    } else if (loadedChannelIdsRef.current[slot]) {
                      commitStandbySlot(slot);
                    }
                  }}
                  onPause={() => {
                    if (activeSlotRef.current === slot) setPlaying(false);
                  }}
                  onWaiting={() => {
                    if (activeSlotRef.current === slot) setBuffering(true);
                  }}
                  onError={() => {
                    if (!loadedChannelIdsRef.current[slot]) return;
                    const msg =
                      'Unable to play this stream in the browser. Copy the URL or open directly on the Android TV APK.';
                    if (activeSlotRef.current === slot) {
                      if (!errorMsg) {
                        setBuffering(false);
                        setErrorMsg(msg);
                      }
                    } else if (pendingSwitch && pendingSwitch.channel.id === loadedChannelIdsRef.current[slot]) {
                      clearPreloadTimer();
                      teardownSlot(slot);
                      setPendingSwitch((prev) =>
                        prev
                          ? {
                              ...prev,
                              error: msg,
                              countdown: errorSkipSeconds > 0 ? errorSkipSeconds : null,
                            }
                          : prev
                      );
                    }
                  }}
                  onClick={isActive ? togglePlay : undefined}
                />
              );
            })}

            {currentSyncMs < 0 && (
              <canvas
                ref={videoDelayCanvasRef}
                className="pointer-events-none absolute inset-0 z-[11] h-full w-full object-contain"
              />
            )}

            {/* Center loading spinner only on initial load / no active channel */}
            {buffering && !errorMsg && !pendingSwitch && (
              <div className="pointer-events-none absolute inset-0 z-20 flex flex-col items-center justify-center gap-3 bg-black/55">
                <div className="h-9 w-9 animate-spin rounded-full border-2 border-white/25 border-t-white" />
                <span className="text-xs font-medium text-white/80">Connecting to {channel.name}...</span>
              </div>
            )}

            {/* Directional side loading circle (or failed preload 3s countdown) while Channel A keeps running */}
            {pendingSwitch && (
              <div
                className={`absolute top-1/2 z-30 -translate-y-1/2 ${
                  pendingSwitch.dir >= 0 ? 'right-5' : 'left-5'
                }`}
              >
                {!pendingSwitch.error ? (
                  <div className="flex flex-col items-center gap-2 rounded-2xl bg-black/35 px-4 py-3.5 text-center shadow-xl ring-1 ring-white/25 backdrop-blur-sm">
                    <div className="relative flex h-11 w-11 items-center justify-center">
                      <div className="h-11 w-11 animate-spin rounded-full border-[3px] border-white/25 border-t-white" />
                      <span className="absolute text-xs font-bold text-white drop-shadow">
                        {pendingSwitch.dir >= 0 ? '→' : '←'}
                      </span>
                    </div>
                    <div className="max-w-[140px]">
                      <p className="truncate text-xs font-semibold text-white drop-shadow">{pendingSwitch.channel.name}</p>
                      <p className="text-[10px] text-white/80 drop-shadow">Loading next...</p>
                    </div>
                  </div>
                ) : (
                  <div className="flex w-[228px] flex-col gap-2 rounded-2xl bg-black/35 p-3.5 shadow-xl ring-1 ring-red-400/50 backdrop-blur-sm">
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <p className="truncate text-xs font-bold text-white drop-shadow">{pendingSwitch.channel.name}</p>
                        <p className="mt-0.5 text-[11px] text-white/90 drop-shadow">
                          {errorSkipSeconds > 0 && pendingSwitch.countdown !== null ? (
                            <>
                              Unavailable · Next in {listLabelFor(pendingSwitch.mode, pendingSwitch.category)} in{' '}
                              <span className="font-bold text-white tabular-nums">{pendingSwitch.countdown}s</span>
                            </>
                          ) : (
                            <>Unavailable · Auto-skip off</>
                          )}
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={cancelPendingSwitch}
                        aria-label="Cancel skip"
                        className="rounded-md p-1 text-white/80 hover:bg-white/15 hover:text-white"
                      >
                        <X className="h-3.5 w-3.5" />
                      </button>
                    </div>
                    {errorSkipSeconds > 0 && pendingSwitch.countdown !== null && (
                      <div className="h-1 w-full overflow-hidden rounded-full bg-white/25">
                        <div
                          className={`h-full transition-all duration-1000 ease-linear ${accentClass}`}
                          style={{
                            width: `${Math.max(0, Math.min(100, (pendingSwitch.countdown / Math.max(1, errorSkipSeconds)) * 100))}%`,
                          }}
                        />
                      </div>
                    )}
                    {(showSkipNowButton || showStayHereButton) && (
                      <div className="flex items-center gap-1.5">
                        {showSkipNowButton && (
                          <button
                            type="button"
                            onClick={() => {
                              const nextInfo = getNextInMode(
                                pendingSwitch.channel,
                                pendingSwitch.dir,
                                pendingSwitch.mode,
                                pendingSwitch.category
                              );
                              if (nextInfo) {
                                if (pendingSwitch.mode === 'category') setStripCategory(nextInfo.nextCategory);
                                startSeamlessSwitch(
                                  nextInfo.channel,
                                  pendingSwitch.step,
                                  nextInfo.fromTape,
                                  pendingSwitch.dir,
                                  pendingSwitch.mode,
                                  nextInfo.nextCategory
                                );
                              }
                            }}
                            className={`flex-1 rounded-lg px-2 py-1 text-[11px] font-semibold text-white backdrop-blur-sm ${
                              incognito ? 'bg-indigo-500/80 hover:bg-indigo-500/95' : 'bg-[#e50914]/80 hover:bg-[#e50914]/95'
                            }`}
                          >
                            Skip now
                          </button>
                        )}
                        {showStayHereButton && (
                          <button
                            type="button"
                            onClick={cancelPendingSwitch}
                            className="flex-1 rounded-lg bg-white/15 px-2 py-1 text-[11px] font-medium text-white backdrop-blur-sm hover:bg-white/25"
                          >
                            Stay here
                          </button>
                        )}
                      </div>
                    )}
                  </div>
                )}
              </div>
            )}

            {errorMsg && (
              <div className="absolute inset-0 z-20 flex flex-col items-center justify-center gap-4 bg-black/65 px-6 text-center backdrop-blur-sm">
                <Tv className="h-10 w-10 text-white/65" />
                <div className="max-w-md space-y-1.5">
                  <p className="text-sm font-semibold text-white">Browser playback restricted</p>
                  <p className="text-xs leading-relaxed text-white/75">{errorMsg}</p>
                  {errorSkipCountdown !== null && !autoSkipCancelled && errorSkipSeconds > 0 && autoSkipTarget && (
                    <div className="mx-auto mt-3 max-w-xs space-y-1.5">
                      <p className="text-xs font-medium text-white/95 tabular-nums">
                        Next in <span className="font-semibold text-white">{autoSkipModeLabel}</span>: {autoSkipTarget.name} in{' '}
                        <span className="font-bold text-[#ff525b]">{errorSkipCountdown}s</span>...
                      </p>
                      <div className="h-1 w-full overflow-hidden rounded-full bg-white/20">
                        <div
                          className={`h-full transition-all duration-1000 ease-linear ${accentClass}`}
                          style={{
                            width: `${Math.max(0, Math.min(100, (errorSkipCountdown / Math.max(1, errorSkipSeconds)) * 100))}%`,
                          }}
                        />
                      </div>
                    </div>
                  )}
                </div>
                <div className="flex flex-wrap items-center justify-center gap-2">
                  {showStayHereButton && errorSkipCountdown !== null && !autoSkipCancelled && autoSkipTarget && (
                    <button
                      type="button"
                      onClick={() => {
                        setAutoSkipCancelled(true);
                        setErrorSkipCountdown(null);
                      }}
                      className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-white/15 px-3.5 py-2 text-xs font-semibold text-white ring-1 ring-white/25 hover:bg-white/25"
                    >
                      <X className="h-3.5 w-3.5" />
                      Stay here ({errorSkipCountdown}s)
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => {
                      setAutoSkipCancelled(true);
                      setErrorSkipCountdown(null);
                      setReloadNonce((n) => n + 1);
                    }}
                    className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg px-3.5 py-2 text-xs font-semibold text-white ${accentClass} hover:opacity-90`}
                  >
                    <RotateCw className="h-3.5 w-3.5" />
                    Retry stream
                  </button>
                  {showSkipNowButton && autoSkipTarget && autoSkipTarget.id !== channel.id && (
                    <button
                      type="button"
                      onClick={() => {
                        setAutoSkipCancelled(true);
                        setErrorSkipCountdown(null);
                        const ctx = resolveErrorContext();
                        const nextInfo = getNextInMode(channel, lastDirRef.current, ctx.mode, ctx.category);
                        if (nextInfo) {
                          if (ctx.mode === 'category') setStripCategory(nextInfo.nextCategory);
                          lastSourceRef.current = {
                            mode: ctx.mode,
                            category: nextInfo.nextCategory,
                            step: ctx.step,
                          };
                          keepStepOnSwitchRef.current = { step: ctx.step, fromTape: nextInfo.fromTape };
                          onSelectChannel(nextInfo.channel);
                        }
                      }}
                      className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-white/10 px-3.5 py-2 text-xs font-medium text-white hover:bg-white/15"
                    >
                      <SkipForward className="h-3.5 w-3.5" />
                      Next in {autoSkipModeLabel}
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => {
                      setAutoSkipCancelled(true);
                      setErrorSkipCountdown(null);
                      void copyStreamUrl();
                    }}
                    className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-white/10 px-3.5 py-2 text-xs font-medium text-white hover:bg-white/15"
                  >
                    {copied ? <Check className="h-3.5 w-3.5 text-emerald-400" /> : <Copy className="h-3.5 w-3.5" />}
                    {copied ? 'Copied URL' : 'Copy stream URL'}
                  </button>
                  <a
                    href={channel.streamUrl}
                    target="_blank"
                    rel="noreferrer"
                    onClick={() => {
                      setAutoSkipCancelled(true);
                      setErrorSkipCountdown(null);
                    }}
                    className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-white/10 px-3.5 py-2 text-xs font-medium text-white hover:bg-white/15"
                  >
                    <ExternalLink className="h-3.5 w-3.5" />
                    Open direct
                  </a>
                </div>
              </div>
            )}

            {/* Minimal corner toast when zapping Left/Right in full screen (downStep === 0) */}
            {zapToastVisible && downStep === 0 && !errorMsg && (
              <div className="pointer-events-none absolute left-4 top-4 z-20 flex items-center gap-2.5 rounded-xl bg-black/80 px-3.5 py-2 ring-1 ring-white/15 backdrop-blur-sm">
                <span className={`h-2 w-2 rounded-full ${accentClass}`} />
                <div className="min-w-0">
                  <p className="truncate text-sm font-bold text-white">{channel.name}</p>
                  <p className="truncate text-[11px] text-[#b4b4be] tabular-nums">
                    {currentEffectiveCategory} · {inCategoryIdx + 1}/{currentCategoryChannels.length} · All{' '}
                    {activeAllIdx + 1}/{orderedByCategory.length}
                  </p>
                </div>
              </div>
            )}

            {/* 4-Step Bottom Overlay: 1=Menu | 2=Recent | 3=Category | 4=All Channels */}
            <div
              className={`absolute inset-x-0 bottom-0 z-20 flex max-h-[65%] flex-col justify-end bg-gradient-to-t from-black/82 via-black/58 to-transparent px-4 pb-3 pt-10 backdrop-blur-[2px] transition-all duration-200 ease-out ${
                downStep > 0
                  ? 'translate-y-0 opacity-100'
                  : 'pointer-events-none translate-y-2 opacity-0'
              }`}
            >
              {/* Step 1: Compact Menu Bar */}
              {downStep === 1 && (
                <>
                  {syncPanelOpen && (
                    <div className="mb-3 rounded-xl border border-white/15 bg-black/80 p-3 shadow-2xl backdrop-blur-md">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <div className="min-w-0">
                          <p className="truncate text-xs font-bold text-white">
                            Audio / Video Sync · {channel.name}
                          </p>
                          <p className="text-[11px] text-white/70">
                            This channel only · Saved automatically
                          </p>
                        </div>
                        <div className="flex items-center gap-2">
                          <span
                            className={`rounded-md px-2 py-0.5 text-[11px] font-bold tabular-nums ${
                              currentSyncMs === 0
                                ? 'bg-white/10 text-white/85'
                                : currentSyncMs > 0
                                ? 'bg-amber-500/20 text-amber-300'
                                : 'bg-sky-500/20 text-sky-300'
                            }`}
                          >
                            {currentSyncMs === 0
                              ? 'Synced (0ms)'
                              : currentSyncMs > 0
                              ? `Audio +${currentSyncMs}ms`
                              : `Video +${Math.abs(currentSyncMs)}ms`}
                          </span>
                          <button
                            type="button"
                            onClick={() => setSyncPanelOpen(false)}
                            aria-label="Close sync panel"
                            className="rounded-md p-1 text-white/75 hover:bg-white/15 hover:text-white"
                          >
                            <X className="h-3.5 w-3.5" />
                          </button>
                        </div>
                      </div>
                      <div className="mt-2.5 flex flex-wrap items-center gap-1.5">
                        <button
                          type="button"
                          onClick={handleAutoSync}
                          className={`rounded-lg px-2.5 py-1.5 text-xs font-semibold text-white transition-colors ${accentClass} hover:opacity-90`}
                        >
                          Auto Sync
                        </button>
                        <button
                          type="button"
                          onClick={() => handleAdjustSync(currentSyncMs - 200)}
                          className="rounded-lg bg-white/10 px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-white/20"
                        >
                          Video +200ms
                        </button>
                        <button
                          type="button"
                          onClick={() => handleAdjustSync(currentSyncMs - 50)}
                          className="rounded-lg bg-white/10 px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-white/20"
                        >
                          Video +50ms
                        </button>
                        <button
                          type="button"
                          onClick={() => handleAdjustSync(0)}
                          className="rounded-lg bg-white/10 px-2.5 py-1.5 text-xs font-semibold text-white/90 hover:bg-white/20"
                        >
                          Reset 0ms
                        </button>
                        <button
                          type="button"
                          onClick={() => handleAdjustSync(currentSyncMs + 50)}
                          className="rounded-lg bg-white/10 px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-white/20"
                        >
                          Audio +50ms
                        </button>
                        <button
                          type="button"
                          onClick={() => handleAdjustSync(currentSyncMs + 200)}
                          className="rounded-lg bg-white/10 px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-white/20"
                        >
                          Audio +200ms
                        </button>
                      </div>
                      <p className="mt-2 text-[10px] text-white/60">
                        {syncStatusMsg ??
                          'Audio too early: use Audio +ms · Audio behind video: use Video +ms'}
                      </p>
                    </div>
                  )}

                  {epg && (
                    <div className="mb-2.5 h-[3px] w-full overflow-hidden rounded-full bg-white/25">
                      <div className={`h-full ${accentClass}`} style={{ width: `${epg.progressPct}%` }} />
                    </div>
                  )}

                  <div className="flex items-center justify-between gap-3">
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={togglePlay}
                        aria-label={playing ? 'Pause' : 'Play'}
                        className="rounded-lg p-1.5 text-white transition-colors hover:bg-[#f1f1f1] hover:text-[#0f0f0f] focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:outline-none"
                      >
                        {playing ? <Pause className="h-5 w-5" /> : <Play className="h-5 w-5 fill-current" />}
                      </button>
                      {prevChannel && prevChannel.id !== channel.id && (
                        <button
                          type="button"
                          onClick={() => switchChannelKeepStep(prevChannel, 1, false, -1)}
                          aria-label="Previous channel"
                          className="rounded-lg p-1.5 text-white/85 transition-colors hover:bg-[#f1f1f1] hover:text-[#0f0f0f] focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:outline-none"
                        >
                          <SkipBack className="h-4 w-4" />
                        </button>
                      )}
                      {nextChannel && nextChannel.id !== channel.id && (
                        <button
                          type="button"
                          onClick={() => switchChannelKeepStep(nextChannel, 1, false, 1)}
                          aria-label="Next channel"
                          className="rounded-lg p-1.5 text-white/85 transition-colors hover:bg-[#f1f1f1] hover:text-[#0f0f0f] focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:outline-none"
                        >
                          <SkipForward className="h-4 w-4" />
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={toggleMute}
                        aria-label={muted ? 'Unmute' : 'Mute'}
                        className="rounded-lg p-1.5 text-white/85 transition-colors hover:bg-[#f1f1f1] hover:text-[#0f0f0f] focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:outline-none"
                      >
                        {muted || volume === 0 ? <VolumeX className="h-4 w-4" /> : <Volume2 className="h-4 w-4" />}
                      </button>
                      <input
                        type="range"
                        min={0}
                        max={1}
                        step={0.05}
                        value={muted ? 0 : volume}
                        onChange={(e) => handleVolumeChange(Number(e.target.value))}
                        aria-label="Volume"
                        className="hidden h-1 w-20 accent-white sm:block"
                      />
                      <span className="ml-1 whitespace-nowrap text-xs font-medium text-white/85">
                        LIVE
                      </span>
                    </div>

                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() => onToggleFavorite(channel.id)}
                        aria-label={favorites.has(channel.id) ? 'Remove from favorites' : 'Add to favorites'}
                        title={favorites.has(channel.id) ? 'Favorited' : 'Favorite'}
                        className={`inline-flex items-center gap-1 rounded-lg px-2 py-1.5 text-xs font-semibold transition-colors focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:outline-none ${
                          favorites.has(channel.id)
                            ? 'bg-amber-500/25 text-amber-300 hover:bg-amber-500/35'
                            : 'text-white/85 hover:bg-[#f1f1f1] hover:text-[#0f0f0f]'
                        }`}
                      >
                        <Star className={`h-3.5 w-3.5 ${favorites.has(channel.id) ? 'fill-amber-400 text-amber-400' : ''}`} />
                        <span className="hidden sm:inline">{favorites.has(channel.id) ? 'Favorited' : 'Favorite'}</span>
                      </button>
                      {onHideChannel && (
                        <button
                          type="button"
                          onClick={() => onHideChannel(channel.id)}
                          aria-label="Hide channel"
                          title="Hide channel and play next"
                          className="inline-flex items-center gap-1 rounded-lg px-2 py-1.5 text-xs font-semibold text-white/85 transition-colors hover:bg-[#f1f1f1] hover:text-[#0f0f0f] focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:outline-none"
                        >
                          <EyeOff className="h-3.5 w-3.5" />
                          <span className="hidden sm:inline">Hide</span>
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => {
                          setSyncPanelOpen((prev) => !prev);
                          bumpControlsTimer(false, Math.max(overlayTimeoutMsRef.current, 15000));
                        }}
                        aria-label="Audio and video sync"
                        title="Per-channel audio/video sync"
                        className={`inline-flex items-center gap-1 rounded-lg px-2 py-1.5 text-xs font-semibold transition-colors focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:outline-none ${
                          syncPanelOpen || currentSyncMs !== 0
                            ? incognito
                              ? 'bg-indigo-500/35 text-indigo-200 hover:bg-indigo-500/50'
                              : 'bg-[#e50914]/35 text-red-200 hover:bg-[#e50914]/50'
                            : 'text-white/85 hover:bg-[#f1f1f1] hover:text-[#0f0f0f]'
                        }`}
                      >
                        <SlidersHorizontal className="h-3.5 w-3.5" />
                        <span className="hidden sm:inline tabular-nums">
                          {currentSyncMs === 0
                            ? 'Sync'
                            : currentSyncMs > 0
                            ? `Audio +${currentSyncMs}ms`
                            : `Video +${Math.abs(currentSyncMs)}ms`}
                        </span>
                      </button>
                      <button
                        type="button"
                        onClick={() => setReloadNonce((n) => n + 1)}
                        aria-label="Reload stream"
                        className="rounded-lg p-1.5 text-white/85 transition-colors hover:bg-[#f1f1f1] hover:text-[#0f0f0f] focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:outline-none"
                      >
                        <RotateCw className="h-4 w-4" />
                      </button>
                      <button
                        type="button"
                        onClick={toggleFullscreen}
                        aria-label={isFullscreen ? 'Exit fullscreen' : 'Fullscreen'}
                        className="rounded-lg p-1.5 text-white/85 transition-colors hover:bg-[#f1f1f1] hover:text-[#0f0f0f] focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:outline-none"
                      >
                        {isFullscreen ? <Minimize className="h-4 w-4" /> : <Maximize className="h-4 w-4" />}
                      </button>
                    </div>
                  </div>
                </>
              )}

              {/* Steps 2, 3, 4: Dynamic Horizontal Strip matching Settings */}
              {downStep >= 2 && activeMode !== 'none' && (
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between text-[11px]">
                    <span className="truncate font-bold text-white">
                      {activeMode === 'recent'
                        ? 'Recent Channels'
                        : activeMode === 'frequent'
                        ? 'Most Frequently Watched'
                        : activeMode === 'favorite'
                        ? 'Favorite Channels'
                        : activeMode === 'category'
                        ? `Category · ${stripCategory}`
                        : `All Channels · ${currentEffectiveCategory} (${inCategoryIdx + 1}/${currentCategoryChannels.length})`}
                    </span>
                    <span className="shrink-0 pl-2 text-[#b4b4be] tabular-nums">
                      {activeStripIdx + 1}/{activeStripChannels.length} ·{' '}
                      {activeMode === 'category'
                        ? categoryNames.length > 1
                          ? '← prev cat · → next cat'
                          : '← prev · → next'
                        : activeMode === 'recent'
                        ? '← prev · → next'
                        : '← / → switch'}
                    </span>
                  </div>
                  <div className="flex gap-2.5 overflow-x-auto pb-1">
                    {windowedStripChannels.map((item, localIdx) => {
                      const idx = windowStart + localIdx;
                      const isRunning = item.id === channel.id;
                      const badge =
                        activeMode === 'recent'
                          ? isRunning
                            ? 'PLAYING'
                            : idx < activeStripIdx
                            ? 'LEFT'
                            : 'NEXT'
                          : activeMode === 'frequent'
                          ? isRunning
                            ? 'PLAYING'
                            : watchCounts[item.id]
                            ? `${watchCounts[item.id]}x`
                            : null
                          : activeMode === 'favorite'
                          ? isRunning
                            ? 'PLAYING'
                            : favorites.has(item.id)
                            ? '★ FAV'
                            : null
                          : activeMode === 'category'
                          ? isRunning
                            ? 'PLAYING'
                            : idx === 0
                            ? 'FIRST'
                            : idx === activeStripChannels.length - 1
                            ? 'LAST'
                            : null
                          : isRunning
                          ? 'PLAYING'
                          : getDisplayCategory(item, categoryMap, brandByChannelId);
                      return (
                        <button
                          key={`${activeMode}-${item.id}`}
                          ref={isRunning ? activeCardRef : undefined}
                          type="button"
                          onClick={() =>
                            switchChannelKeepStep(
                              item,
                              downStep,
                              activeMode === 'recent',
                              idx < activeStripIdx ? -1 : 1,
                              activeMode === 'recent' ||
                                activeMode === 'frequent' ||
                                activeMode === 'favorite' ||
                                activeMode === 'category' ||
                                activeMode === 'all'
                                ? activeMode
                                : 'all',
                              activeMode === 'all'
                                ? getDisplayCategory(item, categoryMap, brandByChannelId)
                                : stripCategory
                            )
                          }
                          className={`group/strip flex w-36 shrink-0 flex-col gap-1 text-left transition-all duration-200 ease-out focus:outline-none ${
                            isRunning ? 'scale-[1.03]' : 'opacity-85 hover:opacity-100 focus-visible:opacity-100'
                          }`}
                        >
                          <div
                            className={`relative flex h-16 w-full items-center justify-center overflow-hidden rounded-lg bg-[#141418] transition-all ${
                              isRunning
                                ? 'ring-2 ring-white'
                                : 'ring-1 ring-white/15 group-hover/strip:ring-white/60 group-focus-visible/strip:ring-2 group-focus-visible/strip:ring-white'
                            }`}
                            style={{
                              backgroundImage: `radial-gradient(circle, ${getChannelColor(item.name)}44 0%, #111115 80%)`,
                            }}
                          >
                            {item.logoUrl ? (
                              <img
                                src={item.logoUrl}
                                alt=""
                                loading="lazy"
                                decoding="async"
                                referrerPolicy="no-referrer"
                                className="max-h-[64%] max-w-[70%] object-contain"
                              />
                            ) : (
                              <span className="font-display text-xs font-bold text-white/90">
                                {getChannelInitials(item.name)}
                              </span>
                            )}
                            {badge && (
                              <span
                                className={`absolute left-1 top-1 max-w-[90%] truncate rounded px-1.5 py-0.5 text-[8px] font-bold text-white ${
                                  isRunning ? accentClass : 'bg-black/75'
                                }`}
                              >
                                {badge}
                              </span>
                            )}
                          </div>
                          <span className={`truncate text-[11px] ${isRunning ? 'font-bold text-white' : 'text-[#d4d4dc]'}`}>
                            {item.name}
                          </span>
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}

              {/* Dynamic indicator showing enabled steps with step number & active mode */}
              <div className="mt-2 flex items-center justify-center gap-3">
                {enabledSteps.map((stepNum) => {
                  const active = downStep === stepNum;
                  const label = `${stepNum} · ${stepModeTitle(modeForStep(stepNum))}`;
                  return (
                    <button
                      key={`${stepNum}-${label}`}
                      type="button"
                      onClick={() => {
                        if (modeForStep(stepNum) === 'category') {
                          setStripCategory(getDisplayCategory(channel, categoryMap, brandByChannelId));
                        }
                        setDownStep(stepNum);
                        setPendingSwitch((prev) => (prev ? { ...prev, step: stepNum } : prev));
                        bumpControlsTimer(false);
                      }}
                      className={`inline-flex items-center gap-1.5 rounded px-1.5 py-0.5 text-[10px] transition-colors ${
                        active ? 'font-bold text-white' : 'font-medium text-[#9b9ba8] hover:text-white'
                      }`}
                    >
                      <span
                        className={`rounded-full ${
                          active ? `h-1.5 w-1.5 ${accentClass}` : 'h-1 w-1 bg-white/30'
                        }`}
                      />
                      {label}
                    </button>
                  );
                })}
              </div>
            </div>
          </div>

          {/* Channel Title & Actions Row */}
          <div className="mt-4 flex flex-wrap items-start justify-between gap-4 border-b border-white/10 pb-4">
            <div className="flex min-w-0 items-center gap-3.5">
              <div
                className="flex h-11 w-11 shrink-0 items-center justify-center overflow-hidden rounded-full text-sm font-bold text-white ring-1 ring-white/10"
                style={{ backgroundColor: getChannelColor(channel.name) }}
              >
                {channel.logoUrl ? (
                  <img
                    src={channel.logoUrl}
                    alt=""
                    referrerPolicy="no-referrer"
                    className="h-full w-full bg-[#18181c] object-contain p-1"
                  />
                ) : (
                  getChannelInitials(channel.name)
                )}
              </div>
              <div className="min-w-0">
                <h1 className="font-display truncate text-xl font-bold text-white">{channel.name}</h1>
                <p className="mt-0.5 truncate text-xs text-[#a6a6b2]">
                  {channel.playlistName} · {channel.category}
                  {channel.latencyMs !== null && channel.status === 'working' && (
                    <span className="tabular-nums"> · {channel.latencyMs}ms</span>
                  )}
                  {channel.country && ` · ${channel.country}`}
                </p>
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={() => onToggleFavorite(channel.id)}
                className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg px-3.5 py-2 text-xs font-semibold transition-colors ${
                  isFav
                    ? 'bg-amber-500/20 text-amber-300 hover:bg-amber-500/30'
                    : 'bg-white/10 text-white hover:bg-white/15'
                }`}
              >
                <Star className={`h-3.5 w-3.5 ${isFav ? 'fill-amber-400 text-amber-400' : ''}`} />
                {isFav ? 'Favorited' : 'Favorite'}
              </button>
              {onHideChannel && (
                <button
                  type="button"
                  onClick={() => onHideChannel(channel.id)}
                  title="Hide this channel from Home, Favorites, Search, and watch lists"
                  className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-white/10 px-3.5 py-2 text-xs font-medium text-[#d4d4dc] transition-colors hover:bg-red-500/20 hover:text-red-200"
                >
                  <EyeOff className="h-3.5 w-3.5" />
                  Hide channel
                </button>
              )}
            </div>
          </div>

          {/* Real EPG Now & Up Next (rendered ONLY when real guide data matches) */}
          {upcoming.length > 0 && (
            <section className="mt-4 rounded-xl bg-[#141418] p-4 ring-1 ring-white/5">
              <h2 className="text-xs font-semibold uppercase tracking-wider text-[#9b9ba8]">
                Program Schedule
              </h2>
              <div className="mt-3 divide-y divide-white/5">
                {upcoming.map((prog, idx) => {
                  const isNow = idx === 0 && epg && prog.startMs === epg.now.startMs;
                  return (
                    <div key={`${prog.startMs}-${prog.title}`} className="py-2.5 first:pt-0 last:pb-0">
                      <div className="flex flex-wrap items-baseline justify-between gap-2">
                        <p className="text-sm font-medium text-white">
                          {isNow && (
                            <span className={`mr-2 text-[11px] font-semibold uppercase tracking-wide ${incognito ? 'text-indigo-300' : 'text-[#ff525b]'}`}>
                              Now
                            </span>
                          )}
                          {prog.title}
                        </p>
                        <span className="whitespace-nowrap text-xs text-[#a6a6b2] tabular-nums">
                          {formatTimeRange(prog.startMs, prog.stopMs)}
                        </span>
                      </div>
                      {isNow && epg && (
                        <div className="mt-2 h-1 w-full overflow-hidden rounded-full bg-white/10">
                          <div className={`h-full ${accentClass}`} style={{ width: `${epg.progressPct}%` }} />
                        </div>
                      )}
                      {prog.desc && (
                        <p className="mt-1 line-clamp-2 text-xs leading-relaxed text-[#a6a6b2]">{prog.desc}</p>
                      )}
                    </div>
                  );
                })}
              </div>
            </section>
          )}
          {/* YouTube-style Press-Down Related Channels Shelf (Same name -> Same category -> More) */}
          {relatedItems.length > 0 && (
            <section ref={relatedShelfRef} className="mt-5">
              <div className="mb-3 flex items-center justify-between gap-2">
                <button
                  type="button"
                  onClick={() => setRelatedOpen((v) => !v)}
                  className="inline-flex items-center gap-1.5 text-sm font-semibold text-white hover:text-white/85"
                >
                  <ChevronDown className={`h-4 w-4 transition-transform ${relatedOpen ? '' : '-rotate-90'}`} />
                  Related Channels
                </button>
                <span className="text-xs text-[#9b9ba8] tabular-nums">
                  Press Down · Showing {Math.min(relatedLimit, relatedItems.length)} of {relatedItems.length}
                </span>
              </div>

              {relatedOpen && (
                <div className="space-y-3">
                  <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
                    {relatedItems.slice(0, relatedLimit).map(({ channel: item, reason }) => {
                      const itemEpg = getChannelEpgSnapshot(item, epgMap, nowTick);
                      return (
                        <button
                          key={item.id}
                          type="button"
                          onClick={() => switchChannelKeepStep(item, 0, false, 1)}
                          className="group flex flex-col gap-1.5 text-left"
                        >
                          <div
                            className="relative flex aspect-video w-full items-center justify-center overflow-hidden rounded-lg bg-[#141418] ring-1 ring-white/8 transition group-hover:ring-white/30"
                            style={{
                              backgroundImage: `radial-gradient(circle, ${getChannelColor(item.name)}44 0%, #111115 80%)`,
                            }}
                          >
                            {item.logoUrl ? (
                              <img
                                src={item.logoUrl}
                                alt=""
                                loading="lazy"
                                decoding="async"
                                referrerPolicy="no-referrer"
                                className="max-h-[60%] max-w-[70%] object-contain"
                              />
                            ) : (
                              <span className="font-display text-lg font-bold text-white/85">
                                {getChannelInitials(item.name)}
                              </span>
                            )}
                            <span className="absolute left-1.5 top-1.5 rounded bg-black/75 px-1.5 py-0.5 text-[9px] font-medium text-white/85">
                              {reason}
                            </span>
                            {itemEpg && (
                              <div className="absolute inset-x-0 bottom-0 bg-gradient-to-t from-black/90 to-transparent px-1.5 pb-1 pt-3">
                                <p className="truncate text-[9px] text-white">{itemEpg.now.title}</p>
                                <div className="mt-0.5 h-[2px] w-full bg-white/25">
                                  <div className={`h-full ${accentClass}`} style={{ width: `${itemEpg.progressPct}%` }} />
                                </div>
                              </div>
                            )}
                          </div>
                          <div className="min-w-0 px-0.5">
                            <p className="truncate text-xs font-semibold text-white">{item.name}</p>
                            <p className="truncate text-[11px] text-[#9b9ba8]">
                              {item.category}
                              {item.latencyMs !== null && item.status === 'working' && (
                                <span className="tabular-nums"> · {item.latencyMs}ms</span>
                              )}
                            </p>
                          </div>
                        </button>
                      );
                    })}
                  </div>

                  {relatedItems.length > relatedLimit && (
                    <div className="flex justify-center pt-1">
                      <button
                        type="button"
                        onClick={() => setRelatedLimit((n) => n + 12)}
                        className="rounded-lg bg-white/10 px-4 py-2 text-xs font-semibold text-white hover:bg-white/16"
                      >
                        Load more ({relatedItems.length - relatedLimit} remaining)
                      </button>
                    </div>
                  )}
                </div>
              )}
            </section>
          )}
        </div>

        {/* Right: YouTube-style Up Next queue */}
        <aside className="flex flex-col gap-2">
          <div className="mb-1 flex items-center justify-between">
            <h2 className="text-sm font-semibold text-white">Up next</h2>
            <span className="text-xs text-[#9b9ba8] tabular-nums">{queue.length} channels</span>
          </div>
          <div className="flex max-h-[calc(100vh-140px)] flex-col gap-2 overflow-y-auto pr-1">
            {queue.slice(0, 60).map((item) => {
              const active = item.id === channel.id;
              const itemEpg = getChannelEpgSnapshot(item, epgMap, nowTick);
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => switchChannelKeepStep(item, 0, false, inferDirection(item))}
                  className={`flex items-start gap-3 rounded-lg p-1.5 text-left transition-colors ${
                    active ? 'bg-white/12 ring-1 ring-white/15' : 'hover:bg-white/6'
                  }`}
                >
                  <div
                    className="relative flex aspect-video w-32 shrink-0 items-center justify-center overflow-hidden rounded-md bg-[#141418]"
                    style={{
                      backgroundImage: `radial-gradient(circle, ${getChannelColor(item.name)}44 0%, #111115 80%)`,
                    }}
                  >
                    {item.logoUrl ? (
                      <img
                        src={item.logoUrl}
                        alt=""
                        loading="lazy"
                        referrerPolicy="no-referrer"
                        className="max-h-[65%] max-w-[75%] object-contain"
                      />
                    ) : (
                      <span className="font-display text-xs font-bold text-white/85">
                        {getChannelInitials(item.name)}
                      </span>
                    )}
                    {itemEpg && (
                      <div className="absolute inset-x-0 bottom-0 h-[2px] bg-white/20">
                        <div className={`h-full ${accentClass}`} style={{ width: `${itemEpg.progressPct}%` }} />
                      </div>
                    )}
                  </div>
                  <div className="min-w-0 flex-1 py-0.5">
                    <p className="line-clamp-2 text-[13px] font-medium leading-snug text-white">
                      {item.name}
                    </p>
                    <p className="mt-0.5 truncate text-[11.5px] text-[#9b9ba8]">
                      {item.playlistName} · {item.category}
                    </p>
                    {itemEpg && (
                      <p className="mt-0.5 truncate text-[11.5px] text-[#c8c8d2] tabular-nums">
                        {itemEpg.now.title}
                      </p>
                    )}
                  </div>
                </button>
              );
            })}
          </div>
        </aside>
      </div>
    </div>
  );
}
