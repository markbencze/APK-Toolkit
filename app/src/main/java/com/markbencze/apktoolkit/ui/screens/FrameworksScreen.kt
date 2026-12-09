package com.markbencze.apktoolkit.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.markbencze.apktoolkit.ui.components.*
import com.markbencze.apktoolkit.ui.theme.OneUiTheme
import com.markbencze.apktoolkit.viewmodel.PendingFrameworkInstall
import com.markbencze.apktoolkit.viewmodel.ToolkitUiState

@Composable
fun FrameworksScreen(
    state: ToolkitUiState,
    onStageFrameworkUris: (List<Uri>) -> Unit,
    onConfirmInstallFramework: (String, String, String, Int, String) -> Unit,
    onDismissPending: () -> Unit,
    onSelectActiveFramework: (String?) -> Unit,
    onDeleteFramework: (String) -> Unit
) {
    val colors = OneUiTheme.colors
    val typography = OneUiTheme.typography

    val frameworkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onStageFrameworkUris(uris)
    }

    state.pendingFrameworkInstall?.let { pending ->
        FrameworkMetadataDialog(
            pending = pending,
            onDismiss = onDismissPending,
            onConfirm = onConfirmInstallFramework
        )
    }

    OneUiScaffoldScreen(
        title = "Frameworks",
        subtitle = "Device-independent framework profiles for Samsung, Pixel, OnePlus & AOSP"
    ) {
        // Active Framework Status Banner Card
        item(key = "active_fw_card") {
            OneUiCard(contentPadding = PaddingValues(18.dp)) {
                val active = state.activeFramework
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CURRENTLY ACTIVE PROFILE",
                            style = typography.badge,
                            color = colors.primaryBlue
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = active?.deviceName ?: "None (Standard Android Framework)",
                            style = typography.itemTitle.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (active != null) {
                                "${active.manufacturer} • ${active.androidVersion} (API ${active.sdkInt}) • Tag: ${active.tag}"
                            } else {
                                "Import framework-res.apk (and Samsung sem_framework-res.apk if applicable) to decode OEM system apps."
                            },
                            style = typography.itemSubtitle,
                            color = colors.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OneUiPrimaryButton(
                        text = "Install Framework APKs",
                        icon = Icons.Outlined.Layers,
                        onClick = {
                            frameworkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (active != null) {
                        OneUiSecondaryButton(
                            text = "Use None",
                            onClick = { onSelectActiveFramework(null) }
                        )
                    }
                }
            }
        }

        // Installed Profiles List
        item(key = "installed_fw_label") {
            OneUiSectionLabel("INSTALLED DEVICE PROFILES (${state.frameworks.size})")
        }

        if (state.frameworks.isEmpty()) {
            item(key = "empty_fw") {
                OneUiCard(contentPadding = PaddingValues(22.dp)) {
                    Text(
                        text = "No custom OEM frameworks installed",
                        style = typography.itemTitle,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Your phone's manufacturer never limits which frameworks you can install. Import framework-res.apk from any Samsung, Google Pixel, or custom ROM.",
                        style = typography.itemSubtitle,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            items(state.frameworks, key = { it.id }) { profile ->
                val isSelected = state.activeFramework?.id == profile.id
                OneUiCard(
                    modifier = Modifier.padding(bottom = 10.dp),
                    contentPadding = PaddingValues(4.dp)
                ) {
                    OneUiListItem(
                        title = profile.deviceName,
                        subtitle = "${profile.manufacturer} • ${profile.androidVersion} (SDK ${profile.sdkInt})\nFiles: ${profile.frameworkFiles.joinToString()}",
                        icon = if (isSelected) Icons.Outlined.CheckCircle else Icons.Outlined.PhoneAndroid,
                        iconTint = if (isSelected) colors.successGreen else colors.primaryBlue,
                        iconContainerColor = if (isSelected) colors.successContainer else colors.primaryBlueContainer,
                        badgeText = if (isSelected) "ACTIVE" else profile.tag,
                        badgeColor = if (isSelected) colors.successGreen else colors.primaryBlue,
                        badgeContainer = if (isSelected) colors.successContainer else colors.primaryBlueContainer,
                        onClick = { onSelectActiveFramework(profile.id) },
                        trailing = {
                            IconButton(onClick = { onDeleteFramework(profile.id) }) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Remove framework",
                                    tint = colors.textTertiary
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FrameworkMetadataDialog(
    pending: PendingFrameworkInstall,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, Int, String) -> Unit
) {
    val colors = OneUiTheme.colors
    var deviceName by remember { mutableStateOf(pending.suggestedDeviceName) }
    var manufacturer by remember { mutableStateOf(pending.suggestedManufacturer) }
    var androidVersion by remember { mutableStateOf(pending.suggestedAndroidVersion) }
    var sdkIntText by remember { mutableStateOf(pending.suggestedSdkInt.toString()) }
    var tag by remember { mutableStateOf(pending.suggestedTag) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = "Configure Framework Profile",
                color = colors.textPrimary,
                style = OneUiTheme.typography.collapsedHeader
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Detected: ${pending.detectedPackage} (v${pending.detectedVersion}) • ${pending.stagedFiles.size} file(s)",
                    style = OneUiTheme.typography.itemSubtitle,
                    color = colors.primaryBlue
                )
                OutlinedTextField(
                    value = deviceName,
                    onValueChange = { deviceName = it },
                    label = { Text("Device Name (e.g. Pixel 9 Pro / S26 Ultra)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = manufacturer,
                    onValueChange = { manufacturer = it },
                    label = { Text("Manufacturer (e.g. Google, Samsung, OnePlus)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = androidVersion,
                    onValueChange = { androidVersion = it },
                    label = { Text("Android / UI Version") },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sdkIntText,
                        onValueChange = { sdkIntText = it.filter(Char::isDigit) },
                        label = { Text("API Level") },
                        singleLine = true,
                        modifier = Modifier.weight(0.4f)
                    )
                    OutlinedTextField(
                        value = tag,
                        onValueChange = { tag = it },
                        label = { Text("Framework Tag") },
                        singleLine = true,
                        modifier = Modifier.weight(0.6f)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(
                        deviceName.ifBlank { "Custom Device" },
                        manufacturer.ifBlank { "Android" },
                        androidVersion.ifBlank { "Android" },
                        sdkIntText.toIntOrNull() ?: pending.suggestedSdkInt,
                        tag.ifBlank { "default" }
                    )
                }
            ) {
                Text("Install", color = colors.primaryBlue, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        }
    )
}
