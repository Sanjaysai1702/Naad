# Naad Android

Naad is a GPLv3 Android music app built by SAI. It uses the BitChord v1.11.1 source. Upstream credit and license notices are retained. See NAAD-NATIVE.txt and LICENSE.

Build with `gradlew.bat :app:assembleProdDebug` after configuring Android API 37.0, NDK 27.0.12077973 and CMake 3.22.1. Put the SDK path in a local, ignored local.properties file. The APK is produced under app/build/outputs/apk/prod/debug.

The Android app uses package ID com.naad.app. Google WebView sign-in and in-app package installation are disabled. See NAAD-SECURITY.md for what has been reviewed and what remains open.

## Download and update Naad

Install the signed APK from the [Naad releases page](https://github.com/Sanjaysai1702/Naad/releases). Android can install an update over an existing Naad build when the package ID is com.naad.app, the signing certificate matches, and the build number is at least as high. Download and open the newer APK, then choose Update when Android prompts you.

The earlier com.naad.bitchord app installs separately and its data stays with that app. Back up anything you want from the old app before removing it. The current GitHub distribution uses Android's installer prompt.
