package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.OsAppId
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.ObsidianIndigo
import com.example.ui.theme.PrivacyEmerald
import com.example.ui.theme.ThreatCrimson
import java.util.Locale

fun osAppIcon(appId: OsAppId): ImageVector = when (appId) {
    OsAppId.CALCULATOR -> Icons.Rounded.Calculate
    OsAppId.NOTES -> Icons.AutoMirrored.Rounded.StickyNote2
    OsAppId.FILES -> Icons.Rounded.FolderZip
    OsAppId.SPREADSHEET -> Icons.Rounded.TableChart
    OsAppId.WORD_EDITOR -> Icons.AutoMirrored.Rounded.Article
    OsAppId.CAMERA -> Icons.Rounded.PhotoCamera
    OsAppId.GALLERY -> Icons.Rounded.PhotoLibrary
    OsAppId.PHOTO_EDITOR -> Icons.Rounded.PhotoFilter
    OsAppId.RECORDER -> Icons.Rounded.Mic
    OsAppId.BROWSER -> Icons.Rounded.Shield
    OsAppId.TERMINAL -> Icons.Rounded.Terminal
    OsAppId.SETTINGS -> Icons.Rounded.Tune
}

fun osAppAccent(appId: OsAppId): Color = when (appId) {
    OsAppId.CALCULATOR -> Color(0xFF60A5FA)
    OsAppId.NOTES -> AlertAmber
    OsAppId.FILES -> PrivacyEmerald
    OsAppId.SPREADSHEET -> Color(0xFF34D399)
    OsAppId.WORD_EDITOR -> ObsidianIndigo
    OsAppId.CAMERA -> Color(0xFF22D3EE)
    OsAppId.GALLERY -> Color(0xFFC084FC)
    OsAppId.PHOTO_EDITOR -> Color(0xFFF472B6)
    OsAppId.RECORDER -> ThreatCrimson
    OsAppId.BROWSER -> Color(0xFF38BDF8)
    OsAppId.TERMINAL -> Color(0xFFA3E635)
    OsAppId.SETTINGS -> Color(0xFFCBD5E1)
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}

fun formatRelative(timestampMs: Long): String {
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86400L -> "${diffSec / 3600L}h ago"
        else -> "${diffSec / 86400L}d ago"
    }
}

@Composable
fun PrivacyScorePill(
    score: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = when {
        score >= 85 -> PrivacyEmerald
        score >= 65 -> AlertAmber
        else -> ThreatCrimson
    }
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag("privacy_score_pill"),
        color = tint.copy(alpha = 0.16f),
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = "Privacy score",
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Shield $score",
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun OsAppHeader(
    appId: OsAppId,
    subtitle: String? = null,
    onHomeRecents: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val accent = osAppAccent(appId)
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onHomeRecents,
                modifier = Modifier.testTag("app_back_home_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Return to Home Recents",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = osAppIcon(appId),
                    contentDescription = appId.title,
                    tint = accent,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = appId.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle ?: appId.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                content = actions
            )
        }
    }
}

@Composable
fun StatusDotBadge(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color)
    )
}
