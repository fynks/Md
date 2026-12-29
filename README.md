# Md

Md is a Markdown reader for Android. Share a `.md` file to Md, or open one from a file manager, and it renders as formatted text. No WebView. No account.

## Install

Download the APK from GitHub Releases and install it.

Updates install normally when a new build has the same signing key as the installed one and a higher version code. Release builds in CI use one stable key from GitHub Secrets, so this holds for every release. Test builds made without that key use a fresh key on each run. Android treats each such build as a different app, so installing one over another needs a reinstall.

## Features

- Opens files from the share sheet, a file manager ("Open with"), the in-app picker, recents, pasted text, or a shared https link. GitHub blob links are converted to raw links automatically.
- Renders headings, paragraphs, lists, task lists you can tick, blockquotes, code blocks with a copy button, tables, images, and links. Links open in a browser tab.
- Images load from relative file paths, `content://` files next to the document, and https URLs.
- Reader tools: contents list from headings, in-document search, Read/Source switch, reading progress bar, share the file back out, copy the source.
- Settings: theme (system, light, dark), text size (15 to 23sp), reopen the last file on launch.
- Opened files are copied into Md's private storage. Recents keep the last 15 files and can be removed at any time. No account, no analytics, no backup.
- The welcome guide on the home screen shows each feature.

## Build locally

Requires JDK 17 and Android SDK platform 37.1:

```bash
sdkmanager "platforms;android-37.1" "build-tools;37.0.0"
./gradlew :app:assembleDebug     # installable debug APK, no signing setup
./gradlew :app:testDebugUnitTest :app:lintRelease
./gradlew :app:assembleRelease   # unsigned locally unless signing is set below
```

`keystore.properties` in the repo root is optional locally. Without it, and without the `MD_*` environment variables described below, release builds are unsigned. That is expected.

## Publish a release

Two ways. Both build the same verified release APK and AAB, then publish a GitHub Release with checksums.

**Manual (button):** Actions tab, Android workflow, Run workflow. Type a version such as `v1.0.0` in `release_tag`, then run. Leave `release_tag` empty for a build-only run. The optional `prerelease` checkbox marks the release as a prerelease.

**Tag:** push a version tag and CI publishes on its own:

```bash
git tag v1.0.0
git push origin v1.0.0
```

Rules for both:

- Publishing requires the four signing secrets below. Without them the build stops before publishing, with a clear error. Normal PR and main builds still run, using a temporary key.
- The version comes from the tag. `v1.2.3` becomes versionName `1.2.3` and versionCode `1002004` (major × 1000000 + minor × 1000 + patch + 1). Use a higher tag for each release.
- The run summary shows the signer certificate SHA-256. The same fingerprint on every release means Android installs each new version as an update over the previous one.

### Signing setup (one time)

Generate a keystore on your own machine, in any folder outside the repo. Requires JDK 17 or newer (`java -version` should work):

```bash
keytool -genkeypair -keystore md-release.keystore -alias mdrelease \
  -keyalg RSA -keysize 2048 -validity 9125 -dname "CN=Md Release, O=Md, C=PK"
```

Enter a store password when asked. Press Enter when asked for the key password, so both secrets below use the same password (PKCS12 keystores need one password here).

Encode the keystore file as one line of Base64:

```bash
# Linux
base64 -w0 md-release.keystore > keystore.b64.txt
# macOS
openssl base64 -A -in md-release.keystore -out keystore.b64.txt
```

```powershell
# Windows PowerShell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\md-release.keystore")) | Out-File -Encoding ascii keystore.b64.txt
```

Add four repository secrets under Settings, Secrets and variables, Actions:

| Secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Contents of `keystore.b64.txt` (one line, no quotes) |
| `ANDROID_KEYSTORE_PASSWORD` | Store password from generation |
| `ANDROID_KEY_ALIAS` | `mdrelease` |
| `ANDROID_KEY_PASSWORD` | Same store password |

Verify: run the Android workflow from the Actions tab with `release_tag` empty. The run summary must show a `Signer SHA-256:` line. Run it again on a later build: the fingerprint must be identical. An identical fingerprint means Android installs new builds as updates over the previous version.

Delete `keystore.b64.txt` after adding the secret. Back up `md-release.keystore` and the passwords offline (password manager or USB drive). Anyone holding them can sign updates. Losing them means future updates need a reinstall under a new key. Never commit the keystore or the Base64 file (both are covered by `.gitignore`).

Local builds can use the same key through environment variables `MD_KEYSTORE_FILE`, `MD_KEYSTORE_PASSWORD`, `MD_KEY_ALIAS`, `MD_KEY_PASSWORD`, or a `keystore.properties` file with `storeFile`, `storePassword`, `keyAlias`, `keyPassword`.

Back up the keystore and passwords offline. Anyone holding them can sign updates, and losing them means future updates need a reinstall under a new key. Never commit the keystore.

## CI

One workflow, `.github/workflows/build.yml`:

- JDK 17, Gradle 9.9.4 from the wrapper (cached by setup-gradle), Android SDK 37.1 installed with the runner's sdkmanager.
- One Gradle run for tests, lint, `assembleRelease`, and `bundleRelease`. Tasks run in parallel inside Gradle. One job is kept on purpose: a second job for tests or lint would repeat the SDK install and the compile for a very small app.
- Release APK checked with `zipalign -P 16` and `apksigner verify`. Signer SHA-256 printed in the run summary. SHA-256 checksums written to `checksums.txt`.
- Every run uploads `Md-apk` and `Md-aab` artefacts. Tag pushes and manual publishes also create a GitHub Release.
- Fork pull requests use a read-only Gradle cache. Main and tag builds write the cache.

## How it works

| File | Role |
| --- | --- |
| `MainActivity.kt` | Splash screen, edge-to-edge, forwards intents to the ViewModel |
| `ui/ReaderViewModel.kt` | Opens and imports files, parses them, holds all reading state |
| `ui/ReaderScreen.kt` | Scaffold, top bars, search, share-out, screen switching |
| `ui/DocumentView.kt` | Renders each block type, plus the source view |
| `ui/InlineText.kt` | Inline styling, link taps, search highlighting |
| `ui/HomeScreen.kt`, `ui/Chrome.kt` | Library screen, bars, search bar, settings and contents sheets |
| `ui/MdTheme.kt`, `ui/Icons.kt` | Colours, type, hand-drawn icons |
| `core/MarkdownConverter.kt` | CommonMark AST to the app's block model in `core/Model.kt` |
| `data/DocumentStore.kt` | Settings, recents, imported files |

Decisions worth knowing:

- One activity and one state flow. No navigation library: there are two screens, library and reader.
- CommonMark (0.33) with GFM tables, strikethrough, and task lists. Pure JVM, no WebView. Text stays real Compose text, so it is selectable and searchable, and the parser has plain unit tests.
- Parsing runs on a background dispatcher, file IO on the IO dispatcher, images through Coil.
- Share and view intents grant temporary file access only, so opened files are copied into private storage. That is what makes recents reliable after a reboot.

## Performance and size

- Pure Kotlin and Java. No native libraries, so the app is safe on 16 KB page size devices by construction.
- `targetSdk 36` with edge-to-edge handling for Android 15 and 16, predictive back enabled, and configuration changes handled without recreating the activity. Scroll position and reading state survive rotation and theme changes.
- Release builds use full R8 optimisation and resource shrinking. The release APK is about 1.4 MB.
- A baseline profile ships with the app for faster cold starts.
- `minSdk 26`.
