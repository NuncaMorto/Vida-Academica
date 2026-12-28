package br.ufop.campus.ui.curriculum

import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.getValue
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.theme.LocalCampusAccessibility

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.ufop.campus.core.curriculum.DynamicCourseNode
import br.ufop.campus.core.curriculum.DynamicCourseStatus
import br.ufop.campus.ui.theme.DarkDepartmentBlueText
import br.ufop.campus.ui.theme.DarkStatusAttendingGreen
import br.ufop.campus.ui.theme.DarkTextPrimary
import br.ufop.campus.ui.theme.DepartmentMathBlue
import br.ufop.campus.ui.theme.HighContrastDarkTextPrimary
import br.ufop.campus.ui.theme.HighContrastLightTextPrimary
import br.ufop.campus.ui.theme.LightTextPrimary
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleTextColor

private data class DynamicCardPalette(
    val container: Color,
    val border: Color,
    val accent: Color,
    val titleColor: Color,
    val badgeBg: Color
)

@Composable
private fun dynamicCardPaletteFor(
    status: DynamicCourseStatus,
    isEnrolled: Boolean,
    isDark: Boolean,
    highContrast: Boolean
): DynamicCardPalette {
    val titleColor = when {
        isDark && highContrast -> HighContrastDarkTextPrimary
        !isDark && highContrast -> HighContrastLightTextPrimary
        isDark -> DarkTextPrimary
        else -> LightTextPrimary
    }

    if (isEnrolled && status != DynamicCourseStatus.COMPLETED) {
        val container = if (isDark) Color(0xFF341C22) else Color(0xFFF6E3E7)
        val primary = MaterialTheme.colorScheme.primary
        val accent = accessibleTextColor(primary, isDark, container)
        return DynamicCardPalette(
            container = container,
            border = primary,
            accent = accent,
            titleColor = titleColor,
            badgeBg = primary.copy(alpha = if (isDark) 0.25f else 0.14f)
        )
    }

    return when (status) {
        DynamicCourseStatus.COMPLETED -> {
            val container = if (isDark) Color(0xFF1B2B20) else Color(0xFFE6F3E7)
            val baseAccent = if (isDark) DarkStatusAttendingGreen else StatusAttendingGreen
            val accent = accessibleTextColor(baseAccent, isDark, container)
            val border = if (highContrast) accent else if (isDark) Color(0xFF2E4A34) else StatusAttendingGreen.copy(alpha = 0.52f)
            DynamicCardPalette(
                container = container,
                border = border,
                accent = accent,
                titleColor = titleColor,
                badgeBg = accent.copy(alpha = if (isDark) 0.22f else 0.14f)
            )
        }
        DynamicCourseStatus.AVAILABLE -> {
            val container = MaterialTheme.colorScheme.surface
            val accent = MaterialTheme.colorScheme.onSurfaceVariant
            val border = if (highContrast) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant
            DynamicCardPalette(
                container = container,
                border = border,
                accent = accent,
                titleColor = titleColor,
                badgeBg = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        }
        DynamicCourseStatus.LOCKED -> {
            val container = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.72f else 0.78f)
            val accent = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
            val border = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
            DynamicCardPalette(
                container = container,
                border = border,
                accent = accent,
                titleColor = titleColor.copy(alpha = 0.78f),
                badgeBg = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DynamicGridLegendRow(
    isDark: Boolean,
    highContrast: Boolean
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        DynamicLegendChip(
            label = "Concluída",
            palette = dynamicCardPaletteFor(DynamicCourseStatus.COMPLETED, isEnrolled = false, isDark = isDark, highContrast = highContrast)
        )
        DynamicLegendChip(
            label = "Cursando",
            palette = dynamicCardPaletteFor(DynamicCourseStatus.AVAILABLE, isEnrolled = true, isDark = isDark, highContrast = highContrast)
        )
        DynamicLegendChip(
            label = "Disponível",
            palette = dynamicCardPaletteFor(DynamicCourseStatus.AVAILABLE, isEnrolled = false, isDark = isDark, highContrast = highContrast)
        )
        DynamicLegendChip(
            label = "Bloqueada",
            palette = dynamicCardPaletteFor(DynamicCourseStatus.LOCKED, isEnrolled = false, isDark = isDark, highContrast = highContrast)
        )
    }
}

@Composable
private fun DynamicLegendChip(
    label: String,
    palette: DynamicCardPalette
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = palette.container,
        border = BorderStroke(1.dp, palette.border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = palette.titleColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
internal fun DynamicCourseCard(
    course: DynamicCourseNode,
    status: DynamicCourseStatus,
    missingPrerequisitesText: String,
    isDark: Boolean,
    highContrast: Boolean,
    fontScaleMultiplier: Float,
    isEnrolled: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = dynamicCardPaletteFor(
        status = status,
        isEnrolled = isEnrolled,
        isDark = isDark,
        highContrast = highContrast
    )
    val statusDescription = when {
        status == DynamicCourseStatus.COMPLETED -> "Concluída. Toque para desmarcar"
        isEnrolled -> "Cursando neste semestre. Toque para marcar como concluída"
        status == DynamicCourseStatus.AVAILABLE -> "Disponível. Toque para marcar como concluída"
        else -> if (missingPrerequisitesText.isNotBlank()) "Bloqueada. Pré-requisitos pendentes: $missingPrerequisitesText" else "Bloqueada"
    }
    val electiveText = if (course.isElective) ", eletiva" else ""
    val a11yDescription =
        "${course.code}, ${course.name}, ${course.workloadHours} horas, ${course.period}º período$electiveText. $statusDescription"
    val clickActionLabel = when (status) {
        DynamicCourseStatus.COMPLETED -> "Desmarcar ${course.code}"
        DynamicCourseStatus.AVAILABLE -> "Marcar ${course.code} como concluída"
        DynamicCourseStatus.LOCKED -> "Ver pré-requisitos de ${course.code}"
    }

    val cardShape = RoundedCornerShape(14.dp)
    val sizeModifier = if (fontScaleMultiplier > 1.05f) {
        Modifier
            .width(176.dp)
            .heightIn(min = 76.dp)
    } else {
        Modifier
            .width(176.dp)
            .height(74.dp)
    }

    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
    val animatedContainer by animateColorAsState(
        targetValue = palette.container,
        animationSpec = CampusMotion.standardTween(reduceMotion),
        label = "DynamicCourseCardContainer"
    )
    val animatedBorder by animateColorAsState(
        targetValue = palette.border,
        animationSpec = CampusMotion.standardTween(reduceMotion),
        label = "DynamicCourseCardBorder"
    )

    Surface(
        modifier = modifier
            .then(sizeModifier)
            .minimumInteractiveComponentSize()
            .clip(cardShape)
            .clickable(onClickLabel = clickActionLabel, onClick = onClick)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = a11yDescription
                onClick(label = clickActionLabel) {
                    onClick()
                    true
                }
            },
        shape = cardShape,
        color = animatedContainer,
        border = BorderStroke(
            width = if (isEnrolled || status == DynamicCourseStatus.COMPLETED || highContrast) 1.5.dp else 1.dp,
            color = animatedBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 13.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                    )
                    Text(
                        text = course.code,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.accent,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (status == DynamicCourseStatus.LOCKED && !isEnrolled) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
                Text(
                    text = "${course.workloadHours}h",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Text(
                text = course.name,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.5.sp,
                    lineHeight = 15.5.sp
                ),
                fontWeight = FontWeight.SemiBold,
                color = palette.titleColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
