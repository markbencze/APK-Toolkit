Place your ARM64 Android aapt2 binary in this directory renamed as:
  libaapt2.so

Why libaapt2.so?
Android's PackageManager automatically extracts files named lib*.so inside jniLibs/<abi>/
into ApplicationInfo.nativeLibraryDir with executable (+x) permissions on Android 10+ (API 29+),
bypassing W^X restrictions on app data directories.

Where to obtain an ARM64 Android aapt2 binary:
1. From Android SDK Build-Tools or Termux (aapt2 package for aarch64), or
2. Compiled from AOSP platform/frameworks/base/tools/aapt2 for android-arm64.

Note: Zipalign and APK V1/V2/V3 Signing are implemented natively in Kotlin inside this project
and require zero external native binaries!
