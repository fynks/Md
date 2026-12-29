# Md

A small, fast, native Android reader for Markdown files.

Share any `.md` file to Md — from a chat app, a browser download, or a file manager — and it opens typeset like a page: serif reading text, quiet chrome, no web view churning underneath. Built for Android 15 on HyperOS 2, and featherweight everywhere else.

## Features

- **Opens from anywhere** — share sheet (`SEND` / `SEND_MULTIPLE`), "Open with" (`VIEW` for `.md` / `.markdown` / `.mdown`, by MIME type or by path), the in-app file picker, recents, pasted text, or a shared `https://` Markdown link (GitHub blob links are rewritten to their raw form automatically).
- **Native rendering, no WebView** — Markdown is parsed with [CommonMark](https://github.com/commonmark/commonmark-java) plus the GFM tables, strikethrough and task-list extensions, then laid out with Jetpack Compose: headings, lists (ticking task items works), blockquotes, code blocks with a copy button and muted syntax tinting, tables, thematic breaks, inline and block images (relative files, `content://` siblings, and https all resolve), and links that open in a Custom Tab.
- **Reading-first chrome** — a hairline progress bar, a contents sheet built from the document's headings, in-document search with match navigation, a Read/Source toggle, and a settings sheet for theme (system/light/dark) and text size.
- **Local and private** — opened files are copied into Md's private storage (share grants are temporary), kept as a short recent list, and deleted on request. No account, no analytics, no backup (`allowBackup=false` plus data-extraction rules). The only network use is loading a document's https images and fetching a link you explicitly share to Md.
- **A bundled welcome guide** — the home screen's "Read the welcome guide" opens a sample document that exercises every renderer, so the app is useful before you have a file handy.

## Screens

**Library** — the app mark, one sentence, one button. Recents underneath, each row showing size and the day it was opened.

**Reader** — a centred reading column (max 680dp) on warm paper. Top bar: back, file name, contents, search, share, overflow. Under it, a Read/Source segmented control and a 2dp reading-progress line that doubles as a page rule when you're at the top.

**Source** — the raw Markdown as selectable monospace lines with search highlighting, for when the rendering looks wrong and you want the bytes.

## Performance notes (Android 15 / HyperOS 2)

- `targetSdk 35` with manual `enableEdgeToEdge()` for older releases; content respects status/navigation-bar insets, and the splash theme avoids the Android 15 cutout-mode crash path in older splashscreen libraries.
- Predictive back is enabled app-wide (`android:enableOnBackInvokedCallback`), and the single activity declares the `configChanges` set Compose actually handles, so rotation and dark-mode flips keep scroll position and reading state instead of recreating anything.
- The app is **pure Kotlin/Java with zero native libraries**, so it is 16 KB page-size safe by construction; AGP 8.7.3+ also aligns packaging correctly for Play's 16 KB requirement.
- Release builds run full-mode R8 with resource shrinking; the only crypto-adjacent work (hashing imports for deduplication) is SHA-256 over at most 8 MB.
- Cold start is assisted by a shipped baseline profile (`app/src/main/assets/baseline-prof.txt` + `androidx.profileinstaller`), no custom `Application` class, and lazy initialisation of everything behind the first frame.
- Parsing runs on `Dispatchers.Default`, file IO on `Dispatchers.IO`, and images through Coil with its default bounded caches — the UI thread never waits on a file.

`minSdk 26` keeps the APK honest: every device that can run HyperOS 2 is far above that floor.

## Build

Requires JDK 17 and the Android 35 SDK (`platforms;android-35`, `build-tools;35.0.0`).

```bash
./gradlew :app:assembleRelease   # optimised, shrunk release APK
./gradlew :app:bundleRelease     # Play bundle (.aab)
./gradlew :app:testReleaseUnitTest :app:lintRelease
```

### Local development

```bash
./gradlew :app:assembleDebug   # debug APK (installable, no signing setup)
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`keystore.properties` is optional locally — without it (and without the `MD_*` env vars below) release builds are simply unsigned, which is expected, not an error. Debug builds need nothing beyond JDK 17 + SDK 35.

### Release signing

Release signing is read from environment variables (CI) or an untracked `keystore.properties` in the repo root (local):

| Source | Keys |
| --- | --- |
| Environment | `MD_KEYSTORE_FILE`, `MD_KEYSTORE_PASSWORD`, `MD_KEY_ALIAS`, `MD_KEY_PASSWORD` |
| `keystore.properties` | `storeFile`, `storePassword`, `keyAlias`, `keyPassword` |

With neither configured, release builds are unsigned locally. CI always signs — see below.

## CI

`.github/workflows/build.yml` runs on every pull request and push to `main`:

1. JDK 17 + Gradle 8.9 (cached user home: distributions, dependencies, build cache) and SDK 35.
2. Signing: uses the `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD` secrets when present; otherwise it generates an **ephemeral CI key** so the produced APK is always installable for on-device testing. Exception: for any release (a `v*` tag push, or a manual run with `release_tag` set) the build **fails fast** if the secrets are missing, and the release job is gated on the same flag — a public release must never ship with a throwaway key.
3. A single Gradle invocation runs unit tests, lint, `assembleRelease` and `bundleRelease` over one shared task graph.
4. The APK is verified with `zipalign -P 16` and `apksigner verify`, checksummed (SHA-256), and uploaded with the bundle as workflow artefacts (`Md-apk`, `Md-aab`).
5. Pushing a `v*` tag additionally publishes a GitHub Release with the APK, bundle and checksums, with generated release notes.
6. Manual publish: **Actions → Android → Run workflow**, type a version like `v1.0.0` into `release_tag` (leave it empty for a build-only run), and GitHub creates the tag + Release for you. Either publish path requires the stable signing secrets.

## Architecture

Single activity, unidirectional state, no navigation library — there are only two destinations (library, reader) and the reader is a property of the ViewModel state. CommonMark (pure JVM) was chosen over a WebView or Markwon: there is no browser engine between the file and the reader, the text stays selectable/searchable Compose text, and the parser is unit-testable on the JVM without Android.

| File | Responsibility |
| --- | --- |
| `MainActivity.kt` | Splash screen, edge-to-edge, intent forwarding to the ViewModel |
| `ui/ReaderViewModel.kt` | Opening/importing/parsing documents, intent handling, settings, recents |
| `ui/ReaderScreen.kt` | Scaffold, top bars, search state, share-out, screen switching |
| `ui/DocumentView.kt` | Block renderers (lists, tables, code, quotes, images), source view, syntax tinting |
| `ui/InlineText.kt` | Inline spans → annotated string, link taps, search highlighting |
| `ui/HomeScreen.kt`, `ui/Chrome.kt` | Library screen, top bars, search bar, settings & contents sheets |
| `ui/MdTheme.kt`, `ui/Icons.kt` | The paper/ink palette, typography, hand-drawn icons and app mark |
| `core/MarkdownConverter.kt` | CommonMark AST → `core/Model.kt` block model (pure JVM, unit-tested) |
| `data/DocumentStore.kt` | Preferences, recents JSON, imported-file storage and pruning |
