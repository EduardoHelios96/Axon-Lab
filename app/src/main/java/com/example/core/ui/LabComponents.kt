package com.example.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.engine.AxonRank
import com.example.core.engine.BilingualText
import com.example.core.engine.CognitiveDomain
import com.example.core.engine.CognitiveGameModule
import com.example.ui.theme.LabAquaTeal
import com.example.ui.theme.LabCardFill
import com.example.ui.theme.LabCyan
import com.example.ui.theme.LocalOledMode
import com.example.ui.theme.NavBarHairline
import com.example.ui.theme.OledCardFill

fun CognitiveDomain.icon(): ImageVector = when (this) {
    CognitiveDomain.WORKING_MEMORY -> Icons.Rounded.GridView
    CognitiveDomain.INHIBITORY_CONTROL -> Icons.Rounded.SwapHoriz
    CognitiveDomain.PROCESSING_SPEED -> Icons.Rounded.Radar
    CognitiveDomain.NUMERICAL_AGILITY -> Icons.Rounded.Calculate
    CognitiveDomain.COGNITIVE_FLEXIBILITY -> Icons.Rounded.Shuffle
    CognitiveDomain.VISUOSPATIAL_MEMORY -> Icons.Rounded.Apps
}

fun CognitiveDomain.accentColor(): Color = when (this) {
    CognitiveDomain.VISUOSPATIAL_MEMORY -> LabAquaTeal
    else -> Color(this.accentHex)
}

@Composable
fun LabSurfaceCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    backgroundColor: Color = if (LocalOledMode.current) OledCardFill else LabCardFill,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isOled = LocalOledMode.current
    val resolvedTop = remember(borderColor, isOled) {
        if (borderColor != null) {
            borderColor.copy(alpha = borderColor.alpha.coerceIn(0.16f, 0.55f))
        } else {
            LabCyan.copy(alpha = if (isOled) 0.14f else 0.16f)
        }
    }
    val resolvedBottom = remember(isOled) {
        NavBarHairline.copy(alpha = if (isOled) 0.52f else 0.60f)
    }
    val specularBrush = remember(resolvedTop, resolvedBottom) {
        Brush.verticalGradient(colors = listOf(resolvedTop, resolvedBottom))
    }
    val stroke = remember(specularBrush) { BorderStroke(1.dp, specularBrush) }
    Surface(
        modifier = if (onClick != null) modifier.clip(MaterialTheme.shapes.large).clickable(onClick = onClick) else modifier,
        shape = MaterialTheme.shapes.large,
        color = backgroundColor,
        border = stroke,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun RankChip(
    rank: AxonRank,
    isSpanish: Boolean,
    modifier: Modifier = Modifier
) {
    val color = Color(rank.colorHex)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(color, CircleShape)
            )
            Text(
                text = rank.title(isSpanish).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ProtocolHeaderBar(
    title: String,
    badge: String,
    remainingSec: Int,
    accentColor: Color,
    soundMuted: Boolean,
    onToggleMute: () -> Unit,
    onExit: () -> Unit,
    muteIcon: ImageVector,
    unmuteIcon: ImageVector,
    isSpanish: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(
            onClick = onExit,
            modifier = Modifier.testTag("session_exit_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = if (isSpanish) "Salir" else "Exit",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor
                )
                Text(
                    text = "•",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val mins = remainingSec / 60
                val secs = remainingSec % 60
                Text(
                    text = "%d:%02d".format(mins, secs),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (remainingSec <= 10) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground
                )
            }
        }

        IconButton(
            onClick = onToggleMute,
            modifier = Modifier.testTag("session_mute_button")
        ) {
            Icon(
                imageVector = if (soundMuted) muteIcon else unmuteIcon,
                contentDescription = if (soundMuted) {
                    if (isSpanish) "Activar sonido" else "Unmute sound"
                } else {
                    if (isSpanish) "Silenciar sonido" else "Mute sound"
                },
                tint = if (soundMuted) MaterialTheme.colorScheme.onSurfaceVariant else accentColor
            )
        }
    }
}

@Composable
fun InteractiveTutorialCard(
    module: CognitiveGameModule,
    levelText: String,
    durationSec: Int,
    isSpanish: Boolean,
    onStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = module.domain.accentColor()
    LabSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = accent.copy(alpha = 0.55f),
        backgroundColor = MaterialTheme.colorScheme.surface
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = module.domain.icon(),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = module.name.resolve(isSpanish),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${module.protocolTag} • $levelText • ${durationSec}s",
                    style = MaterialTheme.typography.labelMedium,
                    color = accent
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = if (isSpanish) "PROTOCOLO RÁPIDO (10s)" else "QUICK PROTOCOL (10s)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))

        module.tutorialSteps.forEachIndexed { idx, step: BilingualText ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(accent.copy(alpha = 0.18f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${idx + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = step.resolve(isSpanish),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = module.cognitiveFunction.resolve(isSpanish),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        Button(
            onClick = onStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("start_protocol_button"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = MaterialTheme.colorScheme.background
            )
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isSpanish) "Iniciar Sesión" else "Start Session",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun MetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun DailyStreakPill(
    streakDays: Int,
    isSpanish: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = if (streakDays > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (isSpanish) {
                    if (streakDays == 1) "1 día" else "$streakDays días"
                } else {
                    if (streakDays == 1) "1 day" else "$streakDays days"
                },
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = accent,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
