import { useCallback, useEffect, useRef, useState } from 'react';
import { ChevronLeft, ChevronRight, Plus } from 'lucide-react';
import { ChannelCard } from './ChannelCard';
import type { EpgMap, IptvChannel, ThumbnailSize } from '../types/iptv';

export const HOME_ROW_INITIAL = 20;
export const HOME_ROW_STEP = 10;

interface ChannelShelfProps {
  title: string;
  subtitle?: string;
  channels: IptvChannel[];
  favorites: Set<string>;
  epgMap: EpgMap;
  nowTick: number;
  size: ThumbnailSize;
  initialLimit?: number;
  stepSize?: number;
  headerActionLabel?: string;
  onHeaderAction?: () => void;
  getSubtitleExtra?: (channel: IptvChannel) => string | undefined;
  removeTitle?: string;
  onRemove?: (channelId: string) => void;
  onHide?: (channelId: string) => void;
  onWatch: (channel: IptvChannel) => void;
  onToggleFavorite: (channelId: string) => void;
}

export function ChannelShelf({
  title,
  subtitle,
  channels,
  favorites,
  epgMap,
  nowTick,
  size,
  initialLimit = HOME_ROW_INITIAL,
  stepSize = HOME_ROW_STEP,
  headerActionLabel,
  onHeaderAction,
  getSubtitleExtra,
  removeTitle,
  onRemove,
  onHide,
  onWatch,
  onToggleFavorite,
}: ChannelShelfProps) {
  const scrollRef = useRef<HTMLDivElement | null>(null);
  const [limit, setLimit] = useState(() => Math.min(initialLimit, channels.length));
  const [canScrollLeft, setCanScrollLeft] = useState(false);
  const [canScrollRight, setCanScrollRight] = useState(false);

  const effectiveLimit = Math.min(limit, channels.length);
  const hasMore = effectiveLimit < channels.length;
  const remaining = Math.max(0, channels.length - effectiveLimit);
  const nextBatch = Math.min(stepSize, remaining);
  const visibleChannels = channels.slice(0, effectiveLimit);
  const compact = size === 'small';
  const cardWidthClass = compact ? 'w-[196px] sm:w-[214px] shrink-0' : 'w-[248px] sm:w-[272px] shrink-0';

  // Ensure initial batch grows back up when channels load after mount
  useEffect(() => {
    setLimit((prev) => {
      if (prev < initialLimit) return Math.min(initialLimit, channels.length);
      return prev;
    });
  }, [channels.length, initialLimit]);

  const loadMore = useCallback(() => {
    setLimit((prev) => (prev >= channels.length ? prev : Math.min(channels.length, prev + stepSize)));
  }, [channels.length, stepSize]);

  const updateScrollButtons = useCallback(() => {
    const el = scrollRef.current;
    if (!el) return;
    setCanScrollLeft(el.scrollLeft > 8);
    setCanScrollRight(el.scrollLeft + el.clientWidth < el.scrollWidth - 8 || hasMore);
  }, [hasMore]);

  useEffect(() => {
    updateScrollButtons();
  }, [effectiveLimit, channels.length, updateScrollButtons]);

  const handleScroll = useCallback(() => {
    const el = scrollRef.current;
    if (!el) return;
    if (hasMore && el.scrollLeft + el.clientWidth >= el.scrollWidth - 280) {
      loadMore();
    }
    updateScrollButtons();
  }, [hasMore, loadMore, updateScrollButtons]);

  const scrollByAmount = (direction: -1 | 1) => {
    const el = scrollRef.current;
    if (!el) return;
    if (direction === 1 && hasMore && el.scrollLeft + el.clientWidth >= el.scrollWidth - 320) {
      loadMore();
    }
    const distance = Math.max(360, Math.round(el.clientWidth * 0.78));
    el.scrollBy({ left: direction * distance, behavior: 'smooth' });
  };

  if (channels.length === 0) return null;

  return (
    <section className="group/shelf space-y-2.5">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <div className="flex flex-wrap items-baseline gap-2">
          <h2 className="font-display text-lg font-bold text-white">{title}</h2>
          <span className="text-xs font-medium text-[#9b9ba8] tabular-nums">
            {hasMore ? `${effectiveLimit} of ${channels.length}` : channels.length}
          </span>
          {subtitle && <span className="text-xs text-[#8e8e9a]">· {subtitle}</span>}
        </div>
        {headerActionLabel && onHeaderAction && (
          <button
            type="button"
            onClick={onHeaderAction}
            className="text-xs font-medium text-[#a6a6b2] hover:text-white"
          >
            {headerActionLabel}
          </button>
        )}
      </div>

      <div className="relative">
        {canScrollLeft && (
          <button
            type="button"
            onClick={() => scrollByAmount(-1)}
            aria-label={`Scroll ${title} left`}
            className="absolute -left-2 top-[34%] z-10 hidden h-9 w-9 -translate-y-1/2 items-center justify-center rounded-full bg-black/80 text-white shadow-lg ring-1 ring-white/20 transition-opacity hover:bg-black md:flex md:opacity-0 md:group-hover/shelf:opacity-100"
          >
            <ChevronLeft className="h-5 w-5" />
          </button>
        )}

        <div
          ref={scrollRef}
          onScroll={handleScroll}
          className={`tv-row-scroll flex overflow-x-auto pb-2 pt-0.5 ${compact ? 'gap-3' : 'gap-4'}`}
        >
          {visibleChannels.map((ch) => (
            <div key={ch.id} className={cardWidthClass}>
              <ChannelCard
                channel={ch}
                isFavorite={favorites.has(ch.id)}
                epgMap={epgMap}
                nowTick={nowTick}
                size={size}
                subtitleExtra={getSubtitleExtra ? getSubtitleExtra(ch) : undefined}
                removeTitle={removeTitle}
                onRemove={onRemove ? () => onRemove(ch.id) : undefined}
                onHide={onHide ? () => onHide(ch.id) : undefined}
                onWatch={onWatch}
                onToggleFavorite={onToggleFavorite}
              />
            </div>
          ))}

          {hasMore && (
            <div className={cardWidthClass}>
              <button
                type="button"
                onClick={loadMore}
                className={`flex aspect-video w-full flex-col items-center justify-center gap-1.5 bg-[#141418] px-4 text-center ring-1 ring-white/12 transition-all duration-150 hover:scale-[1.02] hover:bg-[#1d1d26] hover:ring-2 hover:ring-white/75 focus-visible:scale-[1.02] focus-visible:ring-2 focus-visible:ring-white ${
                  compact ? 'rounded-lg' : 'rounded-xl'
                }`}
              >
                <span className="flex h-8 w-8 items-center justify-center rounded-full bg-white/10 text-white">
                  <Plus className="h-4 w-4" />
                </span>
                <span className="text-xs font-semibold text-white">Load +{nextBatch} more</span>
                <span className="text-[11px] text-[#9b9ba8] tabular-nums">{remaining} remaining</span>
              </button>
            </div>
          )}
        </div>

        {canScrollRight && (
          <button
            type="button"
            onClick={() => scrollByAmount(1)}
            aria-label={`Scroll ${title} right`}
            className="absolute -right-2 top-[34%] z-10 hidden h-9 w-9 -translate-y-1/2 items-center justify-center rounded-full bg-black/80 text-white shadow-lg ring-1 ring-white/20 transition-opacity hover:bg-black md:flex md:opacity-0 md:group-hover/shelf:opacity-100"
          >
            <ChevronRight className="h-5 w-5" />
          </button>
        )}
      </div>
    </section>
  );
}
