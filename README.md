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

## Permanent Fix for "Package Conflicts" on Update (One-Time Setup)
By default, GitHub Actions creates a fresh random debug signing key on every run, which makes Android TV reject updates. Set these **4 GitHub Secrets** once so every future build uses the exact same persistent release key and updates cleanly in place:

1. Generate a keystore once on your computer:
   ```bash
   keytool -genkeypair -v -keystore iptv-release.jks -alias iptv -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Convert `iptv-release.jks` to a single-line Base64 string:
   - **macOS / Linux:** `base64 < iptv-release.jks | tr -d '\n'`
   - **Windows PowerShell:** `[Convert]::ToBase64String([IO.File]::ReadAllBytes("iptv-release.jks")) | Set-Clipboard`
3. Open **GitHub → Settings → Secrets and variables → Actions → New repository secret** and add:
   - `ANDROID_KEYSTORE_BASE64` — the Base64 string from step 2
   - `ANDROID_KEYSTORE_PASSWORD` — the keystore password you chose
   - `ANDROID_KEY_ALIAS` — `iptv`
   - `ANDROID_KEY_PASSWORD` — the key password you chose
4. Keep a safe backup of `iptv-release.jks` (never commit it to git — it is ignored by `.gitignore`).
5. Trigger the workflow once. On your TV: **Export Data** in Settings, uninstall the old random-key debug build **one last time**, install the new signed `IPTV-AndroidTV.apk`, and **Import Data**. Every update after that installs right over the existing app without conflicts.

## Install on Xiaomi TV Box / Google TV
```bash
adb connect <TV_BOX_IP>:5555
adb install -r IPTV-AndroidTV.apk
```
Or download `IPTV-AndroidTV.apk` from the static page and install it from USB / Send Files to TV.
