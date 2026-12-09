# Testing

The frozen 3.7.0 experimental beta was validated against the original Android receiver baseline with the fork's hardening changes applied.

| Environment | Recorded results |
| --- | --- |
| Two clean release builds | Byte-identical unsigned APKs. Full release lint passed with zero errors and 18 inherited warnings. |
| Local JVM | Eight tests passed, including 25,000 synthetic inputs through both decoder entry points. |
| Android 14 emulator | Two instrumented tests passed for track retention and local CSV/RIDF capture. |
| DJI RC Pro (RM510), Android 10 (API 29) | The hardened APK installed in place. The landscape map and aircraft list, monitoring and sound-preview controls, and detection-history screen opened. Android reported a BLE scan request, fresh Wi-Fi Beacon scan results, and a Wi-Fi Aware subscription. The observed process stayed running in the foreground without AndroidRuntime errors. |
| Earlier operational controller build | Screen wake, Start/Stop, scanner restart after returning to the foreground, brightness preference persistence, empty-history CSV export, and speaker chime playback were verified. |

A clean reference build of frozen commit `9364b4f4fb2871d7c3479beada19f33371b9ff6c` passed release assembly, full release lint, and all eight JVM tests. Both instrumented tests passed on a fresh Android 14 emulator. The fresh lint run reported zero errors and 27 warnings, including nine dependency update notices.

The sanitized publication candidate also passed release assembly, full release lint (zero errors and 27 warnings), all eight JVM tests, and both Android 14 instrumented tests. Its unsigned APK matched the frozen build byte for byte. An independently signed test APK passed alignment and Android 10 signature verification, installed on a fresh Android 14 emulator, and reached the Android permission prompt.

Run the local suite from `Android` with `sh gradlew :app:testDebugUnitTest`. With only the intended API 34 emulator connected, run `sh gradlew :app:connectedDebugAndroidTest`.

## Field acceptance still pending

A scanner status reports platform activity. Verify reception with known-good transmitters on BLE, Wi-Fi Beacon, and Wi-Fi Aware separately, and record any transport that could not be tested. Verify independent updates from two aircraft, detection-triggered audio, suppression during continuous broadcasts, and re-detection after the configured absence interval.

Verify reception after Start/Stop, background and return, and screen lock and unlock. Check that populated history survives a restart and that a populated CSV exports to internal shared storage. Record the duration and outcome of a sustained foreground session. Keep live identifiers, locations, and packet captures out of shared test reports.

See the [physical regression procedure](docs/physical-regression.md).
