import React, { useEffect, useMemo, useRef, useState } from 'react';
import Hls from 'hls.js';
import {
  AlertTriangle,
  ArrowLeft,
  ChevronLeft,
  ChevronRight,
  Copy,
  Maximize,
  Pause,
  Play,
  RotateCcw,
  RotateCw,
  SkipForward,
  Subtitles,
  Volume2,
  VolumeX,
} from 'lucide-react';
import {
  ActivePlayback,
  LANGUAGE_LABELS,
  LanguageCode,
  LiveChannel,
  UserPreferences,
  WatchProgress,
} from '../types/cinema';
import { createSubtitleVtt, formatSeconds } from '../data/catalog';

interface VideoPlayerOverlayProps {
  playback: ActivePlayback;
  prefs: UserPreferences;
  initialProgress?: WatchProgress;
  allChannels: LiveChannel[];
  onSaveProgress: (entry: WatchProgress) => void;
  onUpdatePrefs: (patch: Partial<UserPreferences>) => void;
  onPlayNextEpisode?: () => void;
  onSwitchChannel?: (channel: LiveChannel) => void;
  onSwitchSource: (sourceIndex: number) => void;
  onClose: () => void;
}

export const VideoPlayerOverlay: React.FC<VideoPlayerOverlayProps> = ({
  playback,
  prefs,
  initialProgress,
  allChannels,
  onSaveProgress,
  onUpdatePrefs,
  onPlayNextEpisode,
  onSwitchChannel,
  onSwitchSource,
  onClose,
}) => {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const containerRef = useRef<HTMLDivElement | null>(null);
  const hlsRef = useRef<Hls | null>(null);
  const hideTimerRef = useRef<number | null>(null);

  const [playing, setPlaying] = useState(true);
  const [muted, setMuted] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(0);
  const [playbackRate, setPlaybackRate] = useState(1);
  const [showControls, setShowControls] = useState(true);
  const [showSubMenu, setShowSubMenu] = useState(false);
  const [subLang, setSubLang] = useState<LanguageCode | 'off'>(prefs.defaultSubtitleLang);
  const [audioLang, setAudioLang] = useState<LanguageCode>(playback.media.originalLanguage);
  const [hlsAudioTracks, setHlsAudioTracks] = useState<Array<{ id: number; name: string }>>([]);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [nextCountdown, setNextCountdown] = useState<number | null>(null);
  const [copiedUrl, setCopiedUrl] = useState(false);

  const isLive = Boolean(playback.liveChannel);
  const streamUrl = playback.liveChannel?.streamUrl ?? playback.source.streamUrl;

  // Build real synchronized WebVTT subtitle blob URL whenever language or offset changes
  const subtitleTrackUrl = useMemo(() => {
    if (subLang === 'off' || isLive) return null;
    const vtt = createSubtitleVtt(
      playback.episode ? `${playback.media.title} - ${playback.episode.title}` : playback.media.title,
      subLang,
      prefs.subtitleSyncMs
    );
    const blob = new Blob([vtt], { type: 'text/vtt' });
    return URL.createObjectURL(blob);
  }, [subLang, prefs.subtitleSyncMs, playback.media.title, playback.episode, isLive]);

  useEffect(() => {
    return () => {
      if (subtitleTrackUrl) URL.revokeObjectURL(subtitleTrackUrl);
    };
  }, [subtitleTrackUrl]);

  // Attach HLS.js or native MP4 playback
  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;

    setErrorMsg(null);
    setNextCountdown(null);
    if (hlsRef.current) {
      hlsRef.current.destroy();
      hlsRef.current = null;
    }

    const isHls = streamUrl.toLowerCase().includes('.m3u8');

    const tryPlay = () => {
      video.playbackRate = playbackRate;
      const resumeSec =
        !isLive && initialProgress && initialProgress.positionSeconds > 5
          ? initialProgress.positionSeconds
          : 0;
      if (resumeSec > 0 && video.duration && resumeSec < video.duration - 10) {
        video.currentTime = resumeSec;
      }
      video
        .play()
        .then(() => setPlaying(true))
        .catch(() => setPlaying(false));
    };

    if (isHls && Hls.isSupported()) {
      const hls = new Hls({
        enableWorker: true,
        lowLatencyMode: isLive,
        backBufferLength: 30,
      });
      hlsRef.current = hls;
      hls.loadSource(streamUrl);
      hls.attachMedia(video);
      hls.on(Hls.Events.MANIFEST_PARSED, () => {
        if (hls.audioTracks && hls.audioTracks.length > 0) {
          setHlsAudioTracks(
            hls.audioTracks.map((t, i) => ({ id: i, name: t.name || t.lang || `Track ${i + 1}` }))
          );
        }
        tryPlay();
      });
      hls.on(Hls.Events.ERROR, (_evt, data) => {
        if (data.fatal) {
          setErrorMsg(`Stream error (${data.type}). Try switching to a backup source.`);
        }
      });
    } else {
      video.src = streamUrl;
      video.load();
      video.onloadedmetadata = tryPlay;
      video.onerror = () => setErrorMsg('Unable to decode or load this media source.');
    }

    return () => {
      if (hlsRef.current) {
        hlsRef.current.destroy();
        hlsRef.current = null;
      }
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [streamUrl]);

  // Save resume position every 5 seconds for VOD
  useEffect(() => {
    if (isLive) return;
    const interval = window.setInterval(() => {
      const v = videoRef.current;
      if (!v || !Number.isFinite(v.duration) || v.duration <= 0) return;
      onSaveProgress({
        mediaId: playback.media.id,
        episodeId: playback.episode?.id,
        seasonNumber: playback.episode?.seasonNumber,
        episodeNumber: playback.episode?.episodeNumber,
        episodeTitle: playback.episode?.title,
        positionSeconds: v.currentTime,
        durationSeconds: v.duration,
        updatedAt: Date.now(),
      });
    }, 5000);
    return () => window.clearInterval(interval);
  }, [isLive, playback, onSaveProgress]);

  // Auto next episode countdown
  useEffect(() => {
    if (nextCountdown === null) return;
    if (nextCountdown <= 0) {
      setNextCountdown(null);
      onPlayNextEpisode?.();
      return;
    }
    const t = window.setTimeout(() => setNextCountdown((c) => (c !== null ? c - 1 : null)), 1000);
    return () => window.clearTimeout(t);
  }, [nextCountdown, onPlayNextEpisode]);

  const pokeControls = () => {
    setShowControls(true);
    if (hideTimerRef.current) window.clearTimeout(hideTimerRef.current);
    hideTimerRef.current = window.setTimeout(() => {
      if (playing && !showSubMenu) setShowControls(false);
    }, 3500);
  };

  // Remote keyboard handling inside player
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const v = videoRef.current;
      pokeControls();
      if (e.key === 'Escape' || e.key === 'Backspace' || e.key === 'BrowserBack') {
        e.preventDefault();
        handleClose();
      } else if (e.key === 'MediaPlayPause' || e.key === 'MediaPlay' || e.key === 'MediaPause') {
        e.preventDefault();
        togglePlay();
      } else if (e.key === ' ' || e.key === 'Enter' || e.key === 'NumpadEnter') {
        if ((e.target as HTMLElement)?.tagName === 'BUTTON') return;
        e.preventDefault();
        togglePlay();
      } else if ((e.key === 'ArrowLeft' || e.key === 'MediaRewind') && v && !isLive) {
        e.preventDefault();
        v.currentTime = Math.max(0, v.currentTime - 10);
      } else if ((e.key === 'ArrowRight' || e.key === 'MediaFastForward') && v && !isLive) {
        e.preventDefault();
        v.currentTime = Math.min(v.duration || 0, v.currentTime + 10);
      } else if (
        isLive &&
        onSwitchChannel &&
        (e.key === 'ArrowUp' || e.key === 'ArrowDown' || e.key === 'ChannelUp' || e.key === 'ChannelDown')
      ) {
        e.preventDefault();
        const idx = allChannels.findIndex((c) => c.id === playback.liveChannel?.id);
        if (idx >= 0) {
          const isUp = e.key === 'ArrowUp' || e.key === 'ChannelUp';
          const nextIdx = isUp
            ? (idx - 1 + allChannels.length) % allChannels.length
            : (idx + 1) % allChannels.length;
          onSwitchChannel(allChannels[nextIdx]);
        }
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  });

  const handleClose = () => {
    const v = videoRef.current;
    if (!isLive && v && Number.isFinite(v.duration) && v.duration > 0) {
      onSaveProgress({
        mediaId: playback.media.id,
        episodeId: playback.episode?.id,
        seasonNumber: playback.episode?.seasonNumber,
        episodeNumber: playback.episode?.episodeNumber,
        episodeTitle: playback.episode?.title,
        positionSeconds: v.currentTime,
        durationSeconds: v.duration,
        updatedAt: Date.now(),
      });
    }
    onClose();
  };

  const togglePlay = () => {
    const v = videoRef.current;
    if (!v) return;
    if (v.paused) {
      v.play().then(() => setPlaying(true)).catch(() => {});
    } else {
      v.pause();
      setPlaying(false);
    }
  };

  const seekBy = (delta: number) => {
    const v = videoRef.current;
    if (!v || isLive) return;
    v.currentTime = Math.max(0, Math.min(v.duration || 0, v.currentTime + delta));
  };

  const cycleSpeed = () => {
    const speeds = [1, 1.25, 1.5, 2];
    const next = speeds[(speeds.indexOf(playbackRate) + 1) % speeds.length];
    setPlaybackRate(next);
    if (videoRef.current) videoRef.current.playbackRate = next;
  };

  const toggleFullscreen = () => {
    if (!containerRef.current) return;
    if (document.fullscreenElement) document.exitFullscreen().catch(() => {});
    else containerRef.current.requestFullscreen().catch(() => {});
  };

  const copyForExternalPlayer = () => {
    navigator.clipboard?.writeText(streamUrl).catch(() => {});
    setCopiedUrl(true);
    window.setTimeout(() => setCopiedUrl(false), 2000);
  };

  const stepChannel = (delta: -1 | 1) => {
    if (!playback.liveChannel || !onSwitchChannel) return;
    const idx = allChannels.findIndex((c) => c.id === playback.liveChannel?.id);
    if (idx < 0) return;
    const nextIdx = (idx + delta + allChannels.length) % allChannels.length;
    onSwitchChannel(allChannels[nextIdx]);
  };

  return (
    <div
      ref={containerRef}
      onMouseMove={pokeControls}
      className="fixed inset-0 z-50 flex items-center justify-center bg-black text-[#f5f5f7]"
    >
      <video
        ref={videoRef}
        className="h-full w-full object-contain"
        playsInline
        crossOrigin="anonymous"
        muted={muted}
        onTimeUpdate={(e) => setCurrentTime((e.target as HTMLVideoElement).currentTime)}
        onDurationChange={(e) => setDuration((e.target as HTMLVideoElement).duration || 0)}
        onPlay={() => setPlaying(true)}
        onPause={() => setPlaying(false)}
        onEnded={() => {
          if (!isLive && prefs.autoNextEpisode && onPlayNextEpisode) {
            setNextCountdown(8);
          }
        }}
      >
        {subtitleTrackUrl && subLang !== 'off' && (
          <track
            key={subtitleTrackUrl}
            kind="subtitles"
            src={subtitleTrackUrl}
            srcLang={subLang}
            label={LANGUAGE_LABELS[subLang]}
            default
          />
        )}
      </video>

      {/* Error Recovery Overlay */}
      {errorMsg && (
        <div className="absolute inset-0 z-30 flex items-center justify-center bg-black/80 p-6">
          <div className="max-w-md rounded-xl border border-white/15 bg-[#141418] p-6 text-center">
            <AlertTriangle className="mx-auto h-8 w-8 text-[#e50914]" />
            <h3 className="mt-3 font-display text-lg font-semibold">Playback interrupted</h3>
            <p className="mt-1 text-sm text-[#b4b4be]">{errorMsg}</p>
            <div className="mt-5 flex flex-wrap justify-center gap-2.5">
              {playback.media.sources.length > 1 && (
                <button
                  type="button"
                  onClick={() => {
                    const currIdx = playback.media.sources.findIndex(
                      (s) => s.id === playback.source.id
                    );
                    const nextIdx = (currIdx + 1) % playback.media.sources.length;
                    onSwitchSource(nextIdx);
                  }}
                  className="rounded-lg bg-[#e50914] px-4 py-2 text-xs font-semibold text-white hover:bg-[#c80812]"
                >
                  Switch to Backup Source
                </button>
              )}
              <button
                type="button"
                onClick={() => {
                  setErrorMsg(null);
                  videoRef.current?.load();
                  videoRef.current?.play().catch(() => {});
                }}
                className="rounded-lg border border-white/20 px-4 py-2 text-xs font-medium text-[#f5f5f7] hover:bg-white/10"
              >
                Retry
              </button>
              <button
                type="button"
                onClick={copyForExternalPlayer}
                className="inline-flex items-center gap-1.5 rounded-lg border border-white/20 px-4 py-2 text-xs font-medium text-[#f5f5f7] hover:bg-white/10"
              >
                <Copy className="h-3.5 w-3.5" />
                <span>{copiedUrl ? 'URL Copied' : 'Copy Stream URL'}</span>
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Auto Next Episode Countdown */}
      {nextCountdown !== null && onPlayNextEpisode && (
        <div className="absolute bottom-28 right-8 z-30 rounded-xl border border-white/15 bg-[#141418]/95 p-5 shadow-2xl">
          <p className="text-xs text-[#b4b4be]">
            Up next in <span className="font-mono tabular-nums text-[#f5f5f7]">{nextCountdown}s</span>
          </p>
          <p className="mt-1 font-display text-base font-semibold">Play Next Episode</p>
          <div className="mt-3 flex gap-2">
            <button
              type="button"
              onClick={() => {
                setNextCountdown(null);
                onPlayNextEpisode();
              }}
              className="rounded-lg bg-[#e50914] px-4 py-1.5 text-xs font-semibold text-white hover:bg-[#c80812]"
            >
              Play Now
            </button>
            <button
              type="button"
              onClick={() => setNextCountdown(null)}
              className="rounded-lg border border-white/20 px-3 py-1.5 text-xs text-[#b4b4be] hover:text-white"
            >
              Cancel
            </button>
          </div>
        </div>
      )}

      {/* Top Controls */}
      <div
        className={`absolute inset-x-0 top-0 z-20 flex items-center justify-between bg-gradient-to-b from-black/85 to-transparent p-6 transition-opacity duration-200 ${
          showControls ? 'opacity-100' : 'pointer-events-none opacity-0'
        }`}
      >
        <div className="flex items-center gap-4">
          <button
            type="button"
            onClick={handleClose}
            aria-label="Back"
            className="flex h-10 w-10 items-center justify-center rounded-full bg-white/10 text-white transition-colors hover:bg-white/20 focus:outline-none focus:ring-2 focus:ring-white"
          >
            <ArrowLeft className="h-5 w-5" />
          </button>
          <div>
            <p className="font-display text-lg font-semibold leading-tight">
              {playback.liveChannel ? playback.liveChannel.name : playback.media.title}
            </p>
            <p className="font-mono text-xs tabular-nums text-[#b4b4be]">
              {playback.liveChannel
                ? `Live TV · ${playback.liveChannel.category} · Use Up/Down to surf`
                : playback.episode
                ? `S${playback.episode.seasonNumber} E${playback.episode.episodeNumber} · ${playback.episode.title} · ${playback.source.serverName}`
                : `${playback.source.serverName} · ${playback.source.quality}`}
            </p>
          </div>
        </div>

        <button
          type="button"
          onClick={copyForExternalPlayer}
          className="inline-flex items-center gap-1.5 rounded-lg border border-white/20 bg-black/50 px-3 py-1.5 text-xs font-medium text-[#f5f5f7] hover:bg-white/15"
        >
          <Copy className="h-3.5 w-3.5" />
          <span>{copiedUrl ? 'Copied for VLC/MX' : 'External Player URL'}</span>
        </button>
      </div>

      {/* Subtitle & Audio Menu */}
      {showSubMenu && (
        <div className="absolute bottom-24 right-6 z-30 w-72 rounded-xl border border-white/15 bg-[#141418]/95 p-4 shadow-2xl backdrop-blur-md">
          <p className="text-xs font-semibold text-[#f5f5f7]">Subtitles</p>
          <div className="mt-2 grid grid-cols-2 gap-1.5">
            {(['off', 'hi', 'bn', 'en', 'zh'] as const).map((code) => (
              <button
                key={code}
                type="button"
                onClick={() => {
                  setSubLang(code);
                  onUpdatePrefs({ defaultSubtitleLang: code });
                }}
                className={`rounded-md px-2.5 py-1.5 text-xs transition-colors ${
                  subLang === code
                    ? 'bg-[#e50914] font-semibold text-white'
                    : 'bg-white/10 text-[#b4b4be] hover:text-white'
                }`}
              >
                {code === 'off' ? 'Off' : LANGUAGE_LABELS[code].split(' ')[0]}
              </button>
            ))}
          </div>

          <div className="mt-4 flex items-center justify-between border-t border-white/10 pt-3">
            <span className="text-xs text-[#b4b4be]">Subtitle Sync</span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => onUpdatePrefs({ subtitleSyncMs: prefs.subtitleSyncMs - 500 })}
                className="rounded bg-white/10 px-2 py-1 font-mono text-xs hover:bg-white/20"
              >
                -0.5s
              </button>
              <span className="w-12 text-center font-mono text-xs tabular-nums text-[#f5f5f7]">
                {(prefs.subtitleSyncMs / 1000).toFixed(1)}s
              </span>
              <button
                type="button"
                onClick={() => onUpdatePrefs({ subtitleSyncMs: prefs.subtitleSyncMs + 500 })}
                className="rounded bg-white/10 px-2 py-1 font-mono text-xs hover:bg-white/20"
              >
                +0.5s
              </button>
            </div>
          </div>

          <div className="mt-4 border-t border-white/10 pt-3">
            <p className="text-xs font-semibold text-[#f5f5f7]">Audio Track</p>
            <div className="mt-2 flex flex-wrap gap-1.5">
              {hlsAudioTracks.length > 0
                ? hlsAudioTracks.map((t) => (
                    <button
                      key={t.id}
                      type="button"
                      onClick={() => {
                        if (hlsRef.current) hlsRef.current.audioTrack = t.id;
                      }}
                      className="rounded bg-white/10 px-2.5 py-1 text-xs text-[#f5f5f7] hover:bg-white/20"
                    >
                      {t.name}
                    </button>
                  ))
                : playback.media.availableAudio.map((lang) => (
                    <button
                      key={lang}
                      type="button"
                      onClick={() => setAudioLang(lang)}
                      className={`rounded px-2.5 py-1 text-xs ${
                        audioLang === lang
                          ? 'bg-[#f5f5f7] font-semibold text-[#0a0a0c]'
                          : 'bg-white/10 text-[#b4b4be]'
                      }`}
                    >
                      {LANGUAGE_LABELS[lang].split(' ')[0]}
                    </button>
                  ))}
            </div>
          </div>
        </div>
      )}

      {/* Bottom Controls */}
      <div
        className={`absolute inset-x-0 bottom-0 z-20 bg-gradient-to-t from-black/90 via-black/60 to-transparent px-6 pb-6 pt-12 transition-opacity duration-200 ${
          showControls ? 'opacity-100' : 'pointer-events-none opacity-0'
        }`}
      >
        {!isLive && (
          <div className="mb-3 flex items-center gap-3">
            <span className="w-12 font-mono text-xs tabular-nums text-[#b4b4be]">
              {formatSeconds(currentTime)}
            </span>
            <input
              type="range"
              min={0}
              max={duration || 1}
              step={1}
              value={currentTime}
              aria-label="Seek timeline"
              onChange={(e) => {
                const v = videoRef.current;
                const val = Number(e.target.value);
                if (v) v.currentTime = val;
                setCurrentTime(val);
              }}
              className="h-1.5 flex-1 cursor-pointer accent-[#e50914]"
            />
            <span className="w-12 text-right font-mono text-xs tabular-nums text-[#b4b4be]">
              {formatSeconds(duration)}
            </span>
          </div>
        )}

        <div className="flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-2.5">
            <button
              type="button"
              onClick={togglePlay}
              aria-label={playing ? 'Pause' : 'Play'}
              className="flex h-10 w-10 items-center justify-center rounded-full bg-white text-black hover:bg-[#e4e4e7]"
            >
              {playing ? <Pause className="h-4 w-4 fill-current" /> : <Play className="h-4 w-4 fill-current" />}
            </button>

            {isLive ? (
              <>
                <button
                  type="button"
                  onClick={() => stepChannel(-1)}
                  className="inline-flex items-center gap-1 rounded-lg bg-white/10 px-3 py-2 text-xs hover:bg-white/20"
                >
                  <ChevronLeft className="h-4 w-4" />
                  <span>Prev Ch</span>
                </button>
                <button
                  type="button"
                  onClick={() => stepChannel(1)}
                  className="inline-flex items-center gap-1 rounded-lg bg-white/10 px-3 py-2 text-xs hover:bg-white/20"
                >
                  <span>Next Ch</span>
                  <ChevronRight className="h-4 w-4" />
                </button>
              </>
            ) : (
              <>
                <button
                  type="button"
                  onClick={() => seekBy(-10)}
                  aria-label="Rewind 10 seconds"
                  className="flex h-9 w-9 items-center justify-center rounded-full bg-white/10 hover:bg-white/20"
                >
                  <RotateCcw className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  onClick={() => seekBy(10)}
                  aria-label="Forward 10 seconds"
                  className="flex h-9 w-9 items-center justify-center rounded-full bg-white/10 hover:bg-white/20"
                >
                  <RotateCw className="h-4 w-4" />
                </button>
                {onPlayNextEpisode && (
                  <button
                    type="button"
                    onClick={onPlayNextEpisode}
                    className="inline-flex items-center gap-1.5 rounded-lg bg-white/10 px-3 py-2 text-xs font-medium hover:bg-white/20"
                  >
                    <SkipForward className="h-3.5 w-3.5" />
                    <span>Next Ep</span>
                  </button>
                )}
              </>
            )}

            <button
              type="button"
              onClick={() => setMuted((m) => !m)}
              aria-label={muted ? 'Unmute' : 'Mute'}
              className="flex h-9 w-9 items-center justify-center rounded-full bg-white/10 hover:bg-white/20"
            >
              {muted ? <VolumeX className="h-4 w-4" /> : <Volume2 className="h-4 w-4" />}
            </button>
          </div>

          <div className="flex items-center gap-2">
            {!isLive && (
              <button
                type="button"
                onClick={cycleSpeed}
                className="rounded-lg bg-white/10 px-3 py-2 font-mono text-xs tabular-nums hover:bg-white/20"
              >
                {playbackRate}x
              </button>
            )}
            <button
              type="button"
              onClick={() => setShowSubMenu((s) => !s)}
              className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-2 text-xs font-medium ${
                showSubMenu ? 'bg-[#e50914] text-white' : 'bg-white/10 hover:bg-white/20'
              }`}
            >
              <Subtitles className="h-4 w-4" />
              <span>Audio &amp; Subs</span>
            </button>
            <button
              type="button"
              onClick={toggleFullscreen}
              aria-label="Toggle fullscreen"
              className="flex h-9 w-9 items-center justify-center rounded-full bg-white/10 hover:bg-white/20"
            >
              <Maximize className="h-4 w-4" />
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
