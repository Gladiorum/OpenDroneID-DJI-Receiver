# DJI RC Pro experimental pre-release

This OpenDroneID Receiver adaptation adds standalone foreground monitoring, a landscape map and aircraft list, monitoring controls, configurable audible alerts, local encounter history, and manual CSV export.

The hardened app installed and ran on the DJI RC Pro (RM510) with Android 10. Controller checks covered the layout, monitoring and preview controls, history screen, and OS scanner activity. The sanitized source candidate was checked against the frozen application source.

Live reception across BLE, Wi-Fi Beacon, and Wi-Fi Aware still needs field verification. Multi-aircraft tracking, detection-triggered alerts and re-detection, populated export, and sustained reception are also pending. Monitoring is foreground-only. Continuous external SSD logging is unavailable.

This experimental build is for evaluation. It is not production-certified and must not be relied on as the sole aviation safety system. See [testing](../TESTING.md) and [installation instructions](../README.md).
