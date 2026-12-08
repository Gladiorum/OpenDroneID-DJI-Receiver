# OpenDroneID DJI Receiver

**Modification notice** This README describes the independently maintained DJI-controller fork of the OpenDroneID Android Receiver.

A foreground Broadcast Remote ID receiver for DJI Android-based controllers. It is intended for ground observers and compatibility testing. A separate transmitter broadcasts Remote ID over supported Bluetooth or Wi-Fi transports. The receiver can monitor without an aircraft connected to the controller.

This project builds on the [OpenDroneID Android Receiver](https://github.com/opendroneid/receiver-android) and the work of its contributors. The publication history retains upstream author names and sanitizes historical contact metadata. The original upstream baseline is `a2d8e03561fdf94330fed81ebe95366c4388107d`. Robert Schryvers maintains the fork. Development is assisted by OpenAI Codex. The project is independently maintained and has no affiliation with or endorsement from DJI or the upstream developers.

**Experimental pre-release.** Use it for evaluation. Field acceptance remains incomplete. This application is not production-certified and must not be used as the sole aviation safety system.

## Upstream and fork functionality

The upstream app receives and decodes Broadcast Remote ID over supported Bluetooth and Wi-Fi transports and displays aircraft details and positions. This fork adds the controller layout, monitoring controls, encounter history, and configurable alerts described below. See [MODIFICATIONS.md](MODIFICATIONS.md) for changes by component.

## Monitoring

- Landscape map and aircraft list on the DJI RC Pro, with a stacked portrait layout.
- Start/Stop Monitoring, continuous foreground scanning, and screen wake while monitoring.
- Adjustable app brightness and alert volume. Preview the bundled bell, ding, and chime or the system notification sound.
- Alerts for new qualifying aircraft IDs. A continuously seen ID suppresses repeat alerts. A new alert becomes eligible after the configurable absence interval.
- Local detection history with CSV export, scanner status, active receiver uptime, and a unique aircraft counter for the current monitoring session.
- Persistent monitoring and alert preferences.

## Screenshots

Captured on an Android 14 emulator using a landscape viewport. The map is at world scale and the aircraft list is empty.

| Landscape receiver | Monitoring settings |
| --- | --- |
| ![Landscape receiver with map and aircraft list](docs/screenshots/landscape.png) | ![Monitoring settings with brightness, sound preview, volume, and timeout controls](docs/screenshots/monitoring-settings.png) |

## Compatibility and validation

| Environment | Verified |
| --- | --- |
| DJI RC Pro (RM510), Android 10 (API 29) | In-place install of the operational monitoring build, landscape layout, screen wake, Start/Stop and scanner restart across background/return, brightness preference persistence, and empty-history CSV export. The speaker chime was heard. |
| Build configuration | Minimum API 23, compile and target API 34. Receiver capabilities depend on the hardware, firmware, permissions, and available radio transports. |

The hardened beta also installed in place on the RC Pro and passed landscape, monitoring-control, preview-control, and history-screen checks. The device reported BLE scan requests, fresh Wi-Fi Beacon scan results, and a Wi-Fi Aware subscription. A status such as “Scan requested” indicates an operating-system request, not proof of a received frame. Field acceptance is still open for live reception, multiple transmitters, detection-triggered audio, repeat suppression, re-detection timing, populated history and export, and extended monitoring stability. Other DJI controllers and Android releases are unverified for field reception. Background and screen-off reception are outside this release.

OpenStreetMap tiles require network access unless already cached. Wi-Fi scans can be throttled by Android. A detected aircraft without a supported valid Basic ID can appear in the existing aircraft interface without contributing to the encounter counter or alert history. The app is an observation aid. Follow normal visual and operational procedures.

## Build and sign

See [BUILD.md](BUILD.md) for the pinned toolchain and repeatable build checks.

Use JDK 17, Android SDK Platform 34, Android Build Tools 34.0.0, and Android Platform Tools. Gradle 8.7 and its distribution checksum are pinned in the wrapper. The build does not require a map API key or release signing credentials.

```sh
export JAVA_HOME="<path-to-jdk-17>"
export ANDROID_HOME="<path-to-android-sdk>"
cd Android
sh gradlew --no-daemon :app:assembleRelease :app:lintRelease
```

The unsigned APK is `Android/app/build/outputs/apk/release/app-release-unsigned.apk` relative to the repository root. On Windows, use `gradlew.bat`. A first build needs network access for Gradle and Maven dependencies.

Generate an independent release key outside this repository. The signing commands prompt for passwords. Keep the key and passwords backed up privately so future releases can update this installation.

```sh
mkdir -p "$HOME/.local/share/opendroneid-dji-signing"
chmod 700 "$HOME/.local/share/opendroneid-dji-signing"
keytool -genkeypair -storetype PKCS12 \
  -keystore "$HOME/.local/share/opendroneid-dji-signing/release.p12" \
  -alias receiver-release -keyalg RSA -keysize 3072 -validity 10000

# Run from the repository root.
build_tools="$ANDROID_HOME/build-tools/34.0.0"
"$build_tools/zipalign" -f -p 4 \
  Android/app/build/outputs/apk/release/app-release-unsigned.apk \
  receiver-release-aligned.apk
"$build_tools/apksigner" sign \
  --ks "$HOME/.local/share/opendroneid-dji-signing/release.p12" \
  --ks-key-alias receiver-release \
  --out receiver-dji-release.apk receiver-release-aligned.apk
"$build_tools/apksigner" verify --verbose --print-certs receiver-dji-release.apk
```

## Install with ADB

Download the APK and SHA-256 checksum from the experimental GitHub pre-release, or build and sign your own copy. Verify a downloaded APK with `shasum -a 256 -c SHA256SUMS`.

Enable USB debugging on the controller, connect it by USB, and accept the debugging prompt. Run these commands from the directory containing the signed APK.

```sh
adb devices -l
adb install -r OpenDroneID-DJI-Receiver-3.7.0-beta.1.apk
adb shell am start -n org.opendroneid.android/.app.DebugActivity
```

The app retains package ID `org.opendroneid.android`. Android updates an already installed copy only when the signing certificate matches. An independently signed build cannot update a differently signed copy of the same package. The public APK uses a dedicated public-release signing certificate. Preserve an existing privately signed installation and its data if Android reports a signature mismatch. For rollback, retain the previous compatible APK and back up any exportable data beforehand. An in-place rollback requires a matching certificate and a version code Android accepts. When multiple devices are connected, pass `-s <serial>` after `adb`.

## Operate

1. Open the app and grant the requested Bluetooth, nearby-device, and location permissions as applicable. Keep Bluetooth and Wi-Fi enabled for their respective transports.
2. Use **Start monitoring** or **Stop monitoring** in the app bar. Keep the receiver in the foreground for continuous monitoring.
3. Open **Monitoring settings** to set brightness, preview a sound, set alert volume, and configure the absence interval. Select **Save**. Inspect **Monitoring status** for uptime, unique aircraft, last packet age, and scanner state.
4. Open **Detection history** to review recent encounters. Select **Export CSV** and choose a destination in Android’s document picker. Export to the RC Pro’s internal shared storage was verified with an empty history. Continuous logging to an external SSD or USB drive is not implemented. Export to removable storage or a cloud provider was not verified.

Encounter history is written to an on-device database. The receiver keeps up to 256 active transport tracks, expires idle tracks after five minutes, and bounds the displayed map trail. Per-session unique IDs and stored encounter history are bounded. The history limit is 20,000 rows and existing rows are preserved when the limit is reached. Detailed packet CSV and RIDF capture are separate opt-in local diagnostics, bounded to approximately 32 MiB per capture. Alerts and write queues are rate- or capacity-limited, so some events may be skipped under sustained load. Read the [privacy statement](privacy-policy.md) before sharing an export.

See the [security policy](SECURITY.md) for private vulnerability reporting.

## Licence and credits

The source is available under the [Apache License, Version 2.0](LICENSE). Original source headers, [upstream notices](Legal_notices/), and [third-party notices](Legal_notices/Third-party.md) are retained. Map data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright). See [MODIFICATIONS.md](MODIFICATIONS.md) and [CHANGELOG.md](CHANGELOG.md) for the fork changes.

[TESTING.md](TESTING.md) records the validation results and remaining controller acceptance criteria.
