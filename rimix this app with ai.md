# Rimix This App With AI (IPTV App Prompt & Feature Guide)

Copy and paste the instructions below to an AI when you want to rebuild or remix this app:

---

## Prompt Instructions (Copy This Part)

Build an **Android TV Live IPTV app** called **IPTV** (`com.cinemahub.tv`) designed for a **TV remote control** (like Xiaomi TV Box on Android TV 14 with 2 GB RAM). Keep the design clean, dark, and smooth like YouTube TV, with crisp focus highlights so every button is easy to see and use with D-pad Up, Down, Left, Right, OK, and Back.

---

### 1. Built-in Default Playlists & TV Guide (EPG)
Include these 3 built-in playlists turned **ON** by default on first launch, and automatically load their EPG TV schedules:

1. **BDIX IPTV**
   - Playlist URL: `https://raw.githubusercontent.com/saeidrahmanbd/BDIX-IPTV/main/IPTV-Playlist.m3u`
   - EPG URL: `https://raw.githubusercontent.com/saeidrahmanbd/BDIX-IPTV/main/epg/epg.xml`
2. **Mrgify BDIX IPTV**
   - Playlist URL: `https://github.com/abusaeeidx/Mrgify-BDIX-IPTV/raw/main/playlist.m3u`
3. **Rokon IPTV**
   - Playlist URL: `https://raw.githubusercontent.com/time2shine/Rokon-IPTV/main/playlist.m3u`
   - EPG URL: `https://rokon-iptv.pages.dev/epg.xml.gz`

---

### 2. Left Sidebar Menu (Must Never Open Automatically)
- Keep a slim **64dp collapsed icon rail** on the left side with:
  - **Home**
  - **Favorites**
  - **Playlists**
  - **Search**
  - **Pinned Brand or Category Shortcuts** (show up to 5 directly, put extra pinned shortcuts inside a **"More"** button)
  - **Optional 2nd Profile** (hidden until the user creates it in Settings)
  - **Settings**
- **Strict rule**: The sidebar must **never** open or take focus automatically when channels load, scans finish, buttons disappear, or screens change. It should **only** open when the user is already on the left edge of a page and presses the **Left** button on the remote (or taps the rail). Pressing **Right** or **Back** closes it.

---

### 3. Fast Playlist Scanner & Playlist Tab Controls
Inside the **Playlists** tab:
- **Fast 500-Channel Batch Scanning**:
  - Whenever scanning playlists, check **at most 500 channels per batch** using fast parallel stream checks (keep favorites and recently watched channels checked first).
  - Show a **Scan Batch Control Bar** inside the Playlists tab showing how many channels are scanned and how many unscanned channels remain, with buttons for:
    - **Continue Next 500** (scans the next 500 unscanned channels without reloading playlists)
    - **Scan All** (scans all remaining or all channels at once)
    - **Rescan 500** (re-fetches playlists and scans the first 500)
    - **Stop Scan** (stops immediately and keeps all live channels found so far)
- **Add & Manage Playlists**:
  - **Add Link**: Paste 1 or multiple `http://` / `https://` M3U links at once (supports optional playlist name and EPG XML URL).
  - **Import Files**: Import local `.m3u` / `.m3u8` / `.txt` files from TV storage.
  - Per-playlist card with **On/Off**, **Scan 500**, **Edit**, and **Delete** buttons plus working/offline/unscanned/total counts.
- **Channel Inspector & Search Inside Playlists**:
  - Search bar that searches across **all** channels (live, offline, unscanned, and hidden).
  - Filter tabs: **All**, **Non-working**, **Unscanned**, **Working**, and **Hidden**.
  - Quick buttons on each channel row: **Favorite (★/☆)**, **Retest**, **Play**, or **Restore** (for hidden channels).
- **Smart Duplicate Cleanup**:
  - Automatically remove duplicate channels across playlists, always keeping the fastest working stream and never deleting favorited channels.

---

### 4. Home Screen & Smart Rows
- **Top Header Bar**: App title + live count, **Search box** (opens TV keyboard only when OK is pressed), **Clear** button, **Voice** button (Google TV voice search), **Scan** button, and **Playlists** shortcut.
- **Horizontal Channel Shelves**:
  - **Favorites**
  - **Frequently Watched** (sorted by watch count)
  - **Recently Watched** (last 10 watched channels)
  - **Custom Brand Rows** (automatically groups channels sharing a brand name like Sony, Colors, Zee when > 5 channels exist)
  - **Category Rows** (shows categories with > 10 channels; smaller groups go into **Other**)
  - Each row starts with 20 channels and loads 10 more smoothly as you scroll right.
- **Channel Cards**:
  - Show channel logo (cached with Coil for low RAM), channel name, category, latency speed (`ms`), current TV show title & time from EPG, and live program progress bar.
- **Hold OK Quick Menu**:
  - Holding **OK** on any channel opens a popup to **Play**, **Add/Remove Favorite**, **Remove from Recent/Frequent**, or **Hide Channel**.

---

### 5. Fullscreen TV Player & Remote Controls
- Use a **single ExoPlayer instance** (Media3) with careful memory limits so low-RAM TV boxes never freeze or get killed when switching channels.
- **Fullscreen Remote Actions (Step 0)**:
  - **Left / Right**: Switch to previous or next channel inside the current category first, then continue to the next category. Show a brief corner channel banner and a small left/right edge loading spinner.
  - **Channel Up / Channel Down**: Switch across all working channels.
  - **OK or Down**: Open Step 1 overlay menu.
  - **Back**: Exit fullscreen back to the menu.
- **4-Step Down Button Controller**:
  - **Step 1 (Menu)**: Shows channel title, category, live EPG show & progress bar, and buttons for **Play/Pause**, **Audio Sync**, **Favorite**, **Hide**, and **Exit**.
    - **Audio Sync Panel**: Let the user delay audio per channel (`-500ms`, `-100ms`, `+100ms`, `+500ms`, `0ms Reset`, and `Auto Sync`) and save each channel's sync setting.
  - **Step 2, Step 3, Step 4 (Quick Channel Strips)**: Press **Down** again to step through horizontal channel strips right inside the player. Each step can be customized in Settings (**Recently Watched**, **Most Frequent**, **Favorites**, **Category**, **All Channels**, or **Off/Skip** for Steps 3 & 4).
  - Auto-hide the overlay after a user-chosen timeout (5s to 60s).
- **Broken Stream Auto-Skip**:
  - If a channel fails or times out, show a clean error card with a countdown (default 3s, configurable 0s–10s) and optional **Skip now**, **Retry**, **Stay here**, and **Exit** buttons.

---

### 6. Favorites, Search & Optional 2nd Private Profile
- **Favorites Tab**: Grid of all favorited channels (even preserved if offline) with Hold-OK menu and clean focus handling when removing items.
- **Search Tab**: Dedicated grid search across working channels with Google TV keyboard and Voice Search support.
- **Optional 2nd Profile (Private Workspace)**:
  - Hidden until created in Settings.
  - Has its own completely separate playlists, working list, favorites, hidden channels, and watch counts.
  - Supports custom profile name, optional **4+ digit PIN lock**, and **auto-delete timer** if unused (`Off`, `7d`, `14d`, `30d`, `60d`, `90d`).

---

### 7. Settings Tabs (4 Sections)
Organize Settings into 4 clear tabs:
1. **Filters & Sidebar**:
   - **Languages**: Auto-detect languages (priority order: Bangla, Hindi, Urdu, English, Chinese, then others). Defaults to **Bangla + Hindi** selected, with **All Languages** and **Turn All OFF** buttons.
   - **Categories & Areas**: Toggle individual categories ON/OFF, with **Turn All ON** / **Turn All OFF** and live counts.
   - **Sidebar Shortcuts**: Pin/unpin favorite brands or categories directly to the left sidebar.
   - **Restore Hidden Channels**: One button to restore all hidden channels.
2. **Home & Display**:
   - **Thumbnail Size**: Small (4 per row), Medium (3 per row), Large (2 per row).
   - **Home Rows ON/OFF**: Toggle Favorites, Frequent, Recent, Category rows, and individual Custom Brand rows.
   - **Latency Filter**: Any, `≤ 800ms`, `≤ 400ms`, or `≤ 200ms`.
3. **Player & Remote**:
   - Customize Down-button Step 2, Step 3, and Step 4.
   - Choose overlay timeout (`5s` to `60s`).
   - Customize stream error auto-skip delay (`Off` or `1s` to `10s`) and toggle **Skip now** / **Stay here** buttons.
4. **Profile & Data**:
   - **Scan Schedule**: First time only, Every launch, or Every N days (1–365 days).
   - **2nd Profile Manager**: Create, open, PIN-lock, auto-delete, or delete Profile 2.
   - **Full Backup & Restore**: Export and import a single JSON file (`iptv-data-backup-YYYY-MM-DD.json`) containing all playlists, channels, favorites, hidden channels, settings, audio sync offsets, and 2nd profile data.
   - **Refresh EPG**, **Reset Default 3 Playlists**, and **Crash Code & Diagnostics Viewer** (records crash code, last remote action, and stack trace if the app ever crashes so it can be viewed inside the app).

---

### 8. APK Build Workflow
- Include a GitHub Actions workflow (`.github/workflows/build-apk.yml`) to build the Android TV debug/release APK automatically.
