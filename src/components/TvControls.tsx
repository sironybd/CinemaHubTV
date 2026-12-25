import { forwardRef, useEffect, useRef, useState, type KeyboardEvent, type ReactNode } from 'react';
import { EyeOff, Play, Star } from 'lucide-react';
import type { IptvChannel } from '../types/iptv';

interface TvActionButtonProps {
  label: string;
  onClick?: () => void;
  type?: 'button' | 'submit' | 'reset';
  primary?: boolean;
  compact?: boolean;
  translucent?: boolean;
  accent?: 'red' | 'indigo' | 'amber' | 'danger';
  disabled?: boolean;
  title?: string;
  leadingIcon?: ReactNode;
  className?: string;
  dataFocusKey?: string;
  onFocus?: () => void;
  onBlur?: () => void;
}

export const TvActionButton = forwardRef<HTMLButtonElement, TvActionButtonProps>(function TvActionButton(
  {
    label,
    onClick,
    type = 'button',
    primary = false,
    compact = false,
    translucent = false,
    accent = 'red',
    disabled = false,
    title,
    leadingIcon,
    className = '',
    dataFocusKey,
    onFocus,
    onBlur,
  },
  ref
) {
  const accentBg =
    accent === 'indigo'
      ? 'bg-[#818cf8] text-[#0f0f0f] border-transparent'
      : accent === 'amber'
      ? 'bg-amber-600 text-white border-transparent'
      : accent === 'danger'
      ? 'bg-red-600 text-white border-transparent'
      : 'bg-[#e50914] text-white border-transparent';

  const baseClass = primary
    ? `${accentBg} font-bold`
    : translucent
    ? 'bg-white/10 text-[#f5f5f7] border-white/15 font-medium'
    : 'bg-[#24242c] text-[#e6e6ee] border-white/10 font-medium';

  const padClass = compact ? 'px-3 py-1.5 text-[11.5px]' : 'px-3.5 py-2 text-[12.5px]';

  return (
    <button
      ref={ref}
      type={type}
      disabled={disabled}
      title={title}
      data-focus-key={dataFocusKey}
      onClick={onClick}
      onFocus={onFocus}
      onBlur={onBlur}
      className={`inline-flex shrink-0 items-center justify-center gap-1.5 whitespace-nowrap rounded-lg border outline-none transition-all duration-150 ease-out hover:z-10 hover:scale-[1.03] hover:border-white hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f] focus-visible:z-10 focus-visible:scale-[1.03] focus-visible:border-white focus-visible:bg-[#f1f1f1] focus-visible:font-bold focus-visible:text-[#0f0f0f] disabled:pointer-events-none disabled:opacity-50 ${padClass} ${baseClass} ${className}`}
    >
      {leadingIcon && <span className="shrink-0">{leadingIcon}</span>}
      <span>{label}</span>
    </button>
  );
});

interface TvFilterChipProps {
  label: string;
  selected: boolean;
  onClick: () => void;
  accent?: 'light' | 'indigo';
  className?: string;
  dataFocusKey?: string;
}

export const TvFilterChip = forwardRef<HTMLButtonElement, TvFilterChipProps>(function TvFilterChip(
  { label, selected, onClick, accent = 'light', className = '', dataFocusKey },
  ref
) {
  const selectedClass =
    accent === 'indigo'
      ? 'bg-[#818cf8] text-[#0f0f0f] border-transparent font-bold'
      : 'bg-[#f5f5f7] text-[#0f0f0f] border-transparent font-bold';

  return (
    <button
      ref={ref}
      type="button"
      data-focus-key={dataFocusKey}
      onClick={onClick}
      className={`inline-flex shrink-0 items-center justify-center whitespace-nowrap rounded-lg border px-3.5 py-[7px] text-xs outline-none transition-all duration-150 ease-out hover:z-10 hover:scale-[1.03] hover:border-white hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f] focus-visible:z-10 focus-visible:scale-[1.03] focus-visible:border-white focus-visible:bg-[#f1f1f1] focus-visible:font-bold focus-visible:text-[#0f0f0f] ${
        selected ? selectedClass : 'border-white/10 bg-[#212128] font-medium text-[#f5f5f7]'
      } ${className}`}
    >
      {label}
    </button>
  );
});

interface TvFixedGridTileProps {
  title: string;
  subtitle?: string;
  statusText: string;
  active: boolean;
  onClick: () => void;
  disabled?: boolean;
  className?: string;
  dataFocusKey?: string;
}

export const TvFixedGridTile = forwardRef<HTMLButtonElement, TvFixedGridTileProps>(function TvFixedGridTile(
  { title, subtitle, statusText, active, onClick, disabled = false, className = '', dataFocusKey },
  ref
) {
  return (
    <button
      ref={ref}
      type="button"
      disabled={disabled}
      data-focus-key={dataFocusKey}
      onClick={onClick}
      className={`group flex min-h-[54px] w-full items-center justify-between gap-2.5 rounded-lg border px-3.5 py-2.5 text-left outline-none transition-all duration-150 ease-out hover:z-10 hover:scale-[1.02] hover:border-white hover:bg-[#f1f1f1] hover:text-[#0f0f0f] focus-visible:z-10 focus-visible:scale-[1.02] focus-visible:border-white focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] disabled:pointer-events-none disabled:opacity-45 ${
        active
          ? 'border-[#e50914]/70 bg-[#271619] text-white'
          : 'border-white/10 bg-[#1c1c23] text-[#d6d6e2]'
      } ${className}`}
    >
      <div className="min-w-0 flex-1">
        <div className="truncate text-[13.5px] font-semibold leading-snug">{title}</div>
        {subtitle && (
          <div
            className={`truncate text-[12px] font-medium tabular-nums leading-tight group-hover:text-[#3f3f46] group-focus-visible:text-[#3f3f46] ${
              active ? 'text-white/80' : 'text-[#9e9eaa]'
            }`}
          >
            {subtitle}
          </div>
        )}
      </div>
      <span
        className={`w-[64px] shrink-0 rounded-md py-1 text-center text-[11px] font-bold uppercase tracking-wide transition-colors group-hover:bg-[#111116] group-hover:text-white group-focus-visible:bg-[#111116] group-focus-visible:text-white ${
          active ? 'bg-[#e50914] text-white' : 'bg-[#2c2c36] text-[#9e9eaa]'
        }`}
      >
        {statusText}
      </span>
    </button>
  );
});

interface TvTextFieldProps {
  value: string;
  onValueChange: (next: string) => void;
  placeholder: string;
  type?: 'text' | 'url' | 'password' | 'search';
  maxLength?: number;
  required?: boolean;
  multiline?: boolean;
  rows?: number;
  requireClickToActivate?: boolean;
  ariaLabel?: string;
  accent?: 'red' | 'indigo';
  className?: string;
  onSubmitAction?: () => void;
  dataFocusKey?: string;
}

/**
 * Click-to-activate text box matching Android TV TvTextField:
 * Moving focus/cursor over it highlights without opening the on-screen keyboard until clicked/Enter is pressed.
 */
export function TvTextField({
  value,
  onValueChange,
  placeholder,
  type = 'text',
  maxLength,
  required,
  multiline = false,
  rows = 3,
  requireClickToActivate = true,
  ariaLabel,
  accent = 'red',
  className = '',
  onSubmitAction,
  dataFocusKey,
}: TvTextFieldProps) {
  const [editing, setEditing] = useState(!requireClickToActivate);
  const triggerRef = useRef<HTMLButtonElement | null>(null);
  const inputRef = useRef<HTMLInputElement | null>(null);
  const textareaRef = useRef<HTMLTextAreaElement | null>(null);

  useEffect(() => {
    if (!requireClickToActivate) return;
    if (editing) {
      const id = window.setTimeout(() => {
        if (multiline) textareaRef.current?.focus();
        else inputRef.current?.focus();
      }, 20);
      return () => window.clearTimeout(id);
    }
    return undefined;
  }, [editing, multiline, requireClickToActivate]);

  const activeHalo =
    accent === 'indigo'
      ? 'ring-2 ring-white shadow-[0_0_0_3px_rgba(129,140,248,0.42)]'
      : 'ring-2 ring-white shadow-[0_0_0_3px_rgba(229,9,20,0.42)]';

  if (requireClickToActivate && !editing) {
    const displayText = !value
      ? placeholder
      : type === 'password'
      ? '•'.repeat(value.length)
      : value;

    return (
      <button
        ref={triggerRef}
        type="button"
        data-focus-key={dataFocusKey}
        aria-label={ariaLabel || placeholder}
        onClick={() => setEditing(true)}
        className={`flex min-w-0 items-center rounded-lg border border-white/20 bg-[#101016] px-3.5 py-2.5 text-left text-[13.5px] outline-none transition-all duration-150 hover:border-[#f1f1f1] hover:bg-[#22222d] focus-visible:scale-[1.01] focus-visible:border-[#f1f1f1] focus-visible:bg-[#22222d] focus-visible:shadow-[0_0_0_2px_rgba(255,255,255,0.16)] ${
          value ? 'font-medium text-[#f5f5f7]' : 'text-[#8c8c9a]'
        } ${className}`}
      >
        <span className={multiline ? 'line-clamp-3 whitespace-pre-wrap break-all' : 'truncate'}>
          {displayText}
        </span>
      </button>
    );
  }

  if (multiline) {
    return (
      <textarea
        ref={textareaRef}
        rows={rows}
        value={value}
        maxLength={maxLength}
        required={required}
        aria-label={ariaLabel || placeholder}
        placeholder={placeholder}
        data-focus-key={dataFocusKey}
        onChange={(e) => onValueChange(e.target.value)}
        onBlur={() => {
          if (requireClickToActivate) setEditing(false);
        }}
        onKeyDown={(e: KeyboardEvent<HTMLTextAreaElement>) => {
          if (e.key === 'Escape') {
            e.preventDefault();
            e.stopPropagation();
            if (requireClickToActivate) {
              setEditing(false);
              window.setTimeout(() => triggerRef.current?.focus(), 20);
            }
          }
        }}
        className={`min-w-0 rounded-lg bg-[#282834] px-3.5 py-2.5 text-[13.5px] font-medium text-white placeholder-[#d6d6e2]/70 outline-none transition-all duration-150 ${activeHalo} ${className}`}
      />
    );
  }

  return (
    <input
      ref={inputRef}
      type={type === 'search' ? 'text' : type}
      value={value}
      maxLength={maxLength}
      required={required}
      aria-label={ariaLabel || placeholder}
      placeholder={placeholder}
      data-focus-key={dataFocusKey}
      onChange={(e) => onValueChange(e.target.value)}
      onBlur={() => {
        if (requireClickToActivate) setEditing(false);
      }}
      onKeyDown={(e: KeyboardEvent<HTMLInputElement>) => {
        if (e.key === 'Escape') {
          e.preventDefault();
          e.stopPropagation();
          if (requireClickToActivate) {
            setEditing(false);
            window.setTimeout(() => triggerRef.current?.focus(), 20);
          }
        } else if (e.key === 'Enter' && onSubmitAction) {
          onSubmitAction();
          if (requireClickToActivate) {
            setEditing(false);
            window.setTimeout(() => triggerRef.current?.focus(), 20);
          }
        }
      }}
      className={`min-w-0 rounded-lg bg-[#282834] px-3.5 py-2.5 text-[13.5px] font-medium text-white placeholder-[#d6d6e2]/70 outline-none transition-all duration-150 ${activeHalo} ${className}`}
    />
  );
}

interface ChannelActionDialogProps {
  channel: IptvChannel;
  isFavorite: boolean;
  accent?: 'red' | 'indigo';
  onPlay: () => void;
  onToggleFavorite: () => void;
  onRemoveRecent?: () => void;
  onRemoveFrequent?: () => void;
  onHide?: () => void;
  onDismiss: () => void;
}

export function ChannelActionDialog({
  channel,
  isFavorite,
  accent = 'red',
  onPlay,
  onToggleFavorite,
  onRemoveRecent,
  onRemoveFrequent,
  onHide,
  onDismiss,
}: ChannelActionDialogProps) {
  const firstBtnRef = useRef<HTMLButtonElement | null>(null);
  const listRef = useRef<HTMLDivElement | null>(null);
  const openedAtRef = useRef(Date.now());
  const canAct = () => Date.now() - openedAtRef.current > 240;

  useEffect(() => {
    openedAtRef.current = Date.now();
    const id = window.setTimeout(() => {
      firstBtnRef.current?.focus();
    }, 40);
    return () => window.clearTimeout(id);
  }, [channel.id]);

  const handleKeyDown = (e: KeyboardEvent<HTMLDivElement>) => {
    if (e.key === 'Escape' || e.key === 'Backspace') {
      e.preventDefault();
      e.stopPropagation();
      onDismiss();
      return;
    }
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault();
      e.stopPropagation();
      const buttons = Array.from(
        listRef.current?.querySelectorAll<HTMLButtonElement>('button:not(:disabled)') ?? []
      );
      if (buttons.length === 0) return;
      const idx = buttons.indexOf(document.activeElement as HTMLButtonElement);
      const nextIdx =
        e.key === 'ArrowDown'
          ? (idx + 1 + buttons.length) % buttons.length
          : (idx - 1 + buttons.length) % buttons.length;
      buttons[nextIdx]?.focus();
    }
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={`${channel.name} options`}
      onKeyDown={handleKeyDown}
      onClick={() => {
        if (canAct()) onDismiss();
      }}
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/22 p-4 backdrop-blur-[2px]"
    >
      <div
        ref={listRef}
        onClick={(e) => e.stopPropagation()}
        className="w-full max-w-[360px] rounded-2xl border-[1.5px] border-white/25 bg-[#191414]/52 p-5 shadow-2xl backdrop-blur-md"
      >
        <div className="mb-3 space-y-0.5">
          <h3 className="truncate font-display text-[17px] font-bold text-[#f5f5f7]">
            {channel.name}
          </h3>
          <p className="truncate text-xs text-[#b4b4be]">
            {channel.playlistName} · {channel.category}
          </p>
        </div>

        <div className="flex flex-col gap-2.5">
          <TvActionButton
            ref={firstBtnRef}
            label="Play Now"
            primary
            accent={accent}
            leadingIcon={<Play className="h-3.5 w-3.5 fill-current" />}
            onClick={() => {
              if (!canAct()) return;
              onPlay();
              onDismiss();
            }}
            className="w-full"
          />

          <TvActionButton
            label={isFavorite ? 'Remove from Favorites' : 'Move to Favorites'}
            translucent
            leadingIcon={
              <Star
                className={`h-3.5 w-3.5 ${isFavorite ? 'fill-amber-400 text-amber-400' : ''}`}
              />
            }
            onClick={() => {
              if (!canAct()) return;
              onToggleFavorite();
              onDismiss();
            }}
            className="w-full"
          />

          {onRemoveRecent && (
            <TvActionButton
              label="Remove from Recently Watched"
              translucent
              onClick={() => {
                if (!canAct()) return;
                onRemoveRecent();
                onDismiss();
              }}
              className="w-full"
            />
          )}

          {onRemoveFrequent && (
            <TvActionButton
              label="Remove from Frequently Watched"
              translucent
              onClick={() => {
                if (!canAct()) return;
                onRemoveFrequent();
                onDismiss();
              }}
              className="w-full"
            />
          )}

          {onHide && (
            <TvActionButton
              label="Hide Channel"
              translucent
              leadingIcon={<EyeOff className="h-3.5 w-3.5" />}
              onClick={() => {
                if (!canAct()) return;
                onHide();
                onDismiss();
              }}
              className="w-full"
            />
          )}

          <TvActionButton
            label="Cancel"
            translucent
            onClick={() => {
              if (canAct()) onDismiss();
            }}
            className="w-full"
          />
        </div>
      </div>
    </div>
  );
}

interface ScanProgressBannerProps {
  label: string;
  checked: number;
  total: number;
  accent?: 'red' | 'indigo';
  onCancel: () => void;
  onCancelFocusChange?: (focused: boolean) => void;
}

export function ScanProgressBanner({
  label,
  checked,
  total,
  accent = 'red',
  onCancel,
  onCancelFocusChange,
}: ScanProgressBannerProps) {
  const pct = total > 0 ? Math.max(3, Math.min(100, (checked / total) * 100)) : 8;
  return (
    <div className="rounded-[10px] border border-white/8 bg-[#141418] px-3.5 py-2.5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <span className="text-xs font-medium text-[#f5f5f7]">{label}</span>
        <div className="flex items-center gap-3">
          <span className="text-xs text-[#b4b4be] tabular-nums">
            {checked} / {total}
          </span>
          <TvActionButton
            label="Stop"
            compact
            onClick={onCancel}
            onFocus={() => onCancelFocusChange?.(true)}
            onBlur={() => onCancelFocusChange?.(false)}
          />
        </div>
      </div>
      <div className="mt-2 h-1 overflow-hidden rounded-full bg-white/12">
        <div
          className={`h-full transition-all duration-200 ${
            accent === 'indigo' ? 'bg-[#818cf8]' : 'bg-[#e50914]'
          }`}
          style={{ width: `${pct}%` }}
        />
      </div>
    </div>
  );
}

interface EmptyNoticeCardProps {
  title: string;
  message: string;
  actionLabel?: string;
  actionFocusKey?: string;
  onAction?: () => void;
  accent?: 'red' | 'indigo';
}

export function EmptyNoticeCard({
  title,
  message,
  actionLabel,
  actionFocusKey,
  onAction,
  accent = 'red',
}: EmptyNoticeCardProps) {
  return (
    <div className="flex flex-col items-center gap-2 rounded-xl border border-white/6 bg-[#141418] px-7 py-7 text-center">
      <h3 className="font-display text-base font-semibold text-[#f5f5f7]">{title}</h3>
      <p className="max-w-lg text-[13px] text-[#b4b4be]">{message}</p>
      {actionLabel && onAction && (
        <div className="pt-1">
          <TvActionButton
            label={actionLabel}
            primary
            accent={accent}
            dataFocusKey={actionFocusKey}
            onClick={onAction}
          />
        </div>
      )}
    </div>
  );
}
