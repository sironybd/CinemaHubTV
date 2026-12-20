import React, { useEffect, useState } from 'react';
import {
  Activity,
  ArrowDown,
  ArrowUp,
  Download,
  FolderSearch,
  Globe,
  ListVideo,
  Plus,
  RefreshCw,
  Server,
  Trash2,
} from 'lucide-react';
import {
  LANGUAGE_LABELS,
  LanguageCode,
  LiveChannel,
  MediaItem,
  ServerConfig,
  ServerType,
  UserPreferences,
} from '../types/cinema';

interface SettingsViewProps {
  prefs: UserPreferences;
  servers: ServerConfig[];
  initialSection?: 'servers' | 'preferences' | 'export';
  onUpdatePrefs: (patch: Partial<UserPreferences>) => void;
  onAddServer: (server: ServerConfig) => void;
  onUpdateServer: (id: string, patch: Partial<ServerConfig>) => void;
  onRemoveServer: (id: string) => void;
  onProbeServer: (server: ServerConfig) => Promise<void>;
  onImportChannels: (channels: LiveChannel[]) => void;
  onImportMedia: (items: MediaItem[]) => void;
  onClearHistory: () => void;
  onOpenOnboarding: () => void;
}

interface PreviewFile {
  name: string;
  summary: string;
  content: string;
}

export const SettingsView: React.FC<SettingsViewProps> = ({
  prefs,
  servers,
  initialSection = 'servers',
  onUpdatePrefs,
  onAddServer,
  onUpdateServer,
  onRemoveServer,
  onProbeServer,
  onImportChannels,
  onImportMedia,
  onClearHistory,
  onOpenOnboarding,
}) => {
  const [section, setSection] = useState<'servers' | 'preferences' | 'export'>(initialSection);
  const [probingId, setProbingId] = useState<string | null>(null);
  const [probingAll, setProbingAll] = useState(false);

  const [newName, setNewName] = useState('');
  const [newUrl, setNewUrl] = useState('');
  const [newType, setNewType] = useState<ServerType>('jellyfin');

  const [m3uUrl, setM3uUrl] = useState('');
  const [m3uRaw, setM3uRaw] = useState('');
  const [m3uStatus, setM3uStatus] = useState<string | null>(null);

  const [dirUrl, setDirUrl] = useState('');
  const [dirStatus, setDirStatus] = useState<string | null>(null);

  const [previewFiles, setPreviewFiles] = useState<PreviewFile[]>([]);
  const [activePreviewIdx, setActivePreviewIdx] = useState(0);
  const [cacheNotice, setCacheNotice] = useState<string | null>(null);

  useEffect(() => {
    setSection(initialSection);
  }, [initialSection]);

  useEffect(() => {
    if (section === 'export' && previewFiles.length === 0) {
      fetch('/api/android-preview')
        .then((r) => r.json())
        .then((data) => {
          if (Array.isArray(data.files)) setPreviewFiles(data.files);
        })
        .catch(() => {});
    }
  }, [section, previewFiles.length]);

  const probeOne = async (srv: ServerConfig) => {
    setProbingId(srv.id);
    await onProbeServer(srv);
    setProbingId(null);
  };

  const probeAllServers = async () => {
    setProbingAll(true);
    await Promise.all(servers.map((srv) => onProbeServer(srv)));
    setProbingAll(false);
  };

  const handleAddServer = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newName.trim() || !newUrl.trim()) return;
    onAddServer({
      id: `custom-${Date.now()}`,
      name: newName.trim(),
      type: newType,
      baseUrl: newUrl.trim(),
      isInternationalSafe: newType !== 'bdix',
      enabled: true,
      status: 'untested',
      latencyMs: null,
      note: 'User-configured media source. Run connectivity check to verify.',
      isCustom: true,
    });
    setNewName('');
    setNewUrl('');
  };

  const handleImportM3u = async () => {
    setM3uStatus('Parsing authorized playlist...');
    try {
      const res = await fetch('/api/parse-m3u', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ url: m3uUrl || undefined, rawText: m3uRaw || undefined }),
      });
      const data = await res.json();
      if (!res.ok) {
        setM3uStatus(data.error ?? 'Could not parse playlist.');
        return;
      }
      const mapped: LiveChannel[] = (data.channels ?? []).map(
        (c: { name: string; category: string; logoUrl?: string; streamUrl: string; language: LanguageCode }, i: number) => ({
          id: `m3u-${Date.now()}-${i}`,
          name: c.name,
          category: c.category,
          logoText: c.name.slice(0, 2).toUpperCase(),
          logoUrl: c.logoUrl,
          accent: '#e50914',
          streamUrl: c.streamUrl,
          language: c.language ?? 'en',
          serverId: 'sample-m3u',
          isBangladeshFeatured: c.language === 'bn',
        })
      );
      onImportChannels(mapped);
      setM3uStatus(`Imported ${mapped.length} channel${mapped.length === 1 ? '' : 's'} into Live TV.`);
      setM3uRaw('');
      setM3uUrl('');
    } catch {
      setM3uStatus('Network error while parsing playlist.');
    }
  };

  const handleScanDirectory = async () => {
    if (!dirUrl.trim()) return;
    setDirStatus('Scanning authorized HTTP directory...');
    try {
      const res = await fetch('/api/scan-http-dir', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ url: dirUrl.trim() }),
      });
      const data = await res.json();
      if (!res.ok) {
        setDirStatus(data.error ?? 'Could not read directory listing.');
        return;
      }
      const videos = (data.entries ?? []).filter((e: { type: string }) => e.type === 'video');
      const items: MediaItem[] = videos.map((v: { title: string; streamUrl: string }, idx: number) => ({
        id: `dir-${Date.now()}-${idx}`,
        title: v.title,
        type: 'movie',
        originalLanguage: prefs.languageOrder[0] ?? 'hi',
        availableAudio: [prefs.languageOrder[0] ?? 'hi'],
        availableSubtitles: ['en', 'hi', 'bn', 'zh'],
        genres: ['Imported'],
        year: 2025,
        rating: 8.0,
        runtimeMinutes: 90,
        cast: ['HTTP Directory Mirror'],
        synopsis: `Discovered from authorized directory: ${dirUrl.trim()}`,
        posterTheme: { from: '#1a1a2e', via: '#27273f', to: '#0a0a0c', accent: '#e50914', motif: 'noir' },
        sources: [
          {
            id: `dir-src-${Date.now()}-${idx}`,
            serverId: 'open-archive',
            serverName: 'HTTP Directory',
            protocol: v.streamUrl.includes('.m3u8') ? 'hls' : 'mp4',
            streamUrl: v.streamUrl,
            quality: '1080p',
            reachable: true,
            latencyMs: 65,
          },
        ],
        trendingScore: 70,
        watchCount: 100,
        addedAt: new Date().toISOString().slice(0, 10),
      }));
      onImportMedia(items);
      setDirStatus(`Found ${data.count} entries (${items.length} playable videos added to catalog).`);
    } catch {
      setDirStatus('Failed to scan HTTP directory.');
    }
  };

  const moveLanguage = (idx: number, delta: -1 | 1) => {
    const next = [...prefs.languageOrder];
    const target = idx + delta;
    if (target < 0 || target >= next.length) return;
    [next[idx], next[target]] = [next[target], next[idx]];
    onUpdatePrefs({ languageOrder: next });
  };

  const availableCount = servers.filter((s) => s.enabled && s.status === 'available').length;

  return (
    <section className="mx-auto max-w-[1440px] px-6 pb-20 pt-8 sm:px-10">
      <div className="flex flex-wrap items-end justify-between gap-4 border-b border-white/10 pb-5">
        <div>
          <h1 className="font-display text-3xl font-bold tracking-tight text-[#f5f5f7]">
            Settings &amp; Servers
          </h1>
          <p className="mt-1 text-sm text-[#b4b4be]">
            Single unified International Mode · App language locked to English · Automatically hides unplayable sources.
          </p>
        </div>

        <div className="flex items-center gap-1 rounded-lg bg-[#18181f] p-1">
          {(
            [
              { id: 'servers', label: 'Servers & Live TV' },
              { id: 'preferences', label: 'Language & Playback' },
              { id: 'export', label: 'Android APK Export' },
            ] as const
          ).map((tab) => (
            <button
              key={tab.id}
              type="button"
              onClick={() => setSection(tab.id)}
              className={`whitespace-nowrap rounded-md px-3.5 py-2 text-xs font-medium transition-colors ${
                section === tab.id
                  ? 'bg-[#f5f5f7] text-[#0a0a0c]'
                  : 'text-[#b4b4be] hover:text-white'
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>
      </div>

      {section === 'servers' && (
        <div className="mt-7 space-y-8">
          <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-white/10 bg-[#141418] p-5">
            <div className="flex items-start gap-3">
              <Globe className="mt-0.5 h-5 w-5 shrink-0 text-[#e50914]" />
              <div>
                <p className="font-display text-base font-semibold text-[#f5f5f7]">
                  International Mode · {availableCount} of {servers.length} servers playable on your network
                </p>
                <p className="mt-0.5 text-xs text-[#b4b4be]">
                  All global and BDIX servers stay registered here and are checked automatically. Items from unreachable servers are hidden from Home, Movies, Series, and Search so everything shown can play.
                </p>
              </div>
            </div>
            <button
              type="button"
              disabled={probingAll}
              onClick={probeAllServers}
              className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-[#e50914] px-4 py-2 text-xs font-semibold text-white hover:bg-[#c80812] disabled:opacity-60"
            >
              <Activity className="h-3.5 w-3.5" />
              <span>{probingAll ? 'Checking All...' : 'Re-Check All Servers'}</span>
            </button>
          </div>

          <div className="overflow-x-auto rounded-xl border border-white/10 bg-[#141418]">
            <table className="w-full min-w-[680px] text-left text-sm">
              <thead className="border-b border-white/10 text-xs text-[#b4b4be]">
                <tr>
                  <th className="px-4 py-3 font-medium">Server</th>
                  <th className="px-4 py-3 font-medium">Type</th>
                  <th className="px-4 py-3 font-medium">Network Status</th>
                  <th className="px-4 py-3 text-right font-medium">Latency</th>
                  <th className="px-4 py-3 text-right font-medium">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/8">
                {servers.map((srv) => {
                  const statusLabel =
                    srv.status === 'available'
                      ? 'Available (Shown)'
                      : srv.status === 'restricted'
                      ? 'Hidden (Restricted)'
                      : srv.status === 'unavailable'
                      ? 'Hidden (Unavailable)'
                      : 'Checking...';
                  const statusColor =
                    srv.status === 'available'
                      ? 'text-emerald-400'
                      : srv.status === 'restricted'
                      ? 'text-amber-400'
                      : srv.status === 'unavailable'
                      ? 'text-rose-400'
                      : 'text-[#b4b4be]';

                  return (
                    <tr key={srv.id} className="hover:bg-white/[0.02]">
                      <td className="px-4 py-3">
                        <p className="font-medium text-[#f5f5f7]">{srv.name}</p>
                        <p className="max-w-xs truncate font-mono text-[11px] text-[#71717a]">
                          {srv.baseUrl}
                        </p>
                        <p className="mt-0.5 text-[11px] text-[#b4b4be]">{srv.note}</p>
                      </td>
                      <td className="px-4 py-3 font-mono text-xs text-[#b4b4be]">
                        {srv.type.toUpperCase()}
                      </td>
                      <td className={`px-4 py-3 text-xs font-medium ${statusColor}`}>
                        {statusLabel}
                      </td>
                      <td className="px-4 py-3 text-right font-mono text-xs tabular-nums text-[#f5f5f7]">
                        {srv.latencyMs !== null ? `${srv.latencyMs} ms` : '—'}
                      </td>
                      <td className="px-4 py-3 text-right">
                        <div className="inline-flex items-center gap-2">
                          <button
                            type="button"
                            onClick={() => probeOne(srv)}
                            disabled={probingId === srv.id}
                            className="inline-flex items-center gap-1 rounded-md border border-white/15 px-2.5 py-1 text-xs text-[#f5f5f7] hover:bg-white/10"
                          >
                            <RefreshCw className={`h-3 w-3 ${probingId === srv.id ? 'animate-spin' : ''}`} />
                            <span>Check</span>
                          </button>
                          <button
                            type="button"
                            onClick={() => onUpdateServer(srv.id, { enabled: !srv.enabled })}
                            className={`rounded-md px-2.5 py-1 text-xs font-medium ${
                              srv.enabled
                                ? 'bg-white/15 text-[#f5f5f7]'
                                : 'bg-white/5 text-[#71717a]'
                            }`}
                          >
                            {srv.enabled ? 'On' : 'Off'}
                          </button>
                          {srv.isCustom && (
                            <button
                              type="button"
                              onClick={() => onRemoveServer(srv.id)}
                              aria-label={`Remove ${srv.name}`}
                              className="rounded-md p-1 text-[#b4b4be] hover:bg-white/10 hover:text-rose-400"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>

          <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
            <form onSubmit={handleAddServer} className="space-y-3 rounded-xl border border-white/10 bg-[#141418] p-5">
              <div className="flex items-center gap-2">
                <Server className="h-4 w-4 text-[#f5f5f7]" />
                <h3 className="font-display text-sm font-semibold text-[#f5f5f7]">
                  Add Manual Server
                </h3>
              </div>
              <input
                type="text"
                value={newName}
                onChange={(e) => setNewName(e.target.value)}
                placeholder="Server name (e.g. Home Jellyfin)"
                className="w-full rounded-lg border border-white/15 bg-[#0f0f13] px-3 py-2 text-xs text-[#f5f5f7] outline-none focus:border-white"
              />
              <input
                type="url"
                value={newUrl}
                onChange={(e) => setNewUrl(e.target.value)}
                placeholder="https://media.example.com"
                className="w-full rounded-lg border border-white/15 bg-[#0f0f13] px-3 py-2 font-mono text-xs text-[#f5f5f7] outline-none focus:border-white"
              />
              <select
                value={newType}
                onChange={(e) => setNewType(e.target.value as ServerType)}
                className="w-full rounded-lg border border-white/15 bg-[#0f0f13] px-3 py-2 text-xs text-[#f5f5f7] outline-none"
              >
                <option value="jellyfin">Jellyfin</option>
                <option value="emby">Emby</option>
                <option value="nas">Personal NAS</option>
                <option value="http-dir">HTTP / h5ai Directory</option>
                <option value="hls">HLS Stream</option>
                <option value="m3u">M3U/M3U8 IPTV</option>
                <option value="bdix">BDIX Mirror</option>
              </select>
              <button
                type="submit"
                className="inline-flex w-full items-center justify-center gap-1.5 rounded-lg bg-[#f5f5f7] px-4 py-2 text-xs font-semibold text-[#0a0a0c] hover:bg-white"
              >
                <Plus className="h-3.5 w-3.5" />
                <span>Add Server</span>
              </button>
            </form>

            <div className="space-y-3 rounded-xl border border-white/10 bg-[#141418] p-5">
              <div className="flex items-center gap-2">
                <ListVideo className="h-4 w-4 text-[#f5f5f7]" />
                <h3 className="font-display text-sm font-semibold text-[#f5f5f7]">
                  Import Authorized M3U Playlist
                </h3>
              </div>
              <input
                type="url"
                value={m3uUrl}
                onChange={(e) => setM3uUrl(e.target.value)}
                placeholder="https://example.com/playlist.m3u8"
                className="w-full rounded-lg border border-white/15 bg-[#0f0f13] px-3 py-2 font-mono text-xs text-[#f5f5f7] outline-none focus:border-white"
              />
              <textarea
                rows={3}
                value={m3uRaw}
                onChange={(e) => setM3uRaw(e.target.value)}
                placeholder="Or paste #EXTINF playlist lines directly..."
                className="w-full rounded-lg border border-white/15 bg-[#0f0f13] px-3 py-2 font-mono text-[11px] text-[#f5f5f7] outline-none focus:border-white"
              />
              <button
                type="button"
                onClick={handleImportM3u}
                className="w-full rounded-lg bg-[#e50914] px-4 py-2 text-xs font-semibold text-white hover:bg-[#c80812]"
              >
                Import Channels
              </button>
              {m3uStatus && <p className="text-[11px] text-[#b4b4be]">{m3uStatus}</p>}
            </div>

            <div className="space-y-3 rounded-xl border border-white/10 bg-[#141418] p-5">
              <div className="flex items-center gap-2">
                <FolderSearch className="h-4 w-4 text-[#f5f5f7]" />
                <h3 className="font-display text-sm font-semibold text-[#f5f5f7]">
                  Scan HTTP / h5ai Directory
                </h3>
              </div>
              <p className="text-xs text-[#b4b4be]">
                Adds playable videos found in an authorized Apache/nginx/h5ai directory.
              </p>
              <input
                type="url"
                value={dirUrl}
                onChange={(e) => setDirUrl(e.target.value)}
                placeholder="https://mirror.example.com/movies/"
                className="w-full rounded-lg border border-white/15 bg-[#0f0f13] px-3 py-2 font-mono text-xs text-[#f5f5f7] outline-none focus:border-white"
              />
              <button
                type="button"
                onClick={handleScanDirectory}
                className="w-full rounded-lg border border-white/20 bg-white/10 px-4 py-2 text-xs font-semibold text-[#f5f5f7] hover:bg-white/20"
              >
                Scan Directory
              </button>
              {dirStatus && <p className="text-[11px] text-[#b4b4be]">{dirStatus}</p>}
            </div>
          </div>
        </div>
      )}

      {section === 'preferences' && (
        <div className="mt-7 grid grid-cols-1 gap-8 lg:grid-cols-2">
          <div className="rounded-xl border border-white/10 bg-[#141418] p-6">
            <h2 className="font-display text-lg font-semibold text-[#f5f5f7]">
              Content Language Priority (App UI is English)
            </h2>
            <p className="mt-1 text-xs text-[#b4b4be]">
              Movies and series rank automatically in this order. Default: Hindi, Bangla, English, Chinese (Mandarin).
            </p>
            <div className="mt-4 space-y-2">
              {prefs.languageOrder.map((code, idx) => (
                <div
                  key={code}
                  className="flex items-center justify-between rounded-lg border border-white/8 bg-[#1b1b22] px-4 py-2.5"
                >
                  <span className="text-sm font-medium text-[#f5f5f7]">
                    <span className="mr-3 font-mono text-xs tabular-nums text-[#b4b4be]">{idx + 1}.</span>
                    {LANGUAGE_LABELS[code]}
                  </span>
                  <div className="flex gap-1.5">
                    <button
                      type="button"
                      disabled={idx === 0}
                      onClick={() => moveLanguage(idx, -1)}
                      className="rounded border border-white/10 p-1.5 hover:bg-white/10 disabled:opacity-30"
                    >
                      <ArrowUp className="h-3.5 w-3.5" />
                    </button>
                    <button
                      type="button"
                      disabled={idx === prefs.languageOrder.length - 1}
                      onClick={() => moveLanguage(idx, 1)}
                      className="rounded border border-white/10 p-1.5 hover:bg-white/10 disabled:opacity-30"
                    >
                      <ArrowDown className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
            <button
              type="button"
              onClick={onOpenOnboarding}
              className="mt-4 text-xs text-[#e50914] hover:underline"
            >
              Open full-screen language reorder helper
            </button>
          </div>

          <div className="space-y-6 rounded-xl border border-white/10 bg-[#141418] p-6">
            <h2 className="font-display text-lg font-semibold text-[#f5f5f7]">
              Playback, Subtitles &amp; Storage
            </h2>

            <div className="flex items-center justify-between border-b border-white/8 pb-4">
              <div>
                <p className="text-sm font-medium text-[#f5f5f7]">Default Subtitle Language</p>
                <p className="text-xs text-[#b4b4be]">Applied automatically on playback start.</p>
              </div>
              <select
                value={prefs.defaultSubtitleLang}
                onChange={(e) =>
                  onUpdatePrefs({ defaultSubtitleLang: e.target.value as LanguageCode | 'off' })
                }
                className="rounded-lg border border-white/15 bg-[#0f0f13] px-3 py-2 text-xs text-[#f5f5f7]"
              >
                <option value="off">Off</option>
                <option value="hi">Hindi</option>
                <option value="bn">Bangla</option>
                <option value="en">English</option>
                <option value="zh">Chinese (Mandarin)</option>
              </select>
            </div>

            <div className="flex items-center justify-between border-b border-white/8 pb-4">
              <div>
                <p className="text-sm font-medium text-[#f5f5f7]">Automatic Next Episode</p>
                <p className="text-xs text-[#b4b4be]">8-second countdown when an episode finishes.</p>
              </div>
              <button
                type="button"
                onClick={() => onUpdatePrefs({ autoNextEpisode: !prefs.autoNextEpisode })}
                className={`rounded-lg px-4 py-1.5 text-xs font-semibold ${
                  prefs.autoNextEpisode ? 'bg-[#e50914] text-white' : 'bg-white/10 text-[#b4b4be]'
                }`}
              >
                {prefs.autoNextEpisode ? 'Enabled' : 'Off'}
              </button>
            </div>

            <div className="flex items-center justify-between border-b border-white/8 pb-4">
              <div>
                <p className="text-sm font-medium text-[#f5f5f7]">Xiaomi TV Box Remote Optimization</p>
                <p className="text-xs text-[#b4b4be]">D-Pad, Center OK, Back, and media keys work on every screen. Home, Netflix, Prime, YouTube, Apps, and Volume stay handled by Android TV.</p>
              </div>
              <span className="shrink-0 font-mono text-xs text-emerald-400">Active</span>
            </div>

            <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
              <div>
                <p className="text-sm font-medium text-[#f5f5f7]">Clear Watch History &amp; Cache</p>
                <p className="text-xs text-[#b4b4be]">Removes resume positions and scanned directory entries.</p>
              </div>
              <button
                type="button"
                onClick={() => {
                  onClearHistory();
                  setCacheNotice('Watch history and local media cache cleared.');
                }}
                className="rounded-lg border border-rose-500/40 px-4 py-2 text-xs font-medium text-rose-300 hover:bg-rose-500/15"
              >
                Clear History
              </button>
            </div>
            {cacheNotice && <p className="text-xs text-emerald-400">{cacheNotice}</p>}
          </div>
        </div>
      )}

      {section === 'export' && (
        <div className="mt-7 space-y-6">
          <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-white/10 bg-[#141418] p-6">
            <div className="max-w-2xl">
              <h2 className="font-display text-xl font-bold text-[#f5f5f7]">
                GitHub-Ready Android TV Project &amp; Static Page Bundle
              </h2>
              <p className="mt-1.5 text-sm text-[#b4b4be]">
                Downloads the complete Kotlin + Jetpack Compose for TV + Media3 ExoPlayer Android Studio project, standalone <code>docs/index.html</code> feature/download page, and GitHub Actions workflows for automated APK builds and GitHub Pages hosting.
              </p>
            </div>
            <div className="flex flex-wrap gap-2.5">
              <a
                href="https://github.com/sironybd/CinemaHubTV/releases/download/latest/CinemaHub-AndroidTV.apk"
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex items-center gap-2 whitespace-nowrap rounded-lg bg-[#e50914] px-5 py-3 text-sm font-semibold text-white transition-colors hover:bg-[#c80812]"
              >
                <Download className="h-4 w-4" />
                <span>Download Built APK</span>
              </a>
              <a
                href="/api/export-android-project"
                download="CinemaHub-AndroidTV-Project.zip"
                className="inline-flex items-center gap-2 whitespace-nowrap rounded-lg border border-white/20 bg-white/5 px-4 py-3 text-xs font-semibold text-[#f5f5f7] transition-colors hover:bg-white/15"
              >
                <span>Source Project (.zip)</span>
              </a>
            </div>
          </div>

          {previewFiles.length > 0 && (
            <div className="overflow-hidden rounded-xl border border-white/10 bg-[#141418]">
              <div className="flex flex-wrap gap-1 border-b border-white/10 bg-[#0f0f13] p-2">
                {previewFiles.map((f, idx) => (
                  <button
                    key={f.name}
                    type="button"
                    onClick={() => setActivePreviewIdx(idx)}
                    className={`rounded-md px-3 py-1.5 font-mono text-xs transition-colors ${
                      activePreviewIdx === idx
                        ? 'bg-[#22222c] text-[#f5f5f7]'
                        : 'text-[#b4b4be] hover:text-white'
                    }`}
                  >
                    {f.name}
                  </button>
                ))}
              </div>
              <div className="border-b border-white/8 px-4 py-2 text-xs text-[#b4b4be]">
                {previewFiles[activePreviewIdx]?.summary}
              </div>
              <pre className="max-h-[420px] overflow-auto p-4 font-mono text-xs leading-relaxed text-[#d4d4d8]">
                {previewFiles[activePreviewIdx]?.content}
              </pre>
            </div>
          )}
        </div>
      )}
    </section>
  );
};
