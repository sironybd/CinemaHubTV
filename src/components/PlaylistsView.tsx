import { useMemo, useRef, useState } from 'react';
import {
  Check,
  Edit3,
  FileUp,
  Globe,
  Link2,
  Play,
  Plus,
  RefreshCw,
  RotateCcw,
  Search,
  Star,
  Trash2,
  X,
} from 'lucide-react';
import type { IptvChannel, IptvPlaylist, PlaylistScope, ScanProgress } from '../types/iptv';

interface PlaylistsViewProps {
  scope: PlaylistScope;
  playlists: IptvPlaylist[];
  channels: IptvChannel[];
  hiddenChannels?: IptvChannel[];
  favorites: Set<string>;
  scanProgress: ScanProgress;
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
  onResetDefaults?: () => void;
  profileLabel?: string;
}

type ChannelTab = 'all' | 'working' | 'offline' | 'restricted' | 'hidden';

export function PlaylistsView({
  scope,
  playlists,
  channels,
  hiddenChannels = [],
  favorites,
  scanProgress,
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
  onResetDefaults,
  profileLabel,
}: PlaylistsViewProps) {
  const incognito = scope === 'incognito';
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const [addMode, setAddMode] = useState<'url' | 'file' | null>(null);
  const [newName, setNewName] = useState('');
  const [newUrl, setNewUrl] = useState('');
  const [newEpgUrl, setNewEpgUrl] = useState('');
  const [formMsg, setFormMsg] = useState<{ type: 'error' | 'ok'; text: string } | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const [editingId, setEditingId] = useState<string | null>(null);
  const [editName, setEditName] = useState('');
  const [editUrl, setEditUrl] = useState('');
  const [editEpg, setEditEpg] = useState('');

  const [channelTab, setChannelTab] = useState<ChannelTab>('offline');
  const [selectedPlaylistFilter, setSelectedPlaylistFilter] = useState<string>('all');
  const [channelSearch, setChannelSearch] = useState('');
  const [retestingId, setRetestingId] = useState<string | null>(null);

  const accentBtn = incognito
    ? 'bg-indigo-500 hover:bg-indigo-400 text-white'
    : 'bg-[#e50914] hover:bg-[#cc0812] text-white';

  const handleSubmitUrl = async (e: React.FormEvent) => {
    e.preventDefault();
    setFormMsg(null);
    setSubmitting(true);
    const res = await onAddUrl({ name: newName, url: newUrl, epgUrl: newEpgUrl });
    setSubmitting(false);
    if (!res.ok) {
      setFormMsg({ type: 'error', text: res.error ?? 'Could not add playlist.' });
      return;
    }
    setNewName('');
    setNewUrl('');
    setNewEpgUrl('');
    setAddMode(null);
    setFormMsg({ type: 'ok', text: 'Playlist added and scanning for working channels.' });
  };

  const handleFileChange = async (file: File | undefined) => {
    if (!file) return;
    setFormMsg(null);
    if (file.size > 5 * 1024 * 1024) {
      setFormMsg({ type: 'error', text: 'Playlist file must be smaller than 5 MB.' });
      return;
    }
    setSubmitting(true);
    try {
      const rawText = await file.text();
      const res = await onAddFile({
        name: newName || file.name.replace(/\.(m3u8?|txt)$/i, ''),
        fileName: file.name,
        rawText,
        epgUrl: newEpgUrl,
      });
      if (!res.ok) {
        setFormMsg({ type: 'error', text: res.error ?? 'Could not import file.' });
      } else {
        setNewName('');
        setNewEpgUrl('');
        setAddMode(null);
        setFormMsg({
          type: 'ok',
          text: `Imported ${res.count ?? 0} channels from ${file.name}. Scanning streams now.`,
        });
      }
    } catch {
      setFormMsg({ type: 'error', text: 'Failed to read selected file.' });
    } finally {
      setSubmitting(false);
      if (fileInputRef.current) fileInputRef.current.value = '';
    }
  };

  const startEdit = (pl: IptvPlaylist) => {
    setEditingId(pl.id);
    setEditName(pl.name);
    setEditUrl(pl.url);
    setEditEpg(pl.epgUrl ?? '');
  };

  const saveEdit = (pl: IptvPlaylist) => {
    onUpdatePlaylist(pl.id, {
      name: editName,
      url: pl.sourceType === 'url' ? editUrl : pl.url,
      epgUrl: editEpg,
    });
    setEditingId(null);
  };

  const hiddenIdSet = useMemo(() => new Set(hiddenChannels.map((c) => c.id)), [hiddenChannels]);

  const allCombinedChannels = useMemo(() => {
    const map = new Map<string, IptvChannel>();
    for (const c of channels) map.set(c.id, c);
    for (const c of hiddenChannels) {
      if (!map.has(c.id)) map.set(c.id, c);
    }
    return Array.from(map.values());
  }, [channels, hiddenChannels]);

  const tabCounts = useMemo(() => {
    const scoped =
      selectedPlaylistFilter === 'all'
        ? channels
        : channels.filter((c) => c.playlistId === selectedPlaylistFilter);
    const hiddenScoped =
      selectedPlaylistFilter === 'all'
        ? hiddenChannels
        : hiddenChannels.filter((c) => c.playlistId === selectedPlaylistFilter);
    const combinedScoped =
      selectedPlaylistFilter === 'all'
        ? allCombinedChannels
        : allCombinedChannels.filter((c) => c.playlistId === selectedPlaylistFilter);
    return {
      all: combinedScoped.length,
      working: scoped.filter((c) => c.status === 'working').length,
      offline: scoped.filter((c) => c.status === 'offline' || c.status === 'untested').length,
      restricted: scoped.filter((c) => c.status === 'restricted').length,
      hidden: hiddenScoped.length,
    };
  }, [channels, hiddenChannels, allCombinedChannels, selectedPlaylistFilter]);

  const trimmedChannelSearch = channelSearch.trim().toLowerCase();

  const filteredChannels = useMemo(() => {
    if (trimmedChannelSearch) {
      const scopedAll =
        selectedPlaylistFilter === 'all'
          ? allCombinedChannels
          : allCombinedChannels.filter((c) => c.playlistId === selectedPlaylistFilter);
      return scopedAll.filter(
        (c) =>
          c.name.toLowerCase().includes(trimmedChannelSearch) ||
          c.category.toLowerCase().includes(trimmedChannelSearch) ||
          c.playlistName.toLowerCase().includes(trimmedChannelSearch) ||
          (c.statusReason?.toLowerCase().includes(trimmedChannelSearch) ?? false)
      );
    }
    if (channelTab === 'all') {
      return selectedPlaylistFilter === 'all'
        ? allCombinedChannels
        : allCombinedChannels.filter((c) => c.playlistId === selectedPlaylistFilter);
    }
    if (channelTab === 'hidden') {
      return selectedPlaylistFilter === 'all'
        ? hiddenChannels
        : hiddenChannels.filter((c) => c.playlistId === selectedPlaylistFilter);
    }
    const scoped =
      selectedPlaylistFilter === 'all'
        ? channels
        : channels.filter((c) => c.playlistId === selectedPlaylistFilter);
    return scoped.filter((c) => {
      if (channelTab === 'working') return c.status === 'working';
      if (channelTab === 'restricted') return c.status === 'restricted';
      return c.status === 'offline' || c.status === 'untested';
    });
  }, [channelTab, channels, hiddenChannels, allCombinedChannels, selectedPlaylistFilter, trimmedChannelSearch]);

  const handleRetest = async (ch: IptvChannel) => {
    setRetestingId(ch.id);
    await onRetestChannel(ch);
    setRetestingId(null);
  };

  return (
    <div className="space-y-6">
      {/* Header & actions */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">
            {incognito ? `${profileLabel || 'Profile 2'} Playlists` : 'Playlists'}
          </h1>
          <p className="mt-1 text-sm text-[#a6a6b2]">
            {incognito
              ? `M3U links and uploaded files here stay strictly inside ${profileLabel || 'Profile 2'}.`
              : 'Manage M3U links or upload files. Only working channels appear on the Home feed.'}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => {
              setAddMode(addMode === 'url' ? null : 'url');
              setFormMsg(null);
            }}
            className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg px-3.5 py-2 text-xs font-semibold transition-colors ${accentBtn}`}
          >
            <Plus className="h-3.5 w-3.5" />
            Add link
          </button>
          <button
            type="button"
            onClick={() => {
              setAddMode(addMode === 'file' ? null : 'file');
              setFormMsg(null);
            }}
            className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-white/10 px-3.5 py-2 text-xs font-semibold text-white transition-colors hover:bg-white/15"
          >
            <FileUp className="h-3.5 w-3.5" />
            Upload M3U
          </button>
          {scanProgress.active ? (
            <button
              type="button"
              onClick={onCancelScan}
              className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-white/10 px-3.5 py-2 text-xs font-semibold text-amber-300 hover:bg-white/15"
            >
              <X className="h-3.5 w-3.5" />
              Stop scan
            </button>
          ) : (
            <button
              type="button"
              onClick={() => onScanPlaylist()}
              className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-white/10 px-3.5 py-2 text-xs font-semibold text-white hover:bg-white/15"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              Scan all
            </button>
          )}
          {!incognito && onResetDefaults && (
            <button
              type="button"
              onClick={onResetDefaults}
              className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg px-3 py-2 text-xs font-medium text-[#a6a6b2] hover:bg-white/8 hover:text-white"
            >
              <RotateCcw className="h-3.5 w-3.5" />
              Reset defaults
            </button>
          )}
        </div>
      </div>

      {/* Feedback notice */}
      {formMsg && (
        <div
          className={`rounded-lg px-4 py-2.5 text-sm ${
            formMsg.type === 'error'
              ? 'bg-red-500/15 text-red-200 ring-1 ring-red-500/30'
              : 'bg-emerald-500/15 text-emerald-200 ring-1 ring-emerald-500/30'
          }`}
        >
          {formMsg.text}
        </div>
      )}

      {/* Add URL Form */}
      {addMode === 'url' && (
        <form
          onSubmit={handleSubmitUrl}
          className="grid grid-cols-1 gap-3 rounded-xl bg-[#141418] p-4 ring-1 ring-white/10 md:grid-cols-2"
        >
          <div className="space-y-1">
            <label className="text-xs font-medium text-[#b4b4be]">Playlist name</label>
            <input
              type="text"
              value={newName}
              onChange={(e) => setNewName(e.target.value)}
              placeholder="e.g. My Sports IPTV"
              className="w-full rounded-lg bg-[#0d0d11] px-3 py-2 text-sm text-white outline-none ring-1 ring-white/10 focus:ring-white/30"
            />
          </div>
          <div className="space-y-1">
            <label className="text-xs font-medium text-[#b4b4be]">EPG XML URL (optional)</label>
            <input
              type="url"
              value={newEpgUrl}
              onChange={(e) => setNewEpgUrl(e.target.value)}
              placeholder="https://example.com/epg.xml.gz"
              className="w-full rounded-lg bg-[#0d0d11] px-3 py-2 text-sm text-white outline-none ring-1 ring-white/10 focus:ring-white/30"
            />
          </div>
          <div className="space-y-1 md:col-span-2">
            <label className="text-xs font-medium text-[#b4b4be]">M3U / M3U8 Playlist Link</label>
            <input
              type="url"
              required
              value={newUrl}
              onChange={(e) => setNewUrl(e.target.value)}
              placeholder="https://raw.githubusercontent.com/.../playlist.m3u"
              className="w-full rounded-lg bg-[#0d0d11] px-3 py-2 text-sm text-white outline-none ring-1 ring-white/10 focus:ring-white/30"
            />
          </div>
          <div className="flex items-center gap-2 md:col-span-2">
            <button
              type="submit"
              disabled={submitting}
              className={`rounded-lg px-4 py-2 text-xs font-semibold ${accentBtn} disabled:opacity-60`}
            >
              {submitting ? 'Adding...' : 'Save & scan playlist'}
            </button>
            <button
              type="button"
              onClick={() => setAddMode(null)}
              className="rounded-lg px-3 py-2 text-xs font-medium text-[#a6a6b2] hover:text-white"
            >
              Cancel
            </button>
          </div>
        </form>
      )}

      {/* Upload File Panel */}
      {addMode === 'file' && (
        <div className="space-y-3 rounded-xl bg-[#141418] p-4 ring-1 ring-white/10">
          <div className="grid grid-cols-1 gap-3 md:grid-cols-2">
            <div className="space-y-1">
              <label className="text-xs font-medium text-[#b4b4be]">Display name (optional)</label>
              <input
                type="text"
                value={newName}
                onChange={(e) => setNewName(e.target.value)}
                placeholder="Defaults to file name"
                className="w-full rounded-lg bg-[#0d0d11] px-3 py-2 text-sm text-white outline-none ring-1 ring-white/10 focus:ring-white/30"
              />
            </div>
            <div className="space-y-1">
              <label className="text-xs font-medium text-[#b4b4be]">EPG XML URL (optional)</label>
              <input
                type="url"
                value={newEpgUrl}
                onChange={(e) => setNewEpgUrl(e.target.value)}
                placeholder="https://example.com/epg.xml"
                className="w-full rounded-lg bg-[#0d0d11] px-3 py-2 text-sm text-white outline-none ring-1 ring-white/10 focus:ring-white/30"
              />
            </div>
          </div>
          <div className="flex flex-wrap items-center gap-3">
            <input
              ref={fileInputRef}
              type="file"
              accept=".m3u,.m3u8,.txt"
              onChange={(e) => void handleFileChange(e.target.files?.[0])}
              className="hidden"
            />
            <button
              type="button"
              disabled={submitting}
              onClick={() => fileInputRef.current?.click()}
              className={`inline-flex items-center gap-2 rounded-lg px-4 py-2 text-xs font-semibold ${accentBtn}`}
            >
              <FileUp className="h-4 w-4" />
              {submitting ? 'Importing...' : 'Choose .m3u / .m3u8 file'}
            </button>
            <span className="text-xs text-[#9b9ba8]">Max 5 MB · up to 3,000 channels per file</span>
          </div>
        </div>
      )}

      {/* Playlists Table */}
      {playlists.length === 0 ? (
        <div className="rounded-xl bg-[#141418] px-6 py-10 text-center ring-1 ring-white/5">
          <Link2 className="mx-auto h-8 w-8 text-white/35" />
          <p className="mt-3 text-sm font-medium text-white">No playlists added yet</p>
          <p className="mt-1 text-xs text-[#9b9ba8]">
            Add an M3U link or upload a local .m3u / .m3u8 file to start scanning.
          </p>
        </div>
      ) : (
        <div className="divide-y divide-white/8 overflow-hidden rounded-xl bg-[#141418] ring-1 ring-white/5">
          {playlists.map((pl) => {
            const isEditing = editingId === pl.id;
            return (
              <div key={pl.id} className="p-4">
                {isEditing ? (
                  <div className="grid grid-cols-1 gap-2.5 md:grid-cols-2">
                    <input
                      type="text"
                      value={editName}
                      onChange={(e) => setEditName(e.target.value)}
                      placeholder="Playlist name"
                      className="rounded-lg bg-[#0d0d11] px-3 py-2 text-sm text-white outline-none ring-1 ring-white/15"
                    />
                    <input
                      type="url"
                      value={editEpg}
                      onChange={(e) => setEditEpg(e.target.value)}
                      placeholder="Custom EPG URL (optional)"
                      className="rounded-lg bg-[#0d0d11] px-3 py-2 text-sm text-white outline-none ring-1 ring-white/15"
                    />
                    {pl.sourceType === 'url' && (
                      <input
                        type="url"
                        value={editUrl}
                        onChange={(e) => setEditUrl(e.target.value)}
                        placeholder="Playlist M3U URL"
                        className="rounded-lg bg-[#0d0d11] px-3 py-2 text-sm text-white outline-none ring-1 ring-white/15 md:col-span-2"
                      />
                    )}
                    <div className="flex items-center gap-2 md:col-span-2">
                      <button
                        type="button"
                        onClick={() => saveEdit(pl)}
                        className={`inline-flex items-center gap-1 rounded-lg px-3 py-1.5 text-xs font-semibold ${accentBtn}`}
                      >
                        <Check className="h-3.5 w-3.5" /> Save
                      </button>
                      <button
                        type="button"
                        onClick={() => setEditingId(null)}
                        className="rounded-lg px-3 py-1.5 text-xs text-[#a6a6b2] hover:text-white"
                      >
                        Cancel
                      </button>
                    </div>
                  </div>
                ) : (
                  <div className="flex flex-wrap items-start justify-between gap-4">
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center gap-2.5">
                        <input
                          type="checkbox"
                          checked={pl.enabled}
                          onChange={(e) => onUpdatePlaylist(pl.id, { enabled: e.target.checked })}
                          aria-label={`Enable ${pl.name}`}
                          className="h-4 w-4 accent-[#e50914]"
                        />
                        <h3 className="truncate text-[15px] font-semibold text-white">{pl.name}</h3>
                        <span className="text-xs text-[#9b9ba8]">
                          {pl.sourceType === 'file' ? 'File' : 'URL'}
                        </span>
                      </div>

                      <p className="mt-1 flex items-center gap-1.5 truncate text-xs text-[#9b9ba8]">
                        <Globe className="h-3.5 w-3.5 shrink-0" />
                        <span className="truncate">{pl.sourceType === 'file' ? pl.fileName : pl.url}</span>
                      </p>

                      <p className="mt-1.5 text-xs text-[#c8c8d2] tabular-nums">
                        <span className="text-emerald-400">{pl.workingCount} working</span>
                        {' · '}
                        <span>{pl.offlineCount} offline</span>
                        {pl.restrictedCount > 0 && ` · ${pl.restrictedCount} LAN/BDIX`}
                        {' · '}
                        <span className="text-[#9b9ba8]">{pl.channelCount} total</span>
                        {(pl.epgUrl || pl.detectedEpgUrls.length > 0) && ' · EPG linked'}
                      </p>

                      {pl.lastError && (
                        <p className="mt-1 text-xs text-red-300">{pl.lastError}</p>
                      )}
                    </div>

                    <div className="flex items-center gap-1">
                      {pl.sourceType === 'url' && (
                        <button
                          type="button"
                          onClick={() => onScanPlaylist(pl.id)}
                          title="Rescan playlist"
                          className="rounded-lg p-2 text-[#b4b4be] hover:bg-white/10 hover:text-white"
                        >
                          <RefreshCw className="h-4 w-4" />
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => startEdit(pl)}
                        title="Edit playlist"
                        className="rounded-lg p-2 text-[#b4b4be] hover:bg-white/10 hover:text-white"
                      >
                        <Edit3 className="h-4 w-4" />
                      </button>
                      <button
                        type="button"
                        onClick={() => onDeletePlaylist(pl.id)}
                        title="Delete playlist"
                        className="rounded-lg p-2 text-[#b4b4be] hover:bg-red-500/20 hover:text-red-300"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

      {/* Channel status inspector & all-channel search (online, offline, LAN, hidden) */}
      <section className="space-y-3 pt-2">
        <div className="flex flex-wrap items-center gap-2.5">
          <div className="relative min-w-[220px] flex-1">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[#8e8e9a]" />
            <input
              type="text"
              value={channelSearch}
              onChange={(e) => setChannelSearch(e.target.value)}
              placeholder="Search all channels (online, offline, LAN, hidden)..."
              aria-label="Search all channels in playlists"
              className="w-full rounded-lg bg-[#141418] py-2 pl-9 pr-9 text-sm text-white placeholder-[#7d7d8a] outline-none ring-1 ring-white/10 transition-shadow duration-200 focus:ring-white/30"
            />
            {channelSearch && (
              <button
                type="button"
                onClick={() => setChannelSearch('')}
                aria-label="Clear playlist search"
                className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded p-0.5 text-[#9b9ba8] hover:bg-white/10 hover:text-white"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            )}
          </div>
          <select
            value={selectedPlaylistFilter}
            onChange={(e) => setSelectedPlaylistFilter(e.target.value)}
            aria-label="Filter by playlist"
            className="rounded-lg bg-[#141418] px-3 py-2 text-xs text-white outline-none ring-1 ring-white/10"
          >
            <option value="all">All playlists</option>
            {playlists.map((pl) => (
              <option key={pl.id} value={pl.id}>
                {pl.name}
              </option>
            ))}
          </select>
        </div>

        {trimmedChannelSearch && (
          <p className="text-xs text-[#9b9ba8] tabular-nums">
            Searching all channels (online, offline, LAN &amp; hidden) · {filteredChannels.length} found
          </p>
        )}

        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-white/10 pb-2">
          <div className="flex items-center gap-5 overflow-x-auto">
            {(
              [
                { key: 'all', label: `All (${tabCounts.all})` },
                { key: 'offline', label: `Non-working (${tabCounts.offline})` },
                { key: 'restricted', label: `LAN / BDIX (${tabCounts.restricted})` },
                { key: 'working', label: `Working (${tabCounts.working})` },
                { key: 'hidden', label: `Hidden (${tabCounts.hidden})` },
              ] as Array<{ key: ChannelTab; label: string }>
            ).map((tab) => {
              const isSelected = !trimmedChannelSearch && channelTab === tab.key;
              return (
                <button
                  key={tab.key}
                  type="button"
                  onClick={() => {
                    setChannelSearch('');
                    setChannelTab(tab.key);
                  }}
                  className={`whitespace-nowrap border-b-2 pb-2 text-sm font-medium tabular-nums transition-colors duration-200 ${
                    isSelected
                      ? incognito
                        ? 'border-indigo-400 text-white'
                        : 'border-[#e50914] text-white'
                      : 'border-transparent text-[#9b9ba8] hover:text-white'
                  }`}
                >
                  {tab.label}
                </button>
              );
            })}
          </div>
        </div>

        {filteredChannels.length === 0 ? (
          <p className="py-8 text-center text-sm text-[#9b9ba8]">
            {trimmedChannelSearch
              ? `No channels matched "${channelSearch}".`
              : 'No channels in this list yet.'}
          </p>
        ) : (
          <div className="divide-y divide-white/5 overflow-hidden rounded-xl bg-[#141418] ring-1 ring-white/5">
            {filteredChannels.slice(0, 150).map((ch) => {
              const isFav = favorites.has(ch.id);
              const isHidden = hiddenIdSet.has(ch.id);
              const statusLabel = isHidden
                ? 'HIDDEN'
                : ch.status === 'working'
                ? 'LIVE'
                : ch.status === 'restricted'
                ? 'LAN'
                : 'OFFLINE';
              const statusClass = isHidden
                ? 'bg-amber-600/90 text-white'
                : ch.status === 'working'
                ? 'bg-emerald-600/90 text-white'
                : ch.status === 'restricted'
                ? 'bg-sky-600/85 text-white'
                : 'bg-white/12 text-[#d4d4dc]';
              return (
                <div
                  key={ch.id}
                  className="flex items-center justify-between gap-3 px-4 py-2.5 transition-colors duration-150 hover:bg-white/[0.04]"
                >
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2">
                      <p className="truncate text-sm font-medium text-white">{ch.name}</p>
                      <span className={`shrink-0 rounded px-1.5 py-0.5 text-[9px] font-bold tracking-wide ${statusClass}`}>
                        {statusLabel}
                      </span>
                    </div>
                    <p className="truncate text-xs text-[#9b9ba8]">
                      {ch.playlistName} · {ch.category}
                      {ch.statusReason && ` · ${ch.statusReason}`}
                      {ch.latencyMs !== null && ` · ${ch.latencyMs}ms`}
                    </p>
                  </div>
                  <div className="flex shrink-0 items-center gap-1">
                    {isHidden && onUnhideChannel ? (
                      <>
                        <button
                          type="button"
                          onClick={() => onUnhideChannel(ch.id)}
                          className="rounded-lg bg-white/10 px-2.5 py-1 text-xs font-medium text-white transition-colors duration-150 hover:bg-white/16"
                        >
                          Restore
                        </button>
                        <button
                          type="button"
                          onClick={() => onWatchChannel(ch)}
                          title="Try playing"
                          className="rounded-lg p-1.5 text-[#b4b4be] hover:bg-white/10 hover:text-white"
                        >
                          <Play className="h-4 w-4" />
                        </button>
                      </>
                    ) : (
                      <>
                        <button
                          type="button"
                          onClick={() => onToggleFavorite(ch.id)}
                          title={isFav ? 'Remove favorite' : 'Star channel'}
                          className={`rounded-lg p-1.5 hover:bg-white/10 ${
                            isFav ? 'text-amber-400' : 'text-[#8e8e9a] hover:text-white'
                          }`}
                        >
                          <Star className={`h-4 w-4 ${isFav ? 'fill-amber-400' : ''}`} />
                        </button>
                        <button
                          type="button"
                          onClick={() => void handleRetest(ch)}
                          disabled={retestingId === ch.id}
                          title="Retest stream"
                          className="rounded-lg p-1.5 text-[#b4b4be] hover:bg-white/10 hover:text-white disabled:opacity-50"
                        >
                          <RefreshCw className={`h-4 w-4 ${retestingId === ch.id ? 'animate-spin' : ''}`} />
                        </button>
                        <button
                          type="button"
                          onClick={() => onWatchChannel(ch)}
                          title="Try playing"
                          className="rounded-lg p-1.5 text-[#b4b4be] hover:bg-white/10 hover:text-white"
                        >
                          <Play className="h-4 w-4" />
                        </button>
                      </>
                    )}
                  </div>
                </div>
              );
            })}
            {filteredChannels.length > 150 && (
              <p className="px-4 py-2.5 text-center text-xs text-[#9b9ba8]">
                Showing first 150 of {filteredChannels.length} channels. Refine your search to see more.
              </p>
            )}
          </div>
        )}
      </section>
    </div>
  );
}
