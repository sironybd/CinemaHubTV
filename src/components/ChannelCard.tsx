import { useRef, useState } from 'react';
import { EyeOff, Play, Star, Trash2, X } from 'lucide-react';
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
  removeTitle?: string;
  onRemove?: () => void;
  onHide?: () => void;
  onWatch: (channel: IptvChannel) => void;
  onToggleFavorite: (channelId: string) => void;
}

export function ChannelCard({
  channel,
  isFavorite,
  epgMap,
  nowTick,
  size = 'medium',
  incognito = false,
  subtitleExtra,
  removeTitle = 'Remove from list',
  onRemove,
  onHide,
  onWatch,
  onToggleFavorite,
}: ChannelCardProps) {
  const [logoFailed, setLogoFailed] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);
  const holdTimerRef = useRef<number | null>(null);
  const didHoldRef = useRef(false);
  const menuOpenedAtRef = useRef(0);

  const openMenu = () => {
    menuOpenedAtRef.current = Date.now();
    setMenuOpen(true);
  };

  const canActInMenu = () => Date.now() - menuOpenedAtRef.current > 380;

  const bgColor = getChannelColor(`${channel.name}:${channel.category}`);
  const initials = getChannelInitials(channel.name);
  const epg = getChannelEpgSnapshot(channel, epgMap, nowTick);
  const showLogo = Boolean(channel.logoUrl) && !logoFailed;
  const compact = size === 'small';

  const accentBarClass = incognito ? 'bg-indigo-400' : 'bg-[#e50914]';
  const liveTagClass = incognito ? 'bg-indigo-600/95 text-white' : 'bg-[#e50914] text-white';

  const clearHoldTimer = () => {
    if (holdTimerRef.current !== null) {
      window.clearTimeout(holdTimerRef.current);
      holdTimerRef.current = null;
    }
  };

  const handlePointerDown = () => {
    didHoldRef.current = false;
    clearHoldTimer();
    holdTimerRef.current = window.setTimeout(() => {
      didHoldRef.current = true;
      openMenu();
    }, 500);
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

  return (
    <article
      className={`group flex flex-col ${compact ? 'gap-2' : 'gap-2.5'}`}
      onContextMenu={(e) => {
        e.preventDefault();
        openMenu();
      }}
    >
      {/* Clean 16:9 YouTube-style thumbnail — long-press or right-click for Favorite / Remove / Hide menu */}
      <button
        type="button"
        onClick={handleClick}
        onPointerDown={handlePointerDown}
        onPointerUp={handlePointerEnd}
        onPointerCancel={handlePointerEnd}
        onPointerLeave={handlePointerEnd}
        className={`relative aspect-video w-full overflow-hidden bg-[#141418] text-left outline-none ring-1 ring-white/8 transition-all duration-200 ease-out hover:scale-[1.02] hover:ring-2 hover:ring-white/70 focus-visible:scale-[1.02] focus-visible:ring-2 focus-visible:ring-white ${
          compact ? 'rounded-lg' : 'rounded-xl'
        }`}
        style={{
          backgroundImage: `radial-gradient(circle at 50% 35%, ${bgColor}55 0%, #111115 72%)`,
        }}
      >
        <div className={`flex h-full w-full items-center justify-center ${compact ? 'p-4' : 'p-6'}`}>
          {showLogo ? (
            <img
              src={channel.logoUrl}
              alt={channel.name}
              loading="lazy"
              decoding="async"
              referrerPolicy="no-referrer"
              onError={() => setLogoFailed(true)}
              className="max-h-[62%] max-w-[70%] object-contain drop-shadow-[0_4px_18px_rgba(0,0,0,0.65)] transition-transform duration-200 ease-out group-hover:scale-[1.03]"
            />
          ) : (
            <span
              className={`font-display font-bold tracking-tight text-white/90 select-none ${
                compact ? 'text-xl' : 'text-3xl'
              }`}
            >
              {initials}
            </span>
          )}
        </div>

        {/* Subtle play affordance on hover */}
        <div className="pointer-events-none absolute inset-0 flex items-center justify-center bg-black/0 transition-colors duration-200 ease-out group-hover:bg-black/24">
          <div
            className={`flex scale-95 items-center justify-center rounded-full bg-black/75 text-white opacity-0 transition-all duration-200 ease-out group-hover:scale-100 group-hover:opacity-100 ${
              compact ? 'h-9 w-9' : 'h-11 w-11'
            }`}
          >
            <Play className={`ml-0.5 fill-current ${compact ? 'h-4 w-4' : 'h-5 w-5'}`} />
          </div>
        </div>

        {/* Passive star indicator only when favorited (no visible button clutter) */}
        {isFavorite && (
          <span
            className="absolute left-1.5 top-1.5 flex items-center rounded bg-black/70 px-1.5 py-0.5 text-[10px] font-bold text-amber-400"
            aria-label="Favorite"
          >
            ★
          </span>
        )}

        {/* LIVE badge */}
        <span
          className={`absolute right-1.5 rounded px-1.5 py-0.5 font-semibold tracking-wider uppercase ${
            epg ? 'bottom-2.5' : 'bottom-1.5'
          } ${compact ? 'text-[9px]' : 'text-[10px]'} ${
            channel.status === 'working'
              ? liveTagClass
              : channel.status === 'restricted'
              ? 'bg-amber-600/90 text-white'
              : 'bg-black/80 text-white/75'
          }`}
        >
          {channel.status === 'working'
            ? 'LIVE'
            : channel.status === 'restricted'
            ? 'LAN'
            : channel.status === 'offline'
            ? 'OFFLINE'
            : 'TV'}
        </span>

        {/* Live running show overlay directly on thumbnail when real XMLTV schedule exists */}
        {epg && (
          <div className="absolute inset-x-0 bottom-0 bg-gradient-to-t from-black/90 via-black/65 to-transparent px-2 pb-1.5 pt-4">
            <p className={`truncate font-medium text-white ${compact ? 'text-[10px]' : 'text-[11px]'}`}>
              {epg.now.title}
              <span className="ml-1 font-normal text-white/75 tabular-nums">
                · {formatTimeRange(epg.now.startMs, epg.now.stopMs)}
              </span>
            </p>
            <div className="mt-1 h-[3px] w-full overflow-hidden rounded-full bg-white/25">
              <div
                className={`h-full ${accentBarClass}`}
                style={{ width: `${epg.progressPct}%` }}
              />
            </div>
          </div>
        )}
      </button>

      {/* Clean bottom metadata row (no favorite/remove buttons) */}
      <div className={`flex items-start px-0.5 ${compact ? 'gap-2' : 'gap-3'}`}>
        {!compact && (
          <button
            type="button"
            onClick={() => onWatch(channel)}
            aria-label={`Watch ${channel.name}`}
            className="mt-0.5 flex h-9 w-9 shrink-0 items-center justify-center overflow-hidden rounded-full text-xs font-bold text-white ring-1 ring-white/10"
            style={{ backgroundColor: bgColor }}
          >
            {showLogo ? (
              <img
                src={channel.logoUrl}
                alt=""
                loading="lazy"
                decoding="async"
                referrerPolicy="no-referrer"
                className="h-full w-full bg-[#18181c] object-contain p-1"
              />
            ) : (
              initials
            )}
          </button>
        )}

        <div className="min-w-0 flex-1">
          <button
            type="button"
            onClick={() => onWatch(channel)}
            className={`block w-full truncate text-left font-semibold leading-snug text-[#f5f5f7] transition-colors hover:text-white ${
              compact ? 'text-[13px]' : 'text-[15px]'
            }`}
            title={`${channel.name} — Hold or right-click for options`}
          >
            {channel.name}
          </button>

          <p className={`mt-0.5 truncate leading-snug text-[#a6a6b2] ${compact ? 'text-[11px]' : 'text-[12.5px]'}`}>
            {channel.playlistName} · {channel.category}
            {channel.latencyMs !== null && channel.status === 'working' && (
              <span className="tabular-nums"> · {channel.latencyMs}ms</span>
            )}
            {subtitleExtra && <span className="tabular-nums"> · {subtitleExtra}</span>}
          </p>
        </div>
      </div>

      {/* Hold / Right-click Action Menu Modal */}
      {menuOpen && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-xs"
          onClick={() => {
            if (canActInMenu()) setMenuOpen(false);
          }}
        >
          <div
            className="w-full max-w-sm rounded-2xl bg-[#16161e] p-5 shadow-2xl ring-1 ring-white/20"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="mb-4 flex items-start justify-between gap-3">
              <div className="min-w-0">
                <h3 className="truncate text-base font-bold text-white">{channel.name}</h3>
                <p className="truncate text-xs text-[#9b9ba8]">
                  {channel.playlistName} · {channel.category}
                </p>
              </div>
              <button
                type="button"
                onClick={() => {
                  if (canActInMenu()) setMenuOpen(false);
                }}
                aria-label="Close menu"
                className="rounded-lg p-1 text-[#9b9ba8] hover:bg-white/10 hover:text-white"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="flex flex-col gap-2">
              <button
                type="button"
                onClick={() => {
                  if (!canActInMenu()) return;
                  setMenuOpen(false);
                  onWatch(channel);
                }}
                className={`flex items-center justify-center gap-2 rounded-xl px-4 py-2.5 text-sm font-semibold text-white transition-all hover:opacity-95 ${
                  incognito ? 'bg-indigo-500 shadow-[0_0_16px_rgba(99,102,241,0.45)]' : 'bg-[#e50914] shadow-[0_0_16px_rgba(229,9,20,0.45)]'
                }`}
              >
                <Play className="h-4 w-4 fill-current" />
                Play Now
              </button>

              <button
                type="button"
                onClick={() => {
                  if (!canActInMenu()) return;
                  onToggleFavorite(channel.id);
                  setMenuOpen(false);
                }}
                className="flex items-center justify-center gap-2 rounded-xl bg-white/10 px-4 py-2.5 text-sm font-semibold text-white transition-colors hover:bg-white/16"
              >
                <Star className={`h-4 w-4 ${isFavorite ? 'fill-amber-400 text-amber-400' : ''}`} />
                {isFavorite ? 'Remove from Favorites' : 'Move to Favorites'}
              </button>

              {onRemove && (
                <button
                  type="button"
                  onClick={() => {
                    if (!canActInMenu()) return;
                    onRemove();
                    setMenuOpen(false);
                  }}
                  className="flex items-center justify-center gap-2 rounded-xl bg-white/10 px-4 py-2.5 text-sm font-semibold text-white transition-colors hover:bg-red-500/25 hover:text-red-100"
                >
                  <Trash2 className="h-4 w-4" />
                  {removeTitle}
                </button>
              )}

              {onHide && (
                <button
                  type="button"
                  onClick={() => {
                    if (!canActInMenu()) return;
                    onHide();
                    setMenuOpen(false);
                  }}
                  className="flex items-center justify-center gap-2 rounded-xl bg-white/10 px-4 py-2.5 text-sm font-semibold text-[#d4d4dc] transition-colors hover:bg-red-500/25 hover:text-red-100"
                >
                  <EyeOff className="h-4 w-4" />
                  Not favorite (Hide channel)
                </button>
              )}

              <button
                type="button"
                onClick={() => {
                  if (canActInMenu()) setMenuOpen(false);
                }}
                className="rounded-xl px-4 py-2 text-xs font-medium text-[#9b9ba8] hover:bg-white/6 hover:text-white"
              >
                Cancel
              </button>
            </div>
          </div>
        </div>
      )}
    </article>
  );
}
