package com.markbencze.apktoolkit.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.markbencze.apktoolkit.data.ProjectRepository
import com.markbencze.apktoolkit.engine.ApkSignerEngine
import com.markbencze.apktoolkit.engine.ApktoolEngine
import com.markbencze.apktoolkit.engine.FrameworkManager
import com.markbencze.apktoolkit.engine.ZipAligner
import com.markbencze.apktoolkit.model.ApkProject
import com.markbencze.apktoolkit.model.BinaryEnvironmentStatus
import com.markbencze.apktoolkit.model.FrameworkProfile
import com.markbencze.apktoolkit.model.SignatureAnalysisResult
import com.markbencze.apktoolkit.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class PendingFrameworkInstall(
    val stagedFiles: List<File>,
    val detectedPackage: String,
    val detectedVersion: String,
    val suggestedDeviceName: String,
    val suggestedManufacturer: String,
    val suggestedAndroidVersion: String,
    val suggestedSdkInt: Int,
    val suggestedTag: String
)

data class ToolkitUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val projects: List<ApkProject> = emptyList(),
    val frameworks: List<FrameworkProfile> = emptyList(),
    val activeFramework: FrameworkProfile? = null,
    val binaryStatus: BinaryEnvironmentStatus? = null,
    val isBusy: Boolean = false,
    val isImportingOnly: Boolean = false,
    val decompilingProjectId: String? = null,
    val buildingProjectId: String? = null,
    val deletingProjectId: String? = null,
    val consoleLogs: List<String> = listOf("APK Toolkit ready. Apktool 3.0.3 + Pure-Kotlin Zipalign + Apksig initialized."),
    val pendingFrameworkInstall: PendingFrameworkInstall? = null,
    val activeEditorProject: ApkProject? = null,
    val signatureReport: SignatureAnalysisResult? = null,
    val batchSummary: String? = null
)

class ToolkitViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("apktoolkit_prefs", 0)
    val frameworkManager = FrameworkManager(application)
    val projectRepository = ProjectRepository(application)
    val apktoolEngine = ApktoolEngine(application, frameworkManager)
    val signerEngine = ApkSignerEngine(application)

    private val _uiState = MutableStateFlow(ToolkitUiState())
    val uiState: StateFlow<ToolkitUiState> = _uiState.asStateFlow()

    init {
        val savedTheme = prefs.getString("theme_mode", ThemeMode.SYSTEM.name)
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM

        viewModelScope.launch(Dispatchers.IO) {
            apktoolEngine.ensureBaseFrameworkExists(::appendLog)
        }

        _uiState.update {
            it.copy(
                themeMode = savedTheme,
                projects = projectRepository.getProjects(),
                frameworks = frameworkManager.getProfiles(),
                activeFramework = frameworkManager.getActiveProfile(),
                binaryStatus = apktoolEngine.checkBinaryEnvironment()
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString("theme_mode", mode.name).apply()
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun appendLog(message: String) {
        _uiState.update { state ->
            state.copy(consoleLogs = (state.consoleLogs + message).takeLast(200))
        }
    }

    fun clearLogs() {
        _uiState.update { it.copy(consoleLogs = emptyList()) }
    }

    fun importApkOnly(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true, isImportingOnly = true) }
            try {
                appendLog("[Import] Copying selected APK to workspace...")
                val importedApk = projectRepository.copyUriToInternalFile(uri)
                val project = projectRepository.importApkRecord(importedApk)
                _uiState.update { it.copy(projects = projectRepository.getProjects()) }
                appendLog("[Import] Added ${project.name} (v${project.versionName}) to workspace. Tap 'Decompile APK' to decode.")
            } catch (t: Throwable) {
                appendLog("[Error] Import error: ${t.message ?: t.javaClass.simpleName}")
            } finally {
                _uiState.update { it.copy(isBusy = false, isImportingOnly = false) }
            }
        }
    }

    fun decompileProject(project: ApkProject, decodeSources: Boolean = true, decodeResources: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true, decompilingProjectId = project.id) }
            try {
                val sourceApk = File(project.sourceApkPath)
                if (!sourceApk.exists()) {
                    appendLog("[Error] Source APK missing at ${sourceApk.absolutePath}")
                    return@launch
                }

                val outDir = File(
                    projectRepository.workspaceDir,
                    "${sourceApk.nameWithoutExtension}_${System.currentTimeMillis()}"
                )
                val activeFw = frameworkManager.getActiveProfile()

                var decodeResult = apktoolEngine.decodeApk(
                    sourceApk = sourceApk,
                    outputDir = outDir,
                    frameworkTag = activeFw?.tag,
                    decodeSources = decodeSources,
                    decodeResources = decodeResources,
                    onLog = ::appendLog
                )

                if (decodeResult.isFailure && !activeFw?.tag.isNullOrBlank()) {
                    appendLog("[Apktool 3.0.3] Tagged framework decode failed; retrying with base Android framework...")
                    decodeResult = apktoolEngine.decodeApk(
                        sourceApk = sourceApk,
                        outputDir = outDir,
                        frameworkTag = null,
                        decodeSources = decodeSources,
                        decodeResources = decodeResources,
                        onLog = ::appendLog
                    )
                }

                decodeResult.onSuccess { decoded ->
                    projectRepository.markProjectDecompiled(
                        projectId = project.id,
                        decodedDir = decoded,
                        frameworkTag = activeFw?.tag,
                        frameworkDeviceLabel = activeFw?.let { "${it.deviceName} (${it.androidVersion})" }
                    )
                    _uiState.update { it.copy(projects = projectRepository.getProjects()) }
                    appendLog("[Done] Decompiled ${project.name} successfully!")
                }.onFailure { err ->
                    appendLog("[Error] Decompile failed: ${err.message ?: err.javaClass.simpleName}")
                }
            } catch (t: Throwable) {
                appendLog("[Error] Decompile error: ${t.message ?: t.javaClass.simpleName}")
            } finally {
                _uiState.update { it.copy(isBusy = false, decompilingProjectId = null) }
            }
        }
    }

    fun buildZipalignAndSignProject(project: ApkProject) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true, buildingProjectId = project.id) }
            try {
                projectRepository.syncExternalWorkspaceChanges(project)
                val decodedDir = File(project.decodedDirPath)
                val unsignedApk = File(projectRepository.buildsDir, "${project.name}_unsigned.apk")
                val alignedApk = File(projectRepository.buildsDir, "${project.name}_aligned.apk")
                val signedApk = File(projectRepository.buildsDir, "${project.name}_signed.apk")

                val buildRes = apktoolEngine.buildApk(
                    decodedDir = decodedDir,
                    unsignedOutputApk = unsignedApk,
                    frameworkTag = project.frameworkTagUsed,
                    onLog = ::appendLog
                )

                if (buildRes.isFailure) return@launch

                val aligned = ZipAligner.align(
                    inputApk = unsignedApk,
                    outputApk = alignedApk,
                    onLog = ::appendLog
                )
                if (!aligned) return@launch

                val signed = signerEngine.signApk(
                    alignedInputApk = alignedApk,
                    signedOutputApk = signedApk,
                    onLog = ::appendLog
                )
                if (signed) {
                    unsignedApk.delete()
                    alignedApk.delete()

                    val (isAligned, unaligned) = ZipAligner.verifyAlignment(signedApk)
                    val sigInfo = signerEngine.analyzeSignatures(signedApk)
                    appendLog("[Verifier] Alignment Valid=$isAligned ($unaligned unaligned), Signature Valid=${sigInfo.isValid}, Schemes=${sigInfo.verifiedSchemes.joinToString()}")
                    if (sigInfo.errors.isNotEmpty()) {
                        appendLog("[Verifier] Signature Errors: ${sigInfo.errors.joinToString()}")
                    }

                    projectRepository.updateLastBuiltApk(project.id, signedApk.absolutePath)
                    _uiState.update { it.copy(projects = projectRepository.getProjects()) }
                    appendLog("[Done] Final installable APK: ${signedApk.absolutePath}")
                }
            } finally {
                _uiState.update { it.copy(isBusy = false, buildingProjectId = null) }
            }
        }
    }

    fun stageFrameworkApks(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true) }
            try {
                val stagingDir = File(getApplication<Application>().cacheDir, "fw_stage").apply {
                    deleteRecursively()
                    mkdirs()
                }
                val stagedFiles = uris.map { projectRepository.copyUriToInternalFile(it, stagingDir) }
                val detected = frameworkManager.inspectFrameworkApks(stagedFiles)

                _uiState.update {
                    it.copy(
                        pendingFrameworkInstall = PendingFrameworkInstall(
                            stagedFiles = stagedFiles,
                            detectedPackage = detected.packageName,
                            detectedVersion = detected.versionName,
                            suggestedDeviceName = detected.suggestedDeviceName,
                            suggestedManufacturer = detected.suggestedManufacturer,
                            suggestedAndroidVersion = detected.suggestedAndroidVersion,
                            suggestedSdkInt = detected.sdkInt,
                            suggestedTag = detected.suggestedTag
                        )
                    )
                }
            } catch (e: Exception) {
                appendLog("[Framework] Failed to inspect APK: ${e.message}")
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun dismissPendingFramework() {
        _uiState.update { it.copy(pendingFrameworkInstall = null) }
    }

    fun confirmInstallFramework(
        deviceName: String,
        manufacturer: String,
        androidVersion: String,
        sdkInt: Int,
        customTag: String
    ) {
        val pending = _uiState.value.pendingFrameworkInstall ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true, pendingFrameworkInstall = null) }
            try {
                apktoolEngine.installFrameworkApks(
                    apkFiles = pending.stagedFiles,
                    deviceName = deviceName,
                    manufacturer = manufacturer,
                    androidVersion = androidVersion,
                    sdkInt = sdkInt,
                    customTag = customTag,
                    onLog = ::appendLog
                )
                _uiState.update {
                    it.copy(
                        frameworks = frameworkManager.getProfiles(),
                        activeFramework = frameworkManager.getActiveProfile()
                    )
                }
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun selectActiveFramework(profileId: String?) {
        frameworkManager.setActiveProfile(profileId)
        _uiState.update {
            it.copy(activeFramework = frameworkManager.getActiveProfile())
        }
    }

    fun removeFramework(profileId: String) {
        frameworkManager.deleteProfile(profileId)
        _uiState.update {
            it.copy(
                frameworks = frameworkManager.getProfiles(),
                activeFramework = frameworkManager.getActiveProfile()
            )
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true, deletingProjectId = projectId) }
            try {
                projectRepository.deleteProject(projectId)
                val updated = projectRepository.getProjects()
                _uiState.update { it.copy(projects = updated) }
                appendLog("[Workspace] Deleted project")
            } catch (e: Exception) {
                appendLog("[Workspace] Delete failed: ${e.message}")
            } finally {
                _uiState.update { it.copy(isBusy = false, deletingProjectId = null) }
            }
        }
    }

    fun clearSignatureReport() {
        _uiState.update { it.copy(signatureReport = null, batchSummary = null) }
    }

    fun openCodeEditor(project: ApkProject?) {
        _uiState.update { it.copy(activeEditorProject = project) }
    }

    fun runStandaloneZipalignAndSign(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true) }
            try {
                val inputApk = projectRepository.copyUriToInternalFile(uri)
                val alignedApk = File(projectRepository.buildsDir, "${inputApk.nameWithoutExtension}_aligned.apk")
                val signedApk = File(projectRepository.buildsDir, "${inputApk.nameWithoutExtension}_aligned_signed.apk")

                if (ZipAligner.align(inputApk, alignedApk, onLog = ::appendLog)) {
                    if (signerEngine.signApk(alignedApk, signedApk, onLog = ::appendLog)) {
                        alignedApk.delete()
                        appendLog("[Tools] Output ready: ${signedApk.absolutePath}")
                    }
                }
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun runBatchZipalignAndSign(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true, batchSummary = null) }
            var successCount = 0
            try {
                uris.forEachIndexed { index, uri ->
                    appendLog("[Batch ${index + 1}/${uris.size}] Processing...")
                    val inputApk = projectRepository.copyUriToInternalFile(uri)
                    val alignedApk = File(projectRepository.buildsDir, "${inputApk.nameWithoutExtension}_aligned.apk")
                    val signedApk = File(projectRepository.buildsDir, "${inputApk.nameWithoutExtension}_signed.apk")

                    if (ZipAligner.align(inputApk, alignedApk, onLog = ::appendLog) &&
                        signerEngine.signApk(alignedApk, signedApk, onLog = ::appendLog)
                    ) {
                        alignedApk.delete()
                        successCount++
                    }
                }
                _uiState.update {
                    it.copy(batchSummary = "Batch finished: $successCount of ${uris.size} APKs aligned & signed.")
                }
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun inspectApkSignature(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true) }
            try {
                val apkFile = projectRepository.copyUriToInternalFile(uri)
                val report = signerEngine.analyzeSignatures(apkFile)
                _uiState.update { it.copy(signatureReport = report) }
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }
}
