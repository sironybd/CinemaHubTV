import React, { useState } from 'react';
import { Play } from 'lucide-react';
import { LANGUAGE_LABELS, MediaItem, WatchProgress } from '../types/cinema';
import { formatRuntime, formatSeconds } from '../data/catalog';

interface PosterCardProps {
  item: MediaItem;
  progress?: WatchProgress;
  variant?: 'wide' | 'grid';
  onSelect: (item: MediaItem) => void;
  onQuickPlay?: (item: MediaItem) => void;
}

function MotifArt({ motif, accent }: { motif: MediaItem['posterTheme']['motif']; accent: string }) {
  if (motif === 'cosmos') {
    return (
      <svg viewBox="0 0 320 180" className="absolute inset-0 h-full w-full opacity-35" aria-hidden="true">
        <circle cx="230" cy="86" r="48" fill="none" stroke={accent} strokeWidth="1.4" />
        <ellipse cx="230" cy="86" rx="76" ry="18" fill="none" stroke={accent} strokeWidth="1" transform="rotate(-16 230 86)" />
        <circle cx="64" cy="48" r="2" fill="#f5f5f7" />
        <circle cx="140" cy="142" r="1.5" fill="#f5f5f7" />
      </svg>
    );
  }
  if (motif === 'bamboo') {
    return (
      <svg viewBox="0 0 320 180" className="absolute inset-0 h-full w-full opacity-25" aria-hidden="true">
        <line x1="60" y1="0" x2="66" y2="180" stroke={accent} strokeWidth="4" />
        <line x1="94" y1="0" x2="90" y2="180" stroke="#e5e7eb" strokeWidth="2" />
        <line x1="252" y1="0" x2="244" y2="180" stroke={accent} strokeWidth="3.5" />
      </svg>
    );
  }
  if (motif === 'river' || motif === 'horizon') {
    return (
      <svg viewBox="0 0 320 180" className="absolute inset-0 h-full w-full opacity-30" aria-hidden="true">
        <path d="M0 120 Q85 104 165 122 T320 112" fill="none" stroke={accent} strokeWidth="1.8" />
        <path d="M0 138 Q95 126 190 140 T320 134" fill="none" stroke="#f5f5f7" strokeWidth="1" opacity="0.55" />
        <circle cx="240" cy="64" r="24" fill={accent} opacity="0.22" />
      </svg>
    );
  }
  return (
    <svg viewBox="0 0 320 180" className="absolute inset-0 h-full w-full opacity-25" aria-hidden="true">
      <line x1="0" y1="30" x2="320" y2="120" stroke={accent} strokeWidth="1.3" />
      <line x1="0" y1="75" x2="320" y2="165" stroke="#f5f5f7" strokeWidth="0.8" opacity="0.45" />
      <circle cx="250" cy="64" r="34" fill="none" stroke={accent} strokeWidth="1.1" />
    </svg>
  );
}

export const PosterCard: React.FC<PosterCardProps> = ({
  item,
  progress,
  variant = 'wide',
  onSelect,
  onQuickPlay,
}) => {
  const [imgFailed, setImgFailed] = useState(false);
  const srcUrl = item.backdropUrl ?? item.posterUrl;
  const hasImage = Boolean(srcUrl) && !imgFailed;
  const reachableSources = item.sources.filter((s) => s.reachable);
  const bestSource = reachableSources[0] ?? item.sources[0];

  const pct =
    progress && progress.durationSeconds > 0
      ? Math.min(100, Math.max(5, Math.round((progress.positionSeconds / progress.durationSeconds) * 100)))
      : 0;

  const handleKeyDown = (e: React.KeyboardEvent) => {
    if (e.key === 'Enter' || e.key === ' ') {
      e.preventDefault();
      if (progress && onQuickPlay) onQuickPlay(item);
      else onSelect(item);
    }
  };

  return (
    <div
      role="button"
      tabIndex={0}
      data-tv-focusable="true"
      onClick={() => onSelect(item)}
      onKeyDown={handleKeyDown}
      aria-label={`${item.title} (${item.year}, ${LANGUAGE_LABELS[item.originalLanguage]})`}
      className={`group flex cursor-pointer flex-col text-left outline-none ${
        variant === 'wide' ? 'w-[268px] shrink-0 sm:w-[296px]' : 'w-full'
      }`}
    >
      {/* YouTube TV 16:9 Thumbnail Frame with prominent D-pad focus ring */}
      <div
        className="relative aspect-video w-full overflow-hidden rounded-xl bg-[#141418] transition-transform duration-200 ease-out group-hover:scale-[1.03] group-focus:scale-[1.04] group-focus:ring-2 group-focus:ring-[#f5f5f7] group-focus:ring-offset-2 group-focus:ring-offset-[#0a0a0c]"
        style={{
          background: `linear-gradient(145deg, ${item.posterTheme.from} 0%, ${item.posterTheme.via} 55%, ${item.posterTheme.to} 100%)`,
        }}
      >
        {hasImage ? (
          <img
            src={srcUrl}
            alt={item.title}
            referrerPolicy="no-referrer"
            onError={() => setImgFailed(true)}
            className="h-full w-full object-cover"
          />
        ) : (
          <>
            <MotifArt motif={item.posterTheme.motif} accent={item.posterTheme.accent} />
            <div className="relative flex h-full flex-col justify-between p-4">
              <span className="text-[11px] font-medium text-[#f5f5f7]/75">
                {LANGUAGE_LABELS[item.originalLanguage].split(' ')[0]}
              </span>
              <p className="font-display text-lg font-bold leading-tight text-[#f5f5f7] text-balance">
                {item.title}
              </p>
            </div>
          </>
        )}

        <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/70 via-transparent to-transparent" />

        {progress && onQuickPlay && (
          <button
            type="button"
            onClick={(e) => {
              e.stopPropagation();
              onQuickPlay(item);
            }}
            aria-label={`Resume ${item.title}`}
            className="absolute left-3 top-3 flex h-8 w-8 items-center justify-center rounded-full bg-black/75 text-white transition-colors hover:bg-[#e50914]"
          >
            <Play className="h-3.5 w-3.5 fill-current" />
          </button>
        )}

        {/* YouTube-style bottom-right duration / episode label */}
        <span className="absolute bottom-2.5 right-2.5 rounded bg-black/80 px-1.5 py-0.5 font-mono text-[11px] tabular-nums text-[#f5f5f7]">
          {item.type === 'series'
            ? `${item.seasons?.length ?? 1}S`
            : formatRuntime(item.runtimeMinutes)}
        </span>

        {/* Bottom YouTube-style resume bar */}
        {progress && (
          <div className="absolute inset-x-0 bottom-0 h-1 bg-white/25">
            <div className="h-full bg-[#e50914]" style={{ width: `${pct}%` }} />
          </div>
        )}
      </div>

      {/* Crisp YouTube TV Metadata Below Thumbnail */}
      <div className="mt-2.5 px-0.5">
        <p className="truncate font-display text-[15px] font-semibold leading-snug text-[#f5f5f7] group-focus:text-white">
          {item.title}
        </p>
        <p className="mt-0.5 truncate font-mono text-[11px] tabular-nums text-[#b4b4be]">
          {LANGUAGE_LABELS[item.originalLanguage].split(' ')[0]} · {item.year}
          {progress
            ? ` · Resume ${formatSeconds(progress.positionSeconds)}`
            : bestSource
            ? ` · ${bestSource.serverName}`
            : ''}
          {reachableSources.length > 1 ? ` · ${reachableSources.length} mirrors` : ''}
        </p>
      </div>
    </div>
  );
};
