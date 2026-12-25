import { useCallback, useEffect, useRef, useState } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { ChannelCard } from './ChannelCard';
import { TvActionButton } from './TvControls';
import type { EpgMap, IptvChannel, ThumbnailSize } from '../types/iptv';

export const HOME_ROW_INITIAL = 20;
export const HOME_ROW_STEP = 10;

interface ChannelShelfProps {
  shelfKey: string;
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
  onOpenMenu: (channel: IptvChannel) => void;
  onWatch: (channel: IptvChannel) => void;
  onToggleFavorite: (channelId: string) => void;
}

export function ChannelShelf({
  shelfKey,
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
  onOpenMenu,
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
  const large = size === 'large';
  const cardWidthClass = compact
    ? 'w-[196px] sm:w-[202px] shrink-0'
    : large
    ? 'w-[296px] sm:w-[324px] shrink-0'
    : 'w-[236px] sm:w-[248px] shrink-0';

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
    <section className="group/shelf space-y-1">
      <div className="flex flex-wrap items-center justify-between gap-2 pl-6 pr-7">
        <div className="flex flex-wrap items-baseline gap-2">
          <h2 className="font-display text-base font-bold text-[#f5f5f7]">{title}</h2>
          <span className="text-[11px] font-medium text-[#b4b4be] tabular-nums">
            {hasMore ? `${effectiveLimit} of ${channels.length}` : channels.length}
          </span>
          {subtitle && <span className="text-[11px] text-[#b4b4be]">· {subtitle}</span>}
        </div>
        {headerActionLabel && onHeaderAction && (
          <TvActionButton label={headerActionLabel} compact onClick={onHeaderAction} />
        )}
      </div>

      <div className="relative overflow-hidden">
        {canScrollLeft && (
          <button
            type="button"
            tabIndex={-1}
            onClick={() => scrollByAmount(-1)}
            aria-label={`Scroll ${title} left`}
            className="absolute left-2 top-[34%] z-20 hidden h-9 w-9 -translate-y-1/2 items-center justify-center rounded-full bg-black/80 text-white shadow-lg ring-1 ring-white/25 transition-opacity hover:bg-black md:flex md:opacity-0 md:group-hover/shelf:opacity-100"
          >
            <ChevronLeft className="h-5 w-5" />
          </button>
        )}

        <div
          ref={scrollRef}
          onScroll={handleScroll}
          className={`tv-row-scroll flex overflow-x-auto pl-6 pr-8 pt-1.5 pb-2.5 ${
            compact ? 'gap-3' : large ? 'gap-5' : 'gap-4'
          }`}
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
                focusKey={`${shelfKey}_${ch.id}`}
                onWatch={onWatch}
                onOpenMenu={onOpenMenu}
                onToggleFavorite={onToggleFavorite}
              />
            </div>
          ))}

          {hasMore && (
            <div className={cardWidthClass}>
              <button
                type="button"
                onClick={loadMore}
                className={`group flex aspect-video w-full flex-col items-center justify-center gap-1 border border-white/14 bg-[#141418] px-3.5 text-center outline-none transition-all duration-150 hover:z-10 hover:scale-[1.03] hover:border-2 hover:border-white hover:bg-[#232330] focus-visible:z-10 focus-visible:scale-[1.03] focus-visible:border-2 focus-visible:border-white focus-visible:bg-[#232330] ${
                  compact ? 'rounded-[10px]' : large ? 'rounded-[14px]' : 'rounded-[12px]'
                }`}
              >
                <span className="text-[15px] font-bold text-[#e50914] group-hover:text-white group-focus-visible:text-white">
                  +{nextBatch} More
                </span>
                <span className="text-[11px] text-[#b4b4be] tabular-nums">
                  {remaining} left in row
                </span>
              </button>
            </div>
          )}
        </div>

        {canScrollRight && (
          <button
            type="button"
            tabIndex={-1}
            onClick={() => scrollByAmount(1)}
            aria-label={`Scroll ${title} right`}
            className="absolute right-2 top-[34%] z-20 hidden h-9 w-9 -translate-y-1/2 items-center justify-center rounded-full bg-black/80 text-white shadow-lg ring-1 ring-white/25 transition-opacity hover:bg-black md:flex md:opacity-0 md:group-hover/shelf:opacity-100"
          >
            <ChevronRight className="h-5 w-5" />
          </button>
        )}
      </div>
    </section>
  );
}
