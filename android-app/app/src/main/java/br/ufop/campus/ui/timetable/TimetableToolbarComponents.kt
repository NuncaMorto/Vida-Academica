package br.ufop.campus.ui.timetable

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.FriendScheduleInfo
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.ui.designsystem.CampusGroupedList
import br.ufop.campus.ui.designsystem.CampusLimits
import br.ufop.campus.ui.designsystem.CampusOverflowAction
import br.ufop.campus.ui.designsystem.CampusOverflowMenu
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSheetScaffold
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.campusTouchTargetSize
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder

internal fun buildTimetableOverflowActions(
    effectiveSemester: String,
    availableSemesters: List<String>,
    isLandscape: Boolean,
    isReducedMode: Boolean,
    showFullDayGrid: Boolean,
    onToggleLandscape: () -> Unit,
    onToggleReducedMode: () -> Unit,
    onToggleFullDayGrid: () -> Unit,
    onOpenSemesterSheet: () -> Unit
): List<CampusOverflowAction> = buildList {
    add(
        CampusOverflowAction(
            id = "timetable_orientation",
            label = if (isLandscape) "Orientação vertical" else "Orientação horizontal",
            icon = Icons.Outlined.ScreenRotation,
            contentDescription = if (isLandscape) {
                "Alternar grade para orientação vertical"
            } else {
                "Alternar grade para orientação horizontal"
            },
            onClick = onToggleLandscape
        )
    )
    add(
        CampusOverflowAction(
            id = "timetable_density",
            label = if (isReducedMode) "Densidade normal" else "Densidade compacta",
            icon = if (isReducedMode) Icons.Outlined.UnfoldMore else Icons.Outlined.UnfoldLess,
            contentDescription = if (isReducedMode) {
                "Alternar grade para densidade normal"
            } else {
                "Alternar grade para densidade compacta"
            },
            onClick = onToggleReducedMode
        )
    )
    add(
        CampusOverflowAction(
            id = "timetable_hours",
            label = if (showFullDayGrid) "Mostrar só meus horários" else "Grade completa (07:30–22:40)",
            icon = Icons.Outlined.Schedule,
            contentDescription = if (showFullDayGrid) {
                "Mostrar apenas horários matriculados"
            } else {
                "Mostrar faixa horária completa de 07:30 às 22:40"
            },
            onClick = onToggleFullDayGrid
        )
    )
    if (availableSemesters.size > 1) {
        add(
            CampusOverflowAction(
                id = "timetable_semester",
                label = "Semestre ($effectiveSemester)",
                icon = Icons.Outlined.DateRange,
                contentDescription = "Trocar semestre da grade. Atual: $effectiveSemester",
                onClick = onOpenSemesterSheet
            )
        )
    }
}

@Composable
internal fun TimetableTopBar(
    effectiveSemester: String,
    timetableSemester: String,
    activeFriend: FriendScheduleInfo?,
    studentProfile: StudentProfile,
    friendSchedules: List<FriendScheduleInfo>,
    availableSemesters: List<String>,
    selectedGradeLabel: String,
    isDark: Boolean,
    largeTouchTargets: Boolean,
    minTouchTarget: Dp,
    toolbarVisualHeight: Dp,
    isLandscape: Boolean,
    isReducedMode: Boolean,
    showFullDayGrid: Boolean,
    onSelectMyGrade: () -> Unit,
    onSelectFriend: (String) -> Unit,
    onRequestRemoveFriend: (FriendScheduleInfo) -> Unit,
    onImportFile: () -> Unit,
    onOpenImportTextDialog: () -> Unit,
    onOpenQrScanner: () -> Unit = {},
    onSelectSemester: (String) -> Unit,
    onShareGrade: () -> Unit,
    onToggleLandscape: () -> Unit,
    onToggleReducedMode: () -> Unit,
    onToggleFullDayGrid: () -> Unit,
    onDismiss: () -> Unit,
    isEmbedded: Boolean = false
) {
    var showSemesterSheet by rememberSaveable { mutableStateOf(false) }
    val resolvedTouchTarget = minTouchTarget.coerceAtLeast(CampusLimits.MinTouchTarget)

    val overflowActions = remember(
        effectiveSemester,
        availableSemesters,
        isLandscape,
        isReducedMode,
        showFullDayGrid
    ) {
        buildTimetableOverflowActions(
            effectiveSemester = effectiveSemester,
            availableSemesters = availableSemesters,
            isLandscape = isLandscape,
            isReducedMode = isReducedMode,
            showFullDayGrid = showFullDayGrid,
            onToggleLandscape = onToggleLandscape,
            onToggleReducedMode = onToggleReducedMode,
            onToggleFullDayGrid = onToggleFullDayGrid,
            onOpenSemesterSheet = { showSemesterSheet = true }
        )
    }

    // Barra superior com teto de 3 ações visíveis (seletor principal + compartilhar + menu overflow)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
    ) {
        if (!isEmbedded) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Grade de horários",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = buildTimetableHeaderSubtitle(
                            effectiveSemester = effectiveSemester,
                            timetableSemester = timetableSemester,
                            activeFriend = activeFriend
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (activeFriend != null) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (activeFriend != null) {
                            accessibleTextColor(MaterialTheme.colorScheme.primary, isDark)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(CampusSpacing.Sm))

                val closeVisualSize = if (largeTouchTargets) 48.dp else 36.dp
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(
                        minWidth = resolvedTouchTarget,
                        minHeight = resolvedTouchTarget
                    )
                ) {
                    Surface(
                        modifier = Modifier.size(closeVisualSize),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                        border = campusCardBorder()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Fechar grade de horários",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(if (largeTouchTargets) 22.dp else 18.dp)
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Ação 1: Seletor de grade (Minha grade / Amigos / Importar / QR)
            GradeSelectorDropdown(
                selectedGradeLabel = selectedGradeLabel,
                activeFriend = activeFriend,
                studentProfile = studentProfile,
                friendSchedules = friendSchedules,
                isDark = isDark,
                toolbarVisualHeight = toolbarVisualHeight,
                onSelectMyGrade = onSelectMyGrade,
                onSelectFriend = onSelectFriend,
                onRequestRemoveFriend = onRequestRemoveFriend,
                onImportFile = onImportFile,
                onOpenImportTextDialog = onOpenImportTextDialog,
                onOpenQrScanner = onOpenQrScanner,
                modifier = Modifier.weight(1f)
            )

            // Ação 2: Compartilhar grade (.ufopgrade / QR)
            val shareVisualSize = if (largeTouchTargets) resolvedTouchTarget else 40.dp
            IconButton(
                onClick = onShareGrade,
                modifier = Modifier.defaultMinSize(
                    minWidth = resolvedTouchTarget,
                    minHeight = resolvedTouchTarget
                )
            ) {
                Surface(
                    modifier = Modifier.size(shareVisualSize),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = campusCardBorder()
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Compartilhar grade",
                            modifier = Modifier.size(if (largeTouchTargets) 22.dp else 18.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Ação 3: Menu de overflow padronizado (orientação, densidade, faixa de horário, semestre)
            CampusOverflowMenu(
                actions = overflowActions,
                contentDescription = "Mais opções da grade"
            )
        }

        Spacer(modifier = Modifier.height(2.dp))
    }

    if (showSemesterSheet) {
        TimetableSemesterPickerSheet(
            effectiveSemester = effectiveSemester,
            availableSemesters = availableSemesters,
            onSelectSemester = { semester ->
                onSelectSemester(semester)
                showSemesterSheet = false
            },
            onDismiss = { showSemesterSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimetableSemesterPickerSheet(
    effectiveSemester: String,
    availableSemesters: List<String>,
    onSelectSemester: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val touchTarget = campusTouchTargetSize()

    CampusSheetScaffold(
        title = "Selecionar semestre",
        subtitle = "Escolha o período letivo da grade",
        onDismiss = onDismiss
    ) {
        CampusGroupedList(items = availableSemesters) { _, semesterOption ->
            val isSelected = semesterOption == effectiveSemester
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = touchTarget)
                    .clickable(role = Role.RadioButton) { onSelectSemester(semesterOption) }
                    .padding(horizontal = CampusSpacing.Lg, vertical = CampusSpacing.Md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = semesterOption,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Semestre ativo",
                        tint = campusAccentTextColor(),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun ExpressiveSelectorPill(
    label: String,
    isHighlighted: Boolean,
    leadingAvatarName: String? = null,
    leadingAvatarBase64: String? = null,
    leadingAvatarFilePath: String? = null,
    visualHeight: Dp = 36.dp,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = visualHeight),
        shape = CampusRadius.ChipShape,
        color = if (isHighlighted) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.70f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = campusCardBorder()
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = 10.dp,
                vertical = if (visualHeight >= 48.dp) 10.dp else 6.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!leadingAvatarName.isNullOrBlank()) {
                FriendAvatarBadge(
                    friendName = leadingAvatarName,
                    avatarBase64 = leadingAvatarBase64,
                    size = 20.dp,
                    avatarFilePath = leadingAvatarFilePath
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
