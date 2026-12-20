import React, { useState } from 'react';
import { Check, Play, Plus, Server, X } from 'lucide-react';
import {
  EpisodeItem,
  LANGUAGE_LABELS,
  MediaItem,
  MediaSource,
  WatchProgress,
} from '../types/cinema';
import { formatRuntime, formatSeconds } from '../data/catalog';

interface DetailsModalProps {
  item: MediaItem;
  inMyList: boolean;
  progress?: WatchProgress;
  onClose: () => void;
  onPlay: (item: MediaItem, source: MediaSource, episode?: EpisodeItem) => void;
  onToggleMyList: (mediaId: string) => void;
}

export const DetailsModal: React.FC<DetailsModalProps> = ({
  item,
  inMyList,
  progress,
  onClose,
  onPlay,
  onToggleMyList,
}) => {
  const [selectedSourceId, setSelectedSourceId] = useState(item.sources[0]?.id ?? '');
  const [selectedSeasonIdx, setSelectedSeasonIdx] = useState(0);

  const selectedSource =
    item.sources.find((s) => s.id === selectedSourceId) ?? item.sources[0];

  const activeSeason = item.seasons?.[selectedSeasonIdx];
  const heroArt = item.backdropUrl ?? item.posterUrl;

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={item.title}
      className="fixed inset-0 z-40 flex items-start justify-center overflow-y-auto bg-black/80 p-4 backdrop-blur-sm sm:p-8"
      onClick={onClose}
    >
      <div
        className="relative my-auto w-full max-w-4xl overflow-hidden rounded-xl border border-white/10 bg-[#141418]"
        onClick={(e) => e.stopPropagation()}
      >
        <div
          className="relative h-[280px] w-full overflow-hidden sm:h-[360px]"
          style={{
            background: `linear-gradient(145deg, ${item.posterTheme.from}, ${item.posterTheme.via}, ${item.posterTheme.to})`,
          }}
        >
          {heroArt && (
            <img
              src={heroArt}
              alt={item.title}
              referrerPolicy="no-referrer"
              className="h-full w-full object-cover"
            />
          )}
          <div className="absolute inset-0 bg-gradient-to-t from-[#141418] via-[#141418]/45 to-transparent" />

          <button
            type="button"
            onClick={onClose}
            aria-label="Close details"
            className="absolute right-4 top-4 flex h-10 w-10 items-center justify-center rounded-full bg-black/65 text-[#f5f5f7] transition-colors hover:bg-black focus:outline-none focus:ring-2 focus:ring-white"
          >
            <X className="h-5 w-5" />
          </button>

          <div className="absolute inset-x-0 bottom-0 p-6 sm:p-8">
            <h2 className="font-display text-3xl font-bold tracking-tight text-[#f5f5f7] sm:text-4xl text-balance">
              {item.title}
            </h2>
            <div className="mt-2 flex flex-wrap items-center gap-x-2.5 gap-y-1 font-mono text-xs tabular-nums text-[#b4b4be]">
              <span>{item.year}</span>
              <span aria-hidden="true">·</span>
              <span>{LANGUAGE_LABELS[item.originalLanguage]}</span>
              <span aria-hidden="true">·</span>
              <span>{item.type === 'series' ? `${item.seasons?.length ?? 1} Season${(item.seasons?.length ?? 1) > 1 ? 's' : ''}` : formatRuntime(item.runtimeMinutes)}</span>
              <span aria-hidden="true">·</span>
              <span className="text-[#f5f5f7]">Rating {item.rating.toFixed(1)}</span>
              <span aria-hidden="true">·</span>
              <span>{item.genres.join(', ')}</span>
            </div>

            <div className="mt-5 flex flex-wrap items-center gap-3">
              {selectedSource && (
                <button
                  type="button"
                  onClick={() =>
                    onPlay(
                      item,
                      selectedSource,
                      activeSeason?.episodes[0]
                    )
                  }
                  className="inline-flex items-center gap-2 rounded-lg bg-[#e50914] px-6 py-2.5 text-sm font-semibold text-white transition-colors hover:bg-[#c80812] focus:outline-none focus:ring-2 focus:ring-white"
                >
                  <Play className="h-4 w-4 fill-current" />
                  <span>
                    {progress
                      ? `Resume from ${formatSeconds(progress.positionSeconds)}`
                      : item.type === 'series'
                      ? 'Play Episode 1'
                      : `Play (${selectedSource.quality})`}
                  </span>
                </button>
              )}

              <button
                type="button"
                onClick={() => onToggleMyList(item.id)}
                className="inline-flex items-center gap-2 rounded-lg border border-white/20 bg-white/10 px-5 py-2.5 text-sm font-medium text-[#f5f5f7] transition-colors hover:bg-white/20 focus:outline-none focus:ring-2 focus:ring-white"
              >
                {inMyList ? <Check className="h-4 w-4" /> : <Plus className="h-4 w-4" />}
                <span>{inMyList ? 'In My List' : 'My List'}</span>
              </button>
            </div>
          </div>
        </div>

        <div className="space-y-6 p-6 sm:p-8">
          <div className="grid grid-cols-1 gap-6 md:grid-cols-3">
            <div className="md:col-span-2">
              <p className="text-sm leading-relaxed text-[#e4e4e7]">{item.synopsis}</p>
            </div>
            <div className="space-y-2 text-xs text-[#b4b4be]">
              <p>
                <span className="text-[#f5f5f7]">Cast:</span> {item.cast.join(', ')}
              </p>
              <p>
                <span className="text-[#f5f5f7]">Audio:</span>{' '}
                {item.availableAudio.map((c) => LANGUAGE_LABELS[c].split(' ')[0]).join(', ')}
              </p>
              <p>
                <span className="text-[#f5f5f7]">Subtitles:</span>{' '}
                {item.availableSubtitles.map((c) => LANGUAGE_LABELS[c].split(' ')[0]).join(', ')}
              </p>
            </div>
          </div>

          {/* Duplicate detection & available sources */}
          <div className="border-t border-white/10 pt-5">
            <div className="mb-3 flex items-center justify-between">
              <h3 className="flex items-center gap-2 font-display text-sm font-semibold text-[#f5f5f7]">
                <Server className="h-4 w-4 text-[#b4b4be]" />
                <span>Available Sources ({item.sources.length})</span>
              </h3>
              <span className="text-xs text-[#b4b4be]">
                Duplicates merged automatically · Best reachable selected first
              </span>
            </div>
            <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2">
              {item.sources.map((src, idx) => {
                const isSelected = src.id === selectedSource?.id;
                return (
                  <button
                    key={src.id}
                    type="button"
                    disabled={!src.reachable}
                    onClick={() => setSelectedSourceId(src.id)}
                    className={`flex items-center justify-between rounded-lg border px-4 py-3 text-left transition-colors ${
                      isSelected
                        ? 'border-[#f5f5f7] bg-[#1e1e26]'
                        : src.reachable
                        ? 'border-white/10 bg-[#18181e] hover:border-white/25'
                        : 'cursor-not-allowed border-white/5 bg-[#121216] opacity-55'
                    }`}
                  >
                    <div>
                      <p className="text-sm font-medium text-[#f5f5f7]">
                        {src.serverName}
                        {idx === 0 && src.reachable ? ' (Recommended)' : ''}
                      </p>
                      <p className="mt-0.5 font-mono text-[11px] tabular-nums text-[#b4b4be]">
                        {src.quality} · {src.protocol.toUpperCase()} ·{' '}
                        {src.reachable ? `${src.latencyMs} ms` : 'Unavailable on current network'}
                      </p>
                    </div>
                  </button>
                );
              })}
            </div>
          </div>

          {/* Series Seasons & Episodes */}
          {item.type === 'series' && item.seasons && item.seasons.length > 0 && (
            <div className="border-t border-white/10 pt-5">
              <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
                <h3 className="font-display text-base font-semibold text-[#f5f5f7]">Episodes</h3>
                <div className="flex items-center gap-1 rounded-lg bg-[#1c1c22] p-1">
                  {item.seasons.map((season, idx) => (
                    <button
                      key={season.seasonNumber}
                      type="button"
                      onClick={() => setSelectedSeasonIdx(idx)}
                      className={`whitespace-nowrap rounded-md px-3 py-1.5 text-xs font-medium transition-colors ${
                        selectedSeasonIdx === idx
                          ? 'bg-[#f5f5f7] text-[#0a0a0c]'
                          : 'text-[#b4b4be] hover:text-[#f5f5f7]'
                      }`}
                    >
                      {season.title}
                    </button>
                  ))}
                </div>
              </div>

              <div className="divide-y divide-white/8">
                {activeSeason?.episodes.map((ep) => {
                  const epSource = ep.sources[0] ?? selectedSource;
                  return (
                    <button
                      key={ep.id}
                      type="button"
                      onClick={() => epSource && onPlay(item, epSource, ep)}
                      className="flex w-full items-center justify-between gap-4 py-3.5 text-left transition-colors hover:bg-white/[0.03] px-2 rounded-lg"
                    >
                      <div className="flex items-start gap-4">
                        <span className="mt-0.5 font-mono text-sm tabular-nums text-[#b4b4be]">
                          {String(ep.episodeNumber).padStart(2, '0')}
                        </span>
                        <div>
                          <p className="text-sm font-semibold text-[#f5f5f7]">{ep.title}</p>
                          <p className="mt-0.5 text-xs text-[#b4b4be]">{ep.synopsis}</p>
                        </div>
                      </div>
                      <span className="shrink-0 font-mono text-xs tabular-nums text-[#b4b4be]">
                        {ep.runtimeMinutes}m
                      </span>
                    </button>
                  );
                })}
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
