# OpenDroneID Receiver modifications

## Upstream revision

This customization is based on OpenDroneID Receiver commit
`a2d8e03561fdf94330fed81ebe95366c4388107d` in
[opendroneid/receiver-android](https://github.com/opendroneid/receiver-android).
The local clone reflog records this commit at checkout, and the pre-change
rollback metadata records the same hash. The upstream RIDF capture and its
opt-in setting are already present in that revision. The checkout has no
additional commits beyond it. The inventory compares the complete working
tree with that revision, including new files outside the Git index.

The upstream Apache 2.0 license and existing attribution files remain in
`LICENSE` and `Legal_notices/`. Modified text files carry their own notices.
The Gradle wrapper JAR is a third-party build input. Its replacement is
identified here and in the wrapper properties, with the JAR bytes preserved.

## Modified files

| File | Description |
| --- | --- |
| `Android/app/build.gradle` | Changed the Android SDK and dependency versions and made OpenStreetMap the sole map provider. |
| `Android/app/src/main/AndroidManifest.xml` | Removed the portrait lock and Google Maps metadata and enabled in-place orientation handling. |
| `Android/app/src/main/java/org/opendroneid/android/app/AircraftOsMapView.java` | Identify the receiver and its app version in the OpenStreetMap tile user agent. |
| `Android/app/src/main/java/org/opendroneid/android/app/AircraftViewModel.java` | Coordinate scanner lifecycle, monitoring state, and aircraft packet callbacks. |
| `Android/app/src/main/java/org/opendroneid/android/app/DebugActivity.java` | Added landscape layout, foreground monitoring controls, alert settings, status, and history export. |
| `Android/app/src/main/java/org/opendroneid/android/bluetooth/BluetoothScanner.java` | Added Bluetooth scan state and startup error reporting. |
| `Android/app/src/main/java/org/opendroneid/android/bluetooth/OpenDroneIdDataManager.java` | Gate reception by monitoring state, reject stale beacon results, and notify monitoring after decoding. |
| `Android/app/src/main/java/org/opendroneid/android/bluetooth/WiFiBeaconScanner.java` | Track scan health, filter stale results, and stop scan callbacks when monitoring is inactive. |
| `Android/app/src/main/java/org/opendroneid/android/bluetooth/WiFiNaNScanner.java` | Manage Wi-Fi Aware subscription lifecycle and report attach and subscription state. |
| `Android/app/src/main/java/org/opendroneid/android/data/MessageData.java` | Expose the received timestamp for stale beacon filtering. |
| `Android/app/src/main/res/layout/activity_debug.xml` | Group the map, attribution, and aircraft list into panes for landscape and portrait. |
| `Android/app/src/main/res/menu/main_menu.xml` | Added monitoring controls, status, settings, and history and removed Google Maps options. |
| `Android/build.gradle` | Set Android Gradle Plugin to version 8.5.2. |
| `Android/gradle.properties` | Enabled AndroidX and removed map provider selection. |
| `Android/gradle/wrapper/gradle-wrapper.jar` | Replaced the upstream wrapper binary for the move to Gradle 8.7. See the in-file notice in the companion wrapper properties. |
| `Android/gradle/wrapper/gradle-wrapper.properties` | Changed the wrapper distribution and companion wrapper JAR to Gradle 8.7. |
| `Android/settings.gradle` | Removed the Foojay toolchain resolver and JitPack repository. |
| `README.md` | Updated the English build and signing instructions for the OpenStreetMap receiver. |
| `README_jp.md` | Updated the Japanese build instructions for the OpenStreetMap receiver. |

## Added files

| File | Description |
| --- | --- |
| `Android/app/src/main/java/org/opendroneid/android/app/MonitoringSession.java` | Tracks monitoring uptime and aircraft encounters, plays alerts, and stores and exports detection history. |
| `Android/app/src/main/res/raw/monitor_bell.wav` | Synthesized bell sound for aircraft alerts and preview. |
| `Android/app/src/main/res/raw/monitor_chime.wav` | Synthesized chime sound for aircraft alerts and preview. |
| `Android/app/src/main/res/raw/monitor_ding.wav` | Synthesized ding sound for aircraft alerts and preview. |
| `Android/app/src/main/res/values/receiver_dimensions.xml` | Defines the portrait aircraft panel height. |
| `MODIFICATIONS.md` | Records source provenance, modification notices, file changes, and publication exclusions. |

## Deleted files

| File | Description |
| --- | --- |
| `Android/app/src/main/java/org/opendroneid/android/app/AircraftMapView.java` | Removed the Google Maps implementation after making OpenStreetMap the sole map provider. |
| `Android/app/src/main/res/values/google_maps_api.xml` | Removed the Google Maps API key template. |
| `Android/gradle/gradle-daemon-jvm.properties` | Removed the generated daemon toolchain descriptor for the Gradle 8.7 setup. |

## Excluded local material

The publication diff excludes signing keys and passwords, signed APKs and
rollback archives, local SDK paths and build caches, device logs and
capture files, credentials, and personal data. The independent
`Air2SDiagnostic/` project was inventoried locally and is outside the
Receiver publication scope. The paths below are relative to that directory. Java package paths are omitted.

| File | Description |
| --- | --- |
| `.gitignore` | Diagnostic-specific ignore rules. |
| `CHECKPOINT.md` | Local development checkpoint. |
| `build.gradle` | Standalone diagnostic Android module configuration. |
| `gradle.properties` | Diagnostic Gradle project properties. |
| `settings.gradle` | Diagnostic dependency and plugin repositories. |
| `src/main/AndroidManifest.xml` | Diagnostic app manifest and accessory intent handling. |
| `src/main/assets/camera-keys.txt` | Camera API key reference inventory. |
| `src/main/assets/camera-ranges.txt` | Camera parameter range reference inventory. |
| `src/main/assets/camera-reads.txt` | Camera capability read inventory. |
| `CameraReport.java` | Camera diagnostic report generation. |
| `DiagnosticApplication.java` | DJI SDK setup for the diagnostic app. |
| `MainActivity.java` | Standalone diagnostic controls and reporting UI. |
| `src/main/res/xml/accessory_filter.xml` | Diagnostic USB accessory filter. |

## Publication preparation

This section supplements the audited Receiver patch applied before publication preparation.

| Status | File | Description |
| --- | --- | --- |
| Modified | `.gitignore` | Exclude private signing materials, device artifacts, local configuration, build output, and the unrelated diagnostic project. |
| Modified | `Android/app/src/main/AndroidManifest.xml` | Disable Android backup and apply detection-data transfer exclusions. |
| Modified | `Android/app/src/main/java/org/opendroneid/android/app/AircraftOsMapView.java` | Omit selected aircraft positions from logcat. |
| Modified | `Android/app/src/main/java/org/opendroneid/android/app/DeviceList.java` | Omit aircraft identifiers from logcat. |
| Modified | `Android/app/src/main/java/org/opendroneid/android/app/AircraftViewModel.java` | Guard the Wi-Fi Aware status call by API level. |
| Modified | `Android/app/src/main/java/org/opendroneid/android/app/DebugActivity.java` | Add upstream About attribution, use app-specific optional capture storage, and keep API 23-compatible callbacks. |
| Modified | `Android/app/src/main/java/org/opendroneid/android/app/MonitoringSession.java` | Use an API 23-compatible callback for history and export. |
| Modified | `Android/app/src/main/java/org/opendroneid/android/bluetooth/BluetoothScanner.java` | Omit scan result identifiers and payloads from logcat. |
| Modified | `Android/app/src/main/java/org/opendroneid/android/bluetooth/WiFiBeaconScanner.java` | Omit beacon payloads and addresses from logcat. |
| Modified | `Android/app/src/main/java/org/opendroneid/android/bluetooth/WiFiNaNScanner.java` | Remove diagnostic raw packet and interface address logging. |
| Modified | `Android/app/src/main/res/menu/main_menu.xml` | Replace the static version item with About. |
| Modified | `Android/gradle/wrapper/gradle-wrapper.properties` | Pin the SHA-256 checksum of Gradle 8.7. |
| Modified | `Android/gradlew`, `Android/gradlew.bat` | Launch the Gradle 8.7 wrapper class and preserve original script notices. |
| Modified | `README.md`, `README_jp.md` | Document the independent fork and link to legacy upstream screenshots from the Japanese README. |
| Modified | `privacy-policy.md` | Describe local detection history, opt-in capture, map traffic, and user-initiated export. |
| Modified | `supported-smartphones.md`, `supported-smartphones_jp.md` | Omit direct links to historical handset screenshots for privacy and preserve the compatibility tables. |
| Added | `Android/app/src/main/res/values/about_receiver.xml`, `values-fr/about_receiver.xml`, `values-ja/about_receiver.xml` | About text and upstream acknowledgement in English, French, and Japanese. |
| Added | `Android/app/src/main/res/xml/local_detection_data.xml` | Exclude local history and logs from Android 12+ backup and device transfer. |
| Added | `CHANGELOG.md`, `Legal_notices/Third-party.md` | Initial changelog and runtime dependency and asset notices. |
| Added | `docs/screenshots/landscape.png`, `docs/screenshots/monitoring-settings.png` | Empty-history landscape emulator captures with no personal or aircraft information. |
| Added | `docs/initial-release-notes.md`, `docs/publication-audit.md`, `docs/publish-after-approval.md` | Draft experimental beta release text, audit, and gated fork commands. |
| Added | `docs/upstream-image-inventory.txt` | Lists the individual inherited screenshots removed from the current tree. |
| Deleted | [Inventoried upstream proof and example screenshots](docs/upstream-image-inventory.txt) | Keep potentially identifying imagery out of the fork’s current tree while preserving upstream commits. |

## Final experimental beta audit

| Status | File | Description |
| --- | --- | --- |
| Modified | `Android/app/src/main/res/layout/activity_debug.xml` | Replace nested weights in the map pane with constraints while preserving the map and list split. |
| Modified | `Android/app/src/main/res/menu/main_menu.xml`, `Android/app/src/main/java/org/opendroneid/android/app/DebugActivity.java` | Use translated resource labels for the monitoring controls identified by lint. |
| Modified | `Android/app/src/main/res/values/strings.xml`, `Android/app/src/main/res/values-fr/strings.xml`, `Android/app/src/main/res/values-ja/strings.xml` | Remove unused labels for the former map selector and retain original headers. |
| Added | `Android/app/src/main/res/values/monitoring_labels.xml`, `Android/app/src/main/res/values-fr/monitoring_labels.xml`, `Android/app/src/main/res/values-ja/monitoring_labels.xml` | Monitoring control labels in English, French, and Japanese. |
| Modified | `README.md`, `CHANGELOG.md`, `docs/initial-release-notes.md` | Identify the initial source release as experimental beta software and clarify the field and storage limitations. |
| Added | `docs/publication-checklist.md` | Record verified publication checks and decisions required before pushing. |

## Corrections to inherited receiver code

| Files | Change |
| --- | --- |
| `bluetooth/OpenDroneIdParser.java`, `OpenDroneIdDataManager.java`, `BluetoothScanner.java`, `WiFiBeaconScanner.java`, `WiFiNaNScanner.java` | Improve receive-path validation, scanner lifecycle, and active track retention. |
| `log/LogWriter.java`, `RidfWriter.java` and new `CsvText.java` | Improve optional packet-capture reliability and CSV output handling. |
| `app/AircraftOsMapView.java` | Bound map trail retention and tie observation to the map view lifecycle. |

Paths in the tables above are relative to `Android/app/src/main/java/org/opendroneid/android/`.

## Corrections to fork code

| Files | Change |
| --- | --- |
| `Android/app/src/main/java/org/opendroneid/android/app/MonitoringSession.java`, `DebugActivity.java` | Bound pending monitoring work, encounter history, and playback. Restrict export to the selected Android document-provider destination. |
| `Android/app/src/main/AndroidManifest.xml` | Restrict cleartext networking and preserve the local-data backup policy. |
| `SECURITY.md` | Document private reporting and coordinated disclosure. |

## Regression tests and open validation

`Android/app/src/test/` and `Android/app/src/androidTest/` cover local decoder inputs, CSV fields, track retention, and capture. Eight JVM tests and two emulator tests passed. Clean release builds reproduced the unsigned APK and full release lint passed. The hardened candidate passed in-place installation and landscape, monitoring-control, preview-control, and history-screen checks on the DJI RC Pro (RM510) running Android 10. Live radio and sustained monitoring tests remain pending. Build-tool dependency applicability remains under review. The public history omits the historical credential-shaped resource and legacy proof images. Detailed findings are kept in the maintainer’s private audit.
