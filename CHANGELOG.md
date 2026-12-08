# Changelog

## Initial experimental beta (proposed)

Based on [OpenDroneID Receiver](https://github.com/opendroneid/receiver-android) commit `a2d8e03561fdf94330fed81ebe95366c4388107d`.

### DJI controller enhancements

- Added the RC Pro landscape layout and standalone foreground monitoring with screen wake, adjustable brightness, and scanner status.
- Added configurable detection sounds, volume and preview, re-detection settings, active uptime, a unique-aircraft counter, and local encounter history with manual CSV export.
- Standardised on OpenStreetMap and added in-app upstream attribution.

### Corrections to inherited receiver code

- Hardened packet handling across BLE, Wi-Fi Beacon, and Wi-Fi Aware.
- Improved local packet capture and CSV handling, bounded map and track retention, and improved scanner and map lifecycle cleanup.

### Corrections to fork code

- Bounded encounter-processing work, history, and alert playback. Preserved existing encounter rows when history reaches capacity.
- Restricted manual CSV export to a user-selected document provider. Added app-data transfer protections and kept raw packet capture opt-in.

### Validation

- Added local decoder, CSV, capture, and track-retention regressions. Eight JVM tests and two Android 14 emulator tests passed during the security review.
- Clean release builds reproduced the unsigned APK byte for byte. Full release lint reported zero errors and 18 inherited warnings. A test-signed APK passed Android API 29 signature verification.

### Remaining limitations

- The hardened build passed in-place installation and landscape, monitoring-control, preview-control, and history-screen checks on the DJI RC Pro (RM510) running Android 10.
- The hardened build still needs live RF regression and sustained monitoring tests on the Android 10 RC Pro. Detection-triggered alerts, repeat suppression, re-detection, and populated controller export remain field-unverified.
- Continuous external SSD logging is not implemented. The build-tool upgrade is deferred to a subsequent release. Detailed security findings are handled privately under [SECURITY.md](SECURITY.md).
