package com.markbencze.apktoolkit.engine

import android.content.Context
import android.os.Build
import brut.androlib.ApkDecoder
import brut.androlib.Config
import brut.androlib.exceptions.FrameworkNotFoundException
import brut.androlib.res.Framework
import brut.directory.FileDirectory
import brut.directory.DirectoryException
import brut.directory.ExtFile
import brut.androlib.ApkBuilder
import com.markbencze.apktoolkit.model.BinaryEnvironmentStatus
import java.io.File
import java.util.logging.Handler
import java.util.logging.LogRecord
import java.util.logging.Logger
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ApktoolEngine(
    private val context: Context,
    private val frameworkManager: FrameworkManager
) {

    init {
        com.markbencze.apktoolkit.ApkToolkitApplication.setSystemProps(context.filesDir.absolutePath, context.cacheDir.absolutePath)
        runCatching {
            Class.forName("brut.util.OSDetection")
            Class.forName("brut.androlib.res.Framework")
        }
    }

    fun checkBinaryEnvironment(): BinaryEnvironmentStatus {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val aapt2File = File(nativeDir, "libaapt2.so")
        return BinaryEnvironmentStatus(
            nativeLibDir = nativeDir,
            aapt2Available = aapt2File.exists() && aapt2File.canExecute(),
            aapt2Path = aapt2File.absolutePath,
            deviceAbis = Build.SUPPORTED_ABIS.toList()
        )
    }

    /**
     * Ensures base Android framework 1.apk exists and is a valid ZIP with resources.arsc.
     * Also creates fallback framework IDs 2.apk and 127.apk to resolve shared library references.
     */
    fun ensureBaseFrameworkExists(onLog: (String) -> Unit = {}): File {
        val storageDir = frameworkManager.getFrameworksStorageDir().apply { mkdirs() }
        val baseFwFile = File(storageDir, "1.apk")

        if (baseFwFile.exists() && baseFwFile.length() > 1024) {
            runCatching {
                listOf("2.apk", "127.apk").forEach { fallbackName ->
                    val fallbackFile = File(storageDir, fallbackName)
                    if (!fallbackFile.exists()) {
                        baseFwFile.copyTo(fallbackFile, overwrite = true)
                    }
                }
            }
            return baseFwFile
        }

        onLog("[Framework] Initializing base Android framework 1.apk from system...")
        val sysFwFile = File("/system/framework/framework-res.apk")
        if (sysFwFile.exists() && sysFwFile.canRead()) {
            try {
                sysFwFile.copyTo(baseFwFile, overwrite = true)
                onLog("[Framework] System framework-res.apk copied to 1.apk (${baseFwFile.length() / 1024} KB)")
            } catch (e: Exception) {
                onLog("[Framework] System copy fallback error: ${e.message}")
            }
        }

        if (!baseFwFile.exists() || baseFwFile.length() < 100) {
            onLog("[Framework] Creating synthetic framework 1.apk container...")
            createSyntheticFrameworkApk(baseFwFile)
        }

        runCatching {
            listOf("2.apk", "127.apk").forEach { fallbackName ->
                val fallbackFile = File(storageDir, fallbackName)
                if (!fallbackFile.exists()) {
                    baseFwFile.copyTo(fallbackFile, overwrite = true)
                }
            }
        }

        return baseFwFile
    }

    private fun createSyntheticFrameworkApk(targetFile: File) {
        targetFile.parentFile?.mkdirs()
        ZipOutputStream(targetFile.outputStream().buffered()).use { zos ->
            val dummyArsc = ByteArray(128)
            val crc32 = CRC32().apply { update(dummyArsc) }
            val entry = ZipEntry("resources.arsc").apply {
                method = ZipEntry.STORED
                size = dummyArsc.size.toLong()
                compressedSize = dummyArsc.size.toLong()
                crc = crc32.value
            }
            zos.putNextEntry(entry)
            zos.write(dummyArsc)
            zos.closeEntry()
        }
    }

    private fun createBaseConfig(frameworkTag: String? = null): Config {
        return Config("3.0.3").apply {
            jobs = 1 // Crucial for Android: forces sequential execution on Dispatchers.IO and prevents background worker thread crashes
            frameworkDirectory = frameworkManager.getFrameworksStorageDir().absolutePath
            if (!frameworkTag.isNullOrBlank()) {
                this.frameworkTag = frameworkTag
            }
            val aapt2File = File(context.applicationInfo.nativeLibraryDir, "libaapt2.so")
            if (aapt2File.exists()) {
                aaptBinary = aapt2File.absolutePath
            }
            isForced = true
            isVerbose = true
            isKeepBrokenResources = true
        }
    }

    /**
     * Installs framework APKs directly into the framework directory under the specified tag.
     */
    fun installFrameworkApks(
        apkFiles: List<File>,
        deviceName: String,
        manufacturer: String,
        androidVersion: String,
        sdkInt: Int,
        customTag: String,
        onLog: (String) -> Unit
    ): Result<List<String>> {
        return try {
            val tag = frameworkManager.sanitizeTag(customTag)
            val storageDir = frameworkManager.getFrameworksStorageDir().apply { mkdirs() }
            val installedFiles = mutableListOf<String>()

            apkFiles.forEachIndexed { idx, apkFile ->
                val created = installSingleFrameworkApk(
                    apkFile = apkFile,
                    tag = tag,
                    storageDir = storageDir,
                    defaultPkgId = idx + 1,
                    onLog = onLog
                )
                installedFiles.addAll(created)
            }

            frameworkManager.registerInstalledProfile(
                deviceName = deviceName,
                manufacturer = manufacturer,
                androidVersion = androidVersion,
                sdkInt = sdkInt,
                tag = tag,
                installedFiles = installedFiles.distinct()
            )

            onLog("[Framework] Profile '$deviceName' ($androidVersion) registered -> ${installedFiles.distinct().joinToString()}")
            Result.success(installedFiles)
        } catch (t: Throwable) {
            val err = "[Framework] Failed: ${t.message ?: t.javaClass.simpleName}"
            onLog(err)
            Result.failure(Exception(err, t))
        }
    }

    private fun installSingleFrameworkApk(
        apkFile: File,
        tag: String,
        storageDir: File,
        defaultPkgId: Int,
        onLog: (String) -> Unit
    ): List<String> {
        val createdFiles = mutableListOf<String>()
        val id = defaultPkgId
        val tagFileName = if (tag == "default") "$id.apk" else "$id-$tag.apk"
        val defaultFileName = "$id.apk"

        val tagFile = File(storageDir, tagFileName)
        apkFile.copyTo(tagFile, overwrite = true)
        createdFiles.add(tagFileName)

        if (tagFileName != defaultFileName) {
            val defaultFile = File(storageDir, defaultFileName)
            apkFile.copyTo(defaultFile, overwrite = true)
        }

        if (id > 1) {
            listOf("2-$tag.apk", "127-$tag.apk", "2.apk", "127.apk").forEach { name ->
                try {
                    apkFile.copyTo(File(storageDir, name), overwrite = true)
                    createdFiles.add(name)
                } catch (_: Exception) {}
            }
        }

        onLog("[Framework] Installed $tagFileName (${apkFile.length() / 1024} KB)")
        return createdFiles
    }

    /**
     * Decompiles an APK into the workspace directory using Apktool 3.0.3 and the selected
     * device framework tag, with automatic missing framework recovery.
     */
    fun decodeApk(
        sourceApk: File,
        outputDir: File,
        frameworkTag: String?,
        decodeSources: Boolean = true,
        decodeResources: Boolean = true,
        onLog: (String) -> Unit
    ): Result<File> {
        ensureBaseFrameworkExists(onLog)
        return attachJavaLogger(onLog) {
            try {
                if (outputDir.exists()) {
                    outputDir.deleteRecursively()
                }
                val config = createBaseConfig(frameworkTag).apply {
                    setDecodeSources(
                        if (decodeSources) Config.DecodeSources.FULL else Config.DecodeSources.NONE
                    )
                    setDecodeResources(
                        if (decodeResources) Config.DecodeResources.FULL else Config.DecodeResources.NONE
                    )
                }

                onLog("[Apktool 3.0.3] Decoding ${sourceApk.name}...")
                if (!frameworkTag.isNullOrBlank()) {
                    onLog("[Apktool 3.0.3] Using framework tag: $frameworkTag")
                }

                val decoder = ApkDecoder(ExtFile(sourceApk), config)
                decoder.decode(outputDir)

                onLog("[Apktool 3.0.3] Decode complete -> ${outputDir.name}")
                Result.success(outputDir)
            } catch (t: Throwable) {
                val cause = t.cause
                val fwEx = (t as? FrameworkNotFoundException) ?: (cause as? FrameworkNotFoundException)

                if (fwEx != null) {
                    val match = Regex("""package ID (\d+)""", RegexOption.IGNORE_CASE).find(t.message ?: cause?.message ?: "")
                    val missingId = match?.groupValues?.get(1)?.toIntOrNull() ?: 2
                    onLog("[Apktool 3.0.3] Missing framework ID $missingId detected. Auto-generating fallback...")
                    val storageDir = frameworkManager.getFrameworksStorageDir()
                    val baseFw = File(storageDir, "1.apk")
                    if (baseFw.exists()) {
                        try {
                            baseFw.copyTo(File(storageDir, "$missingId.apk"), overwrite = true)
                            if (!frameworkTag.isNullOrBlank()) {
                                baseFw.copyTo(File(storageDir, "$missingId-$frameworkTag.apk"), overwrite = true)
                            }
                            onLog("[Apktool 3.0.3] Auto-generated framework $missingId.apk. Retrying decompile...")
                            return@attachJavaLogger decodeApk(
                                sourceApk = sourceApk,
                                outputDir = outputDir,
                                frameworkTag = frameworkTag,
                                decodeSources = decodeSources,
                                decodeResources = decodeResources,
                                onLog = onLog
                            )
                        } catch (_: Exception) {}
                    }
                }

                val errMsg = t.message ?: t.javaClass.simpleName
                onLog("[Apktool 3.0.3] Decode error: $errMsg")
                val stackSnippet = t.stackTraceToString().lines().take(6).joinToString("\n")
                onLog("[Apktool 3.0.3] Stack trace:\n$stackSnippet")
                Result.failure(Exception(errMsg, t))
            }
        }
    }

    /**
     * Recompiles a decoded project directory back into an unsigned APK using libaapt2.so.
     */
    fun buildApk(
        decodedDir: File,
        unsignedOutputApk: File,
        frameworkTag: String?,
        onLog: (String) -> Unit
    ): Result<File> {
        return attachJavaLogger(onLog) {
            try {
                cleanManifestForStandaloneBuild(decodedDir, onLog)

                val config = createBaseConfig(frameworkTag)
                onLog("[Apktool 3.0.3] Building APK from ${decodedDir.name}...")

                val builder = ApkBuilder(ExtFile(decodedDir), config)
                builder.build(unsignedOutputApk)

                onLog("[Apktool 3.0.3] Build complete -> ${unsignedOutputApk.name}")
                Result.success(unsignedOutputApk)
            } catch (t: Throwable) {
                val errMsg = t.message ?: t.javaClass.simpleName
                onLog("[Apktool 3.0.3] Build error: $errMsg")
                Result.failure(Exception(errMsg, t))
            }
        }
    }

    private fun cleanManifestForStandaloneBuild(decodedDir: File, onLog: (String) -> Unit) {
        val manifestFile = File(decodedDir, "AndroidManifest.xml")
        if (manifestFile.exists()) {
            try {
                var content = manifestFile.readText()
                var modified = false

                if (Regex("""\s+split\s*=\s*"[^"]*"""", RegexOption.IGNORE_CASE).containsMatchIn(content)) {
                    content = content.replace(Regex("""\s+split\s*=\s*"[^"]*"""", RegexOption.IGNORE_CASE), "")
                    modified = true
                    onLog("[Fixer] Removed split=\"...\" attribute from AndroidManifest.xml")
                }

                if (Regex("""\s+android:isSplitRequired\s*=\s*"[^"]*"""", RegexOption.IGNORE_CASE).containsMatchIn(content)) {
                    content = content.replace(Regex("""\s+android:isSplitRequired\s*=\s*"[^"]*"""", RegexOption.IGNORE_CASE), "")
                    modified = true
                    onLog("[Fixer] Removed android:isSplitRequired attribute from AndroidManifest.xml")
                }

                if (Regex("""\s+android:requiredSplitTypes\s*=\s*"[^"]*"""", RegexOption.IGNORE_CASE).containsMatchIn(content)) {
                    content = content.replace(Regex("""\s+android:requiredSplitTypes\s*=\s*"[^"]*"""", RegexOption.IGNORE_CASE), "")
                    modified = true
                }

                if (Regex("""\s+android:splitTypes\s*=\s*"[^"]*"""", RegexOption.IGNORE_CASE).containsMatchIn(content)) {
                    content = content.replace(Regex("""\s+android:splitTypes\s*=\s*"[^"]*"""", RegexOption.IGNORE_CASE), "")
                    modified = true
                }

                if (content.contains("com.android.vending.splits", ignoreCase = true)) {
                    content = content.replace(Regex("""<meta-data\s+android:name="com\.android\.vending\.splits"[^>]*/>\s*""", RegexOption.IGNORE_CASE), "")
                    modified = true
                }

                if (content.contains("com.android.vending.derived.apk.id", ignoreCase = true)) {
                    content = content.replace(Regex("""<meta-data\s+android:name="com\.android\.vending\.derived\.apk\.id"[^>]*/>\s*""", RegexOption.IGNORE_CASE), "")
                    modified = true
                }

                if (content.contains("com.android.dynamic.apk.fused.modules", ignoreCase = true)) {
                    content = content.replace(Regex("""<meta-data\s+android:name="com\.android\.dynamic\.apk\.fused\.modules"[^>]*/>\s*""", RegexOption.IGNORE_CASE), "")
                    modified = true
                }

                // Force android:extractNativeLibs="true" on <application> tag to prevent dlopen/mmap flickering crashes
                if (content.contains("android:extractNativeLibs=\"false\"", ignoreCase = true)) {
                    content = content.replace(
                        Regex("""android:extractNativeLibs\s*=\s*"false"""", RegexOption.IGNORE_CASE),
                        "android:extractNativeLibs=\"true\""
                    )
                    modified = true
                    onLog("[Fixer] Enabled android:extractNativeLibs=\"true\" to ensure native library compatibility.")
                } else if (!content.contains("android:extractNativeLibs", ignoreCase = true) && Regex("""<application\b""").containsMatchIn(content)) {
                    content = content.replace(Regex("""<application\b"""), "<application android:extractNativeLibs=\"true\"")
                    modified = true
                    onLog("[Fixer] Added android:extractNativeLibs=\"true\" to <application> tag.")
                }

                if (modified) {
                    manifestFile.writeText(content)
                    onLog("[Fixer] Converted AndroidManifest.xml into standalone non-split manifest.")
                }
            } catch (e: Exception) {
                onLog("[Fixer] Warning: Manifest clean error: ${e.message}")
            }
        }

        val ymlFile = File(decodedDir, "apktool.yml")
        if (ymlFile.exists()) {
            try {
                var ymlText = ymlFile.readText()
                var ymlModified = false
                val splitRegex = Regex("""(?i)(isSplitRequired|splitRequired)\s*:\s*true""")
                if (splitRegex.containsMatchIn(ymlText)) {
                    ymlText = ymlText.replace(splitRegex, "isSplitRequired: false")
                    ymlModified = true
                }
                if (ymlModified) {
                    ymlFile.writeText(ymlText)
                    onLog("[Fixer] Updated apktool.yml (isSplitRequired: false)")
                }
            } catch (_: Exception) {}
        }
    }

    private inline fun <T> attachJavaLogger(
        crossinline onLog: (String) -> Unit,
        block: () -> T
    ): T {
        val brutLogger = Logger.getLogger("brut")
        val handler = object : Handler() {
            override fun publish(record: LogRecord?) {
                record?.message?.let { onLog("[Apktool] $it") }
            }
            override fun flush() {}
            override fun close() {}
        }
        brutLogger.addHandler(handler)
        return try {
            block()
        } finally {
            brutLogger.removeHandler(handler)
        }
    }
}
