package com.markbencze.apktoolkit.model

data class FrameworkProfile(
    val id: String,
    val deviceName: String,          // e.g. "Samsung Galaxy S26 Ultra", "Google Pixel 9 Pro"
    val manufacturer: String,        // e.g. "Samsung", "Google", "OnePlus", "Custom"
    val androidVersion: String,      // e.g. "Android 16 (One UI 9)", "Android 15"
    val sdkInt: Int,                 // Auto-detected from framework-res.apk or manually specified
    val tag: String,                 // Apktool framework tag (-t <tag>)
    val frameworkFiles: List<String>,// e.g. ["1-samsung_s26u.apk", "2-samsung_s26u.apk"]
    val installedAtEpochMs: Long
)

data class ApkProject(
    val id: String,
    val name: String,
    val packageName: String,
    val versionName: String,
    val versionCode: String,
    val sourceApkPath: String,
    val decodedDirPath: String,
    val frameworkTagUsed: String?,
    val frameworkDeviceLabel: String?,
    val createdAtEpochMs: Long,
    val lastBuiltApkPath: String? = null,
    val isDecompiled: Boolean = false
)

data class SignatureAnalysisResult(
    val fileName: String,
    val isValid: Boolean,
    val verifiedSchemes: List<String>, // e.g. ["V1 (JAR)", "V2 (APK Signature Scheme v2)", "V3"]
    val signerCertificates: List<SignerCertInfo>,
    val errors: List<String>
)

data class SignerCertInfo(
    val subjectDn: String,
    val issuerDn: String,
    val serialNumberHex: String,
    val validFrom: String,
    val validUntil: String,
    val sha256Fingerprint: String,
    val sha1Fingerprint: String,
    val publicKeyAlgorithm: String
)

data class BinaryEnvironmentStatus(
    val nativeLibDir: String,
    val aapt2Available: Boolean,
    val aapt2Path: String,
    val deviceAbis: List<String>,
    val apktoolVersion: String = "3.0.3"
)
