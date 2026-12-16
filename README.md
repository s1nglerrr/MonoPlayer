# Mono Player

A minimalist, fast offline music player for Android. No accounts, no cloud, no ads - just your music on your device.

[![Kotlin](https://img.shields.io/badge/Kotlin-2.x-blue.svg)](https://kotlinlang.org)
[![Android](https://img.shields.io/badge/Android-13%2B-green.svg)](https://developer.android.com)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-brightgreen.svg)](https://developer.android.com/jetpack/compose)
[![API](https://img.shields.io/badge/minSdk-33-lightgrey.svg)](https://developer.android.com)

## Features

- **Local library** - scans your device's audio files via MediaStore and shows all tracks with covers, titles and artists
- **Search & sorting** - quick search by track title, sorting by date added, duration, title or artist
- **Full playback controls** - play / pause, next / previous, shuffle, repeat
- **Track screen** - full metadata: album, genre, year, format, bitrate, sample rate, file size, path, and a built-in delete option
- **Tempo & pitch** - change playback speed from 0.5× to 2×, shift pitch in semitones, or link them "vinyl-style" (speeding up raises the pitch)
- **Built-in audio effects** - a custom DSP running right in the ExoPlayer audio chain:
  - 10-band parametric equalizer (31 Hz - 16 kHz, ±12 dB per band)
  - Stereo width control (mono -> original -> doubled)
  - Virtualizer for a wider, more immersive soundstage
- **Media notification** - playback control from the notification shade, integrates with the system media controls
- **Headset button override** - option to ignore play/pause/next events from your headset
- **Themes** - system, light or dark mode, with night theme support
- **10 languages**  English, Русский, Українська, Deutsch, Français, Español, Polski, Türkçe, 中文, 日本語 (picked automatically from system language)
- **Resume where you left off** - remembers the last track and playback position

## Requirements

- Android 13+ (API 33)
- Permission: access to audio files on the device (`READ_MEDIA_AUDIO`)
- Permission: notifications (for the playback notification)

## Tech stack

| Part | Technology |
|---|---|
| UI | Jetpack Compose, Material 3, Material Icons Extended |
| Playback | Media3 (ExoPlayer + MediaSessionService) |
| Audio DSP | Custom `AudioProcessor`: biquad peaking EQ cascade, Mid/Side width, delay-based virtualizer |
| DI | Hilt (via KSP) |
| Storage | DataStore Preferences (settings) |
| Async | Kotlin Coroutines |
| Images | Coil Compose (album covers) |
| Min / Target SDK | 33 / 35 (compileSdk 35) |
| JVM target | Java 17 |

## Project structure

```
app/src/main/java/com/s1nglerrR/monoplayer/
├── MainActivity.kt          # Entry point, permission handling
├── MusicApp.kt              # Application class (Hilt)
├── data/
│   ├── MediaStoreScanner.kt # Scans device audio via MediaStore
│   ├── MetadataReader.kt    # Reads track metadata & tags
│   ├── SettingsStore.kt     # DataStore-backed app settings
│   └── TrackRepository.kt   # Track list + sorting
├── domain/
│   ├── Models.kt            # AppSettings, EqSettings, sort options
│   └── Track.kt             # Track model
├── player/
│   ├── PlaybackService.kt   # MediaSessionService (foreground playback)
│   ├── PlayerController.kt  # Player UI state
│   ├── AudioFxProcessor.kt  # Custom DSP: EQ, stereo width, virtualizer
│   └── AudioFxCommands.kt   # Session commands for FX control
└── ui/
    ├── AppRoot.kt           # Navigation & theme
    ├── library/             # Library screen + ViewModel
    └── player/              # Track detail, mini player, equalizer
```

## Building

1. Clone the repository:

   ```bash
   git clone https://github.com/<your-username>/MonoPlayer.git
   cd MonoPlayer
   ```

2. Open in **Android Studio** (Ladybug or newer recommended).

3. Sync Gradle and run on a device/emulator with **Android 13+**.

Or build a release APK from the command line:

```bash
./gradlew assembleRelease
```

## Localization

The app has no in-app language switcher - it follows the system language automatically. Translations live in `res/values-*/strings.xml` and are declared in `res/xml/locales_config.xml`. To add a new language, create a `values-<locale>` folder with a translated `strings.xml`.

## Privacy

Mono Player works **entirely offline**. It only requests permission to read audio files on your device and does not collect, store or transmit any personal data.

## License

Private project. All rights reserved.
