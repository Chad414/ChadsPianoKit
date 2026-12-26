# <img src="docs/screenshots/app-icon.png" width="48" height="48" alt=""> Chad’s Piano Kit

An offline practice companion for the Android tablet on your piano.

[GitHub Releases](https://github.com/Chad414/ChadsPianoKit/releases) · [Build from source](#build-from-source)

![Home dashboard with a held C major chord on the 88-key piano, today’s practice totals, and a weekly chart](docs/screenshots/home.webp)

## What’s inside

**Play (development builds):** Open a MIDI file or try one of 12 built-in public-domain practice arrangements. In **Listen**, watch the falling notes, change the speed, or scrub to another part. In **Play along → Learn**, scrub or step to a chord and practice either hand or both in two-hand songs. For imported files with two playable tracks, the lower-pitched track is assigned to the left hand. For files with three or more tracks, use the track picker. The parts you don't choose play automatically. Choose **Score** instead for a run from the beginning with accuracy and results. Both modes wait for you to hold the required notes on a USB MIDI keyboard, or tap the notes on screen.

Choose your MIDI folder in **Settings → MIDI folder**. Play scans its subfolders for `.mid` and `.midi` files and supports Standard MIDI Files in format 0 or 1 with PPQ timing. Playback uses recordings of a Yamaha C5 grand from [Salamander Grand Piano v3](https://sfzinstruments.github.io/pianos/salamander) by Alexander Holm, [CC BY 3.0](app/src/main/assets/piano/LICENSE.txt). The app bundles selected recordings, downmixed to mono, trimmed, and re-encoded as Ogg Vorbis. Compatible USB keyboards can also receive playback when you enable **USB MIDI out**. A MIDI folder is specific to this installation and isn’t part of a backup.

| Scales / Keys | Chord Identifier |
| --- | --- |
| ![E-flat major highlighted on a two-octave keyboard](docs/screenshots/scales-keys.webp) | ![C major in first inversion, with E in the bass](docs/screenshots/chord-identifier.webp) |
| Pick a root and scale to see its notes and key signature. For seven-note scales, switch to [**Chords in key**](docs/screenshots/chords-in-key.webp) for the seven triads in scale order, each with its own keyboard diagram. | Play a USB MIDI keyboard or tap the on-screen keys. See the chord name, short symbol, and inversion. **Hold** keeps the last MIDI voicing on screen after you release the keys. |

| Sight-Reading | Cheat Sheet |
| --- | --- |
| ![Sight-reading flashcard with a note on a grand staff and answer controls below](docs/screenshots/sight-reading.webp) | ![Sheet-music reference showing the grand staff and notation examples](docs/screenshots/cheat-sheet.webp) |
| Work from middle-C positions up to ledger lines, key signatures, intervals, and inverted triads. Answer with MIDI or the on-screen piano, or use note names on single-note cards. **Mixed / adaptive** gives you more practice on pitches you miss. | Look up clefs, note values, time and key signatures, and common markings without leaving the piano. |

| Home | Tuner |
| --- | --- |
| See held MIDI notes and the current chord on the full 88-key keyboard shown above. The dashboard tracks today’s minutes and notes played, a weekly chart, your last session, and your streak. A streak day takes one minute of practice. | ![Microphone tuner with a cents scale and adjustable A4 reference](docs/screenshots/tuner.webp) |
| Practice totals and sight-reading progress are saved on the device. | Play or hum one note at a time and adjust the A4 reference to match your instrument. Microphone audio is analyzed on-device and isn’t saved. |

## Install on Android

Chad’s Piano Kit runs on **Android 8.0 (API 26) or later** and is designed for a tablet in landscape.

1. On your tablet, open [GitHub Releases](https://github.com/Chad414/ChadsPianoKit/releases) and download the release APK.
2. Open the downloaded APK. If Android asks, temporarily allow **Install unknown apps** for the browser or file manager you opened it with.
3. Tap **Install**, then open Chad’s Piano Kit. You can turn off that install permission afterward.

If you're installing from a computer with USB debugging enabled, run `adb install -r <apk-file>`.

### Back up and restore your practice data

Open **Settings → Backup & restore** to export a JSON file or restore one. The signed v1.0.1 APK instead puts **Backup** on Home. The backup includes practice history (used to calculate your streak), sight-reading progress, and your last scale. Restore replaces current data rather than merging it. Keep the file somewhere private.

Current debug builds install as **Chad’s Piano Kit (Debug)** alongside the regular app. The two apps keep separate data; use a backup file if you want to copy your progress between them. You don’t need to uninstall the regular app to try a new debug build.

#### Moving from an older debug build that conflicts with the release

Older debug builds used the same app ID as the release but a different signing key. **Don’t uninstall your old copy until you’ve exported a backup.**

1. If your installed debug build doesn’t have **Backup** on Home, update it in place to a v1.0.1 debug migration APK signed with the same debug key. If that update reports a signature conflict too, stop and leave your existing app installed.
2. On Home, tap **Backup → Export backup** and save the JSON to **Downloads** or another location you’ll retain after uninstalling.
3. Uninstall the debug app, install the signed v1.0.1 release, then tap **Home → Backup → Restore backup**. Pick the JSON and confirm **Replace data**.

### Connect a MIDI keyboard

Plug a USB MIDI keyboard or digital piano into your tablet with a data-capable cable or USB host adapter, then open the app. Compatible devices are detected automatically. Check **Home** for the device name and play a note to see it light up. USB MIDI works on Home, Chords, and Sight-Reading; Bluetooth MIDI isn’t supported.

### Track practice in the background

Open the app with your keyboard attached, or connect it while the app is open. Practice is counted on every tab, and it keeps counting in the background and with the screen off. The timer counts the time between MIDI events up to 30 seconds apart, not the whole time a keyboard is plugged in.

Allow notifications to see today’s time and to use **Stop**. Unplugging the last keyboard also stops background tracking. To resume, reopen the app or reconnect while it’s open; plugging in a keyboard doesn’t launch a closed app. If a Samsung tablet keeps stopping tracking, look for **Settings → Apps → Chad’s Piano Kit → Battery → Unrestricted** (the wording can vary by One UI version).

## Build from source

Use **JDK 17** and the Android SDK. Set `ANDROID_HOME` to the SDK path, or set `sdk.dir` in an untracked `local.properties`.

~~~sh
sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
~~~

You can build and run the unit tests without a connected device.

### Sign a release locally

Keep your JKS keystore and `keystore.properties` **outside the repository**. The properties file needs `storeFile` (absolute, or relative to the properties file), `storePassword`, `keyAlias`, and `keyPassword`. Back up the keystore and its credentials securely: Android requires the same signing key to update an existing install.

~~~sh
CHADSPIANOKIT_KEYSTORE_PROPERTIES=/absolute/path/to/keystore.properties ./gradlew assembleRelease
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --verbose app/build/outputs/apk/release/app-release.apk
~~~

Alternatively, set `chadsPianoKitKeystoreProperties` in your local Gradle properties. Debug builds don’t need signing properties; without them, the release build produces an unsigned APK.

## Tech stack and project layout

Built with **Kotlin**, **Jetpack Compose**, **Material 3**, and the Android MIDI and audio APIs.

- [`app/src/main/java/com/chad/pianokit/`](app/src/main/java/com/chad/pianokit) — Compose screens, Android MIDI and tracking service, and pure Kotlin logic for music theory, practice, sight-reading, and pitch detection.
- [`app/src/test/`](app/src/test) — JVM unit tests for music and practice logic.
- [`docs/screenshots/`](docs/screenshots) — Screenshots from v1.0 on an Android tablet emulator.

See the [changelog](CHANGELOG.md) for release notes. The bundled Noto Music font is covered by the [SIL Open Font License](app/src/main/assets/NOTO-MUSIC-OFL.txt).
