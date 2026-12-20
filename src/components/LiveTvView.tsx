import React, { useMemo, useState } from 'react';
import { Heart, Play, Tv } from 'lucide-react';
import { LANGUAGE_LABELS, LiveChannel } from '../types/cinema';

interface LiveTvViewProps {
  channels: LiveChannel[];
  favoriteIds: string[];
  onPlayChannel: (channel: LiveChannel) => void;
  onToggleFavorite: (channelId: string) => void;
  onOpenM3uSettings: () => void;
}

export const LiveTvView: React.FC<LiveTvViewProps> = ({
  channels,
  favoriteIds,
  onPlayChannel,
  onToggleFavorite,
  onOpenM3uSettings,
}) => {
  const [viewScope, setViewScope] = useState<'bangladesh' | 'more'>('bangladesh');
  const [selectedCategory, setSelectedCategory] = useState<string>('All');

  const bdChannels = useMemo(
    () => channels.filter((c) => c.isBangladeshFeatured !== false),
    [channels]
  );

  const otherChannels = useMemo(
    () => channels.filter((c) => c.isBangladeshFeatured === false),
    [channels]
  );

  const scopedChannels = viewScope === 'bangladesh' ? bdChannels : otherChannels;

  const categories = useMemo(() => {
    const unique = Array.from(new Set(scopedChannels.map((c) => c.category)));
    return ['All', 'Favorites', ...unique];
  }, [scopedChannels]);

  const filtered = useMemo(() => {
    if (selectedCategory === 'All') return scopedChannels;
    if (selectedCategory === 'Favorites') {
      return scopedChannels.filter((c) => favoriteIds.includes(c.id));
    }
    return scopedChannels.filter((c) => c.category === selectedCategory);
  }, [scopedChannels, selectedCategory, favoriteIds]);

  const switchScope = (scope: 'bangladesh' | 'more') => {
    setViewScope(scope);
    setSelectedCategory('All');
  };

  return (
    <section className="mx-auto max-w-[1440px] px-6 pb-20 pt-8 sm:px-10">
      <div className="flex flex-wrap items-end justify-between gap-4 border-b border-white/10 pb-5">
        <div>
          <h1 className="font-display text-3xl font-bold tracking-tight text-[#f5f5f7]">
            {viewScope === 'bangladesh' ? 'Live TV — Top 50 Bangladesh' : 'More Live Channels'}
          </h1>
          <p className="mt-1 text-sm text-[#b4b4be]">
            {viewScope === 'bangladesh'
              ? 'The 50 most popular Bangladeshi channels appear first. Press Up/Down while watching to surf.'
              : 'Additional international channels kept outside the Live TV front page.'}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="flex items-center gap-1 rounded-lg bg-[#18181f] p-1">
            <button
              type="button"
              onClick={() => switchScope('bangladesh')}
              className={`whitespace-nowrap rounded-md px-3.5 py-1.5 text-xs font-medium transition-colors ${
                viewScope === 'bangladesh'
                  ? 'bg-[#f5f5f7] text-[#0a0a0c]'
                  : 'text-[#b4b4be] hover:text-white'
              }`}
            >
              Bangladesh ({bdChannels.length})
            </button>
            <button
              type="button"
              onClick={() => switchScope('more')}
              className={`whitespace-nowrap rounded-md px-3.5 py-1.5 text-xs font-medium transition-colors ${
                viewScope === 'more'
                  ? 'bg-[#f5f5f7] text-[#0a0a0c]'
                  : 'text-[#b4b4be] hover:text-white'
              }`}
            >
              More Channels ({otherChannels.length})
            </button>
          </div>
          <button
            type="button"
            onClick={onOpenM3uSettings}
            className="whitespace-nowrap rounded-lg border border-white/20 bg-white/5 px-3.5 py-2 text-xs font-medium text-[#f5f5f7] transition-colors hover:bg-white/15"
          >
            Import M3U
          </button>
        </div>
      </div>

      <div className="mt-5 flex flex-wrap gap-1.5">
        {categories.map((cat) => (
          <button
            key={cat}
            type="button"
            onClick={() => setSelectedCategory(cat)}
            className={`whitespace-nowrap rounded-lg px-3 py-1.5 text-xs font-medium transition-colors ${
              selectedCategory === cat
                ? 'bg-[#e50914] text-white'
                : 'bg-[#1a1a20] text-[#b4b4be] hover:text-[#f5f5f7]'
            }`}
          >
            {cat}
          </button>
        ))}
      </div>

      {filtered.length === 0 ? (
        <div className="mt-10 rounded-xl border border-white/10 bg-[#141418] p-10 text-center">
          <Tv className="mx-auto h-8 w-8 text-[#b4b4be]" />
          <p className="mt-3 font-display text-lg font-semibold text-[#f5f5f7]">
            No channels in this category
          </p>
          <p className="mt-1 text-sm text-[#b4b4be]">
            Switch back to All or import an authorized M3U/M3U8 playlist in Settings.
          </p>
        </div>
      ) : (
        <div className="mt-6 grid grid-cols-1 gap-3.5 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
          {filtered.map((ch, idx) => {
            const isFav = favoriteIds.includes(ch.id);
            return (
              <div
                key={ch.id}
                role="button"
                tabIndex={0}
                data-tv-focusable="true"
                onClick={() => onPlayChannel(ch)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' || e.key === ' ') {
                    e.preventDefault();
                    onPlayChannel(ch);
                  }
                }}
                className="group flex cursor-pointer items-center justify-between gap-3 rounded-xl border border-white/8 bg-[#141418] p-3.5 outline-none transition-transform duration-150 hover:scale-[1.02] hover:border-white/25 focus:scale-[1.03] focus:ring-2 focus:ring-[#f5f5f7]"
              >
                <div className="flex min-w-0 items-center gap-3">
                  <div
                    className="flex h-12 w-12 shrink-0 items-center justify-center rounded-lg font-display text-sm font-bold text-white"
                    style={{ backgroundColor: ch.accent }}
                  >
                    {ch.logoUrl ? (
                      <img
                        src={ch.logoUrl}
                        alt={ch.name}
                        referrerPolicy="no-referrer"
                        className="h-full w-full rounded-lg object-cover"
                      />
                    ) : (
                      ch.logoText
                    )}
                  </div>
                  <div className="min-w-0">
                    <p className="truncate font-display text-sm font-semibold text-[#f5f5f7]">
                      {viewScope === 'bangladesh' && (
                        <span className="mr-1.5 font-mono text-[11px] tabular-nums text-[#71717a]">
                          {idx + 1}.
                        </span>
                      )}
                      {ch.name}
                    </p>
                    <p className="mt-0.5 truncate font-mono text-[11px] text-[#b4b4be]">
                      {ch.category} · {LANGUAGE_LABELS[ch.language].split(' ')[0]}
                    </p>
                  </div>
                </div>

                <div className="flex shrink-0 items-center gap-1">
                  <button
                    type="button"
                    aria-label={isFav ? `Remove ${ch.name} from favorites` : `Favorite ${ch.name}`}
                    onClick={(e) => {
                      e.stopPropagation();
                      onToggleFavorite(ch.id);
                    }}
                    className={`flex h-8 w-8 items-center justify-center rounded-full transition-colors ${
                      isFav ? 'text-[#e50914]' : 'text-[#b4b4be] hover:bg-white/10 hover:text-white'
                    }`}
                  >
                    <Heart className={`h-3.5 w-3.5 ${isFav ? 'fill-current' : ''}`} />
                  </button>
                  <span className="flex h-8 w-8 items-center justify-center rounded-full bg-white/10 text-white group-hover:bg-[#e50914]">
                    <Play className="h-3.5 w-3.5 fill-current" />
                  </span>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </section>
  );
};
