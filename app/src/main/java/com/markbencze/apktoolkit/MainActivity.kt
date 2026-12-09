package com.markbencze.apktoolkit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.markbencze.apktoolkit.ui.screens.*
import com.markbencze.apktoolkit.ui.theme.ApkToolkitOneUiTheme
import com.markbencze.apktoolkit.ui.theme.OneUiTheme
import com.markbencze.apktoolkit.viewmodel.ToolkitViewModel

enum class MainTab(val label: String, val icon: ImageVector) {
    PROJECTS("Projects", Icons.Outlined.FolderOpen),
    FRAMEWORKS("Frameworks", Icons.Outlined.Layers),
    TOOLS("Tools", Icons.Outlined.Handyman),
    SETTINGS("Settings", Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ApkToolkitApplication.setSystemProps(filesDir.absolutePath, cacheDir.absolutePath)
        enableEdgeToEdge()
        setContent {
            val viewModel: ToolkitViewModel = viewModel()
            val state by viewModel.uiState.collectAsState()

            ApkToolkitOneUiTheme(themeMode = state.themeMode) {
                ApkToolkitAppContent(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun ApkToolkitAppContent(viewModel: ToolkitViewModel) {
    val state by viewModel.uiState.collectAsState()
    val colors = OneUiTheme.colors
    var currentTab by remember { mutableStateOf(MainTab.PROJECTS) }

    val editorProject = state.activeEditorProject
    if (editorProject != null) {
        CodeEditorScreen(
            project = editorProject,
            onClose = { viewModel.openCodeEditor(null) },
            onLog = viewModel::appendLog
        )
        return
    }

    Scaffold(
        containerColor = colors.background,
        bottomBar = {
            OneUiBottomTabBar(
                currentTab = currentTab,
                onSelectTab = { currentTab = it }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                MainTab.PROJECTS -> ProjectsScreen(
                    state = state,
                    onImportApkUri = viewModel::importApkOnly,
                    onDecompileProject = viewModel::decompileProject,
                    onBuildAndSign = viewModel::buildZipalignAndSignProject,
                    onOpenEditor = viewModel::openCodeEditor,
                    onDeleteProject = viewModel::deleteProject,
                    onClearLogs = viewModel::clearLogs
                )
                MainTab.FRAMEWORKS -> FrameworksScreen(
                    state = state,
                    onStageFrameworkUris = viewModel::stageFrameworkApks,
                    onConfirmInstallFramework = viewModel::confirmInstallFramework,
                    onDismissPending = viewModel::dismissPendingFramework,
                    onSelectActiveFramework = viewModel::selectActiveFramework,
                    onDeleteFramework = viewModel::removeFramework
                )
                MainTab.TOOLS -> ToolsScreen(
                    state = state,
                    onZipalignAndSignSingle = viewModel::runStandaloneZipalignAndSign,
                    onBatchZipalignAndSign = viewModel::runBatchZipalignAndSign,
                    onInspectSignature = viewModel::inspectApkSignature,
                    onClearReport = viewModel::clearSignatureReport
                )
                MainTab.SETTINGS -> SettingsScreen(
                    state = state,
                    onSelectThemeMode = viewModel::setThemeMode
                )
            }
        }
    }
}

@Composable
private fun OneUiBottomTabBar(
    currentTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    val colors = OneUiTheme.colors
    val typography = OneUiTheme.typography

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.navBarBackground)
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MainTab.entries.forEach { tab ->
            val selected = tab == currentTab
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(OneUiTheme.shapes.pillRadius)
                    .background(if (selected) colors.pillSelected else colors.navBarBackground)
                    .clickable { onSelectTab(tab) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = if (selected) colors.textPrimary else colors.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = tab.label,
                    style = typography.badge.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (selected) colors.textPrimary else colors.textSecondary
                )
            }
        }
    }
}
