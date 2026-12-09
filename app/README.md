# dream2gether Android app

V1 Android app (Kotlin + Jetpack Compose). It's its own Gradle build and pulls in the shared
`core` from the main build, so the Mac CLI and the phone run the same code.

**Privacy, enforced at build time**

- The manifest removes `INTERNET` and `ACCESS_NETWORK_STATE`, even if a library asks for them.
- Backups are off, and the data-extraction rules exclude everything: no Google cloud backup and
  no device-to-device copy.
- `checkDebugPrivacy` and `checkReleasePrivacy` fail the build if the merged manifest ever asks
  for the network or turns backups on. They run as part of `check`.

## Get the APK

- **From CI.** Every push builds a debug APK. On GitHub go to **Actions → CI → latest run →
  Artifacts → dream2gether-debug-apk**, then download and unzip it.
- **Build it yourself.** You need the Android SDK (Android Studio installs it). From the repo
  root:

  ```sh
  ./gradlew -p app assembleDebug      # → app/build/outputs/apk/debug/app-debug.apk
  ```

  In Android Studio, open the `app/` folder, not the repo root.

## Install on a phone

- With a cable: `adb install app-debug.apk`.
- Or copy the APK to the phone and open it. Android asks once to allow installing apps from that
  source.

Android 10 (API 29) or newer.
