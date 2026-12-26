# IPTV — Smart Android TV App

Live static preview & APK download page: **https://sironybd.github.io/iptv/**  
Direct APK release link (built by GitHub Actions): **https://github.com/sironybd/iptv/releases/download/latest/IPTV-AndroidTV.apk**

## GitHub Pages Setup (One-Time Setting)
1. Open **Settings → Pages** in `sironybd/iptv`.
2. Under **Build and deployment**, set **Source** to **Deploy from a branch** → Branch: **`main`** → Folder: **`/docs`** (or set Source to **GitHub Actions** to use `.github/workflows/deploy-pages.yml`).
3. Save and wait ~30–60 seconds — `https://sironybd.github.io/iptv/` will load the static preview & APK download page.

## Automated Android TV APK Build
The full Kotlin + Jetpack Compose for TV + Media3 ExoPlayer Android Studio project lives inside **`/android/`**.
Every push to `main` triggers **`.github/workflows/build-apk.yml`**, which compiles `IPTV-AndroidTV.apk` with an auto-incrementing version code and automatically publishes it to **Releases (`latest`)** and workflow **Artifacts**.

## Reinstall Tip (Backup & Restore)
If Android TV shows an update conflict when installing a newer APK, use **Settings → Backup & Restore → Export Data** first (with robust local fallback storage at `Android/data/com.cinemahub.tv/files/` when no file manager app is installed on TV), uninstall the old app, install the new `IPTV-AndroidTV.apk`, and tap **Import Data**.

## Install on Xiaomi TV Box / Google TV
```bash
adb connect <TV_BOX_IP>:5555
adb install -r IPTV-AndroidTV.apk
```
Or download `IPTV-AndroidTV.apk` from the static page and install it from USB / Send Files to TV.

