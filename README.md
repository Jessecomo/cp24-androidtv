# CP24 Live for Android TV (unofficial)

Opens straight into CP24's live news stream, full screen, on Android TV / Google TV / NVIDIA Shield.
No browser, no clicking around.

## [⬇ Download CP24Live.apk](https://github.com/Jessecomo/cp24-androidtv/releases/latest/download/CP24Live.apk)

> **Unofficial.** This is a fan-made wrapper around the live player CP24 publishes on its own website.
> It is not affiliated with, endorsed by, or supported by CP24 or Bell Media. All content, ads and
> trademarks belong to their owners. The app does not modify or bypass anything; it just opens
> CP24's public web player full screen.

## Install on your TV with Downloader

1. On your TV, install **Downloader** (by AFTVnews) from the Play Store.
2. Allow it to install apps: **Settings → Device Preferences → Security & restrictions → Unknown sources → Downloader** (the menu names vary a little by device).
3. Open Downloader and enter this page's address: `github.com/Jessecomo/cp24-androidtv`
4. Click **Download CP24Live.apk** above, then **Install**.
5. Open **CP24 Live** from your TV's home screen.

Updating: repeat the same steps. The new version installs over the old one.

## Remote controls

| Button | What it does |
|---|---|
| **OK** or **Play/Pause** | Pause / resume (or start the stream if it didn't start by itself) |
| **Back** | Exit the app |
| **Home** | Leave the app (the stream stops) |
| **Volume** | Works normally |

The stream starts by itself when the app opens, sometimes after an ad. If it ever freezes or you
fall behind live, exit with **Back** and reopen the app.

## Requirements

- Android TV / Google TV with Android 5.0 or newer
- The stream may only be available in Canada

## Building it yourself

No Android Studio or Gradle needed; `build.ps1` (Windows PowerShell) calls the SDK tools directly.

1. Put a JDK 17 in `.tools\jdk\<folder>`, Android build-tools 34 in `.tools\sdk\build-tools\<folder>`
   and Android platform 34 in `.tools\sdk\platforms\<folder>`.
2. Run `.\build.ps1`. It creates `CP24Live.apk`, generating a signing key (`cp24tv.keystore`) the
   first time.

Note: an APK built with your own key can't install over the released one. Uninstall first.
