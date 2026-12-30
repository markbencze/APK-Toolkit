# APK Toolkit (`com.markbencze.apktoolkit`)
You may be able to just import this, sync and build as I've already added the aapt2 binary to this before uploading it but it's possible that you'll need to do a few things.  Not sure about that but feel free to give it a whirl and change whatever you want.  Hopefully you find it helpful!  Cheers!
An offline, rootless Android Studio Kotlin project featuring a **pure Samsung One UI-inspired Jetpack Compose interface** (no Material You dynamic color overrides) and **device-independent framework management**.

**Also by the same developer — Vectorfy, the PNG-to-SVG tracer:**

[![Made with Vectorfy](https://raw.githubusercontent.com/markbencze/Statusfaction-Community-Creations/main/community/vectorfy/vectorfy-sample-packs-banner.png)](https://vectorfy.ca)

*Click the image above to find out more.*

## Included Modules & Engines
1. **Apktool 3.0.3 (`org.apktool:apktool-lib:3.0.3`)**: Full APK resource/Smali decoding, recompilation, and tagged framework installation (`-t <tag>`).
2. **Device-Independent Framework Manager (`FrameworkManager.kt`)**:
   - Install `framework-res.apk` (and Samsung `sem_framework-res.apk`) from **any** manufacturer (Samsung Galaxy, Google Pixel, OnePlus, AOSP) regardless of the phone running APK Toolkit.
   - Auto-detects package name, version, manufacturer, and SDK level from imported framework APKs while letting you customize the device name, Android version, and framework tag.
   - Displays the currently active framework profile and lets you switch or clear profiles with one tap.
3. **Built-in Pure-Kotlin Zipalign (`ZipAligner.kt`)**:
   - Aligns uncompressed `STORED` entries on 4-byte boundaries and native `.so` libraries on 4096-byte page boundaries directly in Kotlin—no external `zipalign` ELF binary needed.
4. **Google `apksig` Signer & Signature Analyzer (`ApkSignerEngine.kt`)**:
   - Automatically generates a persistent local PKCS#12 signing certificate on first run so rebuilt APKs sign with V1/V2/V3 schemes immediately.
   - Inspects any APK's signature schemes and SHA-256 / SHA-1 certificate fingerprints.
5. **Smali & XML Workspace Editor (`CodeEditorScreen.kt`)**:
   - Browse decoded folders and edit `.xml`, `.smali`, `.yml`, and `.json` files directly on-device.

## One-Step Native `aapt2` Setup Before Building
Apktool 3.0.3 uses `aapt2` exclusively for resource recompilation. Because Android 10+ enforces `W^X` (preventing execution from `/data/data/...`), Android extracts executables packaged as `lib*.so` inside `jniLibs` into `nativeLibraryDir` with executable permissions (`useLegacyPackaging = true` is already configured in `app/build.gradle.kts`).

1. Obtain an `arm64-v8a` Android `aapt2` binary (from Android SDK Build-Tools or Termux's `aapt2` package).
2. Place it at:
   `app/src/main/jniLibs/arm64-v8a/libaapt2.so`
3. Open the root `APKToolkit` folder in **Android Studio**, let Gradle sync, and click **Run** or **Build APK(s)**.
