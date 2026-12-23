# Building Cooper

> **CLONE/CI NOTICE (2026-12-22):** This clone (`Khaledhassan12/Cooper.git`) has no `tv-legacy` tag and no `upstream` remote; `SharedModules` and `MediaServiceCore` are git submodules pinned in `.gitmodules` and must be initialized before Gradle (`git submodule update --init --recursive`). Official CI (`.github/workflows/android.yml`, `release.yml`) uses **JDK 21 (Temurin)** on Ubuntu with submodules and permanent signing on `main`. Local verification is currently blocked on this phone (no Android SDK; empty submodules), so use GitHub CI for build/test verification. See `.agent/knowledge/technical-constraints.md`.

Requirements: JDK 17 and Android SDK 37 (the app runs on Android 7 / API 24 and later).
Point `local.properties` at your SDK (`sdk.dir=...`), and clone with submodules:

```bash
git clone --recurse-submodules https://github.com/Khaledhassan12/Cooper.git
```

`MediaServiceCore` and `SharedModules` are upstream Cooper's forks of SmartTube's modules
(`upstream` = yuliskov/<name>).

```bash
# Debug APK (use this for testing on a device)
./gradlew :mobile:assembleStmobileDebug

# Signed distribution build (needs the private keystore.properties)
./gradlew :mobile:assembleStmobileRelease

# Output, per ABI plus universal:
#   mobile/build/outputs/renamed_apks/stmobileDebug/
#   mobile/build/outputs/renamed_apks/stmobileRelease/
```

Install on a connected device, always naming the device:

```bash
adb -s DEVICE_SERIAL install -r mobile/build/outputs/renamed_apks/stmobileDebug/Cooper_<version>_universal.apk
```

On an x86_64 emulator, add `-PemulatorAbi` so Cronet and J2V8 run natively.

Without the private signing key, debug builds use a separate `.debug` application ID, so
they install next to a release build. Never uninstall a daily-driver install to work
around a signature mismatch: you would lose its data.

## Where things are

- `mobile/src/stmobile/`: the phone interface (Android Views + Material Components)
  and the Media3 player.
- `common/`: SmartTube's presenters, settings and account plumbing, shared with the phone UI.
- `docs/mobile-port/STATUS.md` and `HANDOFF.md`: current state and the deep context behind
  the player and network stack. Read HANDOFF before touching either.

The TV flavors were removed in the phone-only port. The pre-port source is kept at the
`tv-legacy` tag and in the `upstream` remote (yuliskov/SmartTube).

## Cooper CI, permanent signing and public updates

The [Android APK workflow](https://github.com/Khaledhassan12/Cooper/actions/workflows/android.yml) builds and verifies permanent-signed release APKs on main. Pull requests and non-main manual runs use a separate debug application ID; they never obtain the release key. Every release APK must match the public certificate SHA-256 recorded in `.github/scripts/cooper-cert-sha256.txt`. The Android application ID is the literal `Cooper` (see technical constraints for AGP single-segment validation risk).

The repository Actions secret `COOPER_SIGNING_BUNDLE` contains the original Cooper PKCS#12 keystore as base64, its password and alias. Do not commit the bundle, keystore, passwords or GitHub tokens, and keep a secure offline backup of the signing material. The key is required to sign all future updates. Replacing or losing this signing key prevents seamless installation over the old app. Older CI debug builds used temporary certificates; moving to this permanent certificate may require a one-time uninstall/reinstall after backing up app data.

The release workflow publishes a new public GitHub Release when `mobile/build.gradle` and the top numbered `CHANGELOG.md` entry specify a new matching version on main, or on a matching version tag/manual dispatch. An existing release is not overwritten. It verifies the package and the pinned certificate before publishing the APKs and `cooper.json`. Changelog content is not sent to translation services.

### In-app updates

The original animated update sheet, version notifications, release notes, download progress and Android installer are retained. Cooper checks its public GitHub release manifest without an account or access token. Automatic checks run on app use and periodically in the background when notifications and checks are enabled (roughly every 15 minutes, subject to Android scheduling). Check manually via Settings → About → Check for updates. Existing users must manually install the first migration release from Cooper GitHub Releases once to switch the update source. After that, the stored private-update credential is removed; revoke the old token in GitHub if it is no longer needed.

The app selects the compatible APK from the public release manifest. The release workflow verifies the package and pinned signing certificate; Android enforces signing compatibility and still requires the user to approve installation.
