import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { ChannelCard } from './ChannelCard';
import { PlaylistsView } from './PlaylistsView';
import {
  ChannelActionDialog,
  EmptyNoticeCard,
  ScanProgressBanner,
  TvActionButton,
  TvFilterChip,
  TvTextField,
} from './TvControls';
import type { AutoDeleteDays, EpgMap, IptvChannel, IptvPlaylist, ScanProgress, ThumbnailSize } from '../types/iptv';

interface IncognitoViewProps {
  profileName: string;
  autoDeleteDays: AutoDeleteDays;
  lastUsedAt: number;
  playlists: IptvPlaylist[];
  channels: IptvChannel[];
  workingChannels: IptvChannel[];
  favoriteChannels: IptvChannel[];
  hiddenChannels?: IptvChannel[];
  favorites: Set<string>;
  epgMap: EpgMap;
  scanProgress: ScanProgress;
  nowTick: number;
  thumbnailSize?: ThumbnailSize;
  pinSet: boolean;
  unlocked: boolean;
  onVerifyPin: (pin: string) => Promise<boolean>;
  onSetPin: (pin: string | null) => Promise<void>;
  onLock: () => void;
  onExit: () => void;
  onClearAll: () => void;
  onRenameProfile: (name: string) => void;
  onSetAutoDeleteDays: (days: AutoDeleteDays) => void;
  onDeleteProfile: () => void;
  onAddUrl: (payload: { name: string; url: string; epgUrl?: string }) => Promise<{ ok: boolean; error?: string; addedCount?: number; skippedCount?: number }>;
  onAddFile: (payload: { name: string; fileName: string; rawText: string; epgUrl?: string }) => Promise<{ ok: boolean; error?: string; count?: number }>;
  onAddFiles?: (items: Array<{ name: string; fileName: string; rawText: string; epgUrl?: string }>) => Promise<{ ok: boolean; error?: string; count?: number; filesAdded?: number; failedFiles?: string[] }>;
  onUpdatePlaylist: (id: string, patch: { name?: string; url?: string; epgUrl?: string; enabled?: boolean }) => void;
  onDeletePlaylist: (id: string) => void;
  onScanPlaylist: (id?: string) => void;
  onCancelScan: () => void;
  onRetestChannel: (channel: IptvChannel) => Promise<void>;
  onWatchChannel: (channel: IptvChannel) => void;
  onToggleFavorite: (channelId: string) => void;
  onUnhideChannel?: (channelId: string) => void;
}

type ProfileTab = 'home' | 'favorites' | 'playlists' | 'settings';

const AUTO_DELETE_OPTIONS: Array<{ value: AutoDeleteDays; label: string }> = [
  { value: 0, label: 'Off' },
  { value: 7, label: '7d' },
  { value: 14, label: '14d' },
  { value: 30, label: '30d' },
  { value: 60, label: '60d' },
  { value: 90, label: '90d' },
];

export function IncognitoView({
  profileName,
  autoDeleteDays,
  lastUsedAt,
  playlists,
  channels,
  workingChannels,
  favoriteChannels,
  hiddenChannels = [],
  favorites,
  epgMap,
  scanProgress,
  nowTick,
  thumbnailSize = 'medium',
  pinSet,
  unlocked,
  onVerifyPin,
  onSetPin,
  onLock,
  onExit,
  onClearAll,
  onRenameProfile,
  onSetAutoDeleteDays,
  onDeleteProfile,
  onAddUrl,
  onAddFile,
  onAddFiles,
  onUpdatePlaylist,
  onDeletePlaylist,
  onScanPlaylist,
  onCancelScan,
  onRetestChannel,
  onWatchChannel,
  onToggleFavorite,
  onUnhideChannel,
}: IncognitoViewProps) {
  const [tab, setTab] = useState<ProfileTab>('home');
  const [query, setQuery] = useState('');
  const [pinInput, setPinInput] = useState('');
  const [pinError, setPinError] = useState('');

  const [nameInput, setNameInput] = useState(profileName);
  const [nameSavedMsg, setNameSavedMsg] = useState('');
  const [newPin, setNewPin] = useState('');
  const [pinSavedMsg, setPinSavedMsg] = useState('');
  const [confirmClear, setConfirmClear] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);

  const [menuTarget, setMenuTarget] = useState<{
    channel: IptvChannel;
    source: 'working' | 'fav';
    orderedIds: string[];
  } | null>(null);

  const prevScanActiveRef = useRef(scanProgress.active);
  const stopFocusedRef = useRef(false);
  const incHeaderRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    const wasActive = prevScanActiveRef.current;
    prevScanActiveRef.current = scanProgress.active;
    if (wasActive && !scanProgress.active && stopFocusedRef.current) {
      stopFocusedRef.current = false;
      window.requestAnimationFrame(() => {
        const firstBtn = incHeaderRef.current?.querySelector<HTMLButtonElement>('button:not([disabled])');
        firstBtn?.focus();
      });
    }
    if (!scanProgress.active) stopFocusedRef.current = false;
  }, [scanProgress.active]);

  useEffect(() => {
    setNameInput(profileName);
  }, [profileName]);

  const filteredWorking = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return workingChannels;
    return workingChannels.filter(
      (c) =>
        c.name.toLowerCase().includes(q) ||
        c.category.toLowerCase().includes(q) ||
        c.playlistName.toLowerCase().includes(q)
    );
  }, [query, workingChannels]);

  const scheduleFocusByKey = useCallback((focusKey: string | null, fallbackKey?: string) => {
    const attempt = () => {
      const tryFocus = (k: string | null | undefined) => {
        if (!k) return false;
        const el = document.querySelector<HTMLElement>(`[data-focus-key="${CSS.escape(k)}"]`);
        if (el) {
          el.focus();
          return true;
        }
        return false;
      };
      if (!tryFocus(focusKey)) {
        tryFocus(fallbackKey);
      }
    };
    window.requestAnimationFrame(() => attempt());
    window.setTimeout(attempt, 45);
  }, []);

  const pickNeighborId = (ids: string[], targetId: string): string | null => {
    const idx = ids.indexOf(targetId);
    if (idx < 0) return ids[0] ?? null;
    return ids[idx + 1] ?? ids[idx - 1] ?? null;
  };

  const gridClass =
    thumbnailSize === 'small'
      ? 'grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4'
      : thumbnailSize === 'large'
      ? 'grid grid-cols-1 gap-5 sm:grid-cols-2'
      : 'grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3';

  const daysUntilAutoDelete =
    autoDeleteDays > 0 && lastUsedAt > 0
      ? Math.max(0, Math.ceil((lastUsedAt + autoDeleteDays * 86_400_000 - nowTick) / 86_400_000))
      : null;

  // PIN gate matching APK IncognitoWorkspaceScreen
  if (pinSet && !unlocked) {
    return (
      <div className="flex min-h-[75vh] items-center justify-center p-8">
        <div className="flex w-full max-w-md flex-col items-center gap-3 rounded-[14px] border border-[#818cf8]/30 bg-[#13131b] p-7 text-center">
          <h1 className="font-display text-xl font-bold text-[#f5f5f7]">{profileName} Locked</h1>
          <p className="text-xs text-[#b4b4be]">
            Enter your PIN to open this separate profile.
          </p>
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              setPinError('');
              const ok = await onVerifyPin(pinInput);
              if (!ok) {
                setPinError('Incorrect PIN.');
                setPinInput('');
              } else {
                setPinInput('');
              }
            }}
            className="mt-1 flex w-full flex-col gap-3"
          >
            <TvTextField
              value={pinInput}
              onValueChange={setPinInput}
              placeholder="Enter PIN"
              type="password"
              accent="indigo"
              className="w-full"
            />
            {pinError && <p className="text-xs text-red-300">{pinError}</p>}
            <div className="flex items-center justify-center gap-2.5">
              <TvActionButton type="submit" label="Unlock" primary accent="indigo" />
              <TvActionButton label="Back" onClick={onExit} />
            </div>
          </form>
        </div>
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-[#0b0b12]">
      {/* Unified top bar: profile info on left, navigation tabs & profile actions organized cleanly on top */}
      <div ref={incHeaderRef} className="pl-6 pr-7 pt-3.5 pb-1">
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-[#818cf8]/30 bg-[#13131b] px-4 py-2.5">
          <div className="min-w-0">
            <div className="flex items-center gap-2">
              <h1 className="font-display text-base font-bold text-[#f5f5f7]">{profileName}</h1>
              <span className="rounded bg-[#818cf8]/15 px-2 py-0.5 text-[10px] font-semibold text-[#a5b4fc]">
                Separate
              </span>
            </div>
            <p className="text-[11px] text-[#b4b4be]">
              Kept apart from Home &amp; search
              {daysUntilAutoDelete !== null && ` · Auto-deletes in ${daysUntilAutoDelete}d`}
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <div className="flex flex-wrap items-center gap-1.5">
              <TvFilterChip
                label={`Working (${workingChannels.length})`}
                selected={tab === 'home'}
                accent="indigo"
                onClick={() => setTab('home')}
              />
              <TvFilterChip
                label={`Favorites (${favoriteChannels.length})`}
                selected={tab === 'favorites'}
                accent="indigo"
                dataFocusKey="inc_tab_fav"
                onClick={() => setTab('favorites')}
              />
              <TvFilterChip
                label={`Playlists (${playlists.length})`}
                selected={tab === 'playlists'}
                accent="indigo"
                onClick={() => setTab('playlists')}
              />
              <TvFilterChip
                label="Profile Settings"
                selected={tab === 'settings'}
                accent="indigo"
                onClick={() => setTab('settings')}
              />
            </div>

            <div className="mx-0.5 hidden h-5 w-px bg-white/15 sm:block" />

            <div className="flex items-center gap-1.5">
              {pinSet && <TvActionButton label="Lock" compact onClick={onLock} />}
              <TvActionButton
                label="Switch to Main"
                primary
                compact
                accent="indigo"
                onClick={onExit}
              />
            </div>
          </div>
        </div>

        {tab === 'home' && workingChannels.length > 0 && (
          <div className="mt-2.5 flex flex-wrap items-center justify-between gap-2">
            <p className="text-xs font-medium text-[#b4b4be] tabular-nums">
              {filteredWorking.length} working channel{filteredWorking.length === 1 ? '' : 's'}
            </p>
            <TvTextField
              value={query}
              onValueChange={setQuery}
              placeholder={`Search ${profileName}...`}
              type="search"
              accent="indigo"
              className="w-full sm:w-64"
            />
          </div>
        )}

        {scanProgress.active && tab !== 'playlists' && (
          <div className="mt-2.5">
            <ScanProgressBanner
              label={scanProgress.label}
              checked={scanProgress.checked}
              total={scanProgress.total}
              accent="indigo"
              onCancel={() => {
                stopFocusedRef.current = true;
                onCancelScan();
              }}
              onCancelFocusChange={(f) => {
                stopFocusedRef.current = f;
              }}
            />
          </div>
        )}
      </div>

      {tab === 'home' && (
        <div className="pl-6 pr-7 py-3.5">
          {filteredWorking.length === 0 ? (
            <EmptyNoticeCard
              title={`No working channels in ${profileName}`}
              message={`Add an M3U link or import a file inside ${profileName} Playlists.`}
              actionLabel="Open Playlists"
              accent="indigo"
              onAction={() => setTab('playlists')}
            />
          ) : (
            <div className={gridClass}>
              {filteredWorking.slice(0, 48).map((ch) => (
                <ChannelCard
                  key={ch.id}
                  channel={ch}
                  isFavorite={favorites.has(ch.id)}
                  epgMap={epgMap}
                  nowTick={nowTick}
                  size={thumbnailSize}
                  incognito
                  focusKey={`inc_home_${ch.id}`}
                  onWatch={onWatchChannel}
                  onToggleFavorite={onToggleFavorite}
                  onOpenMenu={(target) =>
                    setMenuTarget({
                      channel: target,
                      source: 'working',
                      orderedIds: filteredWorking.slice(0, 48).map((c) => c.id),
                    })
                  }
                />
              ))}
            </div>
          )}
        </div>
      )}

      {tab === 'favorites' && (
        <div className="pl-6 pr-7 py-3.5">
          {favoriteChannels.length === 0 ? (
            <EmptyNoticeCard
              title={`No favorites in ${profileName} yet`}
              message={`Hold OK or right-click channels inside ${profileName} to pin them here.`}
              accent="indigo"
            />
          ) : (
            <div className={gridClass}>
              {favoriteChannels.map((ch) => (
                <ChannelCard
                  key={ch.id}
                  channel={ch}
                  isFavorite
                  epgMap={epgMap}
                  nowTick={nowTick}
                  size={thumbnailSize}
                  incognito
                  focusKey={`inc_fav_${ch.id}`}
                  onWatch={onWatchChannel}
                  onToggleFavorite={onToggleFavorite}
                  onOpenMenu={(target) =>
                    setMenuTarget({
                      channel: target,
                      source: 'fav',
                      orderedIds: favoriteChannels.map((c) => c.id),
                    })
                  }
                />
              ))}
            </div>
          )}
        </div>
      )}

      {tab === 'playlists' && (
        <PlaylistsView
          scope="incognito"
          profileLabel={profileName}
          embeddedInProfile
          playlists={playlists}
          channels={channels}
          hiddenChannels={hiddenChannels}
          favorites={favorites}
          scanProgress={scanProgress}
          onAddUrl={onAddUrl}
          onAddFile={onAddFile}
          onAddFiles={onAddFiles}
          onUpdatePlaylist={onUpdatePlaylist}
          onDeletePlaylist={onDeletePlaylist}
          onScanPlaylist={onScanPlaylist}
          onCancelScan={onCancelScan}
          onRetestChannel={onRetestChannel}
          onWatchChannel={onWatchChannel}
          onToggleFavorite={onToggleFavorite}
          onUnhideChannel={onUnhideChannel}
        />
      )}

      {tab === 'settings' && (
        <div className="space-y-3 pl-6 pr-7 py-4">
          <div className="space-y-2.5 rounded-xl border border-white/8 bg-[#13131b] p-4">
            <h2 className="text-[15px] font-semibold text-[#f5f5f7]">Profile Name</h2>
            <form
              onSubmit={(e) => {
                e.preventDefault();
                if (!nameInput.trim()) return;
                onRenameProfile(nameInput.trim());
                setNameSavedMsg('Name saved.');
              }}
              className="flex flex-wrap items-center gap-2"
            >
              <TvTextField
                value={nameInput}
                onValueChange={setNameInput}
                placeholder="Profile 2"
                maxLength={28}
                accent="indigo"
                className="min-w-0 flex-1"
              />
              <TvActionButton type="submit" label="Save Name" primary accent="indigo" />
            </form>
            {nameSavedMsg && <p className="text-xs text-indigo-300">{nameSavedMsg}</p>}
          </div>

          <div className="space-y-2.5 rounded-xl border border-white/8 bg-[#13131b] p-4">
            <h2 className="text-[15px] font-semibold text-[#f5f5f7]">Optional PIN Lock</h2>
            <form
              onSubmit={async (e) => {
                e.preventDefault();
                if (newPin.trim().length < 4) {
                  setPinSavedMsg('Use at least 4 digits or characters.');
                  return;
                }
                await onSetPin(newPin.trim());
                setNewPin('');
                setPinSavedMsg('PIN updated.');
              }}
              className="space-y-2.5"
            >
              <TvTextField
                value={newPin}
                onValueChange={setNewPin}
                placeholder="Enter 4+ digit PIN"
                type="password"
                accent="indigo"
                className="w-full"
              />
              <div className="flex flex-wrap items-center gap-2">
                <TvActionButton
                  type="submit"
                  label={pinSet ? 'Update PIN' : 'Set PIN'}
                  primary
                  accent="indigo"
                />
                {pinSet && (
                  <TvActionButton
                    label="Remove PIN"
                    onClick={async () => {
                      await onSetPin(null);
                      setPinSavedMsg('PIN removed.');
                    }}
                  />
                )}
              </div>
            </form>
            {pinSavedMsg && <p className="text-xs text-indigo-300">{pinSavedMsg}</p>}
          </div>

          <div className="space-y-2.5 rounded-xl border border-white/8 bg-[#13131b] p-4">
            <h2 className="text-[15px] font-semibold text-[#f5f5f7]">Auto-delete if unused</h2>
            <p className="text-xs text-[#b4b4be]">
              Automatically removes {profileName} and all its data if not opened for the chosen number of days.
            </p>
            <div className="flex flex-wrap gap-2">
              {AUTO_DELETE_OPTIONS.map((opt) => (
                <TvActionButton
                  key={opt.value}
                  label={opt.label}
                  primary={autoDeleteDays === opt.value}
                  accent="indigo"
                  compact
                  onClick={() => onSetAutoDeleteDays(opt.value)}
                />
              ))}
            </div>
          </div>

          <div className="space-y-2.5 rounded-xl border border-white/8 bg-[#13131b] p-4">
            <h2 className="text-[15px] font-semibold text-[#f5f5f7]">Clear or Delete Profile</h2>
            <p className="text-xs text-[#b4b4be]">
              Clear erases playlists and favorites; Delete removes {profileName} completely from the sidebar.
            </p>
            <div className="flex flex-wrap items-center gap-2">
              {confirmClear ? (
                <>
                  <TvActionButton
                    label="Confirm Clear"
                    primary
                    accent="amber"
                    onClick={() => {
                      setConfirmClear(false);
                      onClearAll();
                    }}
                  />
                  <TvActionButton label="Cancel" onClick={() => setConfirmClear(false)} />
                </>
              ) : (
                <TvActionButton label="Clear Data" onClick={() => setConfirmClear(true)} />
              )}

              {confirmDelete ? (
                <>
                  <TvActionButton
                    label="Confirm Delete"
                    primary
                    accent="danger"
                    onClick={() => {
                      setConfirmDelete(false);
                      onDeleteProfile();
                    }}
                  />
                  <TvActionButton label="Cancel" onClick={() => setConfirmDelete(false)} />
                </>
              ) : (
                <TvActionButton
                  label={`Delete ${profileName}`}
                  primary
                  accent="danger"
                  onClick={() => setConfirmDelete(true)}
                />
              )}
            </div>
          </div>
        </div>
      )}

      {menuTarget && (
        <ChannelActionDialog
          channel={menuTarget.channel}
          isFavorite={favorites.has(menuTarget.channel.id)}
          accent="indigo"
          onPlay={() => onWatchChannel(menuTarget.channel)}
          onToggleFavorite={() => {
            const ch = menuTarget.channel;
            const wasFav = favorites.has(ch.id);
            onToggleFavorite(ch.id);
            const prefix = menuTarget.source === 'fav' ? 'inc_fav_' : 'inc_home_';
            if (menuTarget.source === 'fav' && wasFav) {
              const next = pickNeighborId(menuTarget.orderedIds, ch.id);
              scheduleFocusByKey(next ? `${prefix}${next}` : null, 'inc_tab_fav');
            } else {
              scheduleFocusByKey(`${prefix}${ch.id}`, 'inc_tab_fav');
            }
          }}
          onDismiss={() => setMenuTarget(null)}
        />
      )}
    </div>
  );
}
