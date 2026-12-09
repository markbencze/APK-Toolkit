package com.markbencze.apktoolkit.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Xml
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser
import com.markbencze.apktoolkit.model.ApkProject
import com.markbencze.apktoolkit.ui.components.*
import com.markbencze.apktoolkit.ui.theme.OneUiTheme
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader

enum class EditorTab(val label: String) {
    CODE("Code Editor"),
    PREVIEW("Vector Preview"),
    SPLIT("Split View")
}

@Composable
fun CodeEditorScreen(
    project: ApkProject,
    onClose: () -> Unit,
    onLog: (String) -> Unit
) {
    val colors = OneUiTheme.colors
    val typography = OneUiTheme.typography
    val context = LocalContext.current
    val rootDir = remember(project) { File(project.decodedDirPath) }

    var currentDir by remember { mutableStateOf(rootDir) }
    var selectedFile by remember { mutableStateOf<File?>(null) }
    var editorContent by remember { mutableStateOf("") }
    var isDirty by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var currentTab by remember { mutableStateOf(EditorTab.CODE) }
    var imageReloadKey by remember { mutableIntStateOf(0) }

    fun requestBackNavigation() {
        when {
            selectedFile != null -> {
                if (isDirty) {
                    showUnsavedDialog = true
                } else {
                    selectedFile = null
                    isDirty = false
                }
            }
            currentDir.absolutePath != rootDir.absolutePath -> {
                currentDir = currentDir.parentFile ?: rootDir
            }
            else -> onClose()
        }
    }

    BackHandler(enabled = true) {
        requestBackNavigation()
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && selectedFile != null) {
            try {
                val targetFile = selectedFile!!
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output)
                    }
                }
                runCatching {
                    val relPath = targetFile.relativeTo(rootDir).path
                    val docs = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS)
                    val extFile = File(docs, "APKToolkit/Workspace/${rootDir.name}/$relPath")
                    extFile.parentFile?.mkdirs()
                    targetFile.copyTo(extFile, overwrite = true)
                }
                imageReloadKey++
                onLog("[Editor] Replaced image file: ${targetFile.name}")
            } catch (e: Exception) {
                onLog("[Editor] Failed to replace image: ${e.message}")
            }
        }
    }

    val entries = remember(currentDir) {
        currentDir.listFiles()
            ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            ?: emptyList()
    }

    val isImageFile = remember(selectedFile) {
        selectedFile?.isFile == true && selectedFile?.extension?.lowercase() in setOf(
            "png", "jpg", "jpeg", "webp", "gif", "bmp"
        )
    }

    val isVectorXml = remember(selectedFile, editorContent) {
        selectedFile?.isFile == true && selectedFile?.extension?.lowercase() == "xml" &&
            editorContent.contains("<vector", ignoreCase = true)
    }

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            containerColor = colors.surfaceElevated,
            title = {
                Text(
                    text = "Discard Unsaved Edits?",
                    color = colors.textPrimary,
                    style = typography.collapsedHeader
                )
            },
            text = {
                Text(
                    text = "You have unsaved changes in ${selectedFile?.name}. Would you like to save before exiting or discard your edits?",
                    style = typography.itemSubtitle,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        selectedFile?.let { file ->
                            file.writeText(editorContent)
                            runCatching {
                                val relPath = file.relativeTo(rootDir).path
                                val docs = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS)
                                val extFile = File(docs, "APKToolkit/Workspace/${rootDir.name}/$relPath")
                                extFile.parentFile?.mkdirs()
                                file.copyTo(extFile, overwrite = true)
                            }
                            isDirty = false
                            onLog("[Editor] Saved ${file.name}")
                        }
                        showUnsavedDialog = false
                        selectedFile = null
                    }
                ) {
                    Text("Save & Exit", color = colors.primaryBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            isDirty = false
                            showUnsavedDialog = false
                            selectedFile = null
                        }
                    ) {
                        Text("Discard", color = colors.errorRed)
                    }
                    TextButton(onClick = { showUnsavedDialog = false }) {
                        Text("Cancel", color = colors.textSecondary)
                    }
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
    ) {
        // One UI Top Navigation Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = ::requestBackNavigation) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = selectedFile?.name ?: project.name,
                    style = typography.collapsedHeader,
                    color = colors.textPrimary,
                    maxLines = 1
                )
                Text(
                    text = (selectedFile ?: currentDir).relativeTo(rootDir).path.ifBlank { "/" },
                    style = typography.itemSubtitle,
                    color = colors.textSecondary,
                    maxLines = 1
                )
            }

            if (selectedFile != null) {
                if (isImageFile) {
                    OneUiPrimaryButton(
                        text = "Replace Image",
                        icon = Icons.Outlined.FileUpload,
                        onClick = {
                            imagePickerLauncher.launch(arrayOf("image/*"))
                        }
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (isDirty) {
                            OneUiSecondaryButton(
                                text = "Discard",
                                onClick = {
                                    selectedFile?.let { editorContent = it.readText() }
                                    isDirty = false
                                }
                            )
                        }
                        OneUiPrimaryButton(
                            text = if (isDirty) "Save File" else "Saved",
                            icon = Icons.Outlined.Save,
                            enabled = isDirty,
                            onClick = {
                                selectedFile?.let { file ->
                                    file.writeText(editorContent)
                                    runCatching {
                                        val relPath = file.relativeTo(rootDir).path
                                        val docs = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS)
                                        val extFile = File(docs, "APKToolkit/Workspace/${rootDir.name}/$relPath")
                                        extFile.parentFile?.mkdirs()
                                        file.copyTo(extFile, overwrite = true)
                                    }
                                    isDirty = false
                                    onLog("[Editor] Saved ${file.name}")
                                }
                            }
                        )
                    }
                }
            }
        }

        if (selectedFile != null) {
            if (isImageFile) {
                // PNG / JPG / WEBP Image Preview Mode
                val imageFile = selectedFile!!
                val bitmap = remember(imageFile, imageReloadKey) {
                    BitmapFactory.decodeFile(imageFile.absolutePath)
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .clip(OneUiTheme.shapes.cardRadius)
                        .background(colors.surfaceCard)
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (bitmap != null) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.surfaceSubtle)
                                .border(1.dp, colors.borderSubtle, RoundedCornerShape(16.dp))
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = imageFile.name,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "${bitmap.width} × ${bitmap.height} px • ${imageFile.length() / 1024} KB",
                            style = typography.itemTitle,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap 'Replace Image' above to substitute this graphic with a new file",
                            style = typography.itemSubtitle,
                            color = colors.textSecondary
                        )
                    } else {
                        Text(
                            text = "Unable to decode image preview",
                            style = typography.itemTitle,
                            color = colors.errorRed
                        )
                    }
                }
            } else {
                // Text / Vector XML Editor Mode
                if (isVectorXml) {
                    // Vector Tab Selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EditorTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            FilterChip(
                                selected = selected,
                                onClick = { currentTab = tab },
                                label = { Text(tab.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primaryBlueContainer,
                                    selectedLabelColor = colors.primaryBlue,
                                    containerColor = colors.surfaceSubtle,
                                    labelColor = colors.textSecondary
                                )
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    // Vector Live Preview Card (if Vector Tab or Split selected)
                    if (isVectorXml && (currentTab == EditorTab.PREVIEW || currentTab == EditorTab.SPLIT)) {
                        val vectorBitmap = remember(editorContent) {
                            renderVectorXmlToBitmap(editorContent)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (currentTab == EditorTab.SPLIT) 180.dp else 320.dp)
                                .clip(OneUiTheme.shapes.cardRadius)
                                .background(colors.surfaceCard)
                                .border(1.dp, colors.borderSubtle, OneUiTheme.shapes.cardRadius)
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (vectorBitmap != null) {
                                Image(
                                    bitmap = vectorBitmap.asImageBitmap(),
                                    contentDescription = "Vector Preview",
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = "Vector XML Preview unavailable (check XML syntax)",
                                    style = typography.itemSubtitle,
                                    color = colors.warningAmber
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    // Code Editor Text Field
                    if (!isVectorXml || currentTab == EditorTab.CODE || currentTab == EditorTab.SPLIT) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .weight(1f)
                                .clip(OneUiTheme.shapes.cardRadius)
                                .background(colors.surfaceCard)
                                .padding(10.dp)
                        ) {
                            OutlinedTextField(
                                value = editorContent,
                                onValueChange = {
                                    editorContent = it
                                    isDirty = true
                                },
                                textStyle = typography.codeMono.copy(color = colors.textPrimary),
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        } else {
            // Workspace Directory Browser
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item {
                    OneUiCard {
                        entries.forEachIndexed { idx, file ->
                            val ext = file.extension.lowercase()
                            val isEditable = file.isFile && ext in setOf(
                                "xml", "smali", "yml", "yaml", "json", "txt", "properties", "gradle", "java", "kt", "mf"
                            )
                            val isImg = file.isFile && ext in setOf(
                                "png", "jpg", "jpeg", "webp", "gif", "bmp"
                            )

                            OneUiListItem(
                                title = file.name,
                                subtitle = if (file.isDirectory) {
                                    "${file.listFiles()?.size ?: 0} items"
                                } else {
                                    "${file.length() / 1024} KB"
                                },
                                icon = when {
                                    file.isDirectory -> Icons.Outlined.Folder
                                    isImg -> Icons.Outlined.Image
                                    ext == "smali" -> Icons.Outlined.Code
                                    ext == "xml" -> Icons.Outlined.Description
                                    else -> Icons.Outlined.InsertDriveFile
                                },
                                iconTint = when {
                                    file.isDirectory -> colors.warningAmber
                                    isImg -> colors.successGreen
                                    else -> colors.primaryBlue
                                },
                                iconContainerColor = when {
                                    file.isDirectory -> colors.warningContainer
                                    isImg -> colors.successContainer
                                    else -> colors.primaryBlueContainer
                                },
                                showDivider = idx < entries.lastIndex,
                                onClick = {
                                    if (file.isDirectory) {
                                        currentDir = file
                                    } else if (isEditable || isImg) {
                                        selectedFile = file
                                        if (isEditable) {
                                            editorContent = file.readText()
                                            isDirty = false
                                        }
                                    } else {
                                        onLog("[Editor] Binary file preview not supported: ${file.name}")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun renderVectorXmlToBitmap(xmlContent: String, sizePx: Int = 400): Bitmap? {
    return try {
        val parser = Xml.newPullParser().apply {
            setInput(StringReader(xmlContent))
        }

        var viewportWidth = 24f
        var viewportHeight = 24f

        data class VectorPath(
            val pathData: String,
            val fillColor: Int?,
            val strokeColor: Int?,
            val strokeWidth: Float
        )

        val paths = mutableListOf<VectorPath>()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG) {
                val name = parser.name
                if (name.equals("vector", ignoreCase = true)) {
                    for (i in 0 until parser.attributeCount) {
                        val attrName = parser.getAttributeName(i)
                        val attrVal = parser.getAttributeValue(i)
                        if (attrName.endsWith("viewportWidth", ignoreCase = true)) {
                            viewportWidth = attrVal.toFloatOrNull() ?: 24f
                        } else if (attrName.endsWith("viewportHeight", ignoreCase = true)) {
                            viewportHeight = attrVal.toFloatOrNull() ?: 24f
                        }
                    }
                } else if (name.equals("path", ignoreCase = true)) {
                    var pathData: String? = null
                    var fillColor: Int? = null
                    var strokeColor: Int? = null
                    var strokeWidth = 1f

                    for (i in 0 until parser.attributeCount) {
                        val attrName = parser.getAttributeName(i)
                        val attrVal = parser.getAttributeValue(i)
                        if (attrName.endsWith("pathData", ignoreCase = true)) {
                            pathData = attrVal
                        } else if (attrName.endsWith("fillColor", ignoreCase = true)) {
                            fillColor = parseColorString(attrVal)
                        } else if (attrName.endsWith("strokeColor", ignoreCase = true)) {
                            strokeColor = parseColorString(attrVal)
                        } else if (attrName.endsWith("strokeWidth", ignoreCase = true)) {
                            strokeWidth = attrVal.toFloatOrNull() ?: 1f
                        }
                    }

                    if (!pathData.isNullOrBlank()) {
                        paths.add(VectorPath(pathData, fillColor ?: Color.BLACK, strokeColor, strokeWidth))
                    }
                }
            }
            eventType = parser.next()
        }

        if (paths.isEmpty()) return null

        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val scaleX = sizePx.toFloat() / viewportWidth
        val scaleY = sizePx.toFloat() / viewportHeight
        canvas.scale(scaleX, scaleY)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }

        for (vPath in paths) {
            val path = PathParser.createPathFromPathData(vPath.pathData) ?: continue
            if (vPath.fillColor != null && vPath.fillColor != Color.TRANSPARENT) {
                fillPaint.color = vPath.fillColor
                canvas.drawPath(path, fillPaint)
            }
            if (vPath.strokeColor != null && vPath.strokeColor != Color.TRANSPARENT) {
                strokePaint.color = vPath.strokeColor
                strokePaint.strokeWidth = vPath.strokeWidth
                canvas.drawPath(path, strokePaint)
            }
        }

        bitmap
    } catch (_: Exception) {
        null
    }
}

private fun parseColorString(valStr: String): Int? {
    return try {
        if (valStr.startsWith("#")) {
            Color.parseColor(valStr)
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }
}
