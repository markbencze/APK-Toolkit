package com.markbencze.apktoolkit

import android.app.Application
import android.content.Context
import android.system.Os
import java.io.File

class ApkToolkitApplication : Application() {

    init {
        val fallback = "/data/data/com.markbencze.apktoolkit/files"
        runCatching { File(fallback).mkdirs() }
        setSystemProps(fallback, "$fallback/cache", null)
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        val filesPath = base.filesDir.absolutePath
        val cachePath = base.cacheDir.absolutePath
        val nativeDir = base.applicationInfo.nativeLibraryDir

        setupAapt2Executable(filesPath, nativeDir)
        setSystemProps(filesPath, cachePath, nativeDir)

        runCatching {
            File(filesPath, "frameworks").mkdirs()
            File(filesPath, ".local/share/apktool/framework").mkdirs()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val filesPath = filesDir.absolutePath
        val cachePath = cacheDir.absolutePath
        val nativeDir = applicationInfo.nativeLibraryDir

        setupAapt2Executable(filesPath, nativeDir)
        setSystemProps(filesPath, cachePath, nativeDir)

        // Eagerly pre-load OSDetection & Framework classes so static initializers run with clean System props
        runCatching {
            Class.forName("brut.util.OSDetection")
            Class.forName("brut.androlib.res.Framework")
        }
    }

    private fun setupAapt2Executable(filesPath: String, nativeDir: String) {
        runCatching {
            val binDir = File(filesPath, "bin").apply { mkdirs() }
            val aapt2Bin = File(binDir, "aapt2")
            val nativeAapt2 = File(nativeDir, "libaapt2.so")
            if (nativeAapt2.exists() && (!aapt2Bin.exists() || aapt2Bin.length() != nativeAapt2.length())) {
                nativeAapt2.copyTo(aapt2Bin, overwrite = true)
            }
            if (aapt2Bin.exists()) {
                aapt2Bin.setExecutable(true, false)
                aapt2Bin.setReadable(true, false)
            }
        }
    }

    companion object {
        fun setSystemProps(filesPath: String, cachePath: String, nativeDir: String? = null) {
            System.setProperty("user.home", filesPath)
            System.setProperty("user.dir", filesPath)
            System.setProperty("java.io.tmpdir", cachePath)
            System.setProperty("XDG_DATA_HOME", filesPath)
            if (System.getProperty("sun.arch.data.model").isNullOrEmpty()) {
                System.setProperty("sun.arch.data.model", "64")
            }
            if (System.getProperty("os.name").isNullOrEmpty()) {
                System.setProperty("os.name", "linux")
            }
            if (System.getProperty("os.arch").isNullOrEmpty()) {
                System.setProperty("os.arch", "aarch64")
            }

            // Export LD_LIBRARY_PATH and PATH so ProcessBuilder / OS.exec finds C++ shared libraries and aapt2
            runCatching {
                val currentLd = runCatching { Os.getenv("LD_LIBRARY_PATH") }.getOrNull() ?: ""
                val currentPath = runCatching { Os.getenv("PATH") }.getOrNull() ?: ""
                val binPath = "$filesPath/bin"

                if (nativeDir != null && !currentLd.contains(nativeDir)) {
                    val newLd = if (currentLd.isBlank()) "$nativeDir:$filesPath/bin" else "$nativeDir:$filesPath/bin:$currentLd"
                    Os.setenv("LD_LIBRARY_PATH", newLd, true)
                }
                if (!currentPath.contains(binPath)) {
                    val newPath = if (currentPath.isBlank()) binPath else "$binPath:$currentPath"
                    Os.setenv("PATH", newPath, true)
                }
            }
        }
    }
}
