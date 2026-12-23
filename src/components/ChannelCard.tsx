import { useState } from 'react';
import { Play, Star, X } from 'lucide-react';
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
  onWatch,
  onToggleFavorite,
}: ChannelCardProps) {
  const [logoFailed, setLogoFailed] = useState(false);
  const bgColor = getChannelColor(`${channel.name}:${channel.category}`);
  const initials = getChannelInitials(channel.name);
  const epg = getChannelEpgSnapshot(channel, epgMap, nowTick);
  const showLogo = Boolean(channel.logoUrl) && !logoFailed;
  const compact = size === 'small';

  const accentBarClass = incognito ? 'bg-indigo-400' : 'bg-[#e50914]';
  const liveTagClass = incognito ? 'bg-indigo-600/95 text-white' : 'bg-[#e50914] text-white';

  return (
    <article className={`group flex flex-col ${compact ? 'gap-2' : 'gap-2.5'}`}>
      {/* 16:9 YouTube-style video thumbnail */}
      <button
        type="button"
        onClick={() => onWatch(channel)}
        className={`relative aspect-video w-full overflow-hidden bg-[#141418] text-left outline-none ring-1 ring-white/5 transition duration-200 hover:ring-white/25 focus-visible:ring-2 focus-visible:ring-white ${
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
              referrerPolicy="no-referrer"
              onError={() => setLogoFailed(true)}
              className="max-h-[62%] max-w-[70%] object-contain drop-shadow-[0_4px_18px_rgba(0,0,0,0.65)] transition-transform duration-200 group-hover:scale-105"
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
        <div className="pointer-events-none absolute inset-0 flex items-center justify-center bg-black/0 transition-colors duration-200 group-hover:bg-black/30">
          <div
            className={`flex scale-90 items-center justify-center rounded-full bg-black/75 text-white opacity-0 transition-all duration-200 group-hover:scale-100 group-hover:opacity-100 ${
              compact ? 'h-9 w-9' : 'h-11 w-11'
            }`}
          >
            <Play className={`ml-0.5 fill-current ${compact ? 'h-4 w-4' : 'h-5 w-5'}`} />
          </div>
        </div>

        {/* Bottom-right duration-slot LIVE label */}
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

      {/* Bottom YouTube-style row: channel avatar + title + unboxed metadata + star button */}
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
            title={channel.name}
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

        <div className="mt-0.5 flex shrink-0 items-center gap-0.5">
          {onRemove && (
            <button
              type="button"
              onClick={onRemove}
              aria-label={removeTitle}
              title={removeTitle}
              className={`flex items-center justify-center rounded-full text-[#8e8e9a] transition-colors hover:bg-red-500/20 hover:text-red-200 ${
                compact ? 'h-7 w-7' : 'h-8 w-8'
              }`}
            >
              <X className={compact ? 'h-3.5 w-3.5' : 'h-4 w-4'} />
            </button>
          )}
          <button
            type="button"
            onClick={() => onToggleFavorite(channel.id)}
            aria-label={isFavorite ? 'Remove from favorites' : 'Add to favorites'}
            title={isFavorite ? 'Starred (remove)' : 'Star to show on front page'}
            className={`flex items-center justify-center rounded-full transition-colors ${
              compact ? 'h-7 w-7' : 'h-8 w-8'
            } ${
              isFavorite
                ? 'text-amber-400 hover:bg-white/10'
                : 'text-[#8e8e9a] hover:bg-white/10 hover:text-white'
            }`}
          >
            <Star className={`${compact ? 'h-3.5 w-3.5' : 'h-4 w-4'} ${isFavorite ? 'fill-amber-400' : ''}`} />
          </button>
        </div>
      </div>
    </article>
  );
}
