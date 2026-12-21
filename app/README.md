# Lufash AI — Android (Kotlin & Jetpack Compose)

Native Android rewrite of **Lufash AI** preserving the pearl-white 3D crystal-glass aesthetic, Cinema Mode gear catalog, local device diagnostics, model integrity verification, and deterministic `LufashDirector` prompt planner in strict **Mobile-Only phase** (zero server fallback, zero cloud APIs, zero simulated slideshow outputs).

## Features

- **Pearl-White Crystal-Glass UI**: Animated iridescent studio ribbons & droplets, bundled Space Grotesk / Plus Jakarta Sans / JetBrains Mono typography, rotating conic-gradient orb loader, and custom adaptive launcher icon.
- **Studio Workspace & Cinema Mode**: Generation mode switching (`T2V`, `I2V`, `OMNI`, `FIRST_LAST_FRAME`, `CHARACTER_REFERENCE`), duration/aspect/resolution selectors, photo picker inputs (`PickVisualMedia`), deterministic `LufashDirector` scene breakdown modal, and Cinema Mode with 12 lenses, 11 cameras, live Canvas FOV cones (14–135 mm), and aperture/focus/framing controls.
- **8-Stage Local Preflight Pipeline**: Runs genuine device checks (CPU, RAM, storage, codecs, Vulkan, battery/thermal) and stops honestly at Stage 4 (`RUNNING_INFERENCE`) saving a local checkpoint and preflight history record — no fake slideshows or hidden cloud fallbacks.
- **Universal Device Compatibility**: Real Android hardware scan using `ActivityManager`, `StatFs`, `Build.SUPPORTED_ABIS`, `BatteryManager`, `PowerManager` thermal status (API 29+), `MediaCodecList`, and Vulkan feature detection.
- **Local Model Manager**: Catalog of 4 quantized model specs with streaming SHA-256 verification via Android Storage Access Framework (`OpenDocument`), HTTPS source URL reference registration with consent check, and local record management.
- **Local MP4 Export Verifier**: Inspects user-selected MP4 videos via `MediaMetadataRetriever` using the zero-permission Android Photo Picker (`VideoOnly`).
- **Creations Library & Video Preview**: Local library with empty state artwork, delete confirmation, and dark-bezel `VideoView` preview screen.
- **Mobile Engine Settings & Account Screens**: Local-only guest session, performance profile selector (`LOW` / `BALANCED` / `ENHANCED`), Long Generation Mode toggle, runtime `POST_NOTIFICATIONS` request (Android 13+), preflight history, and honest Mobile-Only notices on Login / Email OTP / Phone OTP screens.

## Build Requirements

- Gradle Kotlin DSL (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`)
- Kotlin 2.2.10, AGP 9.1.1 (built-in Kotlin), Jetpack Compose BOM 2025.06.01, Material 3, Navigation Compose 2.9.0
- Build with `./gradlew assembleDebug` (no API keys or `local.properties` required).

## Mobile-Only Phase Limitations

- Real on-device neural video diffusion requires both verified model weights and a compiled native inference runtime (GGML/Vulkan or ONNX Runtime Mobile), which is not bundled in this APK.
- Cloud/Server engine, Google Sign-In / Firebase Auth, Admin PIN, Email OTP, and SMS OTP delivery are intentionally disabled during the Mobile-Only phase.
