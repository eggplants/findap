# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

Findap is an Android app (Kotlin, Jetpack Compose) that finds where a Wi-Fi access point is.
The user picks one BSSID from the scan results and walks; the app places each reading of its
RSSI on the walk, which it tracks by dead reckoning, and fits a path loss model to them.

A browser cannot do this (no Web API gives scan results), and neither can an iPhone app (no
public API), which is why it is an Android app. It needs no network and no Google Play services:
the walk comes from the phone's own sensors, not from GPS or the fused location provider.

## Commands

Tools (JDK 21, ktlint, ktfmt, ...) are pinned in `mise.toml`, which is also the canonical list
of tasks.

```bash
mise run build                         # ./gradlew assembleDebug
mise run build:release                 # signed release APK from .env and release.jks (.env.example)
mise run test                          # ./gradlew test (JVM unit tests)
./gradlew testDebugUnitTest --tests 'io.github.eggplants.findap.ApLocatorTest'  # a single test class
mise run format                        # ktlint --format, then ktfmt
mise run lint                          # ktlint + ktfmt check + Android Lint
mise run ci                            # ktlint + ktfmt check, then ./gradlew lint test assembleDebug -- what CI runs
mise run renovate-validate             # check .github/renovate.json
mise run renovate-dry-run              # report what Renovate would raise, changing nothing
```

Renovate (`.github/renovate.json`) raises the action digests, the tools in `mise.toml`, and the
Gradle plugins, the libraries in `gradle/libs.versions.toml` and the wrapper once a month. It
leaves a tool set to `latest` alone, so `mise.toml` names a version for each.

Kotlin style is godlo's and maydo's: `.editorconfig`, ktfmt (`--kotlinlang-style`, 100 columns)
owns the layout and runs last, ktlint with `android_studio` style checks the rest. ktfmt puts a
lone annotation on the line of a one-line declaration, which ktlint refuses; a trailing comment
after the annotation keeps them apart. `mise run format` stops at ktlint's first error, so run
ktfmt alone when a line is too long.

The machine this is developed on has 14 GB of memory: stop the emulator before a full build, or
pass `--max-workers=2`.

## Architecture

- **`FindapApp.kt`** -- the `AppContainer` (settings, `WifiScanner`, `MotionSensors`). Reach it
  with `context.container`.
- **`ui/FindapRoot.kt`** -- the screens as state (list, hunt for one BSSID, settings, licenses)
  with `BackHandler`; there is no navigation library.
- **`wifi/`**
  - `WifiScanner.kt` -- flows that run only while collected, so a screen scans only while it is
    started. `scans()` asks for a scan every 3 s, or every 30 s while Android throttles (4 in 2
    minutes for an app), and sends every `SCAN_RESULTS_AVAILABLE_ACTION`, those of other apps'
    scans too. `connections()` reads the connection's RSSI every 2 s with the deprecated
    `WifiManager.connectionInfo`, since `NetworkCallback` reports only on changes. The calls
    need the precise location; `NEARBY_WIFI_DEVICES` is not asked for, since it would replace
    the location only with `neverForLocation`, and scans work without it (checked on Android
    15). The class is `@SuppressLint("MissingPermission")` and catches what Android throws.
  - `AccessPoint.kt` -- the scan result as plain data, channels and bands.
- **`motion/`** -- `MotionSensors` gives steps and the heading. Steps come from the
  accelerometer through `StepDetector` (no step detector sensor, so no `ACTIVITY_RECOGNITION`).
  The heading comes from the game rotation vector (no compass, which iron in buildings turns),
  through `headingOf`, which works for a phone held flat or upright. `Track` is the walk.
- **`locate/`**
  - `HuntSession.kt` -- one search: the walk and the readings. `getScanResults()` answers with
    its cache, so a result counts only when its `timestamp` is newer than the last counted, and
    it is placed where the walk was at that timestamp, not when the results came. Readings from
    before the session started are shown, never counted.
  - `ApLocator.kt` -- fits `rssi = P0 - 10 n log10(d)`: P0 and n by linear least squares for
    each place on a grid around the walk, then a finer grid around the best cell. The residuals
    give the likelihood map and the spread. It refuses with `NeedMore` below 5 readings, 3 m of
    walk or 4 dB of change in the signal.
  - `Trend.kt` -- stronger or weaker, from the last readings.
- **`ui/hunt/`** -- `HuntViewModel` runs the session while the screen is started
  (`LifecycleStartEffect`) and fits on `Dispatchers.Default` with `mapLatest`; `HuntMap` draws
  it on a `Canvas` in the walk's own metres, up being the way the user faced at the start.

Everything in `locate/` and `motion/` but `MotionSensors` is plain Kotlin; keep new logic there,
out of Android APIs and Compose, so it is testable on the JVM.

## Versioning and releases

As in godlo and maydo: `versionName` / `versionCode` come from the latest
`v<versionName>-<versionCode>` git tag (`git describe`); without tags it is `0.0.0` / `1`. Bump
the code by hand on every tag. CI (`.github/workflows/ci.yml`) runs `mise run ci` on pushes to
`master`, tags and PRs. Pushing such a tag runs `.github/workflows/release.yml`, which signs with
the `FINDAP_*` secrets and attaches `findap-<version>.apk`. Actions are pinned to full commit
SHAs (`mise run pin`). Dependencies must stay free software: no Google Play services or
Firebase (the license list is AboutLibraries). The GitHub repository's settings (description,
homepage, topics, labels, merging, security, Actions, Pages) are in `gh-infra.yaml`, applied
with `gh infra apply` (the `babarot/gh-infra` extension).

### F-Droid

The store listing is in `fastlane/metadata/android/<locale>/` (en-US and ja-JP), which F-Droid
reads from the tagged commit; add `changelogs/<versionCode>.txt` (500 characters at most) to both
for every tag. `fdroid/metadata/io.github.eggplants.findap.yml` is the recipe for fdroiddata, as
godlo's: no NDK and no prebuilt code, so a plain `gradle: [yes]` build, with `-Pfindap.noDirty`
because F-Droid edits the checkout and `-dirty` would change the versionName. Move its `Builds`
entry and `CurrentVersion*` to the latest tag. It has no AntiFeatures: the app has no network
access at all.

The icon (`images/icon.png`, 512 px: the adaptive icon's inner 72 dp on its background) and the
phone screenshots (`images/phoneScreenshots/`, 1080 x 2400) are drawn by Robolectric, not taken
on a device: `mise run screenshots` runs `screenshots/StoreScreenshots.kt` with
`-Pfindap.screenshots`, which records them with Roborazzi straight into fastlane/. The screens
are the stateless `ApListContent` and `HuntContent` (the `*Screen` functions only collect state
and pass it on), fed with made-up scans and a made-up walk whose estimate comes from the real
`ApLocator`. Other test runs exclude that package: it is slow, and Robolectric downloads an
Android image. Re-run it after a visible change to those screens.

### Self-hosted F-Droid repository

`.github/workflows/pages.yml` publishes `fdroid/repo` on GitHub Pages next to the README
rendered as HTML (the site is on the custom domain `egpl.dev/findap`; the Pages source must be
"GitHub Actions", `pages.build_type: workflow` in `gh-infra.yaml`). It is godlo's workflow:

- A Pages site is deployed whole, so both are built in one job. It runs on pushes to the files it
  reads (README, `fastlane/metadata/android/`, `fdroid/metadata/`) and when `release.yml`
  completes (`workflow_run`: the release is created with `GITHUB_TOKEN`, which starts no
  workflow, so there is no `release` trigger).
- It downloads the latest release's APK, checked against its `SHA256SUMS`, and builds none.
- `fdroid update` (fdroidserver from PyPI with pipx, pinned in the workflow) signs the index with
  the release key, the same `FINDAP_KEYSTORE_*` secrets. The repository's fingerprint is
  therefore the APK's certificate SHA-256, which the README's badge carries
  (`DF61E484...3EF26C`); it changes only with the key. The passwords reach fdroid through
  `{env: ...}` in `config.yml`, never on disk.
- The static fields come from the recipe minus `Builds` and `CurrentVersion*`, which are written
  from the tag: a `CurrentVersionCode` below the APK's makes F-Droid offer it as a beta only, and
  `whatsNew` needs a `Builds` entry for it. Texts, screenshots and changelogs are fastlane's.
- `repo_url` is forced to `https://`: `configure-pages` reports `http://` while "Enforce HTTPS"
  is off, and the URL is baked into the signed index.

## Testing conventions

JVM unit tests in `app/src/test/java/io/github/eggplants/findap/` cover the pure logic:
`ApLocator` on synthetic walks (with and without noise, and its refusals), `HuntSession`'s
deduplication and timing, `StepDetector` on synthetic accelerations, `headingOf`, `Track`,
channels. There are no instrumented tests. `screenshots/` is not a test but the store images
(see F-Droid above), left out of `mise run test` and CI.

On the emulator the virtual access point `AndroidWifi` is the only one, its RSSI never changes,
and the virtual sensors can be driven from the console: `adb emu sensor set acceleration 0:0:15`
then `0:0:9.8` makes a step. That checks the screens and the step counting; finding an access
point needs a phone and a walk.

## Commits

Write commit messages as `type: subject` in English without a scope, and with no
`Co-Authored-By` trailer.
