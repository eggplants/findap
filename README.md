# <img src="fastlane/metadata/android/en-US/images/icon.png" alt="logo" width="48" align="top"> <ins>Findap</ins>

[![ci][ci-badge]][ci] [![release][release-badge]][release] [![GitHub Release][gh-release-badge]][gh-release]

[ci-badge]: <https://github.com/eggplants/findap/actions/workflows/ci.yml/badge.svg>
[ci]: <https://github.com/eggplants/findap/actions/workflows/ci.yml>
[release-badge]: <https://github.com/eggplants/findap/actions/workflows/release.yml/badge.svg>
[release]: <https://github.com/eggplants/findap/actions/workflows/release.yml>
[gh-release-badge]: <https://img.shields.io/github/v/release/eggplants/findap?color=white>
[gh-release]: <https://github.com/eggplants/findap/releases/latest>

[<img
  src="https://f-droid.org/badge/get-it-on.png"
  alt="Get it on F-Droid"
  height="80" />
](
  <https://egpl.dev/findap/fdroid/repo?fingerprint=DF61E4848B4DF9AD95E9CB56D9E4EBE21A2E3102F7CC103AADB6868FB73EF26C>
)

An Android app that finds where a Wi-Fi access point is: pick one from the scan, walk around,
and Findap works out its place from how its signal changes along your path.

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" alt="Access points" width="20%">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" alt="Walking in a straight line" width="20%">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" alt="Estimate" width="20%">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" alt="Estimate, dark theme" width="20%">
</p>

<sub>The screenshots are drawn from made-up scans and a made-up walk (`mise run screenshots`).</sub>

## Features

- **Access point list**: every access point the scans hear, strongest first, with its BSSID,
  band and channel. A network with several access points (bands, mesh nodes) lists each one.
- **Signal**: the access point's RSSI now, whether it is getting stronger or weaker, and its
  history.
- **Map**: your walk by dead reckoning (steps from the accelerometer, the heading from the
  gyroscope), so it works indoors, where GPS does not. Every reading is placed where you were
  when the access point was heard.
- **Estimate**: the log-distance path loss model fitted to the readings, drawn as a haze of where
  the access point is likely to be, with its distance from you and how uncertain it is.
- No network access and no Google Play services. English and Japanese UI.

## How to use it

1. Allow the precise location: Android shows scan results only to apps allowed it.
2. Pick the access point (by its BSSID: one network may have several).
3. Hold the phone in front of you and walk in an L or a loop of 10 m or more, not a straight
   line: on a line, both sides of it fit the readings equally well.
4. Walk toward the haze and start over (the button in the top bar) for a closer look.

### Scan throttling

Android 9 and later let an app scan only 4 times in 2 minutes, which makes a reading about
every 30 seconds. To get one every few seconds, turn off **Developer options → Wi-Fi scan
throttling** (Android 10 and later). The access point you are connected to needs neither: its
signal is read every 2 seconds.

### Limits

RSSI wanders by ±5 dB or more with the way you hold the phone, your body and reflections, and
walls and floors weaken the signal more than distance does. Expect "this room" or "within a few
metres", not the exact spot. Steps are counted with a fixed length (set it in the settings), and
the heading drifts slowly over minutes.

## Install

Add the F-Droid repository with the badge above, or its address in the F-Droid app:

```text
https://egpl.dev/findap/fdroid/repo
```

Its fingerprint, the SHA-256 of the release key's certificate:

```text
DF61E4848B4DF9AD95E9CB56D9E4EBE21A2E3102F7CC103AADB6868FB73EF26C
```

The APKs are also attached to the [GitHub releases](https://github.com/eggplants/findap/releases).

## Development

[mise](https://mise.jdx.dev/) and the Android SDK required.

```bash
# first
mise install
mise generate git-pre-commit -w
gh extension install babarot/gh-infra

mise run build
mise run test
mise run lint
mise run format

# Apply the repository settings (description, topics, labels, ...) in gh-infra.yaml
gh infra plan
gh infra apply
```

## Build for distribution

```bash
# 1. Create the key (PKCS12, so the key password is the keystore password):
keytool -genkeypair -keystore release.jks -alias findap -keyalg RSA -keysize 4096 -validity 36500

# 2. Fill in FINDAP_KEYSTORE_BASE64 and FINDAP_KEY_ALIAS:
cp .env.example .env
{
  echo "FINDAP_KEYSTORE_BASE64=$(base64 -w0 release.jks)"
  echo "FINDAP_KEY_ALIAS=findap"
} >> .env

# 3. Add the two same passwords by hand: FINDAP_KEYSTORE_PASSWORD / FINDAP_KEY_PASSWORD
$EDITOR .env

# 4. Send everything to the repository's Actions secrets, and check it:
gh secret set --env-file .env
gh secret list

# 5. Test in local
mise run build:release

# 6. Tag: v<versionName>-<versionCode>, with a higher versionCode every time
git tag vX.Y.Z-N -m ... && git push origin vX.Y.Z-N
```

The release workflow attaches `findap-<version>.apk`, its `SHA256SUMS` and R8's mapping. Add
`fastlane/metadata/android/{en-US,ja-JP}/changelogs/<versionCode>.txt` (500 characters at most)
before the tag: the F-Droid repository on GitHub Pages is rebuilt from the release once it is
published, and shows that file as what is new.

## License

[MIT](LICENSE)
