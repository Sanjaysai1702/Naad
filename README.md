# Naad Android

Naad is a GPLv3 Android music app built by SAI. It uses the BitChord v1.11.1 source. Upstream credit and license notices are retained. See NAAD-NATIVE.txt and LICENSE.

Build with `gradlew.bat :app:assembleProdDebug` after configuring Android API 37.0, NDK 27.0.12077973 and CMake 3.22.1. Put the SDK path in a local, ignored local.properties file. The APK is produced under app/build/outputs/apk/prod/debug.

The Android app uses package ID `com.naad.app`. See [the security checklist](NAAD-SECURITY.md) for what has been reviewed and what remains open.

## Download and update Naad

**Latest version:** **Naad v1.11.57 (Build 57)** — [Release notes](https://github.com/Sanjaysai1702/Naad/releases/tag/v1.11.57-naad.57)
- **Download (most phones — arm64-v8a):** [Naad-Android-v1.11.57-arm64-v8a.apk](https://github.com/Sanjaysai1702/Naad/releases/download/v1.11.57-naad.57/Naad-Android-v1.11.57-arm64-v8a.apk)
- **Download (universal, if unsure):** [Naad-Android-v1.11.57.apk](https://github.com/Sanjaysai1702/Naad/releases/download/v1.11.57-naad.57/Naad-Android-v1.11.57.apk)

**Already on Build 54–56?** Close and reopen Naad while online. Choose **Update now** in the popup or use **Settings → Check for updates**. Android may ask you to allow installs from Naad. Confirm **Update** in the Android installer. Choose **Update later** to keep listening.

Keep the existing app installed and leave its data intact. If Android asks you to uninstall, stop and check that you have the official package and matching signature.

For a new installation, download one APK from [Naad releases](https://github.com/Sanjaysai1702/Naad/releases/latest). Choose the universal APK if unsure. See [the build 55 guide](docs/Naad-55.md) for changes and device checks.

The earlier com.naad.bitchord app installs separately and its data stays with that app. Back up anything you want from the old app before removing it. The current GitHub distribution uses Android's installer prompt.
