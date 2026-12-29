package br.ufop.campus.ui.curriculum

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.curriculum.UfopCourseOfficialLinks
import br.ufop.campus.core.curriculum.UfopLegacyReference
import br.ufop.campus.ui.designsystem.CampusAccordionChevronCapsule
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.DepartmentMathBlue
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation

internal fun formatLegacyReferencesCountPtBr(count: Int): String =
    if (count == 1) {
        "1 referência oficial para consulta"
    } else {
        "$count referências oficiais para consulta"
    }

private fun formatReferenceValidity(ref: UfopLegacyReference): String? {
    val fromLabel = ref.effectiveFromYear?.let { year ->
        "$year/${ref.effectiveFromSemester ?: 1}"
    }
    val untilLabel = ref.effectiveUntilYear?.let { year ->
        "$year/${ref.effectiveUntilSemester ?: 2}"
    }
    return when {
        fromLabel != null && untilLabel != null -> "Vigência: $fromLabel – $untilLabel"
        fromLabel != null -> "Vigência a partir de $fromLabel"
        untilLabel != null -> "Vigência até $untilLabel"
        else -> null
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CurriculumLegacyReferencesCard(
    references: List<UfopLegacyReference>,
    officialLinks: UfopCourseOfficialLinks?,
    initiallyExpanded: Boolean,
    isLegacyAlertContext: Boolean,
    isDark: Boolean,
    reduceMotion: Boolean,
    minTouchTarget: Dp,
    onOpenUrl: (String) -> Unit
) {
    var isExpanded by rememberSaveable(initiallyExpanded, references.firstOrNull()?.id) {
        mutableStateOf(initiallyExpanded)
    }
    val headerInteractionSource = remember { MutableInteractionSource() }
    val containerColor = if (isLegacyAlertContext) {
        StatusCancelledAmber.copy(alpha = 0.08f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (isLegacyAlertContext) {
        StatusCancelledAmber.copy(alpha = 0.36f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.CardShape,
        color = containerColor,
        border = if (isLegacyAlertContext) BorderStroke(1.dp, borderColor) else campusCardBorder(),
        shadowElevation = if (isLegacyAlertContext) 0.dp else campusCardElevation()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = minTouchTarget)
                    .semantics(mergeDescendants = true) {
                        stateDescription = if (isExpanded) "Expandido" else "Recolhido"
                    }
                    .clickable(
                        interactionSource = headerInteractionSource,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = if (isExpanded) "Recolher referências" else "Expandir referências"
                    ) { isExpanded = !isExpanded }
                    .padding(horizontal = CampusSpacing.Xs, vertical = CampusSpacing.Xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Matrizes anteriores e PPCs oficiais",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                    val subtitle = if (references.isNotEmpty()) {
                        formatLegacyReferencesCountPtBr(references.size)
                    } else {
                        "Links oficiais do curso na UFOP"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                CampusAccordionChevronCapsule(
                    expanded = isExpanded,
                    interactionSource = headerInteractionSource,
                    reduceMotion = reduceMotion
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = if (reduceMotion) EnterTransition.None else expandVertically() + fadeIn(),
                exit = if (reduceMotion) ExitTransition.None else shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    references.forEach { ref ->
                        LegacyReferenceItemRow(
                            reference = ref,
                            isDark = isDark,
                            minTouchTarget = minTouchTarget,
                            onOpenUrl = onOpenUrl
                        )
                    }

                    val matrixUrl = officialLinks?.officialMatrixUrl?.takeIf { it.isNotBlank() }
                    val driveUrl = officialLinks?.drivePdfUrl?.takeIf { it.isNotBlank() }
                    if (matrixUrl != null || driveUrl != null) {
                        val footerButtonColors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = campusAccentTextColor()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                        ) {
                            if (matrixUrl != null) {
                                FilledTonalButton(
                                    onClick = { onOpenUrl(matrixUrl) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = minTouchTarget),
                                    shape = CampusRadius.ChipShape,
                                    colors = footerButtonColors,
                                    border = campusCardBorder(),
                                    contentPadding = PaddingValues(horizontal = CampusSpacing.Md, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Portal oficial UFOP",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (driveUrl != null) {
                                FilledTonalButton(
                                    onClick = { onOpenUrl(driveUrl) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = minTouchTarget),
                                    shape = CampusRadius.ChipShape,
                                    colors = footerButtonColors,
                                    border = campusCardBorder(),
                                    contentPadding = PaddingValues(horizontal = CampusSpacing.Md, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "PDF matriz 2026/2",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LegacyReferenceItemRow(
    reference: UfopLegacyReference,
    isDark: Boolean,
    minTouchTarget: Dp,
    onOpenUrl: (String) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.ControlShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = campusCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CampusSpacing.Md),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(CampusSpacing.Xs)
            ) {
                Text(
                    text = reference.versionTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (reference.accessType.isNotBlank()) {
                    Surface(
                        shape = CampusRadius.ChipShape,
                        color = DepartmentMathBlue.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = reference.accessType,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accessibleTextColor(DepartmentMathBlue, isDark),
                            modifier = Modifier.padding(horizontal = CampusSpacing.Sm, vertical = 3.dp)
                        )
                    }
                }
            }

            if (reference.entryRuleSummary.isNotBlank()) {
                Text(
                    text = reference.entryRuleSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            formatReferenceValidity(reference)?.let { validity ->
                Text(
                    text = validity,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FilledTonalButton(
                onClick = { onOpenUrl(reference.url) },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = minTouchTarget),
                shape = CampusRadius.ChipShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = campusAccentTextColor()
                ),
                border = campusCardBorder(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Abrir oficial")
            }
        }
    }
}
