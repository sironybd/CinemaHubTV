import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  EmptyNoticeCard,
  ScanProgressBanner,
  TvActionButton,
  TvFilterChip,
  TvTextField,
} from './TvControls';
import { extractPlaylistLinks } from '../data/defaultPlaylists';
import type { IptvChannel, IptvPlaylist, PlaylistScope, ScanProgress } from '../types/iptv';

interface AddFilePayload {
  name: string;
  fileName: string;
  rawText: string;
  epgUrl?: string;
}

interface PlaylistsViewProps {
  scope: PlaylistScope;
  playlists: IptvPlaylist[];
  channels: IptvChannel[];
  hiddenChannels?: IptvChannel[];
  favorites: Set<string>;
  scanProgress: ScanProgress;
  onAddUrl: (payload: { name: string; url: string; epgUrl?: string }) => Promise<{ ok: boolean; error?: string; addedCount?: number; skippedCount?: number }>;
  onAddFile: (payload: AddFilePayload) => Promise<{ ok: boolean; error?: string; count?: number }>;
  onAddFiles?: (items: AddFilePayload[]) => Promise<{ ok: boolean; error?: string; count?: number; filesAdded?: number; failedFiles?: string[] }>;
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
  embeddedInProfile?: boolean;
}

type ChannelTab = 'all' | 'offline' | 'restricted' | 'working' | 'hidden';

export function PlaylistsView({
  scope,
  playlists,
  channels,
  hiddenChannels = [],
  favorites,
  scanProgress,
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
  onResetDefaults,
  profileLabel,
  embeddedInProfile = false,
}: PlaylistsViewProps) {
  const incognito = scope === 'incognito';
  const accent: 'red' | 'indigo' = incognito ? 'indigo' : 'red';
  const chipAccent: 'light' | 'indigo' = incognito ? 'indigo' : 'light';
  const surfaceBg = incognito ? 'bg-[#13131b]' : 'bg-[#141418]';

  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const addLinkBtnRef = useRef<HTMLButtonElement | null>(null);
  const scanAllBtnRef = useRef<HTMLButtonElement | null>(null);
  const hiddenTabBtnRef = useRef<HTMLButtonElement | null>(null);
  const editBtnRefs = useRef<Record<string, HTMLButtonElement | null>>({});
  const restoreBtnRefs = useRef<Record<string, HTMLButtonElement | null>>({});
  const [pendingFocusKey, setPendingFocusKey] = useState<string | null>(null);
  const [focusTick, setFocusTick] = useState(0);
  const prevScanActiveRef = useRef(scanProgress.active);
  const stopFocusedRef = useRef(false);

  useEffect(() => {
    const wasActive = prevScanActiveRef.current;
    prevScanActiveRef.current = scanProgress.active;
    if (wasActive && !scanProgress.active && stopFocusedRef.current) {
      stopFocusedRef.current = false;
      window.requestAnimationFrame(() => {
        if (scanAllBtnRef.current) scanAllBtnRef.current.focus();
        else addLinkBtnRef.current?.focus();
      });
    }
    if (!scanProgress.active) stopFocusedRef.current = false;
  }, [scanProgress.active]);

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

  const scheduleFocus = useCallback((key: string | null) => {
    setPendingFocusKey(key);
    setFocusTick((t) => t + 1);
  }, []);

  useEffect(() => {
    if (focusTick === 0) return;
    const key = pendingFocusKey;
    const id = window.setTimeout(() => {
      if (key === 'add_link') {
        addLinkBtnRef.current?.focus();
      } else if (key === 'hidden_tab') {
        hiddenTabBtnRef.current?.focus();
      } else if (key?.startsWith('edit_')) {
        const target = editBtnRefs.current[key.slice(5)];
        if (target) target.focus();
        else addLinkBtnRef.current?.focus();
      } else if (key?.startsWith('restore_')) {
        const target = restoreBtnRefs.current[key.slice(8)];
        if (target) target.focus();
        else hiddenTabBtnRef.current?.focus();
      } else {
        addLinkBtnRef.current?.focus();
      }
      setPendingFocusKey(null);
    }, 36);
    return () => window.clearTimeout(id);
  }, [focusTick, pendingFocusKey]);

  const detectedLinks = useMemo(
    () => extractPlaylistLinks(newUrl, newName),
    [newUrl, newName]
  );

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
    const addedCount = res.addedCount ?? 1;
    const skippedNote =
      res.skippedCount && res.skippedCount > 0
        ? ` (${res.skippedCount} duplicate skipped)`
        : '';
    setNewName('');
    setNewUrl('');
    setNewEpgUrl('');
    setAddMode(null);
    setFormMsg({
      type: 'ok',
      text: `Added ${addedCount} playlist${addedCount === 1 ? '' : 's'}${skippedNote} and scanning for working channels.`,
    });
    scheduleFocus('add_link');
  };

  const handleFilesChange = async (fileList: FileList | null) => {
    const files = fileList ? Array.from(fileList) : [];
    if (files.length === 0) return;
    setFormMsg(null);
    const validFiles = files.filter((f) => f.size <= 5 * 1024 * 1024);
    const oversizedCount = files.length - validFiles.length;
    if (validFiles.length === 0) {
      setFormMsg({ type: 'error', text: 'Each playlist file must be smaller than 5 MB.' });
      if (fileInputRef.current) fileInputRef.current.value = '';
      return;
    }
    setSubmitting(true);
    try {
      const payloads: AddFilePayload[] = await Promise.all(
        validFiles.map(async (file) => ({
          name: newName,
          fileName: file.name,
          rawText: await file.text(),
          epgUrl: newEpgUrl,
        }))
      );

      if (onAddFiles) {
        const res = await onAddFiles(payloads);
        if (!res.ok) {
          setFormMsg({ type: 'error', text: res.error ?? 'Could not import selected files.' });
        } else {
          const filesAdded = res.filesAdded ?? payloads.length;
          const totalFailed = oversizedCount + (res.failedFiles?.length ?? 0);
          const skippedText = totalFailed > 0 ? ` (${totalFailed} skipped)` : '';
          setNewName('');
          setNewEpgUrl('');
          setAddMode(null);
          setFormMsg({
            type: 'ok',
            text: `Imported ${res.count ?? 0} channels from ${filesAdded} file${filesAdded === 1 ? '' : 's'}${skippedText}. Scanning streams now.`,
          });
          scheduleFocus('add_link');
        }
      } else {
        let totalChannels = 0;
        let addedFiles = 0;
        for (const p of payloads) {
          const res = await onAddFile({
            ...p,
            name: p.name.trim() || p.fileName.replace(/\.(m3u8?|txt)$/i, ''),
          });
          if (res.ok) {
            addedFiles++;
            totalChannels += res.count ?? 0;
          }
        }
        if (addedFiles === 0) {
          setFormMsg({ type: 'error', text: 'No valid IPTV stream URLs found in selected files.' });
        } else {
          setNewName('');
          setNewEpgUrl('');
          setAddMode(null);
          setFormMsg({
            type: 'ok',
            text: `Imported ${totalChannels} channels from ${addedFiles} file${addedFiles === 1 ? '' : 's'}. Scanning streams now.`,
          });
          scheduleFocus('add_link');
        }
      }
    } catch {
      setFormMsg({ type: 'error', text: 'Failed to read selected file(s).' });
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
    scheduleFocus(`edit_${pl.id}`);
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
    <div className={`space-y-3 pl-6 pr-7 pb-7 ${embeddedInProfile ? 'pt-2' : 'pt-[18px]'}`}>
      {/* Header row matching APK PlaylistsIptvScreen */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="min-w-0 flex-1 pr-3">
          <h1 className="font-display text-[22px] font-bold text-[#f5f5f7]">
            {incognito ? `${profileLabel || 'Profile 2'} Playlists` : 'Playlists'}
          </h1>
          <p className="mt-0.5 text-xs text-[#b4b4be]">
            {incognito
              ? `M3U links & files here stay isolated inside ${profileLabel || 'Profile 2'}.`
              : 'Edit M3U links or import local files. Non-working channels stay here, off Home.'}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <TvActionButton
            ref={addLinkBtnRef}
            label="Add Link"
            primary
            accent={accent}
            onClick={() => {
              setAddMode(addMode === 'url' ? null : 'url');
              setFormMsg(null);
            }}
          />
          <TvActionButton
            label="Import Files"
            onClick={() => {
              setAddMode(addMode === 'file' ? null : 'file');
              setFormMsg(null);
            }}
          />
          {scanProgress.active ? (
            <TvActionButton
              label="Stop"
              onClick={() => {
                stopFocusedRef.current = true;
                onCancelScan();
              }}
              onFocus={() => {
                stopFocusedRef.current = true;
              }}
            />
          ) : (
            <TvActionButton
              ref={scanAllBtnRef}
              label="Scan All"
              onClick={() => onScanPlaylist()}
            />
          )}
          {!incognito && onResetDefaults && (
            <TvActionButton label="Reset Defaults" onClick={onResetDefaults} />
          )}
        </div>
      </div>

      {scanProgress.active && (
        <ScanProgressBanner
          label={scanProgress.label}
          checked={scanProgress.checked}
          total={scanProgress.total}
          accent={accent}
          onCancel={() => {
            stopFocusedRef.current = true;
            onCancelScan();
          }}
          onCancelFocusChange={(f) => {
            stopFocusedRef.current = f;
          }}
        />
      )}

      {formMsg && (
        <div
          className={`rounded-lg px-4 py-2.5 text-xs font-medium ${
            formMsg.type === 'error'
              ? 'border border-red-500/30 bg-red-500/15 text-red-200'
              : 'border border-emerald-500/30 bg-emerald-500/15 text-emerald-200'
          }`}
        >
          {formMsg.text}
        </div>
      )}

      {/* Add URL Form matching APK */}
      {addMode === 'url' && (
        <form
          onSubmit={handleSubmitUrl}
          className={`space-y-2.5 rounded-xl border border-white/10 ${surfaceBg} p-4`}
        >
          <div className="flex flex-wrap items-center justify-between gap-2">
            <p className="text-sm font-semibold text-[#f5f5f7]">Add M3U Playlist Links</p>
            {newUrl.trim() && (
              <span
                className={`text-[11px] font-medium tabular-nums ${
                  detectedLinks.length > 0 ? 'text-emerald-300' : 'text-amber-300'
                }`}
              >
                {detectedLinks.length > 0
                  ? `Detected ${detectedLinks.length} link${detectedLinks.length === 1 ? '' : 's'}`
                  : 'No valid http/https links detected yet'}
              </span>
            )}
          </div>
          <div className="grid grid-cols-1 gap-2.5 md:grid-cols-2">
            <TvTextField
              value={newName}
              onValueChange={setNewName}
              placeholder="Playlist name (optional)"
              accent={accent}
              className="w-full"
            />
            <TvTextField
              value={newEpgUrl}
              onValueChange={setNewEpgUrl}
              placeholder="EPG XML URL (optional)"
              type="url"
              accent={accent}
              className="w-full"
            />
          </div>
          <TvTextField
            value={newUrl}
            onValueChange={setNewUrl}
            placeholder={'Paste 1 or more M3U links (one per line, space, or comma)\nhttps://.../playlist1.m3u\nhttps://.../playlist2.m3u'}
            multiline
            rows={3}
            accent={accent}
            className="w-full"
          />
          <p className="text-[11px] text-[#b4b4be]">
            Paste multiple links at once — every detected http:// or https:// playlist link will be added and scanned together.
          </p>
          <div className="flex flex-wrap items-center gap-2 pt-0.5">
            <TvActionButton
              type="submit"
              label={
                submitting
                  ? 'Adding...'
                  : detectedLinks.length > 1
                  ? `Save & Scan (${detectedLinks.length})`
                  : 'Save & Scan'
              }
              primary
              accent={accent}
              disabled={submitting || detectedLinks.length === 0}
            />
            <TvActionButton
              label="Cancel"
              onClick={() => {
                setAddMode(null);
                scheduleFocus('add_link');
              }}
            />
          </div>
        </form>
      )}

      {/* Import File Form */}
      {addMode === 'file' && (
        <div className={`space-y-2.5 rounded-xl border border-white/10 ${surfaceBg} p-4`}>
          <p className="text-sm font-semibold text-[#f5f5f7]">Import Local M3U Files</p>
          <div className="grid grid-cols-1 gap-2.5 md:grid-cols-2">
            <TvTextField
              value={newName}
              onValueChange={setNewName}
              placeholder="Display name prefix (optional)"
              accent={accent}
              className="w-full"
            />
            <TvTextField
              value={newEpgUrl}
              onValueChange={setNewEpgUrl}
              placeholder="EPG XML URL (optional)"
              type="url"
              accent={accent}
              className="w-full"
            />
          </div>
          <div className="flex flex-wrap items-center gap-3 pt-0.5">
            <input
              ref={fileInputRef}
              type="file"
              multiple
              accept=".m3u,.m3u8,.txt"
              onChange={(e) => void handleFilesChange(e.target.files)}
              className="hidden"
            />
            <TvActionButton
              label={submitting ? 'Importing...' : 'Choose .m3u / .m3u8 Files'}
              primary
              accent={accent}
              disabled={submitting}
              onClick={() => fileInputRef.current?.click()}
            />
            <TvActionButton
              label="Cancel"
              onClick={() => {
                setAddMode(null);
                scheduleFocus('add_link');
              }}
            />
            <span className="text-[11px] text-[#b4b4be]">
              Select 1 or more files · Max 5 MB &amp; 3,000 channels per file
            </span>
          </div>
        </div>
      )}

      {/* Playlist cards matching APK vertical stack */}
      {playlists.length === 0 ? (
        <EmptyNoticeCard
          title="No playlists added yet"
          message="Add an M3U link or import a local .m3u / .m3u8 file to start scanning."
          accent={accent}
        />
      ) : (
        <div className="space-y-3">
          {playlists.map((pl) => {
            const isEditing = editingId === pl.id;
            return (
              <div
                key={pl.id}
                className={`rounded-xl border border-white/6 ${surfaceBg} p-3.5`}
              >
                {isEditing ? (
                  <div className="space-y-2">
                    <TvTextField
                      value={editName}
                      onValueChange={setEditName}
                      placeholder="Playlist name"
                      accent={accent}
                      className="w-full"
                    />
                    {pl.sourceType === 'url' && (
                      <TvTextField
                        value={editUrl}
                        onValueChange={setEditUrl}
                        placeholder="M3U URL"
                        type="url"
                        accent={accent}
                        className="w-full"
                      />
                    )}
                    <TvTextField
                      value={editEpg}
                      onValueChange={setEditEpg}
                      placeholder="EPG URL (optional)"
                      type="url"
                      accent={accent}
                      className="w-full"
                    />
                    <div className="flex items-center gap-2 pt-1">
                      <TvActionButton
                        label="Save"
                        primary
                        accent={accent}
                        onClick={() => saveEdit(pl)}
                      />
                      <TvActionButton
                        label="Cancel"
                        onClick={() => {
                          setEditingId(null);
                          scheduleFocus(`edit_${pl.id}`);
                        }}
                      />
                    </div>
                  </div>
                ) : (
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div className="min-w-0 flex-1 pr-3">
                      <p className="truncate text-[15px] font-semibold text-[#f5f5f7]">
                        {pl.name} · {pl.sourceType === 'file' ? 'File' : 'URL'}
                        {!pl.enabled && ' · Disabled'}
                      </p>
                      <p className="truncate text-[11px] text-[#b4b4be]">
                        {pl.sourceType === 'file' ? pl.fileName : pl.url}
                      </p>
                      <p className="mt-0.5 text-[11px] text-[#c8c8d2] tabular-nums">
                        {pl.workingCount} working · {pl.offlineCount} offline
                        {pl.restrictedCount > 0 && ` · ${pl.restrictedCount} LAN`} · {pl.channelCount} total
                        {(pl.epgUrl || pl.detectedEpgUrls.length > 0) && ' · EPG linked'}
                      </p>
                      {pl.lastError && (
                        <p className="mt-0.5 text-[11px] text-red-300">{pl.lastError}</p>
                      )}
                    </div>

                    <div className="flex flex-wrap items-center gap-1.5">
                      <TvActionButton
                        label={pl.enabled ? 'On' : 'Off'}
                        compact
                        primary={pl.enabled}
                        accent={accent}
                        onClick={() => onUpdatePlaylist(pl.id, { enabled: !pl.enabled })}
                      />
                      {pl.sourceType === 'url' && (
                        <TvActionButton
                          label="Scan"
                          compact
                          onClick={() => onScanPlaylist(pl.id)}
                        />
                      )}
                      <TvActionButton
                        ref={(el) => {
                          editBtnRefs.current[pl.id] = el;
                        }}
                        label="Edit"
                        compact
                        onClick={() => startEdit(pl)}
                      />
                      <TvActionButton
                        label="Delete"
                        compact
                        onClick={() => {
                          const idx = playlists.findIndex((p) => p.id === pl.id);
                          const neighbor = playlists[idx + 1] ?? playlists[idx - 1];
                          onDeletePlaylist(pl.id);
                          scheduleFocus(neighbor ? `edit_${neighbor.id}` : 'add_link');
                        }}
                      />
                    </div>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

      {/* Search bar + Filter chips + Channel list */}
      <section className="space-y-2.5 pt-3">
        <div className="flex flex-wrap items-center gap-2">
          <TvTextField
            value={channelSearch}
            onValueChange={setChannelSearch}
            placeholder="Search all channels (online, offline, LAN, hidden)..."
            type="search"
            ariaLabel="Search all channels in playlists"
            accent={accent}
            className="min-w-[220px] flex-1"
          />
          {channelSearch && (
            <TvActionButton label="Clear" onClick={() => setChannelSearch('')} />
          )}
          <select
            value={selectedPlaylistFilter}
            onChange={(e) => setSelectedPlaylistFilter(e.target.value)}
            aria-label="Filter by playlist"
            className="rounded-lg border border-white/15 bg-[#101016] px-3 py-2 text-xs text-white outline-none focus-visible:border-white"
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
          <p className="text-[11px] text-[#b4b4be] tabular-nums">
            Searching all channels (online, offline, LAN &amp; hidden) · {filteredChannels.length} found
          </p>
        )}

        <div className="flex flex-wrap items-center gap-2">
          <TvFilterChip
            label={`All (${tabCounts.all})`}
            selected={!trimmedChannelSearch && channelTab === 'all'}
            accent={chipAccent}
            onClick={() => {
              setChannelSearch('');
              setChannelTab('all');
            }}
          />
          <TvFilterChip
            label={`Non-working (${tabCounts.offline})`}
            selected={!trimmedChannelSearch && channelTab === 'offline'}
            accent={chipAccent}
            onClick={() => {
              setChannelSearch('');
              setChannelTab('offline');
            }}
          />
          <TvFilterChip
            label={`LAN / BDIX (${tabCounts.restricted})`}
            selected={!trimmedChannelSearch && channelTab === 'restricted'}
            accent={chipAccent}
            onClick={() => {
              setChannelSearch('');
              setChannelTab('restricted');
            }}
          />
          <TvFilterChip
            label={`Working (${tabCounts.working})`}
            selected={!trimmedChannelSearch && channelTab === 'working'}
            accent={chipAccent}
            onClick={() => {
              setChannelSearch('');
              setChannelTab('working');
            }}
          />
          <TvFilterChip
            ref={hiddenTabBtnRef}
            label={`Hidden (${tabCounts.hidden})`}
            selected={!trimmedChannelSearch && channelTab === 'hidden'}
            accent={chipAccent}
            onClick={() => {
              setChannelSearch('');
              setChannelTab('hidden');
            }}
          />
        </div>

        {filteredChannels.length === 0 ? (
          <p className="py-4 text-xs text-[#b4b4be]">
            {trimmedChannelSearch
              ? `No channels matched "${channelSearch}".`
              : 'No channels in this list yet.'}
          </p>
        ) : (
          <div className="space-y-2">
            {filteredChannels.slice(0, 120).map((ch, idx) => {
              const isFav = favorites.has(ch.id);
              const isHidden = hiddenIdSet.has(ch.id);
              const statusLabel = isHidden
                ? 'HIDDEN'
                : ch.status === 'working'
                ? 'LIVE'
                : ch.status === 'restricted'
                ? 'LAN'
                : 'OFFLINE';
              const statusBg = isHidden
                ? 'bg-amber-600/90'
                : ch.status === 'working'
                ? 'bg-emerald-600/90'
                : ch.status === 'restricted'
                ? 'bg-sky-600/85'
                : 'bg-gray-600/85';
              return (
                <div
                  key={ch.id}
                  className={`flex items-center justify-between gap-3 rounded-lg ${surfaceBg} px-3 py-2.5`}
                >
                  <div className="min-w-0 flex-1 pr-2.5">
                    <div className="flex items-center gap-2">
                      <p className="truncate text-[13px] font-medium text-[#f5f5f7]">{ch.name}</p>
                      <span
                        className={`shrink-0 rounded px-1.5 py-0.5 text-[9px] font-bold text-white ${statusBg}`}
                      >
                        {statusLabel}
                      </span>
                    </div>
                    <p className="truncate text-[11px] text-[#b4b4be]">
                      {ch.playlistName} · {ch.category}
                      {ch.statusReason && ` · ${ch.statusReason}`}
                      {ch.latencyMs !== null && ` · ${ch.latencyMs}ms`}
                    </p>
                  </div>

                  <div className="flex shrink-0 items-center gap-1.5">
                    {isHidden && onUnhideChannel ? (
                      <>
                        <TvActionButton
                          ref={(el) => {
                            restoreBtnRefs.current[ch.id] = el;
                          }}
                          label="Restore"
                          compact
                          primary
                          accent={accent}
                          onClick={() => {
                            const neighbor = filteredChannels[idx + 1] ?? filteredChannels[idx - 1];
                            onUnhideChannel(ch.id);
                            scheduleFocus(neighbor ? `restore_${neighbor.id}` : 'hidden_tab');
                          }}
                        />
                        <TvActionButton
                          label="Play"
                          compact
                          onClick={() => onWatchChannel(ch)}
                        />
                      </>
                    ) : (
                      <>
                        <TvActionButton
                          label={isFav ? '★' : '☆'}
                          compact
                          onClick={() => onToggleFavorite(ch.id)}
                          title={isFav ? 'Remove favorite' : 'Star channel'}
                        />
                        <TvActionButton
                          label={retestingId === ch.id ? '...' : 'Retest'}
                          compact
                          disabled={retestingId === ch.id}
                          onClick={() => void handleRetest(ch)}
                        />
                        <TvActionButton
                          label="Play"
                          compact
                          primary={ch.status === 'working'}
                          accent={accent}
                          onClick={() => onWatchChannel(ch)}
                        />
                      </>
                    )}
                  </div>
                </div>
              );
            })}
            {filteredChannels.length > 120 && (
              <p className="py-2 text-center text-xs text-[#b4b4be]">
                Showing first 120 of {filteredChannels.length} channels. Refine your search to see more.
              </p>
            )}
          </div>
        )}
      </section>
    </div>
  );
}
