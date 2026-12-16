# OrviTube Pro

OrviTube Pro is a separately installable, open-source Android video and music client maintained by Guru Mandal. It is a modified build of OrviTube, with independent app storage, updates and installation identity.

## Features

- Video playback, Shorts, OrviTune music and background playback
- Downloads, captions, equalizer and playback controls
- Customizable interface, account support and casting
- Added as a separate installation for side-by-side testing

## Android app

- App name: **OrviTube Pro**
- Package: `com.orvitube.pro`
- Android 7.0 and later

[APK test builds](https://github.com/guru-mandal/OrviTube-Pro/actions) · [Releases](https://github.com/guru-mandal/OrviTube-Pro/releases) · [Report an issue](https://github.com/guru-mandal/OrviTube-Pro/issues)

## Build

Clone with submodules and build the debug APK:

```sh
git clone --recurse-submodules https://github.com/guru-mandal/OrviTube-Pro.git
cd OrviTube-Pro
./gradlew :mobile:assembleStmobileDebug -PciExactPackage
```

Release signing and update distribution require a dedicated Pro signing key. See [build instructions](docs/BUILDING.md).

## Open source

Licensed under GPL-3.0. [License](LICENSE) · [Required copyright and third-party notices](THIRD_PARTY_NOTICES.md). This modified version changes the app identity, update destination and repository branding for independent testing.
