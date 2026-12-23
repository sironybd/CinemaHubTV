import { useEffect, useMemo, useState } from 'react';
import {
  Clock,
  Lock,
  LogOut,
  Search,
  ShieldCheck,
  Star,
  Trash2,
  User,
} from 'lucide-react';
import { ChannelCard } from './ChannelCard';
import { PlaylistsView } from './PlaylistsView';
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
  onAddUrl: (payload: { name: string; url: string; epgUrl?: string }) => Promise<{ ok: boolean; error?: string }>;
  onAddFile: (payload: { name: string; fileName: string; rawText: string; epgUrl?: string }) => Promise<{ ok: boolean; error?: string; count?: number }>;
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
  { value: 7, label: '7 days' },
  { value: 14, label: '14 days' },
  { value: 30, label: '30 days' },
  { value: 60, label: '60 days' },
  { value: 90, label: '90 days' },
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

  const gridClass =
    thumbnailSize === 'small'
      ? 'grid grid-cols-2 gap-x-3 gap-y-4 sm:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5 2xl:grid-cols-6'
      : 'grid grid-cols-1 gap-x-4 gap-y-6 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4';

  const daysUntilAutoDelete =
    autoDeleteDays > 0 && lastUsedAt > 0
      ? Math.max(0, Math.ceil((lastUsedAt + autoDeleteDays * 86_400_000 - nowTick) / 86_400_000))
      : null;

  // PIN gate shown ONLY if the user configured an optional PIN for this profile
  if (pinSet && !unlocked) {
    return (
      <div className="mx-auto flex max-w-md flex-col items-center rounded-2xl bg-[#13131b] p-8 text-center ring-1 ring-indigo-400/20">
        <div className="flex h-12 w-12 items-center justify-center rounded-full bg-indigo-500/20 text-indigo-300">
          <Lock className="h-6 w-6" />
        </div>
        <h1 className="font-display mt-4 text-xl font-bold text-white">{profileName} Locked</h1>
        <p className="mt-1 text-sm text-[#a6a6b2]">
          Enter your PIN to open this separate profile.
        </p>

        <form
          onSubmit={async (e) => {
            e.preventDefault();
            setPinError('');
            const ok = await onVerifyPin(pinInput);
            if (!ok) {
              setPinError('Incorrect PIN. Try again.');
              setPinInput('');
            }
          }}
          className="mt-6 flex w-full flex-col gap-3"
        >
          <input
            type="password"
            inputMode="numeric"
            autoFocus
            value={pinInput}
            onChange={(e) => setPinInput(e.target.value)}
            placeholder="Enter PIN"
            className="w-full rounded-lg bg-[#0a0a10] px-4 py-2.5 text-center text-base tracking-widest text-white outline-none ring-1 ring-white/15 focus:ring-indigo-400"
          />
          {pinError && <p className="text-xs text-red-300">{pinError}</p>}
          <div className="flex items-center justify-center gap-2">
            <button
              type="submit"
              className="rounded-lg bg-indigo-500 px-5 py-2 text-sm font-semibold text-white hover:bg-indigo-400"
            >
              Unlock
            </button>
            <button
              type="button"
              onClick={onExit}
              className="rounded-lg bg-white/10 px-4 py-2 text-sm text-[#d4d4dc] hover:bg-white/15"
            >
              Back
            </button>
          </div>
        </form>
      </div>
    );
  }

  return (
    <div className="space-y-5">
      {/* Separate profile header bar */}
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl bg-[#13131b] px-4 py-3 ring-1 ring-indigo-400/25">
        <div className="flex items-center gap-3">
          <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-indigo-500/20 text-indigo-300">
            <User className="h-5 w-5" />
          </div>
          <div>
            <h1 className="font-display text-base font-bold text-white">{profileName}</h1>
            <p className="text-xs text-[#a6a6b2]">
              Separate profile · Kept apart from your main Home, Favorites, and search
              {daysUntilAutoDelete !== null && ` · Auto-deletes in ${daysUntilAutoDelete}d if unused`}
            </p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          {pinSet && (
            <button
              type="button"
              onClick={onLock}
              className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-white/10 px-3 py-1.5 text-xs font-medium text-white hover:bg-white/15"
            >
              <Lock className="h-3.5 w-3.5" />
              Lock
            </button>
          )}
          <button
            type="button"
            onClick={onExit}
            className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-indigo-500 px-3 py-1.5 text-xs font-semibold text-white hover:bg-indigo-400"
          >
            <LogOut className="h-3.5 w-3.5" />
            Switch to Main
          </button>
        </div>
      </div>

      {/* Sub-navigation */}
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-white/10">
        <nav className="flex items-center gap-5 overflow-x-auto">
          {(
            [
              { key: 'home', label: `Working (${workingChannels.length})` },
              { key: 'favorites', label: `Favorites (${favoriteChannels.length})` },
              { key: 'playlists', label: `Playlists (${playlists.length})` },
              { key: 'settings', label: 'Profile Settings' },
            ] as Array<{ key: ProfileTab; label: string }>
          ).map((item) => (
            <button
              key={item.key}
              type="button"
              onClick={() => setTab(item.key)}
              className={`whitespace-nowrap border-b-2 pb-2.5 text-sm font-medium tabular-nums transition-colors ${
                tab === item.key
                  ? 'border-indigo-400 text-white'
                  : 'border-transparent text-[#9b9ba8] hover:text-white'
              }`}
            >
              {item.label}
            </button>
          ))}
        </nav>

        {tab === 'home' && (
          <div className="relative mb-2 w-full sm:w-64">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-[#9b9ba8]" />
            <input
              type="search"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder={`Search ${profileName}...`}
              className="w-full rounded-lg bg-[#13131b] py-1.5 pl-8 pr-3 text-xs text-white outline-none ring-1 ring-white/10 focus:ring-indigo-400"
            />
          </div>
        )}
      </div>

      {scanProgress.active && (
        <div className="rounded-lg bg-[#13131b] px-4 py-2.5 ring-1 ring-indigo-400/20">
          <div className="flex items-center justify-between text-xs text-[#d4d4dc]">
            <span>{scanProgress.label}</span>
            <span className="tabular-nums">
              {scanProgress.checked} / {scanProgress.total}
            </span>
          </div>
          <div className="mt-1.5 h-1 overflow-hidden rounded-full bg-white/10">
            <div
              className="h-full bg-indigo-400 transition-all"
              style={{
                width: `${scanProgress.total > 0 ? (scanProgress.checked / scanProgress.total) * 100 : 8}%`,
              }}
            />
          </div>
        </div>
      )}

      {tab === 'home' && (
        <>
          {filteredWorking.length === 0 ? (
            <div className="rounded-xl bg-[#13131b] px-6 py-12 text-center ring-1 ring-white/5">
              <User className="mx-auto h-8 w-8 text-indigo-300/60" />
              <p className="mt-3 text-sm font-semibold text-white">
                {playlists.length === 0
                  ? `No playlists in ${profileName} yet`
                  : `No working channels found in ${profileName}`}
              </p>
              <p className="mt-1 text-xs text-[#9b9ba8]">
                {playlists.length === 0
                  ? 'Add an M3U link or upload a local playlist file inside the Playlists tab.'
                  : 'Check the Playlists tab to inspect offline streams or rescan your links.'}
              </p>
              <button
                type="button"
                onClick={() => setTab('playlists')}
                className="mt-4 rounded-lg bg-indigo-500 px-4 py-2 text-xs font-semibold text-white hover:bg-indigo-400"
              >
                Manage playlists
              </button>
            </div>
          ) : (
            <div className={gridClass}>
              {filteredWorking.map((ch) => (
                <ChannelCard
                  key={ch.id}
                  channel={ch}
                  isFavorite={favorites.has(ch.id)}
                  epgMap={epgMap}
                  nowTick={nowTick}
                  size={thumbnailSize}
                  incognito
                  onWatch={onWatchChannel}
                  onToggleFavorite={onToggleFavorite}
                />
              ))}
            </div>
          )}
        </>
      )}

      {tab === 'favorites' && (
        <>
          {favoriteChannels.length === 0 ? (
            <div className="rounded-xl bg-[#13131b] px-6 py-12 text-center ring-1 ring-white/5">
              <Star className="mx-auto h-8 w-8 text-white/30" />
              <p className="mt-3 text-sm font-semibold text-white">No favorites in {profileName} yet</p>
              <p className="mt-1 text-xs text-[#9b9ba8]">
                Star any channel inside {profileName} to keep it pinned here.
              </p>
            </div>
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
                  onWatch={onWatchChannel}
                  onToggleFavorite={onToggleFavorite}
                />
              ))}
            </div>
          )}
        </>
      )}

      {tab === 'playlists' && (
        <PlaylistsView
          scope="incognito"
          profileLabel={profileName}
          playlists={playlists}
          channels={channels}
          hiddenChannels={hiddenChannels}
          favorites={favorites}
          scanProgress={scanProgress}
          onAddUrl={onAddUrl}
          onAddFile={onAddFile}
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
        <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
          {/* Rename Profile */}
          <div className="space-y-3 rounded-xl bg-[#13131b] p-5 ring-1 ring-white/5">
            <div className="flex items-center gap-2 text-white">
              <User className="h-5 w-5 text-indigo-300" />
              <h2 className="text-sm font-semibold">Profile name</h2>
            </div>
            <p className="text-xs leading-relaxed text-[#a6a6b2]">
              Change the label shown in the sidebar and header for this profile.
            </p>
            <form
              onSubmit={(e) => {
                e.preventDefault();
                if (!nameInput.trim()) return;
                onRenameProfile(nameInput.trim());
                setNameSavedMsg('Name saved.');
              }}
              className="flex flex-wrap items-center gap-2"
            >
              <input
                type="text"
                value={nameInput}
                onChange={(e) => setNameInput(e.target.value)}
                placeholder="Profile 2"
                maxLength={28}
                className="min-w-0 flex-1 rounded-lg bg-[#0a0a10] px-3 py-2 text-sm text-white outline-none ring-1 ring-white/10 focus:ring-indigo-400"
              />
              <button
                type="submit"
                className="whitespace-nowrap rounded-lg bg-indigo-500 px-3.5 py-2 text-xs font-semibold text-white hover:bg-indigo-400"
              >
                Save name
              </button>
            </form>
            {nameSavedMsg && <p className="text-xs text-indigo-300">{nameSavedMsg}</p>}
          </div>

          {/* Optional PIN Lock */}
          <div className="space-y-3 rounded-xl bg-[#13131b] p-5 ring-1 ring-white/5">
            <div className="flex items-center gap-2 text-white">
              <ShieldCheck className="h-5 w-5 text-indigo-300" />
              <h2 className="text-sm font-semibold">Optional PIN lock</h2>
            </div>
            <p className="text-xs leading-relaxed text-[#a6a6b2]">
              Protect this profile with a local PIN stored as a SHA-256 hash on this device.
            </p>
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
              className="flex flex-wrap items-center gap-2"
            >
              <input
                type="password"
                value={newPin}
                onChange={(e) => setNewPin(e.target.value)}
                placeholder={pinSet ? 'Enter new PIN' : 'Create PIN (min 4 chars)'}
                className="min-w-0 flex-1 rounded-lg bg-[#0a0a10] px-3 py-2 text-sm text-white outline-none ring-1 ring-white/10 focus:ring-indigo-400"
              />
              <button
                type="submit"
                className="whitespace-nowrap rounded-lg bg-indigo-500 px-3.5 py-2 text-xs font-semibold text-white hover:bg-indigo-400"
              >
                {pinSet ? 'Update PIN' : 'Set PIN'}
              </button>
              {pinSet && (
                <button
                  type="button"
                  onClick={async () => {
                    await onSetPin(null);
                    setPinSavedMsg('PIN removed.');
                  }}
                  className="whitespace-nowrap rounded-lg bg-white/10 px-3 py-2 text-xs text-[#d4d4dc] hover:bg-white/15"
                >
                  Remove PIN
                </button>
              )}
            </form>
            {pinSavedMsg && <p className="text-xs text-indigo-300">{pinSavedMsg}</p>}
          </div>

          {/* Auto-delete after inactivity */}
          <div className="space-y-3 rounded-xl bg-[#13131b] p-5 ring-1 ring-white/5 md:col-span-2">
            <div className="flex items-center gap-2 text-white">
              <Clock className="h-5 w-5 text-indigo-300" />
              <h2 className="text-sm font-semibold">Auto-delete when unused</h2>
            </div>
            <p className="text-xs leading-relaxed text-[#a6a6b2]">
              Automatically remove {profileName} and all of its playlists, channels, favorites, and PIN if you do not open it for the selected number of days.
            </p>
            <div className="flex flex-wrap gap-2">
              {AUTO_DELETE_OPTIONS.map((opt) => {
                const active = autoDeleteDays === opt.value;
                return (
                  <button
                    key={opt.value}
                    type="button"
                    onClick={() => onSetAutoDeleteDays(opt.value)}
                    className={`whitespace-nowrap rounded-lg px-3.5 py-2 text-xs font-semibold ring-1 transition-colors ${
                      active
                        ? 'bg-indigo-500 text-white ring-indigo-500'
                        : 'bg-[#0a0a10] text-[#d4d4dc] ring-white/10 hover:bg-white/8'
                    }`}
                  >
                    {opt.label}
                  </button>
                );
              })}
            </div>
          </div>

          {/* Easy clear or delete profile */}
          <div className="space-y-3 rounded-xl bg-[#13131b] p-5 ring-1 ring-white/5 md:col-span-2">
            <div className="flex items-center gap-2 text-white">
              <Trash2 className="h-5 w-5 text-red-300" />
              <h2 className="text-sm font-semibold">Clear or delete profile</h2>
            </div>
            <p className="text-xs leading-relaxed text-[#a6a6b2]">
              Clear keeps the empty profile, while Delete removes {profileName} completely from the sidebar and erases all its data. Your main profile stays untouched.
            </p>
            <div className="flex flex-wrap items-center gap-2.5">
              {confirmClear ? (
                <>
                  <button
                    type="button"
                    onClick={() => {
                      onClearAll();
                      setConfirmClear(false);
                    }}
                    className="rounded-lg bg-amber-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-amber-500"
                  >
                    Confirm clear data
                  </button>
                  <button
                    type="button"
                    onClick={() => setConfirmClear(false)}
                    className="rounded-lg bg-white/10 px-3 py-2 text-xs text-[#d4d4dc] hover:bg-white/15"
                  >
                    Cancel
                  </button>
                </>
              ) : (
                <button
                  type="button"
                  onClick={() => setConfirmClear(true)}
                  className="rounded-lg bg-white/10 px-3.5 py-2 text-xs font-semibold text-white hover:bg-white/16"
                >
                  Clear playlists &amp; history
                </button>
              )}

              {confirmDelete ? (
                <>
                  <button
                    type="button"
                    onClick={() => {
                      setConfirmDelete(false);
                      onDeleteProfile();
                    }}
                    className="rounded-lg bg-red-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-red-500"
                  >
                    Confirm delete {profileName}
                  </button>
                  <button
                    type="button"
                    onClick={() => setConfirmDelete(false)}
                    className="rounded-lg bg-white/10 px-3 py-2 text-xs text-[#d4d4dc] hover:bg-white/15"
                  >
                    Cancel
                  </button>
                </>
              ) : (
                <button
                  type="button"
                  onClick={() => setConfirmDelete(true)}
                  className="rounded-lg bg-red-500/15 px-3.5 py-2 text-xs font-semibold text-red-300 ring-1 ring-red-500/30 hover:bg-red-500/25"
                >
                  Delete {profileName}
                </button>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
