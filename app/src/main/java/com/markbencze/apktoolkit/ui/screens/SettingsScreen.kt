package com.markbencze.apktoolkit.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.markbencze.apktoolkit.ui.components.*
import com.markbencze.apktoolkit.ui.theme.OneUiTheme
import com.markbencze.apktoolkit.ui.theme.ThemeMode
import com.markbencze.apktoolkit.viewmodel.ToolkitUiState

@Composable
fun SettingsScreen(
    state: ToolkitUiState,
    onSelectThemeMode: (ThemeMode) -> Unit
) {
    val colors = OneUiTheme.colors
    val typography = OneUiTheme.typography
    val bin = state.binaryStatus

    OneUiScaffoldScreen(
        title = "Settings",
        subtitle = "One UI Appearance & Native Engine Diagnostics"
    ) {
        item(key = "appearance_label") {
            OneUiSectionLabel("APPEARANCE")
        }

        item(key = "appearance_card") {
            OneUiCard {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    OneUiListItem(
                        title = mode.label,
                        subtitle = when (mode) {
                            ThemeMode.SYSTEM -> "Automatically match device dark/light setting"
                            ThemeMode.LIGHT -> "Force Samsung One UI Light palette"
                            ThemeMode.DARK -> "Force Samsung One UI AMOLED Dark palette"
                        },
                        showDivider = index < ThemeMode.entries.lastIndex,
                        onClick = { onSelectThemeMode(mode) },
                        trailing = {
                            RadioButton(
                                selected = state.themeMode == mode,
                                onClick = { onSelectThemeMode(mode) },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = colors.primaryBlue,
                                    unselectedColor = colors.textTertiary
                                )
                            )
                        }
                    )
                }
            }
        }

        item(key = "engine_label") {
            OneUiSectionLabel("EMBEDDED ENGINE STATUS")
        }

        item(key = "engine_card") {
            OneUiCard {
                OneUiListItem(
                    title = "Apktool Core Engine",
                    subtitle = "v${bin?.apktoolVersion ?: "3.0.3"} (Offline Java/Kotlin DEX & Resource Engine)",
                    icon = Icons.Outlined.Memory,
                    badgeText = "READY",
                    badgeColor = colors.successGreen,
                    badgeContainer = colors.successContainer,
                    showDivider = true
                )
                OneUiListItem(
                    title = "Zipalign & Apksig Engine",
                    subtitle = "Built-in Pure-Kotlin 4B/4KB Zipalign + Google Apksig V1/V2/V3",
                    icon = Icons.Outlined.VerifiedUser,
                    badgeText = "BUILT-IN",
                    badgeColor = colors.successGreen,
                    badgeContainer = colors.successContainer,
                    showDivider = true
                )
                OneUiListItem(
                    title = "Native ARM64 aapt2 Binary",
                    subtitle = if (bin?.aapt2Available == true) {
                        "Executable found at ${bin.aapt2Path}"
                    } else {
                        "Missing libaapt2.so in jniLibs/arm64-v8a (Required for APK recompilation)"
                    },
                    icon = Icons.Outlined.Terminal,
                    iconTint = if (bin?.aapt2Available == true) colors.successGreen else colors.warningAmber,
                    iconContainerColor = if (bin?.aapt2Available == true) colors.successContainer else colors.warningContainer,
                    badgeText = if (bin?.aapt2Available == true) "INSTALLED" else "SETUP NEEDED",
                    badgeColor = if (bin?.aapt2Available == true) colors.successGreen else colors.warningAmber,
                    badgeContainer = if (bin?.aapt2Available == true) colors.successContainer else colors.warningContainer,
                    showDivider = true
                )
                OneUiListItem(
                    title = "Device ABIs",
                    subtitle = bin?.deviceAbis?.joinToString(", ") ?: "arm64-v8a",
                    icon = Icons.Outlined.DeveloperBoard
                )
            }
        }

        item(key = "about_spacer") {
            val context = androidx.compose.ui.platform.LocalContext.current
            Spacer(modifier = Modifier.height(12.dp))
            OneUiCard(contentPadding = PaddingValues(18.dp)) {
                Text(
                    text = "APK Toolkit",
                    style = typography.itemTitle,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "100% offline, rootless APK reverse-engineering and theming suite with device-independent framework profiles.",
                    style = typography.itemSubtitle,
                    color = colors.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            OneUiCard {
                OneUiListItem(
                    title = "More Apps by Mark Bencze",
                    subtitle = "Visit Google Play Store Developer Portfolio",
                    icon = Icons.Outlined.Storefront,
                    onClick = {
                        try {
                            val intent = android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://play.google.com/store/apps/dev?id=7652809889730036839")
                            )
                            context.startActivity(intent)
                        } catch (_: Exception) {}
                    }
                )
            }
        }
    }
}
