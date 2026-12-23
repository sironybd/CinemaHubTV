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
  Star,
  Tv,
  Volume2,
  VolumeX,
} from 'lucide-react';
import {
  formatTimeRange,
  getChannelColor,
  getChannelEpgSnapshot,
  getChannelInitials,
  getChannelUpcomingEpg,
  rankRelatedChannels,
} from '../data/defaultPlaylists';
import type { EpgMap, IptvChannel } from '../types/iptv';

interface WatchViewProps {
  channel: IptvChannel;
  queue: IptvChannel[];
  recentIds?: string[];
  favorites: Set<string>;
  epgMap: EpgMap;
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
  recentIds = [],
  favorites,
  epgMap,
  nowTick,
  incognito = false,
  onBack,
  onSelectChannel,
  onToggleFavorite,
  onHideChannel,
}: WatchViewProps) {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const playerBoxRef = useRef<HTMLDivElement | null>(null);
  const hlsRef = useRef<Hls | null>(null);
  const activeCardRef = useRef<HTMLButtonElement | null>(null);

  const [playing, setPlaying] = useState(false);
  const [muted, setMuted] = useState(false);
  const [volume, setVolume] = useState(0.9);
  const [buffering, setBuffering] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [copied, setCopied] = useState(false);
  const [reloadNonce, setReloadNonce] = useState(0);
  // 0=fullscreen (clean), 1=menu only, 2=recent strip, 3=category strip, 4=all channels strip
  const [downStep, setDownStep] = useState<0 | 1 | 2 | 3 | 4>(0);
  const [stripCategory, setStripCategory] = useState<string>(channel.category || 'General');
  const [zapToastVisible, setZapToastVisible] = useState(false);
  const [relatedOpen, setRelatedOpen] = useState(true);
  const [relatedLimit, setRelatedLimit] = useState(16);
  const relatedShelfRef = useRef<HTMLDivElement | null>(null);
  const hideTimerRef = useRef<number | null>(null);
  const toastTimerRef = useRef<number | null>(null);

  const epg = getChannelEpgSnapshot(channel, epgMap, nowTick);
  const upcoming = useMemo(
    () => getChannelUpcomingEpg(channel, epgMap, nowTick),
    [channel, epgMap, nowTick]
  );

  const relatedItems = useMemo(
    () => rankRelatedChannels(channel, queue),
    [channel, queue]
  );

  // Group channels contiguously by category so zapping flows smoothly through each category
  const { groupedByCategory, categoryNames, orderedByCategory, channelById } = useMemo(() => {
    const map = new Map<string, IptvChannel[]>();
    for (const c of queue) {
      const cat = c.category?.trim() || 'General';
      const arr = map.get(cat);
      if (arr) arr.push(c);
      else map.set(cat, [c]);
    }
    const names = Array.from(map.keys());
    const ordered = names.flatMap((name) => map.get(name) ?? []);
    const byId = new Map<string, IptvChannel>(ordered.map((c) => [c.id, c]));
    return {
      groupedByCategory: map,
      categoryNames: names,
      orderedByCategory: ordered,
      channelById: byId,
    };
  }, [queue]);

  // Session tape for Step 2: [older / left] -> [RUNNING] -> [next recent / upcoming]
  const [sessionTape, setSessionTape] = useState<string[]>(() => {
    const set = new Set<string>();
    set.add(channel.id);
    for (const id of recentIds) set.add(id);
    for (const c of queue) set.add(c.id);
    return Array.from(set);
  });
  const prevChannelIdRef = useRef<string>(channel.id);
  const keepStepOnSwitchRef = useRef<{ step: 0 | 1 | 2 | 3 | 4; fromTape: boolean } | null>(null);

  const recentStripChannels = useMemo(
    () => sessionTape.map((id) => channelById.get(id)).filter((c): c is IptvChannel => Boolean(c)),
    [sessionTape, channelById]
  );
  const activeRecentIdx = useMemo(() => {
    const idx = recentStripChannels.findIndex((c) => c.id === channel.id);
    return idx >= 0 ? idx : 0;
  }, [recentStripChannels, channel.id]);

  const categoryChannels = useMemo(
    () => groupedByCategory.get(stripCategory) ?? [channel],
    [groupedByCategory, stripCategory, channel]
  );
  const activeCategoryIdx = useMemo(() => {
    const idx = categoryChannels.findIndex((c) => c.id === channel.id);
    return idx >= 0 ? idx : 0;
  }, [categoryChannels, channel.id]);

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
        if (existing >= 0) {
          next.splice(existing, 1);
          const adjusted = existing < insertAt ? insertAt - 1 : insertAt;
          next.splice(Math.max(0, Math.min(adjusted, next.length)), 0, channel.id);
        } else {
          next.splice(Math.max(0, Math.min(insertAt, next.length)), 0, channel.id);
        }
        return next;
      });
    } else if (prevId === channel.id) {
      setSessionTape((prev) => {
        const merged = new Set<string>(prev.length ? prev : [channel.id]);
        for (const id of recentIds) merged.add(id);
        for (const c of queue) merged.add(c.id);
        return Array.from(merged);
      });
    }

    if (switchInfo) {
      setDownStep(switchInfo.step);
      if (switchInfo.step !== 3) {
        setStripCategory(channel.category?.trim() || 'General');
      }
      if (switchInfo.step === 0) showZapToast();
    } else {
      setStripCategory(channel.category?.trim() || 'General');
      setDownStep(0);
    }
  }, [channel.id, channel.category]);

  useEffect(() => {
    if (downStep >= 2) {
      activeCardRef.current?.scrollIntoView({
        behavior: 'smooth',
        inline: 'center',
        block: 'nearest',
      });
    }
  }, [downStep, activeRecentIdx, activeCategoryIdx, activeAllIdx, stripCategory]);

  const bumpControlsTimer = (forceShow = true, customMs?: number) => {
    if (forceShow) setDownStep((prev) => (prev === 0 ? 1 : prev));
    if (hideTimerRef.current !== null) window.clearTimeout(hideTimerRef.current);
    const ms = customMs ?? 5500;
    hideTimerRef.current = window.setTimeout(() => {
      setDownStep(0);
    }, ms);
  };

  useEffect(() => {
    return () => {
      if (hideTimerRef.current !== null) window.clearTimeout(hideTimerRef.current);
      if (toastTimerRef.current !== null) window.clearTimeout(toastTimerRef.current);
    };
  }, []);

  const prevChannel =
    orderedByCategory.length > 0
      ? orderedByCategory[(activeAllIdx - 1 + orderedByCategory.length) % orderedByCategory.length]
      : undefined;
  const nextChannel =
    orderedByCategory.length > 0
      ? orderedByCategory[(activeAllIdx + 1) % orderedByCategory.length]
      : undefined;

  const switchChannelKeepStep = (target: IptvChannel, step: 0 | 1 | 2 | 3 | 4, fromTape = false) => {
    if (target.id === channel.id) return;
    keepStepOnSwitchRef.current = { step, fromTape };
    if (step > 0) bumpControlsTimer(false, 8500);
    onSelectChannel(target);
  };

  const zapAll = (delta: number, step: 0 | 1 | 2 | 3 | 4) => {
    if (orderedByCategory.length === 0) return;
    const nextIdx = (activeAllIdx + delta + orderedByCategory.length) % orderedByCategory.length;
    const target = orderedByCategory[nextIdx];
    if (target) switchChannelKeepStep(target, step, false);
  };

  const stepRecent = (delta: number) => {
    const targetIdx = activeRecentIdx + delta;
    if (targetIdx < 0 || targetIdx >= recentStripChannels.length) return;
    const target = recentStripChannels[targetIdx];
    if (target) switchChannelKeepStep(target, 2, true);
  };

  const stepCategory = (delta: number) => {
    if (categoryChannels.length === 0) return;
    if (delta < 0) {
      // Stop cleanly at the FIRST channel of the current category
      if (activeCategoryIdx <= 0) return;
      const target = categoryChannels[activeCategoryIdx - 1];
      if (target) switchChannelKeepStep(target, 3, false);
    } else {
      const targetIdx = activeCategoryIdx + 1;
      if (targetIdx < categoryChannels.length) {
        const target = categoryChannels[targetIdx];
        if (target) switchChannelKeepStep(target, 3, false);
      } else if (categoryNames.length > 1) {
        // Past the last channel of the category -> continue to NEXT category
        const catPos = Math.max(0, categoryNames.indexOf(stripCategory));
        const nextCat = categoryNames[(catPos + 1) % categoryNames.length];
        const nextTarget = groupedByCategory.get(nextCat)?.[0];
        if (nextTarget) {
          setStripCategory(nextCat);
          switchChannelKeepStep(nextTarget, 3, false);
        }
      }
    }
  };

  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;

    setErrorMsg(null);
    setBuffering(true);
    setPlaying(false);

    if (hlsRef.current) {
      hlsRef.current.destroy();
      hlsRef.current = null;
    }

    const src = channel.streamUrl;
    const isMixedContent =
      typeof window !== 'undefined' &&
      window.location.protocol === 'https:' &&
      src.toLowerCase().startsWith('http://');

    const looksLikeHls = /\.m3u8(\?|$)/i.test(src) || src.includes('/hls/') || src.includes('index.m3u8');

    const startNative = () => {
      video.src = src;
      video.play().catch(() => {
        setBuffering(false);
      });
    };

    if (Hls.isSupported() && (looksLikeHls || !/\.(mp4|mkv|webm|ts)(\?|$)/i.test(src))) {
      const hls = new Hls({
        enableWorker: true,
        lowLatencyMode: false,
        backBufferLength: 30,
        maxBufferLength: 30,
      });
      hlsRef.current = hls;
      hls.loadSource(src);
      hls.attachMedia(video);

      hls.on(Hls.Events.MANIFEST_PARSED, () => {
        setBuffering(false);
        video.play().catch(() => {});
      });

      hls.on(Hls.Events.ERROR, (_event, data) => {
        if (!data.fatal) return;
        if (data.type === Hls.ErrorTypes.NETWORK_ERROR) {
          hls.destroy();
          hlsRef.current = null;
          setBuffering(false);
          setErrorMsg(
            isMixedContent
              ? 'This stream uses plain HTTP while the preview is HTTPS. Open it directly in the Android TV app or VLC.'
              : 'Your browser blocked this stream (CORS, geo-restriction, or BDIX network). It plays directly on the Android TV APK.'
          );
        } else if (data.type === Hls.ErrorTypes.MEDIA_ERROR) {
          hls.recoverMediaError();
        } else {
          hls.destroy();
          hlsRef.current = null;
          setBuffering(false);
          setErrorMsg('Stream format could not be decoded in this browser. Try opening it in the Android TV app.');
        }
      });
    } else if (video.canPlayType('application/vnd.apple.mpegurl') || !looksLikeHls) {
      startNative();
    } else {
      setBuffering(false);
      setErrorMsg('This browser cannot play this stream type directly. Open it on Android TV or an external player.');
    }

    return () => {
      if (hlsRef.current) {
        hlsRef.current.destroy();
        hlsRef.current = null;
      }
    };
  }, [channel.streamUrl, reloadNonce]);

  useEffect(() => {
    const onFs = () => setIsFullscreen(Boolean(document.fullscreenElement));
    document.addEventListener('fullscreenchange', onFs);
    return () => document.removeEventListener('fullscreenchange', onFs);
  }, []);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.target instanceof HTMLInputElement || e.target instanceof HTMLTextAreaElement) return;
      if (e.key === 'Escape' && !document.fullscreenElement) {
        if (downStep > 0) setDownStep(0);
        else onBack();
      } else if (e.key === ' ' && videoRef.current) {
        e.preventDefault();
        if (videoRef.current.paused) void videoRef.current.play();
        else videoRef.current.pause();
        bumpControlsTimer(true);
      } else if (e.key.toLowerCase() === 'm' && videoRef.current) {
        videoRef.current.muted = !videoRef.current.muted;
        setMuted(videoRef.current.muted);
        bumpControlsTimer(true);
      } else if (e.key.toLowerCase() === 'f') {
        toggleFullscreen();
      } else if (e.key === 'ArrowUp') {
        // Never change channel on Up — step up or hide overlay cleanly
        e.preventDefault();
        setDownStep((prev) => {
          if (prev <= 1) return 0;
          bumpControlsTimer(false, 8500);
          return (prev - 1) as 0 | 1 | 2 | 3 | 4;
        });
      } else if (e.key === 'ArrowDown') {
        e.preventDefault();
        setZapToastVisible(false);
        setDownStep((prev) => {
          const next = Math.min(4, prev + 1) as 0 | 1 | 2 | 3 | 4;
          if (next === 3) setStripCategory(channel.category?.trim() || 'General');
          bumpControlsTimer(false, next === 1 ? 6000 : 8500);
          return next;
        });
      } else if (e.key === 'ArrowLeft') {
        e.preventDefault();
        if (downStep === 0) zapAll(-1, 0);
        else if (downStep === 2) stepRecent(-1);
        else if (downStep === 3) stepCategory(-1);
        else if (downStep === 4) zapAll(-1, 4);
      } else if (e.key === 'ArrowRight') {
        e.preventDefault();
        if (downStep === 0) zapAll(1, 0);
        else if (downStep === 2) stepRecent(1);
        else if (downStep === 3) stepCategory(1);
        else if (downStep === 4) zapAll(1, 4);
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [
    activeAllIdx,
    activeCategoryIdx,
    activeRecentIdx,
    categoryChannels,
    categoryNames,
    channel.category,
    channel.id,
    downStep,
    groupedByCategory,
    onBack,
    orderedByCategory,
    recentStripChannels,
    stripCategory,
  ]);

  const togglePlay = () => {
    const video = videoRef.current;
    if (!video) return;
    if (video.paused) void video.play().catch(() => {});
    else video.pause();
  };

  const toggleMute = () => {
    const video = videoRef.current;
    if (!video) return;
    video.muted = !video.muted;
    setMuted(video.muted);
  };

  const handleVolumeChange = (next: number) => {
    const video = videoRef.current;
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
          className="inline-flex items-center gap-2 whitespace-nowrap rounded-lg px-3 py-1.5 text-sm font-medium text-[#d4d4dc] transition-colors hover:bg-white/10 hover:text-white"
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
            onMouseMove={() => bumpControlsTimer(true, downStep >= 2 ? 8500 : 5000)}
            onMouseLeave={() => {
              if (downStep === 1) setDownStep(0);
            }}
            className="group relative aspect-video w-full overflow-hidden rounded-xl bg-black ring-1 ring-white/10"
          >
            <video
              ref={videoRef}
              playsInline
              muted={muted}
              className="h-full w-full object-contain"
              onPlaying={() => {
                setPlaying(true);
                setBuffering(false);
                setErrorMsg(null);
              }}
              onPause={() => setPlaying(false)}
              onWaiting={() => setBuffering(true)}
              onError={() => {
                if (!errorMsg) {
                  setBuffering(false);
                  setErrorMsg(
                    'Unable to play this stream in the browser. Copy the URL or open directly on the Android TV APK.'
                  );
                }
              }}
              onClick={togglePlay}
            />

            {buffering && !errorMsg && (
              <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center gap-3 bg-black/55">
                <div className="h-9 w-9 animate-spin rounded-full border-2 border-white/25 border-t-white" />
                <span className="text-xs font-medium text-white/80">Connecting to {channel.name}...</span>
              </div>
            )}

            {errorMsg && (
              <div className="absolute inset-0 flex flex-col items-center justify-center gap-4 bg-[#0d0d11]/95 px-6 text-center">
                <Tv className="h-10 w-10 text-white/55" />
                <div className="max-w-md space-y-1.5">
                  <p className="text-sm font-semibold text-white">Browser playback restricted</p>
                  <p className="text-xs leading-relaxed text-[#a6a6b2]">{errorMsg}</p>
                </div>
                <div className="flex flex-wrap items-center justify-center gap-2">
                  <button
                    type="button"
                    onClick={() => setReloadNonce((n) => n + 1)}
                    className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg px-3.5 py-2 text-xs font-semibold text-white ${accentClass} hover:opacity-90`}
                  >
                    <RotateCw className="h-3.5 w-3.5" />
                    Retry stream
                  </button>
                  <button
                    type="button"
                    onClick={copyStreamUrl}
                    className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-white/10 px-3.5 py-2 text-xs font-medium text-white hover:bg-white/15"
                  >
                    {copied ? <Check className="h-3.5 w-3.5 text-emerald-400" /> : <Copy className="h-3.5 w-3.5" />}
                    {copied ? 'Copied URL' : 'Copy stream URL'}
                  </button>
                  <a
                    href={channel.streamUrl}
                    target="_blank"
                    rel="noreferrer"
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
                    {channel.category} · {activeAllIdx + 1}/{orderedByCategory.length}
                  </p>
                </div>
              </div>
            )}

            {/* 4-Step Bottom Overlay: 1=Menu | 2=Recent | 3=Category | 4=All Channels */}
            <div
              className={`absolute inset-x-0 bottom-0 z-10 flex max-h-[50%] flex-col justify-end bg-gradient-to-t from-black/95 via-black/82 to-transparent px-4 pb-3 pt-10 transition-all duration-200 ${
                downStep > 0
                  ? 'translate-y-0 opacity-100'
                  : 'pointer-events-none translate-y-2 opacity-0'
              }`}
            >
              {/* Step 1: Compact Menu Bar */}
              {downStep === 1 && (
                <>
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
                        className="rounded-lg p-1.5 text-white hover:bg-white/15"
                      >
                        {playing ? <Pause className="h-5 w-5" /> : <Play className="h-5 w-5 fill-current" />}
                      </button>
                      {prevChannel && prevChannel.id !== channel.id && (
                        <button
                          type="button"
                          onClick={() => switchChannelKeepStep(prevChannel, 1, false)}
                          aria-label="Previous channel"
                          className="rounded-lg p-1.5 text-white/85 hover:bg-white/15 hover:text-white"
                        >
                          <SkipBack className="h-4 w-4" />
                        </button>
                      )}
                      {nextChannel && nextChannel.id !== channel.id && (
                        <button
                          type="button"
                          onClick={() => switchChannelKeepStep(nextChannel, 1, false)}
                          aria-label="Next channel"
                          className="rounded-lg p-1.5 text-white/85 hover:bg-white/15 hover:text-white"
                        >
                          <SkipForward className="h-4 w-4" />
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={toggleMute}
                        aria-label={muted ? 'Unmute' : 'Mute'}
                        className="rounded-lg p-1.5 text-white/85 hover:bg-white/15 hover:text-white"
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
                        onClick={() => setReloadNonce((n) => n + 1)}
                        aria-label="Reload stream"
                        className="rounded-lg p-1.5 text-white/85 hover:bg-white/15 hover:text-white"
                      >
                        <RotateCw className="h-4 w-4" />
                      </button>
                      <button
                        type="button"
                        onClick={toggleFullscreen}
                        aria-label={isFullscreen ? 'Exit fullscreen' : 'Fullscreen'}
                        className="rounded-lg p-1.5 text-white/85 hover:bg-white/15 hover:text-white"
                      >
                        {isFullscreen ? <Minimize className="h-4 w-4" /> : <Maximize className="h-4 w-4" />}
                      </button>
                    </div>
                  </div>
                </>
              )}

              {/* Step 2: Recent Strip (Running anchored; next recent on RIGHT; switched channels move LEFT) */}
              {downStep === 2 && (
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between text-[11px]">
                    <span className="font-bold text-white">Recent Channels</span>
                    <span className="text-[#b4b4be] tabular-nums">
                      {activeRecentIdx + 1}/{recentStripChannels.length} · ← prev · → next · ↑ menu · ↓ category
                    </span>
                  </div>
                  <div className="flex gap-2.5 overflow-x-auto pb-1">
                    {recentStripChannels.map((item, idx) => {
                      const isRunning = item.id === channel.id;
                      const badge = isRunning ? 'PLAYING' : idx < activeRecentIdx ? 'LEFT' : 'NEXT';
                      return (
                        <button
                          key={`rec-${item.id}`}
                          ref={isRunning ? activeCardRef : undefined}
                          type="button"
                          onClick={() => switchChannelKeepStep(item, 2, true)}
                          className={`flex w-36 shrink-0 flex-col gap-1 text-left transition-transform ${
                            isRunning ? 'scale-[1.04]' : 'opacity-80 hover:opacity-100'
                          }`}
                        >
                          <div
                            className={`relative flex h-16 w-full items-center justify-center overflow-hidden rounded-lg bg-[#141418] ${
                              isRunning ? 'ring-2 ring-white' : 'ring-1 ring-white/15'
                            }`}
                            style={{
                              backgroundImage: `radial-gradient(circle, ${getChannelColor(item.name)}44 0%, #111115 80%)`,
                            }}
                          >
                            {item.logoUrl ? (
                              <img src={item.logoUrl} alt="" className="max-h-[64%] max-w-[70%] object-contain" />
                            ) : (
                              <span className="font-display text-xs font-bold text-white/90">
                                {getChannelInitials(item.name)}
                              </span>
                            )}
                            <span
                              className={`absolute left-1 top-1 rounded px-1.5 py-0.5 text-[8px] font-bold text-white ${
                                isRunning ? accentClass : 'bg-black/75'
                              }`}
                            >
                              {badge}
                            </span>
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

              {/* Step 3: Category Strip (Stops at FIRST on Left; continues to NEXT category past Last on Right) */}
              {downStep === 3 && (
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between text-[11px]">
                    <span className="truncate font-bold text-white">Category · {stripCategory}</span>
                    <span className="shrink-0 pl-2 text-[#b4b4be] tabular-nums">
                      {activeCategoryIdx + 1}/{categoryChannels.length} ·{' '}
                      {activeCategoryIdx === 0 ? 'At first' : '← prev'} · → next / next category
                    </span>
                  </div>
                  <div className="flex gap-2.5 overflow-x-auto pb-1">
                    {categoryChannels.map((item, idx) => {
                      const isRunning = item.id === channel.id;
                      const badge = isRunning
                        ? 'PLAYING'
                        : idx === 0
                        ? 'FIRST'
                        : idx === categoryChannels.length - 1
                        ? 'LAST'
                        : null;
                      return (
                        <button
                          key={`cat-${item.id}`}
                          ref={isRunning ? activeCardRef : undefined}
                          type="button"
                          onClick={() => switchChannelKeepStep(item, 3, false)}
                          className={`flex w-36 shrink-0 flex-col gap-1 text-left transition-transform ${
                            isRunning ? 'scale-[1.04]' : 'opacity-80 hover:opacity-100'
                          }`}
                        >
                          <div
                            className={`relative flex h-16 w-full items-center justify-center overflow-hidden rounded-lg bg-[#141418] ${
                              isRunning ? 'ring-2 ring-white' : 'ring-1 ring-white/15'
                            }`}
                            style={{
                              backgroundImage: `radial-gradient(circle, ${getChannelColor(item.name)}44 0%, #111115 80%)`,
                            }}
                          >
                            {item.logoUrl ? (
                              <img src={item.logoUrl} alt="" className="max-h-[64%] max-w-[70%] object-contain" />
                            ) : (
                              <span className="font-display text-xs font-bold text-white/90">
                                {getChannelInitials(item.name)}
                              </span>
                            )}
                            {badge && (
                              <span
                                className={`absolute left-1 top-1 rounded px-1.5 py-0.5 text-[8px] font-bold text-white ${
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

              {/* Step 4: All Channels Strip */}
              {downStep === 4 && (
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between text-[11px]">
                    <span className="truncate font-bold text-white">All Channels · {channel.category}</span>
                    <span className="shrink-0 pl-2 text-[#b4b4be] tabular-nums">
                      {activeAllIdx + 1}/{orderedByCategory.length} · ← / → switch · ↑ category
                    </span>
                  </div>
                  <div className="flex gap-2.5 overflow-x-auto pb-1">
                    {orderedByCategory.map((item) => {
                      const isRunning = item.id === channel.id;
                      return (
                        <button
                          key={`all-${item.id}`}
                          ref={isRunning ? activeCardRef : undefined}
                          type="button"
                          onClick={() => switchChannelKeepStep(item, 4, false)}
                          className={`flex w-36 shrink-0 flex-col gap-1 text-left transition-transform ${
                            isRunning ? 'scale-[1.04]' : 'opacity-80 hover:opacity-100'
                          }`}
                        >
                          <div
                            className={`relative flex h-16 w-full items-center justify-center overflow-hidden rounded-lg bg-[#141418] ${
                              isRunning ? 'ring-2 ring-white' : 'ring-1 ring-white/15'
                            }`}
                            style={{
                              backgroundImage: `radial-gradient(circle, ${getChannelColor(item.name)}44 0%, #111115 80%)`,
                            }}
                          >
                            {item.logoUrl ? (
                              <img src={item.logoUrl} alt="" className="max-h-[64%] max-w-[70%] object-contain" />
                            ) : (
                              <span className="font-display text-xs font-bold text-white/90">
                                {getChannelInitials(item.name)}
                              </span>
                            )}
                            <span
                              className={`absolute left-1 top-1 max-w-[90%] truncate rounded px-1.5 py-0.5 text-[8px] font-bold text-white ${
                                isRunning ? accentClass : 'bg-black/75'
                              }`}
                            >
                              {isRunning ? 'PLAYING' : item.category}
                            </span>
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

              {/* Subtle 4-step indicator */}
              <div className="mt-2 flex items-center justify-center gap-3">
                {(['Menu', 'Recent', 'Category', 'All'] as const).map((label, i) => {
                  const stepNum = (i + 1) as 1 | 2 | 3 | 4;
                  const active = downStep === stepNum;
                  return (
                    <button
                      key={label}
                      type="button"
                      onClick={() => {
                        if (stepNum === 3) setStripCategory(channel.category?.trim() || 'General');
                        setDownStep(stepNum);
                        bumpControlsTimer(false, stepNum === 1 ? 6000 : 8500);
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
                  Not favorite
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
                          onClick={() => onSelectChannel(item)}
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
                  onClick={() => onSelectChannel(item)}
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
