# OrviTube

[![GitHub release (latest SemVer)](https://img.shields.io/github/v/release/guru-mandal/OrviTube-Pro.svg?logo=github&label=Release&cacheSeconds=3600)](https://github.com/guru-mandal/OrviTube-Pro/releases/latest)
[![GitHub all releases](https://img.shields.io/github/downloads/guru-mandal/OrviTube-Pro/total.svg?logo=github&label=Downloads&cacheSeconds=3600)](https://github.com/guru-mandal/OrviTube-Pro/releases/latest)

[![Get it on Orion Store](https://raw.githubusercontent.com/RookieEnough/Orion-Store/main/assets/orion-badge.png)](https://rookieenough.github.io/Orion-Data/app/?id=orvitube-pro)

*Orion Store listing is pending review; the link may not be active yet.*

**OrviTube • By Guru Mandal** is a free, independently maintained, open-source Android video and music client featuring OrviTune, Shorts, Hype discovery, background playback, a floating player, customizable playback controls and in-app updates. This repository contains the public source and signed Android releases.

OrviTube is derived from an upstream open-source project; the original project and copyright information are documented in the [required attributions](THIRD_PARTY_NOTICES.md).

## Features

- Video playback, Shorts, OrviTune music and background playback
- Downloads, captions, equalizer and playback controls
- Customizable interface, account support and casting

## Screenshots

<table>
  <tr>
    <th>Video Search</th>
    <th>OrviTune Music Player</th>
    <th>Settings</th>
  </tr>
  <tr>
    <td><img src="docs/screenshots/video-search.webp" alt="OrviTube video search results" width="260"></td>
    <td><img src="docs/screenshots/music-player.webp" alt="OrviTune music player and playback controls" width="260"></td>
    <td><img src="docs/screenshots/settings.webp" alt="OrviTube settings and customization options" width="260"></td>
  </tr>
</table>

## Android app

- App name: **OrviTube**
- Package: `com.orvitube.guru`
- Android 7.0 and later

[APK test builds](https://github.com/guru-mandal/OrviTube-Pro/actions) · [Releases](https://github.com/guru-mandal/OrviTube-Pro/releases) · [Report an issue](https://github.com/guru-mandal/OrviTube-Pro/issues)

## Build

Clone with submodules and build the debug APK:

```sh
git clone --recurse-submodules https://github.com/guru-mandal/OrviTube-Pro.git
cd OrviTube-Pro
./gradlew :mobile:assembleStmobileDebug 
```

Release signing uses the original OrviTube permanent signing key. See [build instructions](docs/BUILDING.md).

## Open source

Licensed under GPL-3.0. [License](LICENSE) · [Required copyright and third-party notices](THIRD_PARTY_NOTICES.md). Original copyright and third-party notices are preserved. Existing OrviTube users must manually install the first migration APK from this repository; subsequent updates use the new public release feed.
