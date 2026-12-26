# Cooper

[![GitHub release (latest SemVer)](https://img.shields.io/github/v/release/Khaledhassan12/Cooper.svg?logo=github&label=Release&cacheSeconds=3600)](https://github.com/Khaledhassan12/Cooper/releases/latest)
[![GitHub all releases](https://img.shields.io/github/downloads/Khaledhassan12/Cooper/total.svg?logo=github&label=Downloads&cacheSeconds=3600)](https://github.com/Khaledhassan12/Cooper/releases/latest)

[![Get it on Orion Store](https://raw.githubusercontent.com/RookieEnough/Orion-Store/main/assets/orion-badge.png)](https://rookieenough.github.io/Orion-Data/app/?id=orvitube-pro)

*Available on [Orion Store](https://rookieenough.github.io/Orion-Data/app/?id=orvitube-pro) and [GitHub Releases](https://github.com/Khaledhassan12/Cooper/releases/latest).*

**Cooper • By Khaled Banzema** is a free, independently maintained, open-source Android video and music client built for speed, audio quality, and clean customization. It brings together ad-free video playback, Shorts, Hype discovery, and the **Cooper Music** music experience with synced lyrics, downloads, background/floating playback, casting, Android Auto, and signed in-app updates.

Cooper is derived from an upstream open-source project; the original project and copyright information are documented in the [required attributions](THIRD_PARTY_NOTICES.md).

## Features

### Video, Shorts & Discovery
- Smooth video playback, **Shorts**, **Hype** discovery, trending charts, and a configurable Home feed
- **Background playback**, **floating / PiP player**, Most Replayed markers, and seek filmstrip previews
- **Dual captions**, transcripts, comment translation, and optional voice translation (disabled by default)
- Local & account subscriptions with per-channel unwatched upload counters and notification history

### Cooper Music & Audio
- Dedicated **Cooper Music** music player with animated transport controls, crossfade, sleep timer, and home-screen widgets
- **Synced lyrics**, romanization, **Karaoke** vocal separation, and **Canvas** visuals
- **Equalizer**, headphone EQ profiles, bass boost, **Slowed + Reverb**, spatial/HRTF audio, and bit-perfect mode
- **Android Auto** support with car media browsing and lyrics

### Downloads, Performance & Customization
- Fast parallel video & audio downloads with **partial-download playback**, smart offline recovery, clip ranges, subtitles, and embedded cover art/tags
- **Battery Saver dashboard** with daily/7-day watch stats, storage manager, and lazy-loaded player panels
- Customizable glass UI, themes, fonts, accents, progress colors, **app lock**, and **casting** (Cast v2 / DIAL)
- Built-in signed **in-app updates**, **remote notices**, in-app **bug/idea reporting**, and settings backup/transfer

## Screenshots

<table>
  <tr>
    <th>Video Search</th>
    <th>Cooper Music Player</th>
    <th>Settings</th>
  </tr>
  <tr>
    <td><img src="docs/screenshots/video-search.webp" alt="Cooper video search results" width="260"></td>
    <td><img src="docs/screenshots/music-player.webp" alt="Cooper Music music player and playback controls" width="260"></td>
    <td><img src="docs/screenshots/settings.webp" alt="Cooper settings and customization options" width="260"></td>
  </tr>
</table>

## Android app

- App name: **Cooper**
- Application ID: `khaled.banzema.productions.cooper`
- Android 7.0 and later

[Get it on Orion Store](https://rookieenough.github.io/Orion-Data/app/?id=orvitube-pro) · [Releases](https://github.com/Khaledhassan12/Cooper/releases) · [APK test builds](https://github.com/Khaledhassan12/Cooper/actions) · [Report an issue](https://github.com/Khaledhassan12/Cooper/issues)

## Build

Clone with submodules and build the debug APK:

```sh
git clone --recurse-submodules https://github.com/Khaledhassan12/Cooper.git
cd Cooper
./gradlew :mobile:assembleStmobileDebug 
```

Release signing uses the original Cooper permanent signing key. See [build instructions](docs/BUILDING.md).

## Open source

Licensed under GPL-3.0. [License](LICENSE) · [Required copyright and third-party notices](THIRD_PARTY_NOTICES.md). Original copyright and third-party notices are preserved. Existing Cooper users must manually install the first migration APK from this repository; subsequent updates use the new public release feed.
