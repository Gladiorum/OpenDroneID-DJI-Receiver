# Proposed experimental beta · DJI RC Pro foreground monitoring

OpenDroneID DJI Receiver is an independent source fork of the OpenDroneID Android Receiver. It adds a landscape controller interface and standalone foreground monitoring without a connected aircraft.

### DJI controller enhancements

- Start or stop monitoring from the app bar and check scanner status, active uptime, and the session’s unique-aircraft count.
- Set brightness, alert volume, and the re-detection interval. Preview bell, ding, chime, or the system notification sound.
- Review encounter history on the controller and explicitly export it as CSV.

### Reliability and security work

The fork improves inherited packet handling, local capture and CSV processing, and track retention. It also limits its own history and alert workload and restricts export to a user-selected document provider. Detailed findings are reserved for private coordination through [SECURITY.md](../SECURITY.md).

### What was verified

The earlier operational build was tested on the Android 10 RC Pro for layout, scanner start and restart, screen wake, settings persistence, empty-history export, and speaker chime playback. The hardened candidate passed eight JVM tests and two Android 14 emulator tests. Two clean release builds produced identical unsigned APKs, full release lint passed with 18 inherited warnings, and a test-signed package passed signature verification for API 29.

### What remains open

Known-good live RF regression of the hardened build, multi-aircraft tracking, detection-triggered audio, duplicate suppression, re-detection timing, populated export, and extended monitoring remain open. Continuous external SSD logging is not implemented. The build-tool upgrade is deferred to a subsequent release. The inherited-history approval decision remains open.

This source-only beta is distributed under Apache 2.0 with upstream contributor attribution. Robert Schryvers maintains the fork with AI-assisted development using OpenAI Codex. Follow the [README](../README.md) to build and sign independently.

Proposed pre-release tag after approval: `v3.7.0-dji-beta.1`. No APK is proposed for this source release.
