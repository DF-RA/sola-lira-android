# Sola Lira

Sola Lira is an ad-free music player for Android that plays the audio files stored on the device. It has no internet permission: it cannot send or receive anything over the network, and it has no ads, analytics or accounts.

## Features

- Library by songs, albums, artists, genres and folders, with search.
- Playlists and favorites.
- Playback queue that can be reordered and is restored the next time the app opens.
- Shuffle and repeat (all or one song).
- Playback speed from 0.75x to 2x.
- Sleep timer.
- Equalizer with presets, when the device provides one.
- Tag overrides (title, artist, album, genre) stored in the app; the music files are not modified.
- Custom album covers chosen from the device's photos.
- Hide songs from the library, and bring them back later.
- Find duplicate songs.
- Share a song file with another app.
- English and Spanish.
- Five accent themes (violet, coral, emerald, ocean, amber) on an always-dark background.
- Navigation with a bottom bar or with tabs at the top; comfortable or compact song lists; albums as a grid or a list.

## Requirements

Android 8.0 (API 26) or later.

## Building

The project is built with Gradle and needs a JDK 17 or later; the one bundled with Android Studio works. Point `JAVA_HOME` at it (for example `C:\Program Files\Android\Android Studio\jbr` on Windows) and `ANDROID_HOME` at the Android SDK, then run:

```
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`. The unit tests run with `./gradlew testDebugUnitTest`.

### Release signing

`./gradlew assembleRelease` signs the APK only if a `keystore.properties` file exists at the repository root. That file is not in the repository and must never be committed. It has four keys:

```
storeFile=<path to the keystore file>
storePassword=<password of the keystore>
keyAlias=<alias of the signing key>
keyPassword=<password of the signing key>
```

Without that file the release build is produced unsigned.

## Test scripts

- `tools/ui-tests.sh` runs the instrumented tests (`app/src/androidTest`, with Compose Test) on several Android versions at once, on every screen size and in both languages. It opens a window with the progress, explains the failures and collects screenshots. The emulators stay on for the next run; `--stop` turns them off.
- `tools/emulator-tests.sh` walks through the app on emulators of several Android versions and screen sizes, and saves screenshots and a summary.
- `tools/i18n-tests.sh` goes through the screens in English and Spanish and checks that the expected texts are shown.

`tools/make-launcher-icon.py` generates the launcher icon and the in-app logo from a pixel grid.

## Privacy

The app collects no data. The privacy policy is at <https://df-ra.github.io/sola-lira-android/privacy.html>.

## License

Copyright (C) 2026 DF-RA

Sola Lira is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, version 3. It is distributed without any warranty. See [LICENSE](LICENSE) for the full text.
