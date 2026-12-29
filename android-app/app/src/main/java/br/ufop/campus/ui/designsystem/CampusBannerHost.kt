package br.ufop.campus.ui.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.theme.DarkStatusAbsentRed
import br.ufop.campus.ui.theme.DarkStatusCancelledAmber
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation

private val LightStatusInfoBlue = Color(0xFF1D4ED8)
private val DarkStatusInfoBlue = Color(0xFF60A5FA)

enum class CampusBannerPriority(val rank: Int) {
    ERROR(3),
    WARNING(2),
    INFO(1)
}

data class CampusBannerItem(
    val id: String,
    val priority: CampusBannerPriority,
    val title: String,
    val message: String? = null,
    val actionLabel: String? = null,
    val dismissible: Boolean = true
)

/**
 * Seleciona no máximo 1 banner simultâneo (`CampusLimits.MaxSimultaneousBanners`),
 * priorizando o maior `priority.rank` e preservando o primeiro item em caso de empate.
 */
fun selectActiveCampusBanner(banners: List<CampusBannerItem>): CampusBannerItem? {
    if (CampusLimits.MaxSimultaneousBanners <= 0) return null
    return banners.maxByOrNull { it.priority.rank }
}

private data class BannerVisualStyle(
    val accentColor: Color,
    val icon: ImageVector,
    val priorityLabel: String
)

private fun resolveBannerVisualStyle(
    priority: CampusBannerPriority,
    isDark: Boolean
): BannerVisualStyle = when (priority) {
    CampusBannerPriority.ERROR -> BannerVisualStyle(
        accentColor = if (isDark) DarkStatusAbsentRed else StatusAbsentRed,
        icon = Icons.Rounded.ErrorOutline,
        priorityLabel = "Erro"
    )
    CampusBannerPriority.WARNING -> BannerVisualStyle(
        accentColor = if (isDark) DarkStatusCancelledAmber else StatusCancelledAmber,
        icon = Icons.Rounded.WarningAmber,
        priorityLabel = "Aviso"
    )
    CampusBannerPriority.INFO -> BannerVisualStyle(
        accentColor = if (isDark) DarkStatusInfoBlue else LightStatusInfoBlue,
        icon = Icons.Rounded.Info,
        priorityLabel = "Informação"
    )
}

/**
 * Exibe no máximo 1 banner ativo de cada vez com cores semânticas, alvos táteis `>= 48.dp`
 * e descrições em PT-BR para leitores de tela.
 */
@Composable
fun CampusBannerHost(
    banners: List<CampusBannerItem>,
    onAction: (CampusBannerItem) -> Unit = {},
    onDismiss: (CampusBannerItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activeNow = selectActiveCampusBanner(banners)
    val a11y = br.ufop.campus.ui.theme.LocalCampusAccessibility.current.settings
    val reduceMotion = a11y.reduceMotion
    var lastActive by remember { mutableStateOf(activeNow) }
    if (activeNow != null) {
        lastActive = activeNow
    }

    AnimatedVisibility(
        visible = activeNow != null,
        enter = CampusMotion.expandFadeEnter(reduceMotion),
        exit = CampusMotion.shrinkFadeExit(reduceMotion),
        modifier = modifier
    ) {
        val active = lastActive ?: return@AnimatedVisibility
        val isDark = LocalCampusThemeController.current.isDark
        val touchTarget = campusTouchTargetSize()
        val visual = resolveBannerVisualStyle(active.priority, isDark)
        val containerColor = visual.accentColor
            .copy(alpha = if (isDark) 0.15f else 0.08f)
            .compositeOver(MaterialTheme.colorScheme.surface)
        val border = if (a11y.highContrastMode) {
            campusCardBorder(1.5.dp)
        } else {
            BorderStroke(
                width = 1.dp,
                color = visual.accentColor.copy(alpha = if (isDark) 0.30f else 0.24f)
            )
        }

        val bannerDescription = buildString {
            append(visual.priorityLabel)
            append(": ")
            append(active.title)
            if (!active.message.isNullOrBlank()) {
                append(". ")
                append(active.message)
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = bannerDescription
                },
            shape = CampusRadius.CardShape,
            color = containerColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = border,
            shadowElevation = campusCardElevation()
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = CampusSpacing.Lg,
                    top = CampusSpacing.Md,
                    end = CampusSpacing.Sm,
                    bottom = CampusSpacing.Md
                ),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            Icon(
                imageVector = visual.icon,
                contentDescription = visual.priorityLabel,
                tint = visual.accentColor,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(CampusSpacing.Xs)
            ) {
                Text(
                    text = active.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!active.message.isNullOrBlank()) {
                    Text(
                        text = active.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!active.actionLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(CampusSpacing.Xs))
                    TextButton(
                        onClick = { onAction(active) },
                        modifier = Modifier.defaultMinSize(
                            minWidth = touchTarget,
                            minHeight = touchTarget
                        )
                    ) {
                        Text(
                            text = active.actionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = visual.accentColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (active.dismissible) {
                IconButton(
                    onClick = { onDismiss(active) },
                    modifier = Modifier.defaultMinSize(
                        minWidth = touchTarget,
                        minHeight = touchTarget
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Fechar aviso",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    }
}
