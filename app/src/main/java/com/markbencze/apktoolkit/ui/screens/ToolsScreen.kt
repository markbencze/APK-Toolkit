package com.markbencze.apktoolkit.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.markbencze.apktoolkit.ui.components.*
import com.markbencze.apktoolkit.ui.theme.OneUiTheme
import com.markbencze.apktoolkit.viewmodel.ToolkitUiState

@Composable
fun ToolsScreen(
    state: ToolkitUiState,
    onZipalignAndSignSingle: (Uri) -> Unit,
    onBatchZipalignAndSign: (List<Uri>) -> Unit,
    onInspectSignature: (Uri) -> Unit,
    onClearReport: () -> Unit
) {
    val colors = OneUiTheme.colors
    val typography = OneUiTheme.typography

    val singleAlignSignLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onZipalignAndSignSingle(uri)
    }

    val batchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onBatchZipalignAndSign(uris)
    }

    val signaturePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onInspectSignature(uri)
    }

    OneUiScaffoldScreen(
        title = "Tools",
        subtitle = "Standalone Zipalign, V1/V2/V3 Signing, Batch Processing & Signature Analysis"
    ) {
        item(key = "utilities_label") {
            OneUiSectionLabel("APK UTILITIES")
        }

        item(key = "utilities_card") {
            OneUiCard {
                OneUiListItem(
                    title = "Zipalign & Sign APK",
                    subtitle = "4-byte & 4KB page alignment + V1/V2/V3 signing in one pass",
                    icon = Icons.Outlined.Verified,
                    showDivider = true,
                    onClick = {
                        singleAlignSignLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                    }
                )
                OneUiListItem(
                    title = "Batch Align & Sign APKs",
                    subtitle = "Select multiple split or standalone APKs to align and sign in bulk",
                    icon = Icons.Outlined.DynamicFeed,
                    showDivider = true,
                    onClick = {
                        batchLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                    }
                )
                OneUiListItem(
                    title = "Signature & Certificate Analyzer",
                    subtitle = "Verify V1/V2/V3/V4 schemes and inspect SHA-256 / SHA-1 fingerprints",
                    icon = Icons.Outlined.Fingerprint,
                    onClick = {
                        signaturePickerLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                    }
                )
            }
        }

        state.batchSummary?.let { summary ->
            item(key = "batch_summary") {
                Spacer(modifier = Modifier.height(12.dp))
                OneUiCard(contentPadding = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = summary,
                            style = typography.itemTitle,
                            color = colors.successGreen,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearReport) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear report",
                                tint = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }

        state.signatureReport?.let { report ->
            item(key = "sig_report_label") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(top = 18.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SIGNATURE ANALYSIS REPORT",
                        style = typography.sectionTitle,
                        color = colors.textSecondary
                    )
                    IconButton(
                        modifier = Modifier.size(24.dp),
                        onClick = onClearReport
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear analysis report",
                            tint = colors.textSecondary
                        )
                    }
                }
            }

            item(key = "sig_report_card") {
                OneUiCard(contentPadding = PaddingValues(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = report.fileName,
                            style = typography.itemTitle.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OneUiStatusPill(
                            text = if (report.isValid) "VERIFIED" else "INVALID / UNSIGNED",
                            textColor = if (report.isValid) colors.successGreen else colors.errorRed,
                            backgroundColor = if (report.isValid) colors.successContainer else colors.errorContainer
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Schemes: ${report.verifiedSchemes.ifEmpty { listOf("None") }.joinToString(", ")}",
                        style = typography.itemSubtitle,
                        color = colors.textSecondary
                    )

                    report.signerCertificates.forEachIndexed { idx, cert ->
                        Spacer(modifier = Modifier.height(12.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(OneUiTheme.shapes.subCardRadius)
                                .background(colors.background)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "Signer #${idx + 1} (${cert.publicKeyAlgorithm})",
                                style = typography.itemSubtitle.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.primaryBlue
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Subject: ${cert.subjectDn}",
                                style = typography.codeMono,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Valid: ${cert.validFrom} -> ${cert.validUntil}",
                                style = typography.codeMono,
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "SHA-256: ${cert.sha256Fingerprint}",
                                style = typography.codeMono,
                                color = colors.textSecondary
                            )
                            Text(
                                text = "SHA-1: ${cert.sha1Fingerprint}",
                                style = typography.codeMono,
                                color = colors.textTertiary
                            )
                        }
                    }

                    if (report.errors.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        report.errors.forEach { err ->
                            Text(
                                text = err,
                                style = typography.codeMono,
                                color = colors.errorRed
                            )
                        }
                    }
                }
            }
        }
    }
}
