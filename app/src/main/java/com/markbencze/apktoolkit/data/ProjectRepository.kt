package com.markbencze.apktoolkit.data

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.OpenableColumns
import com.markbencze.apktoolkit.model.ApkProject
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class ProjectRepository(private val context: Context) {

    private val gson = Gson()

    // Internal app storage workspace for Apktool & native aapt2 subprocess execution
    val workspaceDir = File(context.filesDir, "workspace").apply { mkdirs() }
    val importsDir = File(context.filesDir, "imports").apply { mkdirs() }

    // Public storage directories for File Manager browsing & APK sharing
    val publicBaseDir: File
        get() {
            val primary = File(Environment.getExternalStorageDirectory(), "APKToolkit")
            runCatching {
                primary.mkdirs()
                File(primary, ".nomedia").createNewFile()
            }
            if (primary.exists() && primary.canWrite()) return primary

            val docs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            val docsDir = File(docs, "APKToolkit")
            runCatching {
                docsDir.mkdirs()
                File(docsDir, ".nomedia").createNewFile()
            }
            return if (docsDir.exists() && docsDir.canWrite()) docsDir else File(context.filesDir, "APKToolkit").apply {
                mkdirs()
                runCatching { File(this, ".nomedia").createNewFile() }
            }
        }

    val externalWorkspaceDir: File
        get() = File(publicBaseDir, "Workspace").apply {
            runCatching {
                mkdirs()
                File(this, ".nomedia").createNewFile()
            }
        }

    val buildsDir: File
        get() = File(publicBaseDir, "Builds").apply { mkdirs() }

    private val indexFile: File
        get() = File(workspaceDir, "projects.json")

    fun getProjects(): List<ApkProject> {
        if (!indexFile.exists()) return emptyList()
        return try {
            val type = object : TypeToken<List<ApkProject>>() {}.type
            gson.fromJson<List<ApkProject>>(indexFile.readText(), type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun copyUriToInternalFile(uri: Uri, targetDir: File = importsDir): File {
        targetDir.mkdirs()
        val displayName = resolveDisplayName(uri) ?: "imported_${System.currentTimeMillis()}.apk"
        val destFile = File(targetDir, displayName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Unable to open selected file URI")
        return destFile
    }

    fun importApkRecord(sourceApk: File): ApkProject {
        val pm = context.packageManager
        val pkgInfo = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(sourceApk.absolutePath, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(sourceApk.absolutePath, 0)
            }
        } catch (_: Exception) { null }

        val appLabel = try {
            pkgInfo?.applicationInfo?.let { appInfo ->
                appInfo.sourceDir = sourceApk.absolutePath
                appInfo.publicSourceDir = sourceApk.absolutePath
                pm.getApplicationLabel(appInfo).toString()
            } ?: sourceApk.nameWithoutExtension
        } catch (_: Exception) {
            sourceApk.nameWithoutExtension
        }

        val projectWorkspaceDir = File(workspaceDir, "${sourceApk.nameWithoutExtension}_workspace")

        val project = ApkProject(
            id = UUID.randomUUID().toString(),
            name = appLabel,
            packageName = pkgInfo?.packageName ?: sourceApk.nameWithoutExtension,
            versionName = pkgInfo?.versionName ?: "1.0",
            versionCode = pkgInfo?.longVersionCode?.toString() ?: "1",
            sourceApkPath = sourceApk.absolutePath,
            decodedDirPath = projectWorkspaceDir.absolutePath,
            frameworkTagUsed = null,
            frameworkDeviceLabel = null,
            createdAtEpochMs = System.currentTimeMillis(),
            isDecompiled = false
        )

        val current = getProjects().toMutableList()
        current.add(0, project)
        saveProjects(current)
        return project
    }

    fun markProjectDecompiled(
        projectId: String,
        decodedDir: File,
        frameworkTag: String?,
        frameworkDeviceLabel: String?
    ) {
        val current = getProjects().map { proj ->
            if (proj.id == projectId) {
                proj.copy(
                    decodedDirPath = decodedDir.absolutePath,
                    frameworkTagUsed = frameworkTag,
                    frameworkDeviceLabel = frameworkDeviceLabel,
                    isDecompiled = true
                )
            } else proj
        }
        saveProjects(current)

        // Mirror decoded directory to public external storage for File Manager access with .nomedia protection
        runCatching {
            val extTarget = File(externalWorkspaceDir, decodedDir.name).apply { mkdirs() }
            File(extTarget, ".nomedia").createNewFile()
            decodedDir.copyRecursively(extTarget, overwrite = true)
        }
    }

    /**
     * Bi-directional smart sync between internal compilation workspace and external public storage workspace.
     * Compares lastModified timestamps so edits in either location are preserved and built into the APK.
     */
    fun syncExternalWorkspaceChanges(project: ApkProject) {
        val internalDir = File(project.decodedDirPath)
        val extTarget = File(externalWorkspaceDir, internalDir.name)
        if (!extTarget.exists()) return

        runCatching {
            // 1. Sync external public files -> internal compilation workspace (if external file is newer)
            extTarget.walkTopDown().forEach { extFile ->
                val relPath = extFile.relativeTo(extTarget).path
                if (relPath.isNotBlank() && !relPath.startsWith(".nomedia")) {
                    val internalFile = File(internalDir, relPath)
                    if (extFile.isDirectory) {
                        internalFile.mkdirs()
                    } else if (extFile.isFile) {
                        if (!internalFile.exists() || extFile.lastModified() > internalFile.lastModified()) {
                            internalFile.parentFile?.mkdirs()
                            extFile.copyTo(internalFile, overwrite = true)
                        }
                    }
                }
            }

            // 2. Sync internal compilation workspace -> external public files (if internal file is newer)
            internalDir.walkTopDown().forEach { internalFile ->
                val relPath = internalFile.relativeTo(internalDir).path
                if (relPath.isNotBlank() && !relPath.startsWith(".nomedia")) {
                    val extFile = File(extTarget, relPath)
                    if (internalFile.isDirectory) {
                        extFile.mkdirs()
                    } else if (internalFile.isFile) {
                        if (!extFile.exists() || internalFile.lastModified() > extFile.lastModified()) {
                            extFile.parentFile?.mkdirs()
                            internalFile.copyTo(extFile, overwrite = true)
                        }
                    }
                }
            }
        }
    }

    fun syncFileToExternalWorkspace(project: ApkProject, editedFile: File) {
        runCatching {
            val internalDir = File(project.decodedDirPath)
            val relPath = editedFile.relativeTo(internalDir).path
            val extTarget = File(externalWorkspaceDir, "${internalDir.name}/$relPath")
            extTarget.parentFile?.mkdirs()
            editedFile.copyTo(extTarget, overwrite = true)
        }
    }

    fun updateLastBuiltApk(projectId: String, builtApkPath: String) {
        val current = getProjects().map {
            if (it.id == projectId) it.copy(lastBuiltApkPath = builtApkPath) else it
        }
        saveProjects(current)
    }

    fun deleteProject(projectId: String) {
        val current = getProjects().toMutableList()
        val target = current.find { it.id == projectId } ?: return
        File(target.decodedDirPath).deleteRecursively()
        runCatching {
            File(externalWorkspaceDir, File(target.decodedDirPath).name).deleteRecursively()
        }
        current.removeAll { it.id == projectId }
        saveProjects(current)
    }

    private fun resolveDisplayName(uri: Uri): String? {
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    return cursor.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun saveProjects(list: List<ApkProject>) {
        indexFile.writeText(gson.toJson(list))
    }
}
