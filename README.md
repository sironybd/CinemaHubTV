# CinemaHub — Smart Android TV App

Live static preview & APK download page: **https://sironybd.github.io/CinemaHub/**  
Direct APK release link (built by GitHub Actions): **https://github.com/sironybd/CinemaHub/releases/download/latest/CinemaHub-AndroidTV.apk**

## Important GitHub Pages Fix (One-Time Setting)
If `https://sironybd.github.io/CinemaHub/` shows a blank page, GitHub Pages is serving the unbuilt root Vite `index.html` instead of `docs/index.html`.
1. Open **Settings → Pages** in `sironybd/CinemaHub`.
2. Under **Build and deployment**, set **Source** to **Deploy from a branch** → Branch: **`main`** → Folder: **`/docs`** (or set Source to **GitHub Actions** to use `.github/workflows/deploy-pages.yml`).
3. Save and wait ~30 seconds — `https://sironybd.github.io/CinemaHub/` will load the static preview & APK download page immediately.

## Automated Android TV APK Build
The full Kotlin + Jetpack Compose for TV + Media3 ExoPlayer Android Studio project lives directly inside **`/android/`**.
Every push to `main` triggers **`.github/workflows/build-apk.yml`**, which compiles `CinemaHub-AndroidTV.apk` and automatically publishes it to **Releases (`latest`)** and workflow **Artifacts**.

## Install on Xiaomi TV Box
```bash
adb connect <XIAOMI_TV_BOX_IP>:5555
adb install -r CinemaHub-AndroidTV.apk
```
Or download `CinemaHub-AndroidTV.apk` from the static page and install it from USB / Send Files to TV.
