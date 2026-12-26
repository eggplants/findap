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
```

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
SHAs (`mise run pin`). There is no F-Droid recipe, fastlane listing or Pages repository yet;
godlo's and maydo's are the model when one is added. Dependencies must stay free software.
The GitHub repository's settings (description, topics, labels, merging, security, Actions) are
in `gh-infra.yaml`, applied with `gh infra apply` (the `babarot/gh-infra` extension).

## Testing conventions

JVM unit tests in `app/src/test/java/io/github/eggplants/findap/` cover the pure logic:
`ApLocator` on synthetic walks (with and without noise, and its refusals), `HuntSession`'s
deduplication and timing, `StepDetector` on synthetic accelerations, `headingOf`, `Track`,
channels. There are no instrumented tests.

On the emulator the virtual access point `AndroidWifi` is the only one, its RSSI never changes,
and the virtual sensors can be driven from the console: `adb emu sensor set acceleration 0:0:15`
then `0:0:9.8` makes a step. That checks the screens and the step counting; finding an access
point needs a phone and a walk.

## Commits

Write commit messages as `type: subject` in English without a scope, and with no
`Co-Authored-By` trailer.
