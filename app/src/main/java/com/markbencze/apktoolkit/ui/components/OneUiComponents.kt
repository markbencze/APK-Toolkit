package com.markbencze.apktoolkit.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.markbencze.apktoolkit.ui.theme.OneUiTheme

/**
 * Samsung One UI Signature Layout:
 * Clean, spacious, stationary header layout with top status bar clearance.
 */
@Composable
fun OneUiScaffoldScreen(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailingAction: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit
) {
    val colors = OneUiTheme.colors
    val typography = OneUiTheme.typography

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item(key = "oneui_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 28.dp, bottom = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = title,
                        style = typography.expandedHeader,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (trailingAction != null) {
                        Spacer(modifier = Modifier.width(12.dp))
                        trailingAction()
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = subtitle,
                        style = typography.itemSubtitle,
                        color = colors.textSecondary
                    )
                }
            }
        }
        content()
    }
}

@Composable
fun OneUiSectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = OneUiTheme.typography.sectionTitle,
        color = OneUiTheme.colors.textSecondary,
        modifier = modifier
            .padding(horizontal = 24.dp)
            .padding(top = 18.dp, bottom = 8.dp)
    )
}

@Composable
fun OneUiCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(vertical = 6.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = OneUiTheme.colors
    val shapes = OneUiTheme.shapes

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(shapes.cardRadius)
            .background(colors.surfaceCard)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun OneUiListItem(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = OneUiTheme.colors.primaryBlue,
    iconContainerColor: Color = OneUiTheme.colors.primaryBlueContainer,
    badgeText: String? = null,
    badgeColor: Color = OneUiTheme.colors.primaryBlue,
    badgeContainer: Color = OneUiTheme.colors.primaryBlueContainer,
    showDivider: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = OneUiTheme.colors
    val typography = OneUiTheme.typography

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(iconContainerColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = typography.itemTitle,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!badgeText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        OneUiStatusPill(
                            text = badgeText,
                            textColor = badgeColor,
                            backgroundColor = badgeContainer
                        )
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = subtitle,
                        style = typography.itemSubtitle,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (trailing != null) {
                Spacer(modifier = Modifier.width(12.dp))
                trailing()
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = if (icon != null) 72.dp else 18.dp, end = 18.dp),
                thickness = 0.7.dp,
                color = colors.divider
            )
        }
    }
}

@Composable
fun OneUiStatusPill(
    text: String,
    textColor: Color = OneUiTheme.colors.primaryBlue,
    backgroundColor: Color = OneUiTheme.colors.primaryBlueContainer
) {
    Box(
        modifier = Modifier
            .clip(OneUiTheme.shapes.pillRadius)
            .background(backgroundColor)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = OneUiTheme.typography.badge,
            color = textColor
        )
    }
}

@Composable
fun OneUiPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val colors = OneUiTheme.colors
    val bgColor = if (enabled) colors.primaryBlue else colors.surfaceSubtle
    val fgColor = if (enabled) colors.onPrimary else colors.textTertiary

    Row(
        modifier = modifier
            .clip(OneUiTheme.shapes.buttonRadius)
            .background(bgColor)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = OneUiTheme.typography.itemTitle.copy(fontWeight = FontWeight.SemiBold),
            color = fgColor
        )
    }
}

@Composable
fun OneUiSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val colors = OneUiTheme.colors
    val bgColor = if (enabled) colors.surfaceSubtle else colors.surfaceSubtle.copy(alpha = 0.5f)
    val fgColor = if (enabled) colors.textPrimary else colors.textTertiary

    Row(
        modifier = modifier
            .clip(OneUiTheme.shapes.buttonRadius)
            .background(bgColor)
            .border(0.7.dp, colors.borderSubtle, OneUiTheme.shapes.buttonRadius)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = OneUiTheme.typography.itemTitle.copy(fontWeight = FontWeight.Medium),
            color = fgColor
        )
    }
}
