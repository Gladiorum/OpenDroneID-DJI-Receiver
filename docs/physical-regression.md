# Physical regression · frozen experimental beta

**Target** DJI RC Pro running Android 10 (API 29). Use an authorised location and known-good Remote ID transmitters broadcasting ordinary test traffic. Keep the control software and flight functions outside the test.

## Setup and rollback

1. Record controller firmware and Android version, candidate APK SHA-256, and test date. Confirm the expected controller with `adb devices -l`.
2. Record the installed Receiver version and preserve the exact installed APK before updating. Use `adb -s <serial> shell pm path org.opendroneid.android` and pull the reported base APK to private storage. If split APKs are listed, save all parts and use a compatible split-install rollback. Verify the installed and candidate signing certificates match.
3. Install in place using `adb -s <serial> install -r <private-signed-beta.apk>`. If installation reports a signature mismatch, stop and keep the installed app and data. On the established same-version build, rollback uses `adb -s <serial> install -r <saved-original-base.apk>`. An APK backup does not snapshot application data. Keep the operational rollback artifacts private.

## Acceptance tests

| Test | Pass criteria |
| --- | --- |
| Standalone startup | Receiver starts without a connected aircraft. Landscape shows the map and aircraft list side by side. Start/Stop changes scanner state and the screen stays awake while monitoring. |
| Known-good reception | Independently verify each available BLE, Wi-Fi Beacon, and Wi-Fi Aware test source. For each tested transport, confirm the expected identifier, reported location and repeated updates. Record unavailable transports as untested. |
| Multiple aircraft and alerts | Run two sources with distinct IDs. Verify independent rows and map markers, correct unique count, and one alert for each initial detection. Continued broadcasts should suppress repeat alerts. Check audible preview and configured volume. |
| Re-detection | Stop one source for longer than the configured absence interval, then resume it. Check for one new alert and history entry. The other aircraft should continue refreshing. |
| Lifecycle recovery | With both sources active, test Stop/Start, foreground return after pressing Home, and lock/unlock. Verify scanners resume and tracks update. Check for duplicate tracks and crashes. |
| History and CSV | Verify populated history across a relaunch, then export to internal shared storage and check headers and encounter rows. Keep identifiers and locations private. Continuous external SSD logging is outside scope. |
| Sustained monitoring | Run a recorded foreground soak, ideally at least one hour. Check ongoing updates, stability, screen wake, and unexpected alert bursts. Longer-duration claims require a test that matches the claimed duration. |

Record each test as pass, fail, or untested with firmware, transport, duration, and observed impact. Keep any raw captures or populated CSVs private. Resolve failed checks or explicitly document scope limitations before requesting source-only publication approval.
