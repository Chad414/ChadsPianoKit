# Chad's Piano Kit

An offline Android reference for the tablet on your piano. It supports Android 8.0 (API 26) and newer, in landscape or portrait.

- **Home:** See held USB MIDI notes and the current chord on a full piano keyboard. Open the app with a USB MIDI keyboard attached (or connect one while the app is open) to track note presses and the time between MIDI events up to 30 seconds apart. Practice keeps counting on any tab, in the background, and with the display off. Allow notifications to see today's time and use **Stop** to end background tracking; opening the app again or reconnecting while it's open enables background tracking again. Unplugging the last keyboard stops background tracking. Practice totals, the last session, and your last selected scale are saved locally. Streaks count days with at least one minute of practice.
- **Scales & keys:** Choose a root and scale, then use the highlighted two-octave keyboard as a reference. For seven-note scales, switch to **Chords in key** to see the diatonic triads in scale order on individual keyboards. The displayed signature is shared with its parent diatonic key; chromatic alterations within a scale are written separately in its note names. Melodic minor uses the ascending form.
- **Chord identifier:** Tap notes or play a USB MIDI keyboard. MIDI follows the keys you hold; turn on **Hold** to keep the last voicing on screen until the next press. Each match shows a full chord name, its position or inversion based on the lowest selected key, and the short chord symbol. Unrecognized or incomplete voicings aren't guessed.
- **Sight-reading:** Practice from middle-C positions to grand staff, ledger lines, accidentals, key signatures, intervals, and inverted triads. Answer with USB MIDI, the on-screen piano, or (for single notes) note names. Mixed practice repeats pitches you miss more often; best streaks and level totals are stored on the device.
- **Cheat sheet:** Learn to read the grand staff, rhythms, key and time signatures, and common markings.
- **Tuner:** Tap Start listening and grant microphone access, then play or hum one note at a time. Set the A4 reference to match your instrument. Audio is analyzed on-device in memory, not saved or sent anywhere.

## Install version 1.0

Download `ChadsPianoKit-v1.0.apk` from the [v1.0 release](https://github.com/Chad414/ChadsPianoKit/releases/tag/v1.0). Open it on your tablet and, if Android asks, allow the app you opened it from to install unknown apps. You can also install it over USB:

```sh
adb install -r ChadsPianoKit-v1.0.apk
```

If you already installed a debug build, Android won't replace it with the signed release. Uninstalling the debug version lets you install the release but removes local practice and sight-reading progress from that installation.

## Build and test

Use JDK 17 and Android SDK Platform 35 / Build Tools 35.0.0. Set `ANDROID_HOME` to your SDK or set `sdk.dir` in an untracked `local.properties`.

```sh
sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"
./gradlew testDebugUnitTest
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Build the debug APK locally with `./gradlew assembleDebug`. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. A connected device or emulator is only needed to run the app, not to build it.

If Maven Central rate-limits your build, set `PIANOKIT_MAVEN_MIRROR` to an alternate Maven Central URL such as `https://repo1.maven.org/maven2/`.

### Build a signed release locally

Keep your JKS release key and a private `keystore.properties` outside the repository. The properties file needs `storeFile` (absolute or relative to the properties file), `storePassword`, `keyAlias`, and `keyPassword`. Keep a secure backup of the key and credentials: Android requires the same signing key for updates.

```sh
CHADSPIANOKIT_KEYSTORE_PROPERTIES=/absolute/path/to/keystore.properties ./gradlew assembleRelease
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --verbose app/build/outputs/apk/release/app-release.apk
```

Alternatively, set `chadsPianoKitKeystoreProperties` in your local Gradle properties. Without either setting, debug builds still work and `assembleRelease` produces `app-release-unsigned.apk`. Never distribute the unsigned file as a release.

Musical glyphs use Noto Music under the [SIL Open Font License](app/src/main/assets/NOTO-MUSIC-OFL.txt).
