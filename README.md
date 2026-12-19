# Live Alerts — ColorOS 15/16/17 Fluid Cloud Engine

Android replica of OPPO ColorOS 15/16/17 **Live Alerts (Fluid Cloud)** built with:
- Hardware-accelerated `AccessibilityService` (`TYPE_ACCESSIBILITY_OVERLAY`) capsule engine
- **Liquid Acrylic + Luminous** glass renderer with radial touch glow & live window blur
- Simultaneous `SpringAnimation` physics + `VelocityTracker` fling handling across all 5 capsule states
- ColorOS-styled **Jetpack Compose** Settings app with live cutout calibration sliders and interactive demo alerts
- Automated cloud APK builds via **GitHub Actions** (JDK 17 + `gradle/actions/setup-gradle@v4`)

## Download APK
1. Open this repository on GitHub.
2. Tap **Actions → Build Fluid Cloud Debug APK**.
3. Open the latest green run and download **`app-debug`**.
4. Unzip and install `app-debug.apk` on your Android 13+ phone.

## Milestone Roadmap
- **Milestone 1 (Complete):** Project skeleton, GitHub Actions APK pipeline, `AccessibilityService` overlay, Liquid Acrylic & Luminous renderer, Spring physics + all gestures, Cutout Calibration tool, and interactive Demo Trigger Deck.
- **Milestone 2:** `NotificationListenerService`, `MediaSessionManager`, Priority Queue, full Media & Timer modules.
- **Milestone 3:** Android 16+ `ProgressStyle` compat parser, Delivery/Rides, Navigation & Live Sports modules.
- **Milestone 4:** Screen Recorder, Voice Recorder, Hotspot, SuperVOOC Charging wattage, Bluetooth, Toggles, Calls & Smart OTP.
- **Milestone 5:** Lock Screen polish, Per-App settings list, landscape auto-hide & battery hardening.
