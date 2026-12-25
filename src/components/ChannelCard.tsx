import { useRef, useState, type KeyboardEvent } from 'react';
import { MoreVertical } from 'lucide-react';
import {
  formatTimeRange,
  getChannelColor,
  getChannelEpgSnapshot,
  getChannelInitials,
} from '../data/defaultPlaylists';
import type { EpgMap, IptvChannel, ThumbnailSize } from '../types/iptv';

interface ChannelCardProps {
  channel: IptvChannel;
  isFavorite: boolean;
  epgMap: EpgMap;
  nowTick: number;
  size?: ThumbnailSize;
  incognito?: boolean;
  subtitleExtra?: string;
  focusKey?: string;
  onWatch: (channel: IptvChannel) => void;
  onOpenMenu?: (channel: IptvChannel) => void;
  onToggleFavorite: (channelId: string) => void;
}

/**
 * Clean YouTube-TV style channel card matching APK YouTubeChannelCard:
 * - Single focus stop per card with crisp 2.5px white frame & 1.03x scale on focus/hover
 * - Passive ★ badge only when favorited, LIVE/LAN/OFF badge top-right, live EPG bar bottom
 * - Enter / Click watches; Hold OK / Enter / ContextMenu / Right-click opens ChannelActionDialog
 */
export function ChannelCard({
  channel,
  isFavorite,
  epgMap,
  nowTick,
  size = 'medium',
  incognito = false,
  subtitleExtra,
  focusKey,
  onWatch,
  onOpenMenu,
  onToggleFavorite,
}: ChannelCardProps) {
  const [logoFailed, setLogoFailed] = useState(false);
  const holdTimerRef = useRef<number | null>(null);
  const didHoldRef = useRef(false);
  const keyHoldFiredRef = useRef(false);

  const bgColor = getChannelColor(`${channel.name}:${channel.category}`);
  const initials = getChannelInitials(channel.name);
  const epg = getChannelEpgSnapshot(channel, epgMap, nowTick);
  const showLogo = Boolean(channel.logoUrl) && !logoFailed;
  const compact = size === 'small';
  const large = size === 'large';

  const accentBarClass = incognito ? 'bg-[#818cf8]' : 'bg-[#e50914]';
  const liveTagClass = incognito ? 'bg-[#818cf8] text-[#0f0f0f]' : 'bg-[#e50914] text-white';

  const triggerMenu = () => {
    if (onOpenMenu) onOpenMenu(channel);
    else onToggleFavorite(channel.id);
  };

  const clearHoldTimer = () => {
    if (holdTimerRef.current !== null) {
      window.clearTimeout(holdTimerRef.current);
      holdTimerRef.current = null;
    }
  };

  const handlePointerDown = (e: React.PointerEvent) => {
    if (e.button !== 0) return;
    didHoldRef.current = false;
    clearHoldTimer();
    holdTimerRef.current = window.setTimeout(() => {
      didHoldRef.current = true;
      triggerMenu();
    }, 480);
  };

  const handlePointerEnd = () => {
    clearHoldTimer();
  };

  const handleClick = () => {
    if (didHoldRef.current) {
      didHoldRef.current = false;
      return;
    }
    onWatch(channel);
  };

  const handleKeyDown = (e: KeyboardEvent<HTMLDivElement>) => {
    if (e.key === 'ContextMenu' || (e.shiftKey && e.key === 'F10')) {
      e.preventDefault();
      e.stopPropagation();
      triggerMenu();
      return;
    }
    if (e.key === 'Enter' || e.key === ' ') {
      if (e.repeat) {
        e.preventDefault();
        if (!keyHoldFiredRef.current) {
          keyHoldFiredRef.current = true;
          triggerMenu();
        }
        return;
      }
      if (e.key === ' ') e.preventDefault();
    }
  };

  const handleKeyUp = (e: KeyboardEvent<HTMLDivElement>) => {
    if (e.key === 'Enter' || e.key === ' ') {
      if (keyHoldFiredRef.current) {
        e.preventDefault();
        keyHoldFiredRef.current = false;
        return;
      }
      if (e.key === ' ') {
        e.preventDefault();
        onWatch(channel);
      }
    }
  };

  const tagText =
    channel.status === 'working'
      ? 'LIVE'
      : channel.status === 'restricted'
      ? 'LAN'
      : channel.status === 'offline'
      ? 'OFF'
      : 'TV';

  const tagClass =
    channel.status === 'working'
      ? liveTagClass
      : channel.status === 'restricted'
      ? 'bg-amber-600 text-white'
      : 'bg-black/80 text-white/80';

  return (
    <article
      role="button"
      tabIndex={0}
      data-focus-key={focusKey}
      aria-label={`${channel.name} — ${channel.playlistName} ${channel.category}`}
      onClick={handleClick}
      onPointerDown={handlePointerDown}
      onPointerUp={handlePointerEnd}
      onPointerCancel={handlePointerEnd}
      onPointerLeave={handlePointerEnd}
      onKeyDown={handleKeyDown}
      onKeyUp={handleKeyUp}
      onContextMenu={(e) => {
        e.preventDefault();
        triggerMenu();
      }}
      className="group relative flex w-full cursor-pointer flex-col text-left outline-none transition-transform duration-180 ease-out hover:z-10 hover:scale-[1.03] focus-visible:z-10 focus-visible:scale-[1.03]"
    >
      {/* 16:9 Thumbnail with APK white 2.5px focus/hover frame (zero layout shift) */}
      <div
        className={`relative aspect-video w-full overflow-hidden bg-[#141418] border border-white/8 transition-colors duration-180 group-hover:border-[2.5px] group-hover:border-white/95 group-focus-visible:border-[2.5px] group-focus-visible:border-white/95 ${
          compact ? 'rounded-[10px]' : large ? 'rounded-[14px]' : 'rounded-[12px]'
        }`}
        style={{
          backgroundImage: `radial-gradient(circle at 50% 40%, ${bgColor}66 0%, #141418 76%)`,
        }}
      >
        <div className="flex h-full w-full items-center justify-center p-3">
          {showLogo ? (
            <img
              src={channel.logoUrl}
              alt={channel.name}
              loading="lazy"
              decoding="async"
              referrerPolicy="no-referrer"
              onError={() => setLogoFailed(true)}
              className="max-h-[62%] max-w-[68%] object-contain drop-shadow-[0_4px_16px_rgba(0,0,0,0.65)]"
            />
          ) : (
            <span
              className={`font-display font-bold tracking-tight text-white/92 select-none ${
                compact ? 'text-[18px]' : large ? 'text-[28px]' : 'text-[24px]'
              }`}
            >
              {initials}
            </span>
          )}
        </div>

        {/* Passive ★ badge top-left ONLY when favorited */}
        {isFavorite && (
          <span
            className="pointer-events-none absolute left-1.5 top-1.5 rounded bg-black/72 px-1.5 py-0.5 text-[10px] font-bold text-amber-400"
            aria-label="Favorite"
          >
            ★
          </span>
        )}

        {/* Top-right LIVE / LAN / OFF badge */}
        <span
          className={`pointer-events-none absolute right-1.5 top-1.5 rounded px-1.5 py-0.5 font-bold uppercase tracking-wide ${
            compact ? 'text-[8px]' : large ? 'text-[10px]' : 'text-[9px]'
          } ${tagClass}`}
        >
          {tagText}
        </span>

        {/* Live XMLTV show title & progress bar */}
        {epg && (
          <div className="pointer-events-none absolute inset-x-0 bottom-0 bg-gradient-to-t from-black/90 via-black/65 to-transparent px-2 pb-1.5 pt-3">
            <p className={`truncate font-medium text-white ${compact ? 'text-[9px]' : large ? 'text-[11px]' : 'text-[10px]'}`}>
              {epg.now.title} · {formatTimeRange(epg.now.startMs, epg.now.stopMs)}
            </p>
            <div className="mt-[3px] h-[3px] w-full overflow-hidden rounded-full bg-white/25">
              <div className={`h-full ${accentBarClass}`} style={{ width: `${epg.progressPct}%` }} />
            </div>
          </div>
        )}
      </div>

      {/* Bottom YouTube-TV metadata row */}
      <div className={`flex items-start px-0.5 ${compact ? 'mt-1.5 gap-1.5' : large ? 'mt-2.5 gap-2.5' : 'mt-2 gap-2'}`}>
        {!compact && (
          <div
            className={`flex shrink-0 items-center justify-center overflow-hidden rounded-full font-bold text-white ${
              large ? 'h-8 w-8 text-[11px]' : 'h-7 w-7 text-[10px]'
            }`}
            style={{ backgroundColor: bgColor }}
          >
            {showLogo ? (
              <img
                src={channel.logoUrl}
                alt=""
                loading="lazy"
                decoding="async"
                referrerPolicy="no-referrer"
                className="h-full w-full bg-[#18181c] object-contain p-0.5"
              />
            ) : (
              initials
            )}
          </div>
        )}

        <div className="min-w-0 flex-1">
          <p
            className={`truncate leading-tight text-[#f5f5f7] group-hover:font-bold group-hover:text-white group-focus-visible:font-bold group-focus-visible:text-white ${
              compact ? 'text-xs font-semibold' : large ? 'text-[15.5px] font-semibold' : 'text-[14px] font-semibold'
            }`}
          >
            {channel.name}
          </p>
          <p className={`mt-0.5 truncate text-[#b4b4be] ${compact ? 'text-[10px]' : large ? 'text-[12px]' : 'text-[11px]'}`}>
            {channel.playlistName} · {channel.category}
            {channel.latencyMs !== null && channel.status === 'working' && (
              <span className="tabular-nums"> · {channel.latencyMs}ms</span>
            )}
            {subtitleExtra && <span className="tabular-nums"> · {subtitleExtra}</span>}
          </p>
        </div>

        {/* Non-tabbable hover affordance for mouse/trackpad users */}
        {onOpenMenu && (
          <button
            type="button"
            tabIndex={-1}
            title="Channel options (or Hold OK / Right-click)"
            aria-label={`Options for ${channel.name}`}
            onClick={(e) => {
              e.stopPropagation();
              triggerMenu();
            }}
            className="mt-0.5 shrink-0 rounded p-1 text-[#b4b4be] opacity-0 transition-opacity hover:bg-white/12 hover:text-white group-hover:opacity-100"
          >
            <MoreVertical className="h-3.5 w-3.5" />
          </button>
        )}
      </div>
    </article>
  );
}
