# Third-party software and assets

The original [Intel attribution file](Attributions.txt) and [Apache 2.0 licence copy](LICENSE-2.0.txt) are retained. The initial source release does not bundle an APK or dependency cache. Gradle resolves dependencies from their declared repositories.

| Component | Licence and source |
| --- | --- |
| AndroidX libraries | Apache 2.0. [AndroidX sources](https://github.com/androidx/androidx) |
| Material Components for Android 1.12.0 | Apache 2.0. [Material Components sources](https://github.com/material-components/material-components-android/tree/1.12.0) |
| FastAdapter and its extensions 5.7.0 | Apache 2.0. [FastAdapter sources](https://github.com/mikepenz/FastAdapter) |
| osmdroid 6.1.20 | Apache 2.0. [osmdroid licence at 6.1.20](https://github.com/osmdroid/osmdroid/blob/osmdroid-parent-6.1.20/LICENSE) |
| Kotlin runtime, JetBrains annotations, and kotlinx.coroutines | Apache 2.0. [Kotlin](https://github.com/JetBrains/kotlin), [annotations](https://github.com/JetBrains/java-annotations), [coroutines](https://github.com/Kotlin/kotlinx.coroutines) |
| Guava ListenableFuture and Error Prone annotations | Apache 2.0. [Guava](https://github.com/google/guava), [Error Prone](https://github.com/google/error-prone) |
| Gradle wrapper 8.7 | Apache 2.0. Unmodified official wrapper JAR. [Gradle licence](https://github.com/gradle/gradle/blob/v8.7.0/LICENSE), [wrapper checksum](https://gradle.org/release-checksums/#8.7) |

The release runtime graph was checked against the resolved dependencies’ published POM metadata. Guava ListenableFuture inherits its licence from `guava-parent:26.0-android`.

The bell, ding, and chime WAV files in `Android/app/src/main/res/raw` were synthesized for the fork from generated tones. They contain no third-party recordings or samples and are distributed with the project under Apache 2.0. The system notification option plays the device’s configured sound at runtime. That sound is not included in the source.

Map data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright). OpenStreetMap data is available under the ODbL, with separate conditions for the [standard tile service](https://operations.osmfoundation.org/policies/tiles/). The application and README screenshots retain map attribution. Upstream project artwork retains its original attribution.
