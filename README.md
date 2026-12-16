# OrviTube

OrviTube is an independently maintained Android video and music client by Guru Mandal, based on [MeeTube](https://github.com/yashoncode/meetube). This repository is the public source and signed release destination for OrviTube.

## Features

- Video playback, Shorts, OrviTune music and background playback
- Downloads, captions, equalizer and playback controls
- Customizable interface, account support and casting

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
