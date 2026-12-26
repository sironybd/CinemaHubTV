# Rimix This App With AI — Complete IPTV Android TV App Blueprint

Copy and paste this entire document to an AI assistant to rebuild, remix, or extend this exact **Android TV Live IPTV** application (**IPTV**, package `com.cinemahub.tv`).

---

## 1. Identity, Target Hardware & Tech Stack
- **App Name**: `IPTV`
- **Package ID**: `com.cinemahub.tv`
- **Developer Credit**: Shahidul Islam (`sirony15@gmail.com`)
- **Primary Target Device**: **Xiaomi TV Box (`MiTV-AFKR0`), Android TV 14, 2 GB RAM** (also supports Android TV 6.0+ / API 23+).
- **Core Stack**:
  - Kotlin + Jetpack Compose for TV (`androidx.tv:tv-material:1.0.0`, Compose BOM `2024.09.02`)
  - `compileSdk = 34`, `minSdk = 23`, `targetSdk = 34`
  - **Media3 ExoPlayer `1.4.1`** (`exoplayer`, `exoplayer-hls`, `ui`)
  - **Jetpack DataStore Preferences `1.1.1`** (plus JSON cache files for large channel lists)
  - **Coil `2.7.0`** (memory cache capped at 15%, disk cache 24 MB in `coil_logo_cache`, `allowRgb565(true)`, `crossfade(false)` for low RAM)
  - **OkHttp `4.12.0`** (parallel M3U/EPG fetching and fast stream probing)
- **CI / APK Build**: GitHub Actions workflow `.github/workflows/build-apk.yml`.

---

## 2. Native Google TV Visual Design Tokens (`CinemaHubTheme.kt`)
Follow a clean, calm, living-room-legible **native Google TV** dark aesthetic with flat matte surfaces, subtle hairline borders, and crisp white focus pills with dark ink (zero layout shift on focus):
- `CinemaBlack` (App Canvas): `#0E0E12`
- `CinemaRail` (Collapsed Left Rail): `#121218`
- `CinemaSurface` (Cards & Modals): `#18181F`
- `CinemaSurfaceVariant` (Elevated Inputs/Tiles): `#23232D`
- `CinemaRed` (Primary Brand Accent): `#E50914`
- `CinemaText` (Primary Ink): `#F5F5F8`
- `CinemaMuted` (Secondary Ink): `#A8A8B8`
- **Profile 2 (Private Workspace) Accent**:
  - `IncognitoAccent`: `#818CF8`
  - `IncognitoSurface`: `#13131B`
  - `IncognitoCanvas`: `#0B0B12`
- **Shapes & Focus Rules**:
  - Action buttons (`TvActionButton`), filter chips (`TvFilterChip`), and sidebar nav items (`SidebarNavItem` / `SidebarShortcutItem`): **stadium pills (`RoundedCornerShape(999.dp)`)**, solid `#F5F5F8` fill + `#0E0E12` ink + `1.dp` white border + gentle `1.03f` scale on focus.
  - Settings & dialog cards (`SettingCard`, `SettingRowCard`, `BackupFolderPickerDialog`, `BackupFileChooserDialog`): **matte rounded cards (`16.dp`–`20.dp` radius)** with `White 8%`–`14%` hairline border.
  - Setting selection tiles (`FixedSettingTile`): `12.dp` radius, active red-tinted dark fill (`#271619`), crisp white focus fill (`#F1F1F1`) with dark ink.

---

## 3. Kotlin File Architecture Map
- `android/app/src/main/java/com/cinemahub/tv/MainActivity.kt`
  - Entry point, installs `CrashDiagnostics` uncaught handler, configures low-RAM Coil `ImageLoader`, wires Google TV Voice Search (`RecognizerIntent`) and playlist file picker (`OpenMultipleDocuments` safely wrapped in `runCatching`). **No external file picker intents are used for backup/restore.**
- `android/app/src/main/java/com/cinemahub/tv/data/Models.kt`
  - Core models: `IptvPlaylist`, `IptvChannel`, `ChannelStatus` (`WORKING`, `OFFLINE`, `RESTRICTED`, `UNTESTED`), `EpgProgram`, `EpgSnapshot`, `NavSection`, `PlaylistScope` (`STANDARD`, `INCOGNITO`), `ScanProgress`.
- `android/app/src/main/java/com/cinemahub/tv/data/CatalogData.kt`
  - Default 3 playlists + EPG URLs, `inferChannelLanguage(...)`, `detectBrandGroups(...)`, `buildDisplayCategories(...)`, `effectiveCategory(...)`, `normalizeStreamUrl(...)`, `findEpgSnapshot(...)`, `MAX_RECENT_DISPLAY = 10`, `DEFAULT_SELECTED_LANGUAGES`, `ALL_LANGUAGES_SENTINEL`, `sha256Hex(...)`.
- `android/app/src/main/java/com/cinemahub/tv/data/MediaServerClient.kt`
  - Parallel M3U/M3U8 parser, XMLTV / `.xml.gz` EPG fetcher, fast stream health prober returning `status`, `latencyMs`, and `statusReason`.
- `android/app/src/main/java/com/cinemahub/tv/data/PreferencesRepository.kt`
  - 3-phase fast boot data (`FastBootData`, `StartupData`), DataStore keys, cached channel/favorite/hidden snapshot JSON persistence, **Full Backup v3 JSON builder & parser** (`buildFullBackupJson`, `parseFullBackupJson`), and `saveBackupFolder(...)`.
- `android/app/src/main/java/com/cinemahub/tv/data/BackupStorage.kt`
  - **100% in-app storage engine** with ZERO DocumentsUI/file-manager intents. Uses `MediaStore.Downloads` & `MediaStore.Files` (`IS_PENDING`) on Android 10–14 so backups survive app uninstall with zero special permissions, plus direct POSIX support for USB drives, subfolders, and private app storage fallback.
- `android/app/src/main/java/com/cinemahub/tv/data/CrashDiagnostics.kt`
  - Records uncaught crashes with crash code, summary, last remote action, exception line, and full stack trace in `filesDir`.
- `android/app/src/main/java/com/cinemahub/tv/ui/theme/CinemaHubTheme.kt`
  - Native Google TV dark theme tokens.
- `android/app/src/main/java/com/cinemahub/tv/ui/screens/TvComponents.kt`
  - Reusable Google TV components: `TvActionButton`, `TvFilterChip`, `YouTubeChannelCard`, `CrashReportDialog`, `LoadingCircleSpinner`.
- `android/app/src/main/java/com/cinemahub/tv/ui/screens/BackupDialogs.kt`
  - 100% D-pad friendly in-app modals: `BackupFolderPickerDialog` (root locations, subfolder browser, `+ Create IPTV-Backups`, optional `Allow All Files Access`) and `BackupFileChooserDialog` (auto-discovers `.json` backups across Downloads, Documents, USB, and App Storage with size/date/location and `RESTORE`/`APP` badge).
- `android/app/src/main/java/com/cinemahub/tv/ui/screens/CinemaHubScreens.kt`
  - Root `CinemaHubApp` orchestrating 3-phase progressive boot, strict opt-in left sidebar rail, navigation, standard & Profile 2 isolated state, scanning, `IptvPlayerScreen` launch (full parity between Main & Profile 2), `SettingsScreen` wiring, and in-app backup/restore dialogs (JSON serialization on `Dispatchers.Default`, file I/O on `Dispatchers.IO`).
- `android/app/src/main/java/com/cinemahub/tv/ui/screens/HomeAndCatalogScreens.kt`
  - `HomeIptvScreen` (shelves, search bar, voice search, progressive horizontal loading, Hold-OK quick menu) and `FavoritesIptvScreen`.
- `android/app/src/main/java/com/cinemahub/tv/ui/screens/LiveTvAndSearchScreens.kt`
  - `PlaylistsIptvScreen`, `IncognitoWorkspaceScreen` (Profile 2), `SearchIptvScreen`, and `TvTextField` (click-to-activate so D-pad browsing never pops the keyboard unexpectedly).
- `android/app/src/main/java/com/cinemahub/tv/ui/screens/DetailsAndPlayerScreens.kt`
  - `IptvPlayerScreen` with **True Load-First-Then-Switch Seamless Standby ExoPlayer**, `ChannelAudioDelayProcessor` (per-channel audio delay), 4-step Down controller, corner loading toast, directional buffering indicator, and auto-skip error card.
- `android/app/src/main/java/com/cinemahub/tv/ui/screens/SettingsScreen.kt`
  - 4-tab Google TV settings interface (`Filters & Sidebar`, `Home & Display`, `Player & Remote`, `Profile & Data`).

---

## 4. Built-in Default Playlists & TV Guide (EPG)
Turned **ON** by default on first launch:
1. **BDIX IPTV**
   - Playlist URL: `https://raw.githubusercontent.com/saeidrahmanbd/BDIX-IPTV/main/IPTV-Playlist.m3u`
   - EPG URL: `https://raw.githubusercontent.com/saeidrahmanbd/BDIX-IPTV/main/epg/epg.xml`
2. **Mrgify BDIX IPTV**
   - Playlist URL: `https://github.com/abusaeeidx/Mrgify-BDIX-IPTV/raw/main/playlist.m3u`
3. **Rokon IPTV**
   - Playlist URL: `https://raw.githubusercontent.com/time2shine/Rokon-IPTV/main/playlist.m3u`
   - EPG URL: `https://rokon-iptv.pages.dev/epg.xml.gz`

---

## 5. Strict Left Sidebar Rail Rules (Must Never Auto-Open)
- Fixed slim **64dp collapsed icon rail** (expands to **220dp overlay** with dimmed scrim when intentionally opened; never pushes or reflows main content).
- Entries in exact deterministic focus order:
  1. `Home`
  2. `Favorites`
  3. `Playlists`
  4. `Search`
  5. Up to 5 pinned Brand/Category shortcuts + `More (N)` overflow toggle
  6. Optional `Profile 2` (hidden until enabled in Settings)
  7. `Settings`
- **Strict Focus Rule**:
  - `sidebarFocusArmed` defaults to `false`; the rail must **never** open or steal focus on startup, scan completion, item removal, or screen transitions.
  - Only opens when the user is already at the far-left edge of a screen and presses `DPAD_LEFT` (or taps the rail). Pressing `DPAD_RIGHT` or `Back` closes it cleanly.
  - Dialogs and Hold-OK menus set `sidebarFocusGuard = true` while open.

---

## 6. True Seamless "Load First, Then Switch" Player (Zero Black Screen)
Works **identically** in **Main Profile** and **Separate Profile (Profile 2)**!
- **Standby Preload Architecture (`PlayerHolder` in `DetailsAndPlayerScreens.kt`)**:
  - `PlayerView` sets **`setKeepContentOnPlayerReset(true)`** and **`setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)`** so the last live frame remains visible with zero black flash during any swap.
  - When pressing Next/Prev (`Left`/`Right`, `CH+`/`CH-`, or stepping inside Steps 2–4 strips):
    1. A **220ms rapid-zap debounce** lets users jump multiple channels quickly without spawning wasted decoders; the corner toast updates immediately to the target channel with a subtle loading spinner (`"Loading next channel…"`).
    2. The currently playing `activePlayer` **keeps playing live video & audio uninterrupted**.
    3. An on-demand **muted `standbyPlayer`** (`volume = 0f`, **no video surface attached yet**, `handleAudioFocus = false` so it never steals audio focus from the live channel) prepares the target stream using a lean buffer (`minBufferMs = 2000`, `maxBufferMs = 6000`, `bufferForPlaybackMs = 1000`, `bufferForPlaybackAfterRebufferMs = 1800`, `targetBufferBytes = 4 MB`).
    4. When `standbyPlayer` reaches **`Player.STATE_READY`**, it performs an **atomic handoff**: mutes/pauses the old player, attaches `playerView.player = standbyPlayer`, sets `volume = 1f` and `playWhenReady = true`, promotes standby to active, updates metadata/recent history/watch counts, and safely releases the old player.
    5. **Failure & Timeout Protection**:
       - If the standby stream fails with a **non-decoder error** (404 / offline / unreachable), or times out after **10 seconds**, the standby is discarded, the **current live channel keeps playing uninterrupted**, and a subtle top-center toast explains (`"Couldn't load [Channel] — staying on [Current]"`).
       - If low-RAM hardware throws a **decoder/codec conflict** (`ERROR_CODE_DECODER_INIT_FAILED`, `ERROR_CODE_DECODING_FAILED`, `ERROR_CODE_DECODING_FORMAT_UNSUPPORTED`), it falls back once to direct single-player switching so the channel still plays.
- **Full Profile 2 Parity**:
  - `incWorkingChannels` preserves playlist/category order (no latency re-sorting mismatch).
  - `incDetectedBrandGroups` and `incRecentIds` are passed directly into `IptvPlayerScreen` and saved to DataStore on every channel switch.
- **4-Step Down Button Controller**:
  - **Step 0 (Fullscreen)**: `Left/Right` seamless zap, `CH+/CH-` zap all, `OK/Down` open Step 1, `Back` exit.
  - **Step 1 (Menu)**: Channel name, category, live EPG show & progress bar, **Play/Pause**, **Audio Sync** (`-500ms`, `-100ms`, `+100ms`, `+500ms`, `0ms Reset`, `Auto Sync` saved per channel), **Favorite**, **Hide**, **Exit**.
  - **Steps 2–4 (Quick Strips)**: Customizable in Settings (`Recent`, `Frequent`, `Favorites`, `Category`, `All`, or `Off` for Steps 3–4).
  - **Audio Delay**: Stock Media3 audio sink whenever sync offset is `0ms`; attaches `ChannelAudioDelayProcessor` only when positive delay (`> 0ms`) is active.
  - **Error Overlay & Auto-Skip**: Configurable countdown (`Off` or `1s–10s`, default `3s`) with optional `Skip now`, `Stay here`, `Retry`, and `Exit` buttons.

---

## 7. 3-Phase Fast Boot & Batch Scanner
- **3-Phase Progressive Startup**:
  1. Phase 1 loads settings, favorites, history, playlists, and compact home preview (`homePreviewChannels`) so Home renders instantly.
  2. Phase 2 loads the full cached Standard channel catalog & imported file channels on a background thread.
  3. Phase 3 lazily loads Profile 2 data and checks auto-delete expiration (`7d`, `14d`, `30d`, `60d`, `90d`).
- **500-Batch Playlist Scanner (`PlaylistsIptvScreen`)**:
  - Scans up to **500 channels per batch**, prioritizing favorites and recently watched channels first.
  - Batch bar controls: **Continue Next 500**, **Scan All**, **Rescan 500**, **Stop Scan**.
  - Per-playlist actions: **On/Off**, **Scan 500**, **Edit** (name/URL/EPG), **Delete**, live counts (`working`, `offline`, `restricted`, `unscanned`, `total`).
  - Channel inspector with search + filter tabs (**All**, **Non-working**, **Unscanned**, **Working**, **Hidden**) and row actions (**Favorite**, **Retest**, **Play**, **Restore**).
  - Smart duplicate cleanup keeps the fastest working stream and never removes favorites.

---

## 8. 100% In-App Backup & Restore (ZERO External File Manager)
Android TV boxes often lack `com.android.documentsui`, causing system file pickers (`ACTION_CREATE_DOCUMENT`, `ACTION_OPEN_DOCUMENT`, `ACTION_OPEN_DOCUMENT_TREE`) to fail with `"no app that can do this operation"`. This app performs **100% of Backup & Restore internally**:
- **Android Manifest Permissions**:
  - `READ_EXTERNAL_STORAGE` (`maxSdkVersion="32"`)
  - `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="29"`)
  - `MANAGE_EXTERNAL_STORAGE` (optional, for browsing arbitrary custom subfolders on Android 11–14)
- **Default Export Location**: Public **Downloads** (`/storage/emulated/0/Download`), written via **`MediaStore.Downloads` with `IS_PENDING`** on Android 10–14 so it requires **zero special permissions** and **survives app uninstall**!
- **In-App Folder Picker (`BackupFolderPickerDialog`)**:
  - Choose **Downloads (Default)**, **Downloads / IPTV-Backups**, **Documents**, **Documents / IPTV-Backups**, connected **USB drives**, browse **Subfolders**, tap **`+ Create IPTV-Backups`**, optional **`Allow All Files Access`**, or **App Private Storage** (clearly labeled `TEMP` — deleted on uninstall).
- **In-App Restore File Chooser (`BackupFileChooserDialog`)**:
  - Automatically scans MediaStore Downloads/Documents, the preferred folder, public `Download`/`Documents` + `IPTV-Backups` subfolders, connected USB drives (root + 1 subfolder level), and private app storage.
  - Lists every `.json` backup file sorted with `iptv-data-backup-*.json` first, then newest date, showing filename, location, size, modified date, and `RESTORE` / `APP` badge.
- **Complete Backup JSON Schema (Version 3)**:
  - Filename format: `iptv-data-backup-YYYY-MM-DD-HHmm.json` (read limit up to 25 MB).
  - Exports & restores:
    - **Main Profile**: `playlists`, full `channels` scan list (up to 20,000, prioritizing tested/favorited; includes `status`, `latencyMs`, `statusReason`, `lastCheckedAt`), `favorites`, `hidden`, `recentIds`, `watchCounts`, `channelSyncOffsets`, `lastScanAt`.
    - **Settings**: `selectedLanguages`, `disabledCategories`, `disabledBrandGroups`, `sidebarPinned`, `scanMode`, `scanIntervalDays`, `thumbnailSize`, `maxLatencyMs`, `playerStep2Mode`, `playerStep3Mode`, `playerStep4Mode`, `playerControlsTimeoutSeconds`, `showHomeFavorites`, `showHomeFrequent`, `showHomeRecent`, `showHomeCategories`, `customBrandRowsEnabled`, `errorSkipSeconds`, `showSkipNowButton`, `showStayHereButton`.
    - **Separate Profile (`profile2`)**: `enabled`, `name`, `autoDeleteDays`, `lastUsedAt`, `pinHash`, `playlists`, full `channels` scan list (up to 10,000), `favorites`, `hidden`, `recentIds`, `watchCounts`, `channelSyncOffsets`.

---

## 9. Complete DataStore Keys (`PreferencesRepository.kt`)
- Standard: `std_playlists_json`, `std_favorites_json`, `std_recent_json`, `std_watch_counts_json`, `std_hidden_ids_json`, `std_file_channels_json`, `std_channel_sync_offsets_json`, `std_selected_languages_json`, `std_selected_languages_configured_v1`, `std_selected_languages_sentinel_v2`
- Display & Filters: `thumbnail_size`, `max_latency_ms`, `show_home_favorites`, `show_home_frequent`, `show_home_recent`, `show_home_categories`, `custom_brand_rows_enabled`, `disabled_brand_groups_json`, `disabled_categories_json`, `sidebar_pinned_json`
- Scanning: `auto_scan_launch`, `scan_mode`, `scan_interval_days`, `last_scan_at`
- Player: `player_step2_mode`, `player_step3_mode`, `player_step4_mode`, `player_controls_timeout_sec`, `error_skip_seconds`, `show_skip_now_button`, `show_stay_here_button`
- Profile 2 (Isolated): `profile2_enabled`, `profile2_name`, `profile2_autodelete_days`, `profile2_last_used_at`, `inc_pin_hash`, `inc_playlists_json`, `inc_favorites_json`, `inc_recent_json`, `inc_watch_counts_json`, `inc_hidden_ids_json`, `inc_file_channels_json`, `inc_channel_sync_offsets_json`
- Backup Folder Preference: `backup_folder_id`, `backup_folder_path`, `backup_folder_label`

---

## 10. Settings Tabs (4 Sections)
1. **Filters & Sidebar**: Languages (priority Bangla, Hindi, Urdu, English, Chinese, then others; default Bangla + Hindi), Categories ON/OFF, Sidebar pinned shortcuts, Restore Hidden Channels.
2. **Home & Display**: Thumbnail Size (`Small` 4/row, `Medium` 3/row, `Large` 2/row), Home shelf toggles, Custom Brand rows, Latency filter (`Any`, `≤800ms`, `≤400ms`, `≤200ms`).
3. **Player & Remote**: Step 2–4 Down-button modes, overlay timeout (`5s–60s`), auto-skip delay (`Off`, `1s–10s`), `Skip now` and `Stay here` button toggles.
4. **Profile & Data**: Scan schedule (`First time`, `On launch`, `Every N days 1–365`), 2nd Profile manager (name, PIN lock, auto-delete timer, delete), **In-App Backup & Restore** (`Save location` status card + full Main & Profile 2 scan metrics + `Export Data`, `Choose Folder`, `Restore Backup`), Refresh EPG, Reset Default 3 Playlists, Crash Code & Diagnostics viewer, About/Developer credit.

---

## 11. Crash Diagnostics & Safety
- `CrashDiagnostics` logs uncaught exceptions with a crash code, summary, last remote action, exception line, and stack trace.
- Shown as a `HEALTHY` / `[CODE]` badge inside Settings -> Profile & Data, plus a popup dialog (`CrashReportDialog`) on next launch with **View Crash Code & Trace** and **Clear Log**.
