package br.ufop.campus.ui.activities

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.AssessmentWithCourse
import br.ufop.campus.core.ffi.DisciplineSummaryCard
import br.ufop.campus.core.ffi.extractDepartmentAcronym
import br.ufop.campus.core.ffi.formatAcademicAssessmentTitle
import br.ufop.campus.ui.components.CampusDatePickerField
import br.ufop.campus.ui.components.CampusTimePickerField
import br.ufop.campus.ui.components.defaultTodayIsoDate
import br.ufop.campus.ui.components.formatIsoToBrDate
import br.ufop.campus.ui.designsystem.CampusFilterChip
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.SyncDialogSystemBars
import br.ufop.campus.ui.designsystem.campusTouchTargetSize
import br.ufop.campus.ui.designsystem.rememberAnimatedSheetDismiss
import br.ufop.campus.ui.disciplines.normalizeAssessmentDateInput
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleContentColorOn
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.parseHexColor
import br.ufop.campus.ui.theme.tabularNums

private val ASSESSMENT_KIND_OPTIONS = listOf(
    "Prova",
    "Trabalho",
    "Seminário",
    "Lista",
    "Relatório",
    "Projeto",
    "Exame"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AssessmentDetailBottomSheet(
    entry: AssessmentWithCourse,
    disciplines: List<DisciplineSummaryCard>,
    onDismiss: () -> Unit,
    onToggleCompleted: (completed: Boolean) -> Unit,
    onSaveEdit: (courseId: String, title: String, kind: String, dueDate: String, dueTime: String, completed: Boolean) -> Unit,
    onDelete: () -> Unit,
    onOpenDiscipline: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isDark = LocalCampusThemeController.current.isDark
    val a11y = LocalCampusAccessibility.current.settings
    val animatedDismiss = rememberAnimatedSheetDismiss(
        sheetState = sheetState,
        reduceMotion = a11y.reduceMotion,
        onDismiss = onDismiss
    )
    val minTouchTarget = campusTouchTargetSize()
    val closeVisualSize = if (a11y.largeTouchTargets) 44.dp else 36.dp
    val item = entry.assessment

    var isEditing by remember(item.id) { mutableStateOf(false) }
    var editCourseId by remember(item.id, item.courseId) { mutableStateOf(item.courseId) }
    var editTitle by remember(item.id, item.title) { mutableStateOf(item.title) }
    var editKind by remember(item.id, item.kind) { mutableStateOf(item.kind) }
    var editDueDate by remember(item.id, item.dueDate) {
        mutableStateOf(normalizeAssessmentDateInput(item.dueDate).ifBlank { defaultTodayIsoDate() })
    }
    var editDueTime by remember(item.id, item.dueTime) { mutableStateOf(item.dueTime) }
    var editCompleted by remember(item.id, item.completed) { mutableStateOf(item.completed) }
    var showTitleError by remember(item.id) { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember(item.id) { mutableStateOf(false) }

    val selectedCourse = remember(editCourseId, disciplines) {
        disciplines.find { it.courseId == editCourseId }
    }
    val headerAccentColor = parseHexColor(
        if (isEditing && selectedCourse != null) selectedCourse.colorHex else entry.colorHex
    )
    val rawCourseName = if (isEditing && selectedCourse != null) selectedCourse.name else entry.courseName
    val rawDeptAcronym = extractDepartmentAcronym(
        if (isEditing && selectedCourse != null) selectedCourse.departmentName else entry.departmentName
    )
    val headerCourseLabel = if (rawDeptAcronym.isNotEmpty()) {
        "$rawCourseName · $rawDeptAcronym"
    } else {
        rawCourseName
    }

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            shape = CampusRadius.CardShape,
            title = {
                Text(
                    text = "Excluir avaliação?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Deseja excluir \"${item.title}\"? Você poderá desfazer essa ação logo em seguida.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirmDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = minTouchTarget)
                ) {
                    Text(
                        text = "Cancelar",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDelete()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = minTouchTarget),
                    shape = CampusRadius.ControlShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusAbsentRed,
                        contentColor = accessibleContentColorOn(StatusAbsentRed)
                    )
                ) {
                    Text("Excluir")
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.statusBarsPadding(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = CampusRadius.SheetTopShape
    ) {
        SyncDialogSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = CampusSpacing.Xxl, end = CampusSpacing.Xxl, top = 6.dp)
                .navigationBarsPadding()
                .padding(bottom = CampusSpacing.Xxl)
        ) {
            // Header: ponto 6.dp da disciplina + Título + Botão Fechar (>= 48.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(headerAccentColor)
                        )
                        Text(
                            text = headerCourseLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isEditing) "Editar avaliação" else formatAcademicAssessmentTitle(item.title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                }

                Spacer(modifier = Modifier.width(CampusSpacing.Md))

                Surface(
                    onClick = animatedDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(closeVisualSize)
                        .semantics {
                            role = Role.Button
                            contentDescription = "Fechar"
                        },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    border = if (a11y.highContrastMode) campusCardBorder(1.5.dp) else null
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(CampusSpacing.Lg))

            AnimatedContent(
                targetState = isEditing,
                transitionSpec = { CampusMotion.crossfadeTransform(a11y.reduceMotion) },
                label = "AssessmentDetailMode"
            ) { editingMode ->
                if (!editingMode) {
                    val accessibleGreen = remember(isDark) {
                        accessibleTextColor(StatusAttendingGreen, isDark)
                    }
                    val accessibleRed = remember(isDark) {
                        accessibleTextColor(StatusAbsentRed, isDark)
                    }
                    val themeAccent = campusAccentTextColor()
                    val isCompleted = item.completed
                    val isOverdue = remember(item.dueDate, isCompleted) {
                        !isCompleted && overdueDaysFor(item.dueDate) != null
                    }
                    val secondaryButtonHeight = if (a11y.largeTouchTargets) minTouchTarget else 44.dp
                    val primaryButtonHeight = if (a11y.largeTouchTargets) minTouchTarget else 48.dp

                    Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)) {
                        // Resumo limpo (Opção A): zero linhas divisórias 1px internas
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = CampusRadius.CardShape,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            border = campusCardBorder()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(CampusSpacing.Lg),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Data (sinal único de atraso: apenas a data em vermelho)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Event,
                                        contentDescription = null,
                                        tint = if (isOverdue) {
                                            accessibleRed
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = formatIsoToBrDate(item.dueDate),
                                        style = MaterialTheme.typography.bodyMedium.tabularNums(),
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isOverdue) {
                                            accessibleRed
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }

                                // Horário
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (item.dueTime.isNotBlank()) {
                                            item.dueTime
                                        } else {
                                            "Horário não informado"
                                        },
                                        style = MaterialTheme.typography.bodyMedium.tabularNums(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                // Tipo e status em texto limpo sem excesso de pílulas
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isCompleted) {
                                            Icons.Outlined.CheckCircle
                                        } else {
                                            Icons.Outlined.RadioButtonUnchecked
                                        },
                                        contentDescription = null,
                                        tint = if (isCompleted) {
                                            accessibleGreen
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = buildString {
                                            if (item.kind.isNotBlank()) {
                                                append(item.kind)
                                                append(" · ")
                                            }
                                            append(if (isCompleted) "Concluída" else "Pendente")
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isCompleted) {
                                            accessibleGreen
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }

                        // Link Ver disciplina (limpo, sem divisória 1px)
                        if (onOpenDiscipline != null) {
                            Surface(
                                onClick = onOpenDiscipline,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .defaultMinSize(minHeight = minTouchTarget)
                                    .semantics { role = Role.Button },
                                shape = CampusRadius.ControlShape,
                                color = MaterialTheme.colorScheme.surface,
                                border = campusCardBorder()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = CampusSpacing.Lg, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                                        contentDescription = null,
                                        tint = themeAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Ver disciplina",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = themeAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = themeAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        // Ações secundárias (radius 12.dp): Editar + Excluir
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    editCourseId = item.courseId
                                    editTitle = item.title
                                    editKind = item.kind
                                    editDueDate = normalizeAssessmentDateInput(item.dueDate)
                                        .ifBlank { defaultTodayIsoDate() }
                                    editDueTime = item.dueTime
                                    editCompleted = item.completed
                                    showTitleError = false
                                    isEditing = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .defaultMinSize(minHeight = secondaryButtonHeight),
                                shape = CampusRadius.ControlShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Editar",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            FilledTonalButton(
                                onClick = { showDeleteConfirmDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .defaultMinSize(minHeight = secondaryButtonHeight),
                                shape = CampusRadius.ControlShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    contentColor = accessibleRed
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = null,
                                    tint = accessibleRed,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Excluir",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accessibleRed,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        // CTA primário na cor do tema ativo (radius 12.dp)
                        Button(
                            onClick = {
                                onToggleCompleted(!isCompleted)
                                animatedDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .defaultMinSize(minHeight = primaryButtonHeight),
                            shape = CampusRadius.ControlShape,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text(
                                text = if (isCompleted) "Reabrir atividade" else "Marcar como concluída",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)) {
                        OutlinedTextField(
                            value = editTitle,
                            onValueChange = {
                                editTitle = it
                                if (it.isNotBlank()) showTitleError = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Título da avaliação") },
                            placeholder = { Text("Ex.: Prova 1 de Cálculo") },
                            isError = showTitleError,
                            supportingText = if (showTitleError) {
                                { Text("Informe o título da avaliação.") }
                            } else {
                                null
                            },
                            singleLine = true,
                            shape = CampusRadius.InputShape
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Tipo",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
                                verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                            ) {
                                ASSESSMENT_KIND_OPTIONS.forEach { option ->
                                    val selected = editKind.equals(option, ignoreCase = true)
                                    CampusFilterChip(
                                        label = option,
                                        selected = selected,
                                        onClick = { editKind = option }
                                    )
                                }
                            }
                        }

                        if (disciplines.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Disciplina",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                                ) {
                                    disciplines.forEach { course ->
                                        val isSelected = editCourseId == course.courseId
                                        val courseColor = parseHexColor(course.colorHex)
                                        CampusFilterChip(
                                            label = course.name,
                                            selected = isSelected,
                                            onClick = { editCourseId = course.courseId },
                                            leadingIcon = {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(courseColor)
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        CampusDatePickerField(
                            label = "Data",
                            isoDate = editDueDate,
                            onIsoDateSelected = { editDueDate = it },
                            minHeight = minTouchTarget
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            CampusTimePickerField(
                                label = "Horário (opcional)",
                                time24h = editDueTime,
                                onTimeSelected = { editDueTime = it },
                                minHeight = minTouchTarget
                            )
                            if (editDueTime.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = { editDueTime = "" },
                                        modifier = Modifier.defaultMinSize(minHeight = minTouchTarget)
                                    ) {
                                        Text(
                                            text = "Limpar horário",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            onClick = { editCompleted = !editCompleted },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = minTouchTarget),
                            shape = CampusRadius.ControlShape,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = CampusSpacing.Lg, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Marcar como concluída",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Switch(
                                    checked = editCompleted,
                                    onCheckedChange = { editCompleted = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                                        checkedBorderColor = MaterialTheme.colorScheme.primary,
                                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        uncheckedTrackColor = if (isDark) {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)
                                        },
                                        uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                    )
                                )
                            }
                        }

                        val useStackedEditActions = LocalConfiguration.current.fontScale >= 1.25f
                        val cancelEditButton: @Composable (Modifier) -> Unit = { buttonModifier ->
                            OutlinedButton(
                                onClick = {
                                    isEditing = false
                                    showTitleError = false
                                },
                                modifier = buttonModifier
                                    .minimumInteractiveComponentSize()
                                    .defaultMinSize(minHeight = minTouchTarget),
                                shape = CampusRadius.ControlShape,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Text(
                                    text = "Cancelar",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        val saveEditButton: @Composable (Modifier) -> Unit = { buttonModifier ->
                            Button(
                                onClick = {
                                    val cleanTitle = editTitle.trim()
                                    if (cleanTitle.isEmpty()) {
                                        showTitleError = true
                                        return@Button
                                    }
                                    val normalizedDate = normalizeAssessmentDateInput(editDueDate)
                                    val cleanTime = editDueTime.trim()
                                    onSaveEdit(
                                        editCourseId,
                                        cleanTitle,
                                        editKind.trim().ifBlank { "Avaliação" },
                                        normalizedDate,
                                        cleanTime,
                                        editCompleted
                                    )
                                    isEditing = false
                                },
                                modifier = buttonModifier
                                    .minimumInteractiveComponentSize()
                                    .defaultMinSize(minHeight = minTouchTarget),
                                shape = CampusRadius.ControlShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Text(
                                    text = "Salvar alterações",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (useStackedEditActions) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md, Alignment.End),
                                verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                            ) {
                                cancelEditButton(Modifier)
                                saveEditButton(Modifier)
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
                            ) {
                                cancelEditButton(Modifier.weight(1f))
                                saveEditButton(Modifier.weight(1.35f))
                            }
                        }
                    }
                }
            }
        }
    }
}
