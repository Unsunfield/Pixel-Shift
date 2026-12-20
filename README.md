# Pixel Shift

[![Latest Release](https://img.shields.io/github/v/release/Unsunfield/Pixel-Shift?color=FF6B00)](https://github.com/Unsunfield/Pixel-Shift/releases/tag/v1.0.1)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-4CAF50)](https://github.com/Unsunfield/Pixel-Shift)
[![Kotlin Jetpack Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-1E1E1E)](https://kotlinlang.org/)
[![License: MIT](https://img.shields.io/github/license/Unsunfield/Pixel-Shift)](LICENSE)
[![Website](https://img.shields.io/badge/Website-GitHub%20Pages-E5B84B)](https://unsunfield.github.io/Pixel-Shift/)

An open-source Android multi-frame pixel-shift camera app built with Kotlin, Jetpack Compose, CameraX, and OpenGL ES 3.0 for high-resolution, low-noise photography.

> **Website:** [unsunfield.github.io/Pixel-Shift](https://unsunfield.github.io/Pixel-Shift/) &nbsp;|&nbsp; **Latest Release:** [v1.0.1](https://github.com/Unsunfield/Pixel-Shift/releases/tag/v1.0.1) &nbsp;|&nbsp; **APK:** [Download Signed APK](https://github.com/Unsunfield/Pixel-Shift/raw/v1.0.1/app/release/app-release.apk)  
> *(If upgrading from `v1.0.0`, uninstall `v1.0.0` first before installing `v1.0.1` due to the updated release signing key.)*

![Pixel Shift multi-frame super-resolution comparison on Android: Shot with Pixel Shift (left) vs Normal Photo (right)](docs/assets/pixel-shift-comparison.png)

## Key Features

- **Multi-Frame Stacking & Resolution Scaling:** Captures **4 to 256 frames** per shot with target scales from **12MP to 600MP** (`12MP`, `50MP`, `100MP`, `200MP`, `300MP`, `400MP`, `500MP`, `600MP`), enforced minimum frame thresholds for ultra-high resolutions, and RAM-aware dynamic scaling.
- **Flexible Processing Engines (`HYBRID`, `GPU`, `CPU`):**
  - **GPU:** OpenGL ES 3.0 pipeline using `highp float` (FP32) shaders, `RGBA16F` accumulation FBO (with `RGBA8` fallback), 5-tap Catmull-Rom bicubic sampling, and an isotropic 9-tap Gaussian unsharp mask with `smoothstep` noise-floor coring.
  - **CPU:** Multi-threaded vertical-strip blending across available CPU cores for ultra-high resolutions and devices or dimensions exceeding GPU texture limits.
  - **HYBRID:** Automatically balances GPU and CPU strip processing (plus tiled GPU enhancement) based on target resolution, frame count, and available memory.
- **Capture Enhancements:**
  - **HQ Reconstruction:** Edge-aware sharpening for maximum detail.
  - **Night Shift:** Multi-frame noise reduction and detail enhancement for low-light scenes.
  - **Light Balance:** Multi-exposure HDR fusion (`-EV` highlights, `0EV` core, `+EV` shadows).
  - **Anti-Ghosting:** Motion suppression against the reference frame to reduce artifacts from moving objects.
- **Camera Controls & UX:**
  - Real-time **`StabilityMeter`** (a **tripod** is strongly recommended for multi-frame clarity).
  - Live viewfinder HUD showing `F`, `ISO`, `SHUTTER`, and `RES`.
  - Tap-to-focus and long-press **AF/AE Lock**.
  - Aspect ratios: `4:3`, `1:1`, `16:9`, and `Full Screen`.
  - Flash modes: `OFF`, `ON`, `AUTO`.
  - Optional 3×3 rule-of-thirds viewfinder grid.
  - **Hardware Shutter:** Trigger captures using volume keys or Bluetooth camera remotes.
  - Adaptive portrait phone and landscape tablet layouts.
  - Built-in **Album** reading saved captures from `Pictures/PixelShift`.

## Tech Stack

- **Language:** Kotlin, C++ (JNI via CMake)
- **UI:** Jetpack Compose, Material 3 Adaptive, Navigation 3, Coil
- **Camera & Graphics:** CameraX (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`), Camera2 Interop, OpenGL ES 3.0 (`EGL14` / `GLES30`)
- **Architecture & Persistence:** Hilt DI, ViewModel + StateFlow, Kotlin Coroutines, DataStore Preferences, Room

## Project Structure

```text
app/src/main/
├── cpp/                                  # Native C++ library (CMake)
└── java/com/unsunfield/pixelshift/
    ├── MainActivity.kt                   # Entry point, Navigation 3 routes, hardware shutter dispatch
    ├── PixelShiftApp.kt                  # Hilt Application class
    ├── data/
    │   ├── GpuPixelShiftEngine.kt        # OpenGL ES 3.0 FP32 multi-frame accumulation & shader passes
    │   ├── MediaRepository.kt            # MediaStore saving (Pictures/PixelShift)
    │   ├── SecurityManager.kt            # Optional APK signature integrity check
    │   ├── SettingsRepository.kt         # DataStore persistence
    │   └── StabilityManager.kt           # Motion sensor stability monitoring
    ├── di/
    │   └── AppModule.kt                  # Hilt singleton bindings
    ├── domain/
    │   ├── AspectRatio.kt                # 4:3, 1:1, 16:9, Full Screen
    │   ├── CameraSettings.kt             # Persisted camera settings model
    │   ├── FlashMode.kt                  # OFF, ON, AUTO
    │   ├── ImageProcessor.kt             # Decoding, scaling, cropping, CPU/tiled-GPU enhancement
    │   ├── ProcessingMode.kt             # CPU, HYBRID, GPU
    │   └── ResolutionScale.kt            # 12MP – 600MP presets
    ├── ui/
    │   ├── CameraPreview.kt              # CameraX Preview & tap/long-press focus metering
    │   ├── CameraScreen.kt               # Main viewfinder, HUD, quick settings sheet
    │   ├── CameraViewModel.kt            # Capture pipeline & state management
    │   ├── GalleryScreen.kt              # Built-in album grid
    │   ├── GalleryViewModel.kt           # MediaStore loader & deletion
    │   ├── KeyEventViewModel.kt          # Hardware shutter event stream
    │   ├── SettingsScreen.kt             # Quality & processing engine settings
    │   ├── SkeuomorphicComponents.kt     # Camera buttons, steppers, dials
    │   └── theme/                        # Material 3 colors, typography, theme
    └── utils/
        ├── RamManager.kt                 # Background memory cleanup helper
        └── SecurityUtils.kt              # JNI bridge
docs/                                     # SEO-optimized GitHub Pages website & assets
```

## Requirements

- **Android:** 8.0+ (`minSdk = 26`, `targetSdk = 35`, `compileSdk = 37`)
- **JDK:** 11+
- **Native Build:** Android NDK and CMake `3.22.1`
- **Gradle Version Catalog:** `gradle/libs.versions.toml` is not committed in this repository; provide your compatible version catalog locally when building from source.

## Building from Source

1. Clone the repository:
   ```bash
   git clone https://github.com/Unsunfield/Pixel-Shift.git
   cd Pixel-Shift
   ```
2. Open the project in Android Studio (or configure `local.properties` in the project root):
   ```properties
   sdk.dir=/path/to/android-sdk

   # Optional: required for signed release builds
   pixelshift.storeFile=/path/to/your-release.jks
   pixelshift.storePassword=YOUR_STORE_PASSWORD
   pixelshift.keyAlias=YOUR_KEY_ALIAS
   pixelshift.keyPassword=YOUR_KEY_PASSWORD
   ```
3. Run unit tests and build APKs:
   ```bash
   ./gradlew testDebugUnitTest
   ./gradlew assembleDebug
   ./gradlew assembleRelease
   ```

## Türkçe Özet

**Pixel Shift**, Kotlin, Jetpack Compose, CameraX ve OpenGL ES 3.0 ile geliştirilmiş açık kaynaklı bir **Android çok kareli yüksek çözünürlüklü kamera uygulamasıdır**. Tek çekimde **4–256 kare** yakalayıp cihaz üzerinde yerel olarak (`HYBRID`, `GPU` ve `CPU` modlarıyla) **12MP–600MP** arası düşük gürültülü ve yüksek detaylı fotoğraflar üretir. Night Shift, Light Balance (HDR), Anti-Ghosting, `StabilityMeter`, dokunarak odaklama / `AF/AE Lock` ve donanım deklanşörü desteği içerir. Fotoğraflar hiçbir dış sunucuya yüklenmeden doğrudan `Pictures/PixelShift` albümüne kaydedilir.

## Security

See [SECURITY.md](SECURITY.md) for security policy details.

## License

This project is licensed under the **MIT License** — see [LICENSE](LICENSE) for details.
