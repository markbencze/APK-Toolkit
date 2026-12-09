package com.markbencze.apktoolkit.engine

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.markbencze.apktoolkit.model.FrameworkProfile
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * Manages device-independent Apktool framework profiles.
 * Profiles are completely decoupled from the host phone's manufacturer—so a Samsung user can
 * import Pixel or OnePlus frameworks (and vice versa), tag them, inspect what is installed,
 * and switch active framework profiles at any time.
 */
class FrameworkManager(private val context: Context) {

    private val gson = Gson()
    private val frameworksRootDir = File(context.filesDir, "frameworks").apply { mkdirs() }
    private val profilesIndexFile = File(frameworksRootDir, "profiles.json")
    private val prefs = context.getSharedPreferences("apktoolkit_prefs", Context.MODE_PRIVATE)

    data class DetectedFrameworkMeta(
        val packageName: String,
        val versionName: String,
        val sdkInt: Int,
        val suggestedManufacturer: String,
        val suggestedDeviceName: String,
        val suggestedAndroidVersion: String,
        val suggestedTag: String
    )

    /**
     * Reads metadata from all staged framework APKs (e.g. framework-res.apk + sem_framework-res.apk)
     * using PackageManager and ZIP structure inspection to accurately detect OEM manufacturer (Samsung,
     * Pixel, OnePlus, etc.), target API level (e.g. API 37 = Android 17), and suggested tags.
     */
    fun inspectFrameworkApks(apkFiles: List<File>): DetectedFrameworkMeta {
        if (apkFiles.isEmpty()) {
            return DetectedFrameworkMeta(
                packageName = "android",
                versionName = "1.0",
                sdkInt = 36,
                suggestedManufacturer = "Android / AOSP",
                suggestedDeviceName = "Android Device",
                suggestedAndroidVersion = "Android 16",
                suggestedTag = "android_fw"
            )
        }

        var detectedPkg = "android"
        var detectedVer = "Unknown"
        var maxSdk = 0

        var isSamsung = false
        var isGoogle = false
        var isOnePlus = false
        var isXiaomi = false

        val pm = context.packageManager

        for (apkFile in apkFiles) {
            val fileName = apkFile.name.lowercase(Locale_US)
            if (fileName.contains("sem") || fileName.contains("sec") || fileName.contains("samsung") || fileName.contains("knox") || fileName.contains("oneui")) {
                isSamsung = true
            } else if (fileName.contains("pixel") || fileName.contains("google")) {
                isGoogle = true
            } else if (fileName.contains("oneplus") || fileName.contains("oplus") || fileName.contains("oxygen")) {
                isOnePlus = true
            } else if (fileName.contains("miui") || fileName.contains("xiaomi") || fileName.contains("hyperos")) {
                isXiaomi = true
            }

            val flags = PackageManager.GET_META_DATA or PackageManager.GET_ACTIVITIES
            val pkgInfo = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
                }
            } catch (_: Exception) { null }

            pkgInfo?.let { info ->
                if (!info.packageName.isNullOrBlank() && info.packageName != "android") {
                    detectedPkg = info.packageName
                }
                if (!info.versionName.isNullOrBlank() && info.versionName != "Unknown") {
                    detectedVer = info.versionName!!
                }

                val targetSdk = info.applicationInfo?.targetSdkVersion ?: 0
                val minSdk = info.applicationInfo?.minSdkVersion ?: 0
                val compileSdk = runCatching {
                    val field = info.javaClass.getField("compileSdkVersion")
                    field.getInt(info)
                }.getOrDefault(0)
                val highestInFile = maxOf(targetSdk, minSdk, compileSdk)
                if (highestInFile > maxSdk) {
                    maxSdk = highestInFile
                }

                val pkgNameLower = (info.packageName ?: "").lowercase(Locale_US)
                if (pkgNameLower.contains("samsung") || pkgNameLower.contains("sec") || pkgNameLower.contains("sem")) {
                    isSamsung = true
                } else if (pkgNameLower.contains("google") || pkgNameLower.contains("pixel")) {
                    isGoogle = true
                }
            }

            // Inspect contents of zip file for Samsung / OEM markers if not yet matched
            if (!isSamsung && !isGoogle && !isOnePlus && !isXiaomi) {
                try {
                    java.util.zip.ZipFile(apkFile).use { zip ->
                        val entryNames = zip.entries().asSequence().map { it.name.lowercase(Locale_US) }.take(100).toList()
                        if (entryNames.any { it.contains("sem_") || it.contains("sec_") || it.contains("samsung") || it.contains("twframework") }) {
                            isSamsung = true
                        }
                    }
                } catch (_: Exception) {}
            }
        }

        // Fallback SDK detection from binary AndroidManifest.xml if needed
        if (maxSdk <= 0) {
            for (apkFile in apkFiles) {
                val parsedSdk = extractTargetSdkFromManifest(apkFile)
                if (parsedSdk > maxSdk) maxSdk = parsedSdk
            }
        }

        val finalSdk = if (maxSdk in 21..38) maxSdk else 37

        val manufacturer = when {
            isSamsung -> "Samsung"
            isGoogle -> "Google"
            isOnePlus -> "OnePlus"
            isXiaomi -> "Xiaomi"
            else -> "Android / AOSP"
        }

        val androidVerNumber = when (finalSdk) {
            37 -> "17"
            36 -> "16"
            35 -> "15"
            34 -> "14"
            33 -> "13"
            32 -> "12L"
            31 -> "12"
            30 -> "11"
            29 -> "10"
            else -> "$finalSdk"
        }

        val deviceName = when (manufacturer) {
            "Samsung" -> "Samsung Galaxy (One UI)"
            "Google" -> "Google Pixel"
            "OnePlus" -> "OnePlus (OxygenOS)"
            "Xiaomi" -> "Xiaomi (HyperOS)"
            else -> "Android Device (SDK $finalSdk)"
        }

        val androidVersion = when (manufacturer) {
            "Samsung" -> "Android $androidVerNumber (One UI)"
            "Google" -> "Android $androidVerNumber"
            "OnePlus" -> "Android $androidVerNumber (OxygenOS)"
            "Xiaomi" -> "Android $androidVerNumber (HyperOS)"
            else -> "Android $androidVerNumber"
        }

        val tag = when (manufacturer) {
            "Samsung" -> "samsung_a$androidVerNumber"
            "Google" -> "pixel_a$androidVerNumber"
            "OnePlus" -> "oneplus_a$androidVerNumber"
            "Xiaomi" -> "xiaomi_a$androidVerNumber"
            else -> "android_a$androidVerNumber"
        }.lowercase(Locale_US).replace(" ", "_")

        return DetectedFrameworkMeta(
            packageName = detectedPkg,
            versionName = detectedVer,
            sdkInt = finalSdk,
            suggestedManufacturer = manufacturer,
            suggestedDeviceName = deviceName,
            suggestedAndroidVersion = androidVersion,
            suggestedTag = tag
        )
    }

    private fun extractTargetSdkFromManifest(apkFile: File): Int {
        return try {
            java.util.zip.ZipFile(apkFile).use { zip ->
                val entry = zip.getEntry("AndroidManifest.xml") ?: return 0
                val bytes = zip.getInputStream(entry).readBytes()
                val text = String(bytes, Charsets.ISO_8859_1)
                val match = Regex("""platformBuildVersionCode=["']?(\d+)""").find(text)
                    ?: Regex("""targetSdkVersion=["']?(\d+)""").find(text)
                match?.groupValues?.get(1)?.toIntOrNull() ?: 0
            }
        } catch (_: Exception) {
            0
        }
    }

    fun getProfiles(): List<FrameworkProfile> {
        if (!profilesIndexFile.exists()) return emptyList()
        return try {
            val type = object : TypeToken<List<FrameworkProfile>>() {}.type
            gson.fromJson<List<FrameworkProfile>>(profilesIndexFile.readText(), type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getActiveProfile(): FrameworkProfile? {
        val activeId = prefs.getString("active_framework_id", null) ?: return getProfiles().firstOrNull()
        return getProfiles().find { it.id == activeId } ?: getProfiles().firstOrNull()
    }

    fun setActiveProfile(profileId: String?) {
        prefs.edit().putString("active_framework_id", profileId).apply()
    }

    fun getFrameworksStorageDir(): File = frameworksRootDir

    fun registerInstalledProfile(
        deviceName: String,
        manufacturer: String,
        androidVersion: String,
        sdkInt: Int,
        tag: String,
        installedFiles: List<String>
    ): FrameworkProfile {
        val existing = getProfiles().toMutableList()
        val sameTagIndex = existing.indexOfFirst { it.tag.equals(tag, ignoreCase = true) }

        val profile = FrameworkProfile(
            id = if (sameTagIndex >= 0) existing[sameTagIndex].id else UUID.randomUUID().toString(),
            deviceName = deviceName.trim(),
            manufacturer = manufacturer.trim(),
            androidVersion = androidVersion.trim(),
            sdkInt = sdkInt,
            tag = tag.trim(),
            frameworkFiles = installedFiles,
            installedAtEpochMs = System.currentTimeMillis()
        )

        if (sameTagIndex >= 0) {
            existing[sameTagIndex] = profile
        } else {
            existing.add(0, profile)
        }

        saveProfiles(existing)
        setActiveProfile(profile.id)
        return profile
    }

    fun deleteProfile(profileId: String) {
        val existing = getProfiles().toMutableList()
        val target = existing.find { it.id == profileId } ?: return
        target.frameworkFiles.forEach { fileName ->
            File(frameworksRootDir, fileName).delete()
        }
        existing.removeAll { it.id == profileId }
        saveProfiles(existing)
        if (prefs.getString("active_framework_id", null) == profileId) {
            setActiveProfile(existing.firstOrNull()?.id)
        }
    }

    fun sanitizeTag(raw: String): String {
        return raw.lowercase(Locale_US)
            .replace(Regex("[^a-z0-9_-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { "default" }
    }

    private fun saveProfiles(list: List<FrameworkProfile>) {
        profilesIndexFile.writeText(gson.toJson(list))
    }

    companion object {
        private val Locale_US = java.util.Locale.US
    }
}
