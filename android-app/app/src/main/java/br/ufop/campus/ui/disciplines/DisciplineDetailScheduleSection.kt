package br.ufop.campus.ui.disciplines

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.AbsenceHistoryEntry
import br.ufop.campus.core.ffi.AttendanceStatus
import br.ufop.campus.core.ffi.CourseScheduleSlotItem
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder

private val ISO_DATE_DAY_MONTH_REGEX = Regex("^(\\d{4})-(\\d{2})-(\\d{2})")

internal fun formatCompactDayMonth(isoDate: String, fallback: String): String {
    val match = ISO_DATE_DAY_MONTH_REGEX.find(isoDate.trim())
    return if (match != null) {
        "${match.groupValues[3]}/${match.groupValues[2]}"
    } else {
        fallback
    }
}

internal fun formatAbsenceHistoryPreview(absenceHistory: List<AbsenceHistoryEntry>): String {
    val latest = absenceHistory.firstOrNull() ?: return "Nenhuma falta registrada"
    val shortDate = formatCompactDayMonth(latest.sessionDate, latest.formattedDate)
    val detailLabel = when {
        latest.status == AttendanceStatus.CANCELLED && latest.isExamDay -> "prova adiada"
        latest.status == AttendanceStatus.CANCELLED -> "cancelada"
        latest.isExamDay -> "prova"
        latest.classWeight == 1 -> "1 aula"
        else -> "${latest.classWeight} aulas"
    }
    return "Última: $shortDate ($detailLabel)"
}

internal fun formatAbsenceHistoryHeaderSummary(absenceHistory: List<AbsenceHistoryEntry>): String {
    if (absenceHistory.isEmpty()) return "0 reg."
    val absenceClasses = absenceHistory
        .filter { it.status == AttendanceStatus.ABSENT && !it.isExamDay }
        .sumOf { it.classWeight }
    val cancelledCount = absenceHistory.count { it.status == AttendanceStatus.CANCELLED && !it.isExamDay }
    val examCount = absenceHistory.count { it.isExamDay }
    val parts = buildList {
        if (absenceClasses > 0) add("${absenceClasses}f")
        if (cancelledCount > 0) add("$cancelledCount canc.")
        if (examCount > 0) add(if (examCount == 1) "1 prova" else "$examCount provas")
    }
    return parts.joinToString(" · ").ifEmpty { "${absenceHistory.size} reg." }
}

internal fun formatAbsenceHistoryExpandedSummary(absenceHistory: List<AbsenceHistoryEntry>): String {
    if (absenceHistory.isEmpty()) return "Nenhuma sessão marcada como falta ou cancelada"
    val absenceClasses = absenceHistory
        .filter { it.status == AttendanceStatus.ABSENT && !it.isExamDay }
        .sumOf { it.classWeight }
    val cancelledCount = absenceHistory.count { it.status == AttendanceStatus.CANCELLED && !it.isExamDay }
    val examCount = absenceHistory.count { it.isExamDay }
    val parts = buildList {
        if (absenceClasses > 0) {
            add(if (absenceClasses == 1) "1 falta" else "$absenceClasses faltas")
        }
        if (cancelledCount > 0) {
            add(if (cancelledCount == 1) "1 aula cancelada" else "$cancelledCount aulas canceladas")
        }
        if (examCount > 0) {
            add(if (examCount == 1) "1 prova" else "$examCount provas")
        }
    }
    val summary = parts.joinToString(" · ").ifEmpty { "${absenceHistory.size} registro(s)" }
    return "$summary em sessões de aula"
}

@Composable
internal fun DisciplineAbsenceHistoryAccordion(
    absenceHistory: List<AbsenceHistoryEntry>,
    @Suppress("UNUSED_PARAMETER") historySummaryText: String,
    accentColor: Color,
    accessibleAccent: Color,
    isDark: Boolean,
    expanded: Boolean,
    reduceMotion: Boolean,
    minTouchTarget: Dp,
    onToggle: () -> Unit
) {
    val historyPreview = formatAbsenceHistoryPreview(absenceHistory)
    val resolvedHeaderSummary = formatAbsenceHistoryHeaderSummary(absenceHistory)
    val resolvedExpandedSummary = formatAbsenceHistoryExpandedSummary(absenceHistory)

    DisciplineAccordionCard(
        title = "Histórico de faltas",
        summaryPillText = resolvedHeaderSummary,
        accentColor = accentColor,
        accessibleAccent = accessibleAccent,
        expanded = expanded,
        previewSubtitle = historyPreview,
        reduceMotion = reduceMotion,
        minTouchTarget = minTouchTarget,
        grouped = true,
        onToggle = onToggle
    ) {
        Text(
            text = resolvedExpandedSummary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (absenceHistory.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CampusRadius.ControlShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                border = campusCardBorder()
            ) {
                Text(
                    text = "Nenhuma falta ou aula cancelada foi registrada nas sessões de aula desta disciplina até o momento. As marcações feitas na Agenda aparecerão aqui.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                absenceHistory.forEach { entry ->
                    AbsenceHistoryRowCard(entry = entry, isDark = isDark)
                }
            }
        }
    }
}

@Composable
internal fun DisciplineScheduleSlotsAccordion(
    courseName: String,
    scheduleSlots: List<CourseScheduleSlotItem>,
    slotsSummaryPill: String,
    accentColor: Color,
    accessibleAccent: Color,
    expanded: Boolean,
    reduceMotion: Boolean,
    minTouchTarget: Dp,
    secondaryControlHeight: Dp,
    secondaryChipHeight: Dp,
    showAddSlotForm: Boolean,
    slotDraft: ScheduleSlotDraft,
    slotErrorMessage: String?,
    editingSlotId: String?,
    editSlotDraft: ScheduleSlotDraft,
    editSlotErrorMessage: String?,
    onToggleExpanded: () -> Unit,
    onToggleAddSlotForm: () -> Unit,
    onSlotDraftChange: (ScheduleSlotDraft) -> Unit,
    onCancelAddSlot: () -> Unit,
    onSaveAddSlot: () -> Unit,
    onToggleEditSlot: (CourseScheduleSlotItem) -> Unit,
    onEditSlotDraftChange: (ScheduleSlotDraft) -> Unit,
    onCancelEditSlot: () -> Unit,
    onSaveEditSlot: (CourseScheduleSlotItem) -> Unit,
    onDeleteSlot: (String) -> Unit
) {
    val slotsPreview = if (scheduleSlots.isEmpty()) {
        "Nenhum horário semanal cadastrado"
    } else {
        val sorted = scheduleSlots.sortedWith(compareBy({ it.dayOfWeek }, { it.startTime }))
        val times = sorted.take(2).joinToString(" · ") { "${it.dayLabel.take(3)} ${it.startTime}" }
        val room = sorted.first().room.trim().ifBlank { sorted.first().shortLocation.trim() }
        if (room.isNotBlank()) "$times · $room" else times
    }

    DisciplineAccordionCard(
        title = "Horários semanais",
        summaryPillText = slotsSummaryPill,
        accentColor = accentColor,
        accessibleAccent = accessibleAccent,
        expanded = expanded,
        previewSubtitle = slotsPreview,
        reduceMotion = reduceMotion,
        minTouchTarget = minTouchTarget,
        grouped = true,
        onToggle = onToggleExpanded
    ) {
        val themeAccent = campusAccentTextColor()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onToggleAddSlotForm,
                modifier = Modifier.defaultMinSize(minHeight = secondaryControlHeight),
                shape = CampusRadius.ControlShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = themeAccent
                )
            ) {
                Icon(
                    imageVector = if (showAddSlotForm) Icons.Default.Close else Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (showAddSlotForm) "Fechar" else "Adicionar horário",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (showAddSlotForm) MaterialTheme.colorScheme.onSurfaceVariant else themeAccent
                )
            }
        }

        if (showAddSlotForm) {
            Spacer(modifier = Modifier.height(12.dp))
            InlineSlotEditorCard(
                title = "Novo horário para $courseName",
                saveButtonLabel = "Salvar horário",
                draft = slotDraft,
                errorMessage = slotErrorMessage,
                accentColor = accentColor,
                secondaryControlHeight = secondaryControlHeight,
                secondaryChipHeight = secondaryChipHeight,
                onDraftChange = onSlotDraftChange,
                onCancel = onCancelAddSlot,
                onSave = onSaveAddSlot
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (scheduleSlots.isEmpty()) {
            Text(
                text = "Nenhum horário semanal cadastrado para esta disciplina.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                scheduleSlots.forEach { slot ->
                    val isEditingThisSlot = editingSlotId == slot.slotId
                    ScheduleSlotRowCard(
                        slot = slot,
                        accentColor = accentColor,
                        accessibleAccent = accessibleAccent,
                        isEditing = isEditingThisSlot,
                        minTouchTarget = minTouchTarget,
                        onEdit = { onToggleEditSlot(slot) },
                        onDelete = { onDeleteSlot(slot.slotId) }
                    )

                    if (isEditingThisSlot) {
                        InlineSlotEditorCard(
                            title = "Editar horário (${slot.dayLabel} ${slot.startTime}–${slot.endTime})",
                            saveButtonLabel = "Salvar alterações",
                            draft = editSlotDraft,
                            errorMessage = editSlotErrorMessage,
                            accentColor = accentColor,
                            secondaryControlHeight = secondaryControlHeight,
                            secondaryChipHeight = secondaryChipHeight,
                            onDraftChange = onEditSlotDraftChange,
                            onCancel = onCancelEditSlot,
                            onSave = { onSaveEditSlot(slot) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineSlotEditorCard(
    title: String,
    saveButtonLabel: String,
    draft: ScheduleSlotDraft,
    errorMessage: String?,
    accentColor: Color,
    secondaryControlHeight: Dp,
    secondaryChipHeight: Dp,
    onDraftChange: (ScheduleSlotDraft) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }

            DetailScheduleSlotEditorFields(
                draft = draft,
                accentColor = accentColor,
                chipMinHeight = secondaryChipHeight,
                onDraftChange = onDraftChange
            )

            if (errorMessage != null) {
                InlineErrorBanner(message = errorMessage)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.defaultMinSize(minHeight = secondaryControlHeight),
                    shape = CampusRadius.ControlShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Text("Cancelar")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onSave,
                    modifier = Modifier.defaultMinSize(minHeight = secondaryControlHeight),
                    shape = CampusRadius.ControlShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(saveButtonLabel)
                }
            }
        }
    }
}
