# Build from source

Use a clean checkout of the revision you intend to verify.

| Build input | Version |
| --- | --- |
| JDK | OpenJDK 17 |
| Gradle | 8.7, pinned with its distribution SHA-256 in the wrapper |
| Android Gradle Plugin | 8.5.2 |
| Android SDK Platform | 34 |
| Android SDK Build Tools | 34.0.0 |

Install Android SDK Platform Tools for ADB. Install an API 34 emulator image for the instrumented tests. Accept the SDK licences before building. The first build needs access to the Gradle distribution and the Maven repositories declared in the project. Release compilation produces an unsigned APK and requires no signing key or map API key.

From the repository root, set `JAVA_HOME` to JDK 17 and `ANDROID_HOME` to the Android SDK, then run:

```sh
cd Android
sh gradlew --no-daemon :app:assembleRelease :app:lintRelease :app:testDebugUnitTest
```

On Windows, invoke `gradlew.bat` with the same arguments. The unsigned APK is at `app/build/outputs/apk/release/app-release-unsigned.apk`, relative to `Android`.

To check reproducibility, build the same revision from two clean source directories with separate Gradle homes and the same JDK and SDK versions. Compare the unsigned APKs byte for byte or compare their SHA-256 hashes. See the README for signing and controller installation.
