import { useMemo, useRef, useState } from 'react';
import { Download, ExternalLink, FolderArchive, Mail } from 'lucide-react';
import {
  ALL_LANGUAGES_SENTINEL,
  APK_DOWNLOAD_URL,
  REPO_URL,
  type BrandGroup,
} from '../data/defaultPlaylists';
import type { useIptvStore } from '../hooks/useIptvStore';
import type {
  AutoDeleteDays,
  MaxLatencyOption,
  PlayerStep2Mode,
  PlayerStepMode,
  ScanMode,
} from '../types/iptv';
import { TvActionButton, TvFixedGridTile, TvTextField } from './TvControls';

type IptvStore = ReturnType<typeof useIptvStore>;

type SettingsTabId = 'filters' | 'display' | 'player' | 'data';

const SETTINGS_TABS: Array<{ id: SettingsTabId; label: string }> = [
  { id: 'filters', label: 'Filters & Sidebar' },
  { id: 'display', label: 'Home & Display' },
  { id: 'player', label: 'Player & Remote' },
  { id: 'data', label: 'Profile & Data' },
];

const LATENCY_OPTIONS: Array<{ value: MaxLatencyOption; label: string }> = [
  { value: 0, label: 'Any' },
  { value: 800, label: '≤ 800ms' },
  { value: 400, label: '≤ 400ms' },
  { value: 200, label: '≤ 200ms' },
];

const STEP2_OPTIONS: Array<{ value: PlayerStep2Mode; label: string }> = [
  { value: 'recent', label: 'Recently Watched' },
  { value: 'frequent', label: 'Most Frequent' },
  { value: 'favorite', label: 'Favorites' },
];

const OPTIONAL_STEP_OPTIONS: Array<{ value: PlayerStepMode; label: string }> = [
  { value: 'recent', label: 'Recent' },
  { value: 'frequent', label: 'Most Frequent' },
  { value: 'favorite', label: 'Favorites' },
  { value: 'category', label: 'Category' },
  { value: 'all', label: 'All Channels' },
  { value: 'none', label: 'Off (Skip)' },
];

const AUTO_DELETE_OPTIONS: Array<{ value: AutoDeleteDays; label: string }> = [
  { value: 0, label: 'Off' },
  { value: 7, label: '7d' },
  { value: 14, label: '14d' },
  { value: 30, label: '30d' },
  { value: 60, label: '60d' },
  { value: 90, label: '90d' },
];

const INITIAL_GRID_COUNT = 6;
const GRID_MORE_STEP = 10;

function stepLabel(mode: PlayerStepMode): string {
  return (
    [...STEP2_OPTIONS, ...OPTIONAL_STEP_OPTIONS].find((o) => o.value === mode)?.label ?? 'Off (Skip)'
  );
}

interface GridPaginationBarProps {
  shownCount: number;
  totalCount: number;
  onMore: () => void;
  onLess: () => void;
}

function GridPaginationBar({ shownCount, totalCount, onMore, onLess }: GridPaginationBarProps) {
  if (totalCount <= INITIAL_GRID_COUNT) return null;
  const remaining = Math.max(0, totalCount - shownCount);
  const nextBatch = Math.min(GRID_MORE_STEP, remaining);

  return (
    <div className="flex flex-wrap items-center justify-between gap-2 border-t border-white/6 pt-2.5">
      <span className="text-[11.5px] font-medium text-[#9e9eaa] tabular-nums">
        Showing {shownCount} of {totalCount}
      </span>
      <div className="flex shrink-0 items-center gap-2">
        {shownCount > INITIAL_GRID_COUNT && (
          <TvActionButton label="Show less" compact onClick={onLess} />
        )}
        {remaining > 0 && (
          <TvActionButton
            label={`More (+${nextBatch})`}
            compact
            translucent
            onClick={onMore}
          />
        )}
      </div>
    </div>
  );
}

interface SettingsViewProps {
  store: IptvStore;
  sidebarBrandOptions: Array<{ key: string; name: string; count: number }>;
  sidebarCategoryOptions: Array<{ key: string; name: string; count: number }>;
  detectedBrandGroups: BrandGroup[];
  onClearSidebarFilter: () => void;
  onOpenProfile2: () => void;
  scheduleFocusByKey: (focusKey: string | null | string[], fallbackKey?: string) => void;
}

export function SettingsView({
  store,
  sidebarBrandOptions,
  sidebarCategoryOptions,
  detectedBrandGroups,
  onClearSidebarFilter,
  onOpenProfile2,
  scheduleFocusByKey,
}: SettingsViewProps) {
  const [activeTab, setActiveTab] = useState<SettingsTabId>('filters');

  const [langLimit, setLangLimit] = useState(INITIAL_GRID_COUNT);
  const [catLimit, setCatLimit] = useState(INITIAL_GRID_COUNT);
  const [sidebarBrandLimit, setSidebarBrandLimit] = useState(INITIAL_GRID_COUNT);
  const [sidebarCatLimit, setSidebarCatLimit] = useState(INITIAL_GRID_COUNT);
  const [customBrandLimit, setCustomBrandLimit] = useState(INITIAL_GRID_COUNT);

  const [newProfileName, setNewProfileName] = useState('');
  const [settingsConfirmDeleteProfile, setSettingsConfirmDeleteProfile] = useState(false);
  const [backupMessage, setBackupMessage] = useState<string | null>(null);
  const [backupError, setBackupError] = useState<string | null>(null);
  const backupInputRef = useRef<HTMLInputElement | null>(null);

  const disabledBrandSet = useMemo(
    () => new Set(store.disabledBrandGroups.map((k) => k.toLowerCase())),
    [store.disabledBrandGroups]
  );

  const activeStepOrderText = [
    'Menu',
    stepLabel(store.playerStep2Mode),
    ...(store.playerStep3Mode !== 'none' ? [stepLabel(store.playerStep3Mode)] : []),
    ...(store.playerStep4Mode !== 'none' ? [stepLabel(store.playerStep4Mode)] : []),
  ].join(' → ');

  const languageItems = useMemo(
    () =>
      store.availableLanguages.length > 0
        ? store.availableLanguages
        : [
            { name: 'Bangla', count: 0 },
            { name: 'Hindi', count: 0 },
            { name: 'Urdu', count: 0 },
            { name: 'English', count: 0 },
            { name: 'Chinese', count: 0 },
          ],
    [store.availableLanguages]
  );
  const visibleLanguages = languageItems.slice(0, langLimit);
  const visibleCategories = store.availableCategories.slice(0, catLimit);
  const visibleSidebarBrands = sidebarBrandOptions.slice(0, sidebarBrandLimit);
  const visibleSidebarCategories = sidebarCategoryOptions.slice(0, sidebarCatLimit);
  const visibleCustomBrands = detectedBrandGroups.slice(0, customBrandLimit);

  const scanStatusSummary = useMemo(() => {
    const modeText =
      store.scanMode === 'first_time'
        ? 'First time only'
        : store.scanMode === 'on_launch'
        ? 'Every launch'
        : `Every ${store.scanIntervalDays}d`;

    const lastScanText =
      store.lastScanAt > 0
        ? new Date(store.lastScanAt).toLocaleString(undefined, {
            month: 'short',
            day: 'numeric',
            hour: 'numeric',
            minute: '2-digit',
          })
        : 'Not scanned yet';

    let nextScanText = 'On manual scan';
    if (store.scanMode === 'on_launch') {
      nextScanText = 'Next launch';
    } else if (store.scanMode === 'every_n_days') {
      if (store.lastScanAt <= 0) {
        nextScanText = 'Due on next launch';
      } else {
        const leftMs =
          store.lastScanAt + store.scanIntervalDays * 86_400_000 - Date.now();
        const leftDays = Math.ceil(leftMs / 86_400_000);
        nextScanText = leftDays <= 0 ? 'Due on next launch' : `In ${leftDays}d`;
      }
    } else if (store.lastScanAt <= 0) {
      nextScanText = 'Pending first scan';
    } else {
      nextScanText = 'Completed';
    }

    return { modeText, lastScanText, nextScanText };
  }, [store.lastScanAt, store.scanIntervalDays, store.scanMode]);

  return (
    <div className="space-y-4 pl-6 pr-7 pt-[18px] pb-8">
      {/* Header + Category Tab Bar */}
      <div className="space-y-3">
        <div className="flex flex-wrap items-end justify-between gap-3">
          <div>
            <h1 className="font-display text-[22px] font-bold tracking-tight text-[#f5f5f7]">
              Settings
            </h1>
            <p className="mt-0.5 text-xs text-[#b4b4be]">
              Configure language and category filters, Home layout, player steps, and full data backup.
            </p>
          </div>
          <div className="flex items-center gap-2 text-xs text-[#9e9eaa] tabular-nums">
            <span>{store.workingChannels.length} live channels</span>
            <span aria-hidden="true">·</span>
            <span>{store.playlists.length} playlists</span>
            <span aria-hidden="true">·</span>
            <span>{store.favoriteChannels.length} favorites</span>
          </div>
        </div>

        <nav
          aria-label="Settings sections"
          className="inline-flex max-w-full flex-wrap items-center gap-1.5 rounded-xl border border-white/8 bg-[#101015] p-1"
        >
          {SETTINGS_TABS.map((tab) => {
            const active = activeTab === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                onClick={() => setActiveTab(tab.id)}
                className={`whitespace-nowrap shrink-0 rounded-lg px-3.5 py-2 text-[12.5px] transition-all duration-150 outline-none focus-visible:ring-2 focus-visible:ring-white ${
                  active
                    ? 'bg-[#e50914] font-bold text-white shadow-sm'
                    : 'font-medium text-[#b4b4be] hover:bg-white/8 hover:text-white'
                }`}
              >
                {tab.label}
              </button>
            );
          })}
        </nav>
      </div>

      {/* TAB 1: FILTERS & SIDEBAR */}
      {activeTab === 'filters' && (
        <div className="space-y-4">
          {/* Languages */}
          <section className="space-y-3 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
            <div className="flex flex-wrap items-center justify-between gap-2.5">
              <div>
                <h2 className="text-[15px] font-semibold text-[#f5f5f7]">
                  Languages ({languageItems.length})
                </h2>
                <p className="mt-0.5 text-xs text-[#b4b4be]">
                  Priority order: Bangla, Hindi, Urdu, English, Chinese, then top remaining. Active:{' '}
                  <span className="font-semibold text-white">
                    {store.isAllLanguagesSelected
                      ? 'All Languages'
                      : store.selectedLanguages.length === 0
                      ? 'None (All OFF)'
                      : store.selectedLanguages
                          .filter((l) => l !== ALL_LANGUAGES_SENTINEL)
                          .slice()
                          .sort()
                          .join(', ')}
                  </span>
                  . Counts update live based on enabled categories.
                </p>
              </div>
              <div className="flex shrink-0 items-center gap-2">
                <TvActionButton
                  label="All Languages"
                  primary={store.isAllLanguagesSelected}
                  compact
                  dataFocusKey="settings_all_langs"
                  onClick={() => store.clearLanguages()}
                />
                <TvActionButton
                  label="Turn All OFF"
                  compact
                  disabled={store.selectedLanguages.length === 0}
                  onClick={() => store.turnAllLanguagesOff()}
                />
              </div>
            </div>

            {store.availableLanguages.length === 0 && (
              <p className="text-[11.5px] text-[#9e9eaa]">
                Scan playlists to detect all channel languages. Your defaults (Bangla, Hindi) are pre-selected below:
              </p>
            )}

            <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 lg:grid-cols-4">
              {visibleLanguages.map((lang) => {
                const enabled =
                  !store.isAllLanguagesSelected && store.selectedLanguages.includes(lang.name);
                return (
                  <TvFixedGridTile
                    key={lang.name}
                    title={lang.name}
                    subtitle={store.availableLanguages.length > 0 ? `${lang.count} ch` : 'Priority'}
                    statusText={enabled ? 'ON' : 'OFF'}
                    active={enabled}
                    onClick={() => store.toggleLanguage(lang.name)}
                  />
                );
              })}
            </div>

            <GridPaginationBar
              shownCount={visibleLanguages.length}
              totalCount={languageItems.length}
              onMore={() => setLangLimit((prev) => prev + GRID_MORE_STEP)}
              onLess={() => setLangLimit(INITIAL_GRID_COUNT)}
            />

            {store.otherLanguageBreakdown.length > 0 && (
              <p className="border-t border-white/6 pt-2.5 text-[11.5px] text-[#9e9eaa]">
                Inside Other:{' '}
                {store.otherLanguageBreakdown.map((c) => `${c.name} (${c.count})`).join(' · ')} — toggle any category below.
              </p>
            )}
          </section>

          {/* Categories & areas */}
          <section className="space-y-3 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
            <div className="flex flex-wrap items-center justify-between gap-2.5">
              <div>
                <h2 className="text-[15px] font-semibold text-[#f5f5f7]">
                  Categories &amp; areas ({store.availableCategories.length})
                </h2>
                <p className="mt-0.5 text-xs text-[#b4b4be]">
                  Sorted with highest-channel categories first and fixed in position when toggled. Counts update live from enabled Languages.
                </p>
              </div>
              {store.availableCategories.length > 0 && (
                <div className="flex shrink-0 items-center gap-2">
                  <TvActionButton
                    label={
                      store.disabledCategories.length > 0
                        ? `Turn All ON (${store.disabledCategories.length} off)`
                        : 'Turn All ON'
                    }
                    compact
                    disabled={store.disabledCategories.length === 0}
                    onClick={store.enableAllCategories}
                  />
                  <TvActionButton
                    label="Turn All OFF"
                    compact
                    disabled={
                      !store.availableCategories.some(
                        (c) =>
                          !store.disabledCategories.includes(
                            c.name.trim().toLowerCase() || 'other'
                          )
                      )
                    }
                    onClick={store.disableAllCategories}
                  />
                </div>
              )}
            </div>

            {store.availableCategories.length === 0 ? (
              <p className="text-[11.5px] text-[#9e9eaa]">
                Scan playlists to detect all categories and regional areas.
              </p>
            ) : (
              <>
                <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 lg:grid-cols-4">
                  {visibleCategories.map((cat) => {
                    const key = cat.name.trim().toLowerCase() || 'other';
                    const enabled = !store.disabledCategories.includes(key);
                    return (
                      <TvFixedGridTile
                        key={cat.name}
                        title={cat.name}
                        subtitle={`${cat.count} ch`}
                        statusText={enabled ? 'ON' : 'OFF'}
                        active={enabled}
                        onClick={() => store.toggleCategoryEnabled(cat.name)}
                      />
                    );
                  })}
                </div>
                <GridPaginationBar
                  shownCount={visibleCategories.length}
                  totalCount={store.availableCategories.length}
                  onMore={() => setCatLimit((prev) => prev + GRID_MORE_STEP)}
                  onLess={() => setCatLimit(INITIAL_GRID_COUNT)}
                />
              </>
            )}
          </section>

          {/* Sidebar brand & category shortcuts */}
          <section className="space-y-3 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
            <div className="flex flex-wrap items-center justify-between gap-2.5">
              <div>
                <h2 className="text-[15px] font-semibold text-[#f5f5f7]">
                  Sidebar brand &amp; category shortcuts ({store.sidebarPinned.length} pinned)
                </h2>
                <p className="mt-0.5 text-xs text-[#b4b4be]">
                  Pin brands or categories to the left sidebar. Up to 5 show directly; extras move under &ldquo;More&rdquo;. Counts match active filters.
                </p>
              </div>
              {(sidebarBrandOptions.length > 0 || sidebarCategoryOptions.length > 0) && (
                <TvActionButton
                  label={`Clear all (${store.sidebarPinned.length})`}
                  compact
                  disabled={store.sidebarPinned.length === 0}
                  onClick={() => {
                    store.clearSidebarPinned();
                    onClearSidebarFilter();
                  }}
                />
              )}
            </div>

            {sidebarBrandOptions.length === 0 && sidebarCategoryOptions.length === 0 ? (
              <p className="text-[11.5px] text-[#9e9eaa]">
                Scan playlists first to pick brands and categories for your sidebar.
              </p>
            ) : (
              <div className="space-y-4 pt-1">
                {sidebarBrandOptions.length > 0 && (
                  <div className="space-y-2.5">
                    <p className="text-xs font-semibold text-[#b4b4be]">
                      Brands ({sidebarBrandOptions.length})
                    </p>
                    <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 lg:grid-cols-4">
                      {visibleSidebarBrands.map((group) => {
                        const token = `brand:${group.key}`;
                        const pinned = store.sidebarPinned.includes(token);
                        return (
                          <TvFixedGridTile
                            key={token}
                            title={group.name}
                            subtitle={`${group.count} ch`}
                            statusText={pinned ? 'PINNED' : 'PIN'}
                            active={pinned}
                            onClick={() => store.toggleSidebarPinned(token)}
                          />
                        );
                      })}
                    </div>
                    <GridPaginationBar
                      shownCount={visibleSidebarBrands.length}
                      totalCount={sidebarBrandOptions.length}
                      onMore={() => setSidebarBrandLimit((prev) => prev + GRID_MORE_STEP)}
                      onLess={() => setSidebarBrandLimit(INITIAL_GRID_COUNT)}
                    />
                  </div>
                )}

                {sidebarCategoryOptions.length > 0 && (
                  <div className="space-y-2.5 border-t border-white/6 pt-3">
                    <p className="text-xs font-semibold text-[#b4b4be]">
                      Categories ({sidebarCategoryOptions.length})
                    </p>
                    <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 lg:grid-cols-4">
                      {visibleSidebarCategories.map((cat) => {
                        const token = `cat:${cat.key}`;
                        const pinned = store.sidebarPinned.includes(token);
                        return (
                          <TvFixedGridTile
                            key={token}
                            title={cat.name}
                            subtitle={`${cat.count} ch`}
                            statusText={pinned ? 'PINNED' : 'PIN'}
                            active={pinned}
                            onClick={() => store.toggleSidebarPinned(token)}
                          />
                        );
                      })}
                    </div>
                    <GridPaginationBar
                      shownCount={visibleSidebarCategories.length}
                      totalCount={sidebarCategoryOptions.length}
                      onMore={() => setSidebarCatLimit((prev) => prev + GRID_MORE_STEP)}
                      onLess={() => setSidebarCatLimit(INITIAL_GRID_COUNT)}
                    />
                  </div>
                )}
              </div>
            )}
          </section>

          {/* Hidden channels */}
          {store.hiddenChannels.length > 0 && (
            <section className="flex flex-wrap items-center justify-between gap-3.5 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
              <div className="min-w-0 flex-1">
                <h2 className="text-[15px] font-semibold text-[#f5f5f7]">Hidden channels</h2>
                <p className="mt-0.5 text-xs text-[#b4b4be]">
                  {store.hiddenChannels.length} channel(s) hidden from Home, Search, Favorites, and watch lists.
                </p>
              </div>
              <TvActionButton
                label="Restore All"
                compact
                onClick={() => {
                  store.restoreAllHidden('standard');
                  scheduleFocusByKey('settings_all_langs');
                }}
              />
            </section>
          )}
        </div>
      )}

      {/* TAB 2: HOME & DISPLAY */}
      {activeTab === 'display' && (
        <div className="space-y-4">
          {/* Thumbnail size */}
          <section className="space-y-3 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
            <div>
              <h2 className="text-[15px] font-semibold text-[#f5f5f7]">Thumbnail size</h2>
              <p className="mt-0.5 text-xs text-[#b4b4be]">
                Choose how many channel cards appear per row across Home, Favorites, and Search.
              </p>
            </div>
            <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-3">
              {(
                [
                  { id: 'small', title: 'Small', sub: '4 cards per row' },
                  { id: 'medium', title: 'Medium', sub: '3 cards per row' },
                  { id: 'large', title: 'Large', sub: '2 large cards per row' },
                ] as const
              ).map((opt) => (
                <TvFixedGridTile
                  key={opt.id}
                  title={opt.title}
                  subtitle={opt.sub}
                  statusText={store.thumbnailSize === opt.id ? 'ACTIVE' : 'USE'}
                  active={store.thumbnailSize === opt.id}
                  onClick={() => store.setThumbnailSize(opt.id)}
                />
              ))}
            </div>
          </section>

          {/* Home screen rows ON/OFF */}
          <section className="space-y-3 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
            <div>
              <h2 className="text-[15px] font-semibold text-[#f5f5f7]">Home screen rows</h2>
              <p className="mt-0.5 text-xs text-[#b4b4be]">
                Toggle horizontal shelves on Home. Rows start with 20 channels and load 10 more as you scroll right.
              </p>
            </div>
            <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-4">
              <TvFixedGridTile
                title="Favorites"
                subtitle="Saved channels"
                statusText={store.showHomeFavorites ? 'ON' : 'OFF'}
                active={store.showHomeFavorites}
                onClick={() => store.setShowHomeFavorites(!store.showHomeFavorites)}
              />
              <TvFixedGridTile
                title="Frequently Watched"
                subtitle="Top played"
                statusText={store.showHomeFrequent ? 'ON' : 'OFF'}
                active={store.showHomeFrequent}
                onClick={() => store.setShowHomeFrequent(!store.showHomeFrequent)}
              />
              <TvFixedGridTile
                title="Recently Watched"
                subtitle="Watch history"
                statusText={store.showHomeRecent ? 'ON' : 'OFF'}
                active={store.showHomeRecent}
                onClick={() => store.setShowHomeRecent(!store.showHomeRecent)}
              />
              <TvFixedGridTile
                title="Category Rows"
                subtitle="Playlist shelves"
                statusText={store.showHomeCategories ? 'ON' : 'OFF'}
                active={store.showHomeCategories}
                onClick={() => store.setShowHomeCategories(!store.showHomeCategories)}
              />
            </div>
          </section>

          {/* Custom brand categories */}
          <section className="space-y-3 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
            <div className="flex flex-wrap items-center justify-between gap-2.5">
              <div>
                <h2 className="text-[15px] font-semibold text-[#f5f5f7]">
                  Custom brand categories (&gt; 5 channels)
                </h2>
                <p className="mt-0.5 text-xs text-[#b4b4be]">
                  Groups channels sharing a leading brand name (e.g. Sony, Colors, Zee) into dedicated Home shelves.
                </p>
              </div>
              <div className="flex shrink-0 items-center gap-2">
                <TvActionButton
                  label={`Brand Rows: ${store.customBrandRowsEnabled ? 'ON' : 'OFF'}`}
                  primary={store.customBrandRowsEnabled}
                  compact
                  onClick={() => store.setCustomBrandRowsEnabled(!store.customBrandRowsEnabled)}
                />
                {store.customBrandRowsEnabled && (
                  <TvActionButton
                    label="Turn All ON"
                    compact
                    disabled={disabledBrandSet.size === 0}
                    onClick={store.enableAllBrandGroups}
                  />
                )}
              </div>
            </div>

            {store.customBrandRowsEnabled &&
              (detectedBrandGroups.length === 0 ? (
                <p className="text-[11.5px] text-[#9e9eaa]">
                  Scan playlists first to detect brand groups with more than 5 matching channels.
                </p>
              ) : (
                <div className="space-y-2.5 border-t border-white/6 pt-3">
                  <p className="text-xs font-semibold text-[#b4b4be]">
                    Detected brands ({detectedBrandGroups.length})
                  </p>
                  <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 lg:grid-cols-4">
                    {visibleCustomBrands.map((group) => {
                      const enabled = !disabledBrandSet.has(group.key);
                      return (
                        <TvFixedGridTile
                          key={group.key}
                          title={group.name}
                          subtitle={`${group.channels.length} ch`}
                          statusText={enabled ? 'ON' : 'OFF'}
                          active={enabled}
                          onClick={() => store.toggleBrandGroup(group.key)}
                        />
                      );
                    })}
                  </div>
                  <GridPaginationBar
                    shownCount={visibleCustomBrands.length}
                    totalCount={detectedBrandGroups.length}
                    onMore={() => setCustomBrandLimit((prev) => prev + GRID_MORE_STEP)}
                    onLess={() => setCustomBrandLimit(INITIAL_GRID_COUNT)}
                  />
                </div>
              ))}
          </section>

          {/* Channel latency filter */}
          <section className="space-y-3 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
            <div>
              <h2 className="text-[15px] font-semibold text-[#f5f5f7]">Channel latency filter</h2>
              <p className="mt-0.5 text-xs text-[#b4b4be]">
                Working channels are sorted fastest-first. Limit latency to keep only fast-responding streams on Home.
              </p>
            </div>
            <div className="flex flex-wrap gap-2">
              {LATENCY_OPTIONS.map((opt) => (
                <TvActionButton
                  key={opt.value}
                  label={opt.label}
                  primary={store.maxLatencyMs === opt.value}
                  compact
                  onClick={() => store.setMaxLatencyMs(opt.value)}
                />
              ))}
            </div>
          </section>
        </div>
      )}

      {/* TAB 3: PLAYER & REMOTE */}
      {activeTab === 'player' && (
        <div className="space-y-4">
          {/* Player Down 4-Step Control Settings */}
          <section className="space-y-3 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 className="text-[15px] font-semibold text-[#f5f5f7]">
                  Player Down-button controls (4 steps)
                </h2>
                <p className="mt-0.5 text-xs text-[#b4b4be]">
                  Step 1 is fixed to Menu. Choose Step 2, optionally enable or skip Step 3 and Step 4, and set overlay stay duration.
                </p>
              </div>
              <span className="text-xs font-semibold text-[#ffb4b8]">
                {activeStepOrderText}
              </span>
            </div>

            <div className="space-y-3 border-t border-white/6 pt-3">
              <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
                <span className="font-semibold text-[#f5f5f7]">Step 1</span>
                <span className="text-[#9e9eaa]">Menu (Fixed)</span>
              </div>

              <div className="space-y-1.5 border-t border-white/6 pt-2.5">
                <p className="text-xs font-semibold text-[#b4b4be]">
                  Step 2 · <span className="text-white">{stepLabel(store.playerStep2Mode)}</span>
                </p>
                <div className="flex flex-wrap gap-2">
                  {STEP2_OPTIONS.map((opt) => (
                    <TvActionButton
                      key={opt.value}
                      label={opt.label}
                      primary={store.playerStep2Mode === opt.value}
                      compact
                      onClick={() => store.setPlayerStep2Mode(opt.value)}
                    />
                  ))}
                </div>
              </div>

              <div className="space-y-1.5 border-t border-white/6 pt-2.5">
                <p className="text-xs font-semibold text-[#b4b4be]">
                  Step 3 (optional) ·{' '}
                  <span className="text-white">{stepLabel(store.playerStep3Mode)}</span>
                </p>
                <div className="flex flex-wrap gap-2">
                  {OPTIONAL_STEP_OPTIONS.map((opt) => (
                    <TvActionButton
                      key={opt.value}
                      label={opt.label}
                      primary={store.playerStep3Mode === opt.value}
                      compact
                      onClick={() => store.setPlayerStep3Mode(opt.value)}
                    />
                  ))}
                </div>
              </div>

              <div className="space-y-1.5 border-t border-white/6 pt-2.5">
                <p className="text-xs font-semibold text-[#b4b4be]">
                  Step 4 (optional) ·{' '}
                  <span className="text-white">{stepLabel(store.playerStep4Mode)}</span>
                </p>
                <div className="flex flex-wrap gap-2">
                  {OPTIONAL_STEP_OPTIONS.map((opt) => (
                    <TvActionButton
                      key={opt.value}
                      label={opt.label}
                      primary={store.playerStep4Mode === opt.value}
                      compact
                      onClick={() => store.setPlayerStep4Mode(opt.value)}
                    />
                  ))}
                </div>
              </div>

              <div className="space-y-1.5 border-t border-white/6 pt-2.5">
                <p className="text-xs font-semibold text-[#b4b4be]">
                  Controls active duration ·{' '}
                  <span className="text-white tabular-nums">
                    {store.playerControlsTimeoutSeconds}s
                  </span>
                </p>
                <div className="flex flex-wrap gap-2">
                  {([5, 8, 10, 15, 20, 30, 45, 60] as const).map((sec) => (
                    <TvActionButton
                      key={sec}
                      label={`${sec}s`}
                      primary={store.playerControlsTimeoutSeconds === sec}
                      compact
                      onClick={() => store.setPlayerControlsTimeoutSeconds(sec)}
                    />
                  ))}
                </div>
              </div>
            </div>
          </section>

          {/* Stream Error Auto-Skip */}
          <section className="space-y-3 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
            <div>
              <h2 className="text-[15px] font-semibold text-[#f5f5f7]">Stream error auto-skip</h2>
              <p className="mt-0.5 text-xs text-[#b4b4be]">
                Choose how long to wait before skipping an unavailable channel, and which buttons appear on the transparent error card.
              </p>
            </div>
            <div className="space-y-3 border-t border-white/6 pt-3">
              <div className="space-y-1.5">
                <p className="text-xs font-semibold text-[#b4b4be]">Skip delay</p>
                <div className="flex flex-wrap gap-2">
                  {([0, 1, 2, 3, 5, 8, 10] as const).map((sec) => (
                    <TvActionButton
                      key={sec}
                      label={sec === 0 ? 'Off' : `${sec}s`}
                      primary={store.errorSkipSeconds === sec}
                      compact
                      onClick={() => store.setErrorSkipSeconds(sec)}
                    />
                  ))}
                </div>
              </div>
              <div className="space-y-1.5 border-t border-white/6 pt-2.5">
                <p className="text-xs font-semibold text-[#b4b4be]">Overlay buttons</p>
                <div className="flex flex-wrap gap-2">
                  <TvActionButton
                    label={`Skip now: ${store.showSkipNowButton ? 'ON' : 'OFF'}`}
                    primary={store.showSkipNowButton}
                    compact
                    onClick={() => store.setShowSkipNowButton((v) => !v)}
                  />
                  <TvActionButton
                    label={`Stay here: ${store.showStayHereButton ? 'ON' : 'OFF'}`}
                    primary={store.showStayHereButton}
                    compact
                    onClick={() => store.setShowStayHereButton((v) => !v)}
                  />
                </div>
              </div>
            </div>
          </section>

          {/* Google TV Remote & Voice Tips */}
          <section className="space-y-2.5 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
            <h2 className="text-[15px] font-semibold text-[#f5f5f7]">
              Google TV Remote &amp; Voice Tips
            </h2>
            <div className="divide-y divide-white/6 text-xs text-[#b4b4be]">
              <p className="py-2">
                Press Left from the edge (or hover the rail) to expand navigation; press Right or Back to collapse it.
              </p>
              <p className="py-2">
                Search boxes stay inactive until clicked or pressed OK, and Hold OK or Right-click on any channel card opens channel options.
              </p>
              <p className="pt-2">
                Full screen: Left and Right switch channels within your current category before advancing to the next category; Down steps through Menu, Step 2, Step 3, and Step 4.
              </p>
            </div>
          </section>
        </div>
      )}

      {/* TAB 4: PROFILE & DATA (Polished Scan Schedule, Profile 2, and Full Data Backup) */}
      {activeTab === 'data' && (
        <div className="space-y-4">
          {/* Channel scan schedule */}
          <section className="space-y-3.5 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <h2 className="text-[15px] font-semibold text-[#f5f5f7]">Channel scan schedule</h2>
                <p className="mt-0.5 text-xs text-[#b4b4be]">
                  Choose when playlists verify live channels in the background.
                </p>
              </div>
              <TvActionButton
                label={store.scanProgress.active ? 'Scanning...' : 'Re-scan now'}
                primary
                compact
                disabled={store.scanProgress.active}
                onClick={() => void store.scanScopePlaylists('standard')}
              />
            </div>

            <div className="grid grid-cols-1 gap-3 border-y border-white/6 py-3 sm:grid-cols-3">
              <div>
                <div className="text-[11px] font-medium text-[#9e9eaa]">Active schedule</div>
                <div className="mt-0.5 text-sm font-semibold text-[#f5f5f7]">
                  {scanStatusSummary.modeText}
                </div>
              </div>
              <div>
                <div className="text-[11px] font-medium text-[#9e9eaa]">Last scanned</div>
                <div className="mt-0.5 text-sm font-semibold text-[#f5f5f7] tabular-nums">
                  {scanStatusSummary.lastScanText}
                </div>
              </div>
              <div>
                <div className="text-[11px] font-medium text-[#9e9eaa]">Next check</div>
                <div className="mt-0.5 text-sm font-semibold text-[#f5f5f7] tabular-nums">
                  {scanStatusSummary.nextScanText}
                </div>
              </div>
            </div>

            <div className="space-y-2.5">
              <div className="flex flex-wrap gap-2">
                {(
                  [
                    { id: 'first_time', label: 'First time only' },
                    { id: 'on_launch', label: 'Every launch' },
                    { id: 'every_n_days', label: `Every ${store.scanIntervalDays}d` },
                  ] as Array<{ id: ScanMode; label: string }>
                ).map((opt) => (
                  <TvActionButton
                    key={opt.id}
                    label={opt.label}
                    primary={store.scanMode === opt.id}
                    compact
                    onClick={() => store.setScanMode(opt.id)}
                  />
                ))}
              </div>

              {store.scanMode === 'every_n_days' && (
                <div className="space-y-1.5 border-t border-white/6 pt-2.5">
                  <p className="text-xs font-semibold text-[#b4b4be]">Repeat interval</p>
                  <div className="flex flex-wrap items-center gap-2">
                    {[1, 2, 3, 7, 14, 30].map((d) => (
                      <TvActionButton
                        key={d}
                        label={`${d}d`}
                        primary={store.scanIntervalDays === d}
                        compact
                        onClick={() => store.setScanIntervalDays(d)}
                      />
                    ))}
                    <TvActionButton
                      label="-1d"
                      compact
                      onClick={() => store.setScanIntervalDays(Math.max(1, store.scanIntervalDays - 1))}
                    />
                    <TvActionButton
                      label="+1d"
                      compact
                      onClick={() => store.setScanIntervalDays(Math.min(365, store.scanIntervalDays + 1))}
                    />
                  </div>
                </div>
              )}
            </div>
          </section>

          {/* Separate profile (optional) */}
          <section className="space-y-3.5 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <h2 className="text-[15px] font-semibold text-[#f5f5f7]">
                  Separate profile (optional)
                </h2>
                <p className="mt-0.5 text-xs text-[#b4b4be]">
                  Create a 2nd profile with its own playlists, favorites, and watch lists. Hidden from the sidebar until created.
                </p>
              </div>
              <div className="text-right text-xs text-[#9e9eaa]">
                <div>
                  Status:{' '}
                  <span className="font-semibold text-[#f5f5f7]">
                    {store.profile2Enabled ? store.profile2Name : 'Not created'}
                  </span>
                </div>
                {store.profile2Enabled && (
                  <div className="mt-0.5 tabular-nums">
                    {store.incPlaylists.length} playlists · {store.incFavoriteChannels.length} fav
                  </div>
                )}
              </div>
            </div>

            <div className="border-t border-white/6 pt-3">
              {!store.profile2Enabled ? (
                <form
                  onSubmit={(e) => {
                    e.preventDefault();
                    store.createProfile2(newProfileName.trim() || 'Profile 2');
                    setNewProfileName('');
                    scheduleFocusByKey('settings_profile_action');
                  }}
                  className="flex flex-wrap items-center gap-2.5"
                >
                  <TvTextField
                    value={newProfileName}
                    onValueChange={setNewProfileName}
                    placeholder="Profile name (e.g. Profile 2)"
                    maxLength={28}
                    accent="indigo"
                    className="min-w-[220px] flex-1"
                  />
                  <TvActionButton
                    type="submit"
                    label="Create Profile"
                    primary
                    compact
                    accent="indigo"
                    dataFocusKey="settings_profile_action"
                  />
                </form>
              ) : (
                <div className="space-y-3">
                  <div className="flex flex-wrap gap-2">
                    <TvActionButton
                      label={`Open ${store.profile2Name}`}
                      primary
                      compact
                      accent="indigo"
                      dataFocusKey="settings_profile_action"
                      onClick={onOpenProfile2}
                    />
                    {settingsConfirmDeleteProfile ? (
                      <>
                        <TvActionButton
                          label="Confirm Delete"
                          primary
                          compact
                          accent="danger"
                          onClick={() => {
                            setSettingsConfirmDeleteProfile(false);
                            store.deleteProfile2();
                            scheduleFocusByKey('settings_profile_action');
                          }}
                        />
                        <TvActionButton
                          label="Cancel"
                          compact
                          onClick={() => {
                            setSettingsConfirmDeleteProfile(false);
                            scheduleFocusByKey('settings_profile_action');
                          }}
                        />
                      </>
                    ) : (
                      <TvActionButton
                        label="Delete Profile"
                        compact
                        onClick={() => setSettingsConfirmDeleteProfile(true)}
                      />
                    )}
                  </div>

                  <div className="space-y-1.5 border-t border-white/6 pt-2.5">
                    <p className="text-xs font-semibold text-[#b4b4be]">
                      Auto-delete if unused for
                    </p>
                    <div className="flex flex-wrap gap-2">
                      {AUTO_DELETE_OPTIONS.map((opt) => (
                        <TvActionButton
                          key={opt.value}
                          label={opt.label}
                          primary={store.profile2AutoDeleteDays === opt.value}
                          compact
                          accent="indigo"
                          onClick={() => store.setProfile2AutoDeleteDays(opt.value)}
                        />
                      ))}
                    </div>
                  </div>
                </div>
              )}
            </div>
          </section>

          {/* Backup & Restore Full App Data */}
          <section className="space-y-3.5 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
            <div>
              <h2 className="text-[15px] font-semibold text-[#f5f5f7]">Backup &amp; Restore Data</h2>
              <p className="mt-0.5 text-xs text-[#b4b4be]">
                Save playlists, working channels, favorites, hidden list, settings, and 2nd profile data into one file (`iptv-data-backup-...`) for smooth recovery after reset.
              </p>
            </div>

            <div className="grid grid-cols-2 gap-3 border-y border-white/6 py-3 sm:grid-cols-4">
              <div>
                <div className="text-[11px] font-medium text-[#9e9eaa]">Playlists</div>
                <div className="mt-0.5 text-base font-semibold text-[#f5f5f7] tabular-nums">
                  {store.playlists.length}
                </div>
              </div>
              <div>
                <div className="text-[11px] font-medium text-[#9e9eaa]">Favorites</div>
                <div className="mt-0.5 text-base font-semibold text-[#f5f5f7] tabular-nums">
                  {store.favoriteChannels.length}
                </div>
              </div>
              <div>
                <div className="text-[11px] font-medium text-[#9e9eaa]">Hidden</div>
                <div className="mt-0.5 text-base font-semibold text-[#f5f5f7] tabular-nums">
                  {store.hiddenChannels.length}
                </div>
              </div>
              <div>
                <div className="text-[11px] font-medium text-[#9e9eaa]">2nd Profile</div>
                <div className="mt-0.5 text-base font-semibold text-[#f5f5f7] tabular-nums">
                  {store.profile2Enabled ? store.profile2Name : 'Off'}
                </div>
              </div>
            </div>

            <input
              ref={backupInputRef}
              type="file"
              accept=".json,application/json"
              className="hidden"
              onChange={async (e) => {
                const file = e.target.files?.[0];
                e.target.value = '';
                if (!file) return;
                try {
                  const text = await file.text();
                  const res = store.importBackupData(text, 'standard');
                  if (res.ok) {
                    setBackupError(null);
                    const parts = [
                      res.playlistCount > 0 ? `${res.playlistCount} playlist(s)` : '',
                      `${res.favCount} favorite(s)`,
                      `${res.hiddenCount} hidden`,
                      res.restoredSettings ? 'settings' : '',
                      res.restoredProfile2 ? '2nd profile' : '',
                    ].filter(Boolean);
                    setBackupMessage(`Imported ${parts.join(', ')}.`);
                  } else {
                    setBackupMessage(null);
                    setBackupError(res.error ?? 'Could not import backup file.');
                  }
                } catch {
                  setBackupMessage(null);
                  setBackupError('Failed to read the selected backup file.');
                }
              }}
            />

            <div className="flex flex-wrap gap-2">
              <TvActionButton
                label="Export Data"
                primary
                compact
                onClick={() => {
                  const json = store.exportBackupData('standard');
                  const blob = new Blob([json], { type: 'application/json' });
                  const url = URL.createObjectURL(blob);
                  const a = document.createElement('a');
                  a.href = url;
                  a.download = `iptv-data-backup-${new Date().toISOString().slice(0, 10)}.json`;
                  document.body.appendChild(a);
                  a.click();
                  document.body.removeChild(a);
                  URL.revokeObjectURL(url);
                  setBackupError(null);
                  setBackupMessage(
                    `Exported ${store.playlists.length} playlist(s), ${store.favoriteChannels.length} favorite(s), ${store.hiddenChannels.length} hidden, settings${store.profile2Enabled ? `, and ${store.profile2Name}` : ''}.`
                  );
                }}
              />
              <TvActionButton
                label="Import Data"
                compact
                onClick={() => backupInputRef.current?.click()}
              />
            </div>

            {backupMessage && (
              <p className="rounded-lg border border-emerald-500/30 bg-emerald-950/30 px-3 py-2 text-xs text-emerald-300">
                {backupMessage}
              </p>
            )}
            {backupError && (
              <p className="rounded-lg border border-[#e50914]/35 bg-[#e50914]/15 px-3 py-2 text-xs text-red-200">
                {backupError}
              </p>
            )}
          </section>

          {/* Utilities row: Refresh EPG & Restore Defaults */}
          <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
            <section className="flex flex-wrap items-center justify-between gap-3.5 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
              <div className="min-w-0 flex-1">
                <h2 className="text-[15px] font-semibold text-[#f5f5f7]">
                  Refresh program guide (EPG)
                </h2>
                <p className="mt-0.5 text-xs text-[#b4b4be]">
                  Updates the running show and time range displayed on channel thumbnails.
                </p>
              </div>
              <TvActionButton
                label="Refresh EPG"
                compact
                onClick={() => void store.refreshAllEpg('standard')}
              />
            </section>

            <section className="flex flex-wrap items-center justify-between gap-3.5 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
              <div className="min-w-0 flex-1">
                <h2 className="text-[15px] font-semibold text-[#f5f5f7]">
                  Restore default 3 playlists
                </h2>
                <p className="mt-0.5 text-xs text-[#b4b4be]">
                  Resets to BDIX IPTV, Mrgify BDIX IPTV, and Rokon IPTV and rescans.
                </p>
              </div>
              <TvActionButton
                label="Reset Defaults"
                compact
                onClick={() => store.resetDefaultPlaylists()}
              />
            </section>
          </div>

          {/* Android TV App & About */}
          <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
            <section className="space-y-2.5 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5 lg:col-span-2">
              <h2 className="text-[15px] font-semibold text-[#f5f5f7]">
                Android TV App &amp; Source
              </h2>
              <p className="text-xs text-[#b4b4be]">
                Play BDIX, LAN, and HTTP streams directly on the native Android TV ExoPlayer APK with Google TV voice search and D-pad remote control.
              </p>
              <div className="flex flex-wrap items-center gap-2 pt-0.5">
                <a
                  href={APK_DOWNLOAD_URL}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-[#e50914] px-3.5 py-2 text-xs font-bold text-white transition-all hover:scale-[1.03] hover:bg-[#f1f1f1] hover:text-[#0f0f0f]"
                >
                  <Download className="h-3.5 w-3.5" />
                  Download IPTV APK
                </a>
                <a
                  href="/api/export-android-project"
                  download="IPTV-AndroidTV-Project.zip"
                  className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg border border-white/10 bg-[#24242c] px-3.5 py-2 text-xs font-medium text-[#e6e6ee] transition-all hover:scale-[1.03] hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f]"
                >
                  <FolderArchive className="h-3.5 w-3.5" />
                  Download Source ZIP
                </a>
                <a
                  href={REPO_URL}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg border border-white/10 bg-[#24242c] px-3.5 py-2 text-xs font-medium text-[#e6e6ee] transition-all hover:scale-[1.03] hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f]"
                >
                  <ExternalLink className="h-3.5 w-3.5" />
                  GitHub Repo
                </a>
              </div>
            </section>

            <section className="space-y-2 rounded-xl border border-white/8 bg-[#141419] p-4 sm:p-5">
              <h2 className="text-[15px] font-semibold text-[#f5f5f7]">About &amp; Developer</h2>
              <p className="text-xs text-[#b4b4be]">
                Credit: <span className="font-semibold text-[#f5f5f7]">Shahidul Islam</span>
              </p>
              <a
                href="mailto:sirony15@gmail.com"
                className="inline-flex items-center gap-1.5 rounded-lg border border-white/10 bg-[#24242c] px-3 py-2 text-xs font-medium text-[#f5f5f7] transition-all hover:bg-[#f1f1f1] hover:font-bold hover:text-[#0f0f0f]"
              >
                <Mail className="h-3.5 w-3.5" />
                sirony15@gmail.com
              </a>
            </section>
          </div>
        </div>
      )}
    </div>
  );
}
