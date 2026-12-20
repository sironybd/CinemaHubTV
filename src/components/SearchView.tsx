import React, { useMemo, useState } from 'react';
import { Delete, Mic, Play, Space, Trash2 } from 'lucide-react';
import { LANGUAGE_LABELS, LanguageCode, LiveChannel, MediaItem } from '../types/cinema';
import { ALL_GENRES } from '../data/catalog';
import { PosterCard } from './PosterCard';

interface SearchViewProps {
  catalog: MediaItem[];
  channels: LiveChannel[];
  languageOrder: LanguageCode[];
  initialQuery?: string;
  initialGenre?: string;
  onSelectItem: (item: MediaItem) => void;
  onPlayChannel: (channel: LiveChannel) => void;
  onVoiceSearch: (onResult: (text: string) => void) => void;
}

const KEY_ROWS = [
  ['A', 'B', 'C', 'D', 'E', 'F'],
  ['G', 'H', 'I', 'J', 'K', 'L'],
  ['M', 'N', 'O', 'P', 'Q', 'R'],
  ['S', 'T', 'U', 'V', 'W', 'X'],
  ['Y', 'Z', '0', '1', '2', '3'],
  ['4', '5', '6', '7', '8', '9'],
];

const QUICK_SUGGESTIONS = ['Hindi', 'Bangla', 'Somoy TV', 'Jamuna TV', 'Thriller', 'Sci-Fi', 'Sintel', 'Desert Meridian'];

export const SearchView: React.FC<SearchViewProps> = ({
  catalog,
  channels,
  languageOrder,
  initialQuery = '',
  initialGenre = 'All',
  onSelectItem,
  onPlayChannel,
  onVoiceSearch,
}) => {
  const [query, setQuery] = useState(initialQuery);
  const [selectedLang, setSelectedLang] = useState<LanguageCode | 'all'>('all');
  const [selectedGenre, setSelectedGenre] = useState<string>(initialGenre);

  const matchingMedia = useMemo(() => {
    const q = query.trim().toLowerCase();
    return catalog.filter((item) => {
      if (selectedLang !== 'all' && item.originalLanguage !== selectedLang) return false;
      if (selectedGenre !== 'All' && !item.genres.includes(selectedGenre)) return false;
      if (!q) return true;
      const hay = [
        item.title,
        ...item.cast,
        ...item.genres,
        LANGUAGE_LABELS[item.originalLanguage],
        ...item.sources.filter((s) => s.reachable).map((s) => s.serverName),
      ]
        .join(' ')
        .toLowerCase();
      return hay.includes(q);
    });
  }, [catalog, query, selectedLang, selectedGenre]);

  const matchingChannels = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q && selectedGenre !== 'All') return [];
    return channels.filter((ch) => {
      if (selectedLang !== 'all' && ch.language !== selectedLang) return false;
      if (!q) return ch.isBangladeshFeatured;
      return `${ch.name} ${ch.category} ${LANGUAGE_LABELS[ch.language]}`.toLowerCase().includes(q);
    }).slice(0, 8);
  }, [channels, query, selectedLang, selectedGenre]);

  const pressKey = (char: string) => setQuery((prev) => prev + char.toLowerCase());
  const pressBackspace = () => setQuery((prev) => prev.slice(0, -1));

  return (
    <section className="mx-auto max-w-[1440px] px-6 pb-20 pt-8 sm:px-10">
      <div className="grid grid-cols-1 gap-8 lg:grid-cols-[330px_1fr]">
        {/* YouTube TV Left Column: On-Screen D-pad Keyboard + Voice Search */}
        <div className="space-y-4">
          <div className="flex items-center gap-2 rounded-xl border border-white/15 bg-[#141418] px-3.5 py-2.5">
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search titles, actors, channels..."
              className="w-full bg-transparent text-sm text-[#f5f5f7] placeholder-[#71717a] outline-none"
            />
            <button
              type="button"
              data-tv-focusable="true"
              onClick={() => onVoiceSearch((text) => setQuery(text))}
              aria-label="Voice search"
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-[#e50914] text-white outline-none hover:bg-[#c80812] focus:ring-2 focus:ring-white"
            >
              <Mic className="h-4 w-4" />
            </button>
          </div>

          <div className="rounded-xl border border-white/10 bg-[#141418] p-3">
            <div className="space-y-1.5">
              {KEY_ROWS.map((row, rIdx) => (
                <div key={rIdx} className="grid grid-cols-6 gap-1.5">
                  {row.map((key) => (
                    <button
                      key={key}
                      type="button"
                      data-tv-focusable="true"
                      onClick={() => pressKey(key)}
                      className="flex h-10 items-center justify-center rounded-md bg-[#1f1f26] font-mono text-sm font-medium text-[#f5f5f7] outline-none transition-colors hover:bg-white/20 focus:bg-[#f5f5f7] focus:text-[#0a0a0c]"
                    >
                      {key}
                    </button>
                  ))}
                </div>
              ))}
            </div>

            <div className="mt-2 grid grid-cols-3 gap-1.5">
              <button
                type="button"
                data-tv-focusable="true"
                onClick={() => setQuery((p) => `${p} `)}
                className="flex h-10 items-center justify-center gap-1 rounded-md bg-[#1f1f26] text-xs font-medium text-[#f5f5f7] outline-none hover:bg-white/20 focus:bg-[#f5f5f7] focus:text-[#0a0a0c]"
              >
                <Space className="h-3.5 w-3.5" />
                <span>Space</span>
              </button>
              <button
                type="button"
                data-tv-focusable="true"
                onClick={pressBackspace}
                className="flex h-10 items-center justify-center gap-1 rounded-md bg-[#1f1f26] text-xs font-medium text-[#f5f5f7] outline-none hover:bg-white/20 focus:bg-[#f5f5f7] focus:text-[#0a0a0c]"
              >
                <Delete className="h-3.5 w-3.5" />
                <span>Delete</span>
              </button>
              <button
                type="button"
                data-tv-focusable="true"
                onClick={() => setQuery('')}
                className="flex h-10 items-center justify-center gap-1 rounded-md bg-[#1f1f26] text-xs font-medium text-[#b4b4be] outline-none hover:bg-white/20 hover:text-white focus:bg-[#f5f5f7] focus:text-[#0a0a0c]"
              >
                <Trash2 className="h-3.5 w-3.5" />
                <span>Clear</span>
              </button>
            </div>
          </div>

          <div>
            <p className="mb-2 text-xs font-medium text-[#b4b4be]">Quick Searches</p>
            <div className="flex flex-wrap gap-1.5">
              {QUICK_SUGGESTIONS.map((s) => (
                <button
                  key={s}
                  type="button"
                  data-tv-focusable="true"
                  onClick={() => setQuery(s)}
                  className="rounded-md bg-[#1a1a20] px-2.5 py-1.5 text-xs text-[#d4d4d8] outline-none hover:bg-white/15 focus:ring-2 focus:ring-white"
                >
                  {s}
                </button>
              ))}
            </div>
          </div>
        </div>

        {/* Right Column: Instant Live Results */}
        <div className="space-y-6">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex flex-wrap items-center gap-1.5">
              <button
                type="button"
                onClick={() => setSelectedLang('all')}
                className={`rounded-lg px-3 py-1.5 text-xs font-medium transition-colors ${
                  selectedLang === 'all'
                    ? 'bg-[#f5f5f7] text-[#0a0a0c]'
                    : 'bg-[#1a1a20] text-[#b4b4be] hover:text-white'
                }`}
              >
                All Languages
              </button>
              {languageOrder.map((code) => (
                <button
                  key={code}
                  type="button"
                  onClick={() => setSelectedLang(code)}
                  className={`rounded-lg px-3 py-1.5 text-xs font-medium transition-colors ${
                    selectedLang === code
                      ? 'bg-[#f5f5f7] text-[#0a0a0c]'
                      : 'bg-[#1a1a20] text-[#b4b4be] hover:text-white'
                  }`}
                >
                  {LANGUAGE_LABELS[code].split(' ')[0]}
                </button>
              ))}
            </div>

            <select
              value={selectedGenre}
              onChange={(e) => setSelectedGenre(e.target.value)}
              aria-label="Filter by genre"
              className="rounded-lg border border-white/15 bg-[#1a1a20] px-3 py-1.5 text-xs text-[#f5f5f7] outline-none"
            >
              <option value="All">All Genres</option>
              {ALL_GENRES.map((g) => (
                <option key={g} value={g}>
                  {g}
                </option>
              ))}
            </select>
          </div>

          {matchingMedia.length === 0 && matchingChannels.length === 0 ? (
            <div className="rounded-xl border border-white/10 bg-[#141418] p-10 text-center">
              <p className="font-display text-lg font-semibold text-[#f5f5f7]">No playable matches</p>
              <p className="mt-1 text-sm text-[#b4b4be]">
                Only sources verified reachable on your current network appear in Search.
              </p>
            </div>
          ) : (
            <>
              {matchingMedia.length > 0 && (
                <div>
                  <h2 className="mb-3 font-display text-base font-semibold text-[#f5f5f7]">
                    Movies &amp; Series ({matchingMedia.length})
                  </h2>
                  <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 xl:grid-cols-3">
                    {matchingMedia.map((item) => (
                      <PosterCard
                        key={item.id}
                        item={item}
                        variant="grid"
                        onSelect={onSelectItem}
                      />
                    ))}
                  </div>
                </div>
              )}

              {matchingChannels.length > 0 && (
                <div>
                  <h2 className="mb-3 font-display text-base font-semibold text-[#f5f5f7]">
                    Live TV Channels ({matchingChannels.length})
                  </h2>
                  <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                    {matchingChannels.map((ch) => (
                      <button
                        key={ch.id}
                        type="button"
                        data-tv-focusable="true"
                        onClick={() => onPlayChannel(ch)}
                        className="flex items-center justify-between gap-3 rounded-xl border border-white/10 bg-[#141418] p-3 text-left outline-none hover:border-white/25 focus:ring-2 focus:ring-white"
                      >
                        <div className="flex min-w-0 items-center gap-3">
                          <span
                            className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg font-display text-sm font-bold text-white"
                            style={{ backgroundColor: ch.accent }}
                          >
                            {ch.logoText}
                          </span>
                          <div className="min-w-0">
                            <p className="truncate text-sm font-semibold text-[#f5f5f7]">{ch.name}</p>
                            <p className="font-mono text-[11px] text-[#b4b4be]">
                              {ch.category} · {LANGUAGE_LABELS[ch.language].split(' ')[0]}
                            </p>
                          </div>
                        </div>
                        <Play className="h-4 w-4 shrink-0 fill-current text-[#e50914]" />
                      </button>
                    ))}
                  </div>
                </div>
              )}
            </>
          )}
        </div>
      </div>
    </section>
  );
};
