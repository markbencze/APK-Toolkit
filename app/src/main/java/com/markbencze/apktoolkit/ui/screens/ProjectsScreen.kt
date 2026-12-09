package com.markbencze.apktoolkit.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.markbencze.apktoolkit.model.ApkProject
import com.markbencze.apktoolkit.receiver.PackageInstallReceiver
import com.markbencze.apktoolkit.ui.components.*
import com.markbencze.apktoolkit.ui.theme.OneUiTheme
import com.markbencze.apktoolkit.viewmodel.ToolkitUiState
import java.io.File

@Composable
fun ProjectsScreen(
    state: ToolkitUiState,
    onImportApkUri: (Uri) -> Unit,
    onDecompileProject: (ApkProject) -> Unit,
    onBuildAndSign: (ApkProject) -> Unit,
    onOpenEditor: (ApkProject) -> Unit,
    onDeleteProject: (String) -> Unit,
    onClearLogs: () -> Unit
) {
    val colors = OneUiTheme.colors
    val typography = OneUiTheme.typography
    val context = LocalContext.current

    var projectToDeletePending by remember { mutableStateOf<ApkProject?>(null) }

    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportApkUri(uri)
    }

    if (projectToDeletePending != null) {
        val proj = projectToDeletePending!!
        AlertDialog(
            onDismissRequest = { projectToDeletePending = null },
            containerColor = colors.surfaceElevated,
            title = {
                Text(
                    text = "Delete ${proj.name}?",
                    color = colors.textPrimary,
                    style = typography.collapsedHeader
                )
            },
            text = {
                Text(
                    text = "This will permanently remove ${proj.name} (${proj.packageName}) and all decompiled source files from storage.",
                    style = typography.itemSubtitle,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteProject(proj.id)
                        projectToDeletePending = null
                    }
                ) {
                    Text("Delete", color = colors.errorRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { projectToDeletePending = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    OneUiScaffoldScreen(
        title = "APK Toolkit",
        subtitle = state.activeFramework?.let {
            "Active Framework: ${it.deviceName} (${it.androidVersion})"
        } ?: "No device framework active (Standard AOSP resources)"
    ) {
        // Primary Import Action Card
        item(key = "import_card") {
            OneUiCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Import New APK",
                            style = typography.itemTitle.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Load an APK into your workspace. Tap 'Decompile' when ready.",
                            style = typography.itemSubtitle,
                            color = colors.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    if (state.isImportingOnly) {
                        CircularProgressIndicator(
                            color = colors.primaryBlue,
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp
                        )
                    } else {
                        OneUiPrimaryButton(
                            text = "Import",
                            icon = Icons.Outlined.Add,
                            enabled = !state.isBusy,
                            onClick = {
                                apkPickerLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                            }
                        )
                    }
                }
            }
        }

        // Workspace Projects List
        item(key = "projects_section_label") {
            OneUiSectionLabel("WORKSPACE (${state.projects.size})")
        }

        if (state.projects.isEmpty()) {
            item(key = "empty_projects") {
                OneUiCard(contentPadding = PaddingValues(24.dp)) {
                    Text(
                        text = "No workspace projects yet",
                        style = typography.itemTitle,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap Import above to select any system or user APK from storage.",
                        style = typography.itemSubtitle,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            items(state.projects, key = { it.id }) { project ->
                OneUiCard(
                    modifier = Modifier.padding(bottom = 10.dp),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = project.name,
                                    style = typography.itemTitle.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                if (project.isDecompiled) {
                                    OneUiStatusPill(text = "Decompiled", textColor = colors.successGreen, backgroundColor = colors.successContainer)
                                } else {
                                    OneUiStatusPill(text = "Imported", textColor = colors.warningAmber, backgroundColor = colors.warningContainer)
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "${project.packageName} • v${project.versionName}",
                                style = typography.itemSubtitle,
                                color = colors.textSecondary
                            )
                            if (project.isDecompiled && !project.frameworkDeviceLabel.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Framework: ${project.frameworkDeviceLabel}",
                                    style = typography.badge,
                                    color = colors.primaryBlue
                                )
                            }
                        }

                        IconButton(
                            enabled = !state.isBusy,
                            onClick = { projectToDeletePending = project }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete project",
                                tint = colors.textTertiary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (state.deletingProjectId == project.id) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                color = colors.errorRed,
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Deleting workspace files...",
                                style = typography.itemSubtitle,
                                color = colors.errorRed
                            )
                        }
                    } else if (!project.isDecompiled) {
                        // Imported state: Decompile Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (state.decompilingProjectId == project.id) {
                                CircularProgressIndicator(
                                    color = colors.primaryBlue,
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.5.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Decompiling resources & smali...",
                                    style = typography.itemSubtitle,
                                    color = colors.primaryBlue
                                )
                            } else {
                                OneUiPrimaryButton(
                                    text = "Decompile APK",
                                    icon = Icons.Outlined.UnfoldMore,
                                    enabled = !state.isBusy,
                                    onClick = { onDecompileProject(project) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    } else {
                        // Decompiled state: Explore & Build Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OneUiSecondaryButton(
                                text = "Explore APK",
                                icon = Icons.Outlined.FolderOpen,
                                onClick = { onOpenEditor(project) },
                                modifier = Modifier.weight(1f)
                            )
                            if (state.buildingProjectId == project.id) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(OneUiTheme.shapes.buttonRadius)
                                        .background(colors.primaryBlueContainer)
                                        .padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        color = colors.primaryBlue,
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Building...",
                                        style = typography.itemTitle.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.primaryBlue
                                    )
                                }
                            } else {
                                OneUiPrimaryButton(
                                    text = "Build & Sign",
                                    icon = Icons.Outlined.Build,
                                    enabled = !state.isBusy,
                                    onClick = { onBuildAndSign(project) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    val builtPath = project.lastBuiltApkPath
                    if (project.isDecompiled && !builtPath.isNullOrBlank() && File(builtPath).exists()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(OneUiTheme.shapes.subCardRadius)
                                .background(colors.successContainer)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Signed APK ready",
                                style = typography.itemSubtitle.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.successGreen,
                                modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OneUiSecondaryButton(
                                    text = "Share",
                                    icon = Icons.Outlined.Share,
                                    onClick = {
                                        val file = File(builtPath)
                                        val uri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            file
                                        )
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/vnd.android.package-archive"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Signed APK"))
                                    }
                                )
                                OneUiPrimaryButton(
                                    text = "Install APK",
                                    icon = Icons.Outlined.InstallMobile,
                                    onClick = {
                                        val file = File(builtPath)
                                        val uri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            file
                                        )
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                                            val manageIntent = Intent(
                                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                                Uri.parse("package:${context.packageName}")
                                            ).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(manageIntent)
                                        } else {
                                            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(uri, "application/vnd.android.package-archive")
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            try {
                                                context.startActivity(installIntent)
                                            } catch (_: Exception) {
                                                context.startActivity(Intent.createChooser(installIntent, "Install APK"))
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Build & Engine Console Log Card
        item(key = "console_label") {
            OneUiSectionLabel("ENGINE OUTPUT")
        }

        item(key = "console_card") {
            OneUiCard(contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Live Console",
                        style = typography.itemTitle,
                        color = colors.textPrimary
                    )
                    Row {
                        IconButton(
                            onClick = {
                                val fullLog = state.consoleLogs.joinToString("\n")
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Live Console Log", fullLog))
                                Toast.makeText(context, "Log copied to clipboard", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy console log",
                                tint = colors.textSecondary
                            )
                        }
                        IconButton(
                            onClick = {
                                val fullLog = state.consoleLogs.joinToString("\n")
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "APK Toolkit Log")
                                    putExtra(Intent.EXTRA_TEXT, fullLog)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Send / Share Console Log"))
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "Share console log",
                                tint = colors.textSecondary
                            )
                        }
                        IconButton(onClick = onClearLogs) {
                            Icon(
                                imageVector = Icons.Outlined.ClearAll,
                                contentDescription = "Clear console",
                                tint = colors.textSecondary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                SelectionContainer {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(OneUiTheme.shapes.subCardRadius)
                            .background(colors.background)
                            .padding(12.dp)
                    ) {
                        state.consoleLogs.takeLast(14).forEach { line ->
                            Text(
                                text = line,
                                style = typography.codeMono,
                                color = when {
                                    line.contains("Error", ignoreCase = true) -> colors.errorRed
                                    line.contains("Done", ignoreCase = true) ||
                                        line.contains("complete", ignoreCase = true) -> colors.successGreen
                                    else -> colors.textSecondary
                                },
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
