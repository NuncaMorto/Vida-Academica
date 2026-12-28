package br.ufop.campus.ui.disciplines

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.AbsenceHistoryEntry
import br.ufop.campus.core.ffi.CourseScheduleSlotItem
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.accessibleContentColorOn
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

@Composable
internal fun DisciplineAbsenceHistoryAccordion(
    absenceHistory: List<AbsenceHistoryEntry>,
    historySummaryText: String,
    accentColor: Color,
    accessibleAccent: Color,
    isDark: Boolean,
    expanded: Boolean,
    reduceMotion: Boolean,
    minTouchTarget: Dp,
    onToggle: () -> Unit
) {
    val historyPreview = absenceHistory.firstOrNull()?.let { latest ->
        val aulasLabel = if (latest.classWeight == 1) "1 aula" else "${latest.classWeight} aulas"
        val shortDate = formatCompactDayMonth(latest.sessionDate, latest.formattedDate)
        "Última: $shortDate ($aulasLabel)"
    } ?: "Nenhuma falta registrada"

    DisciplineAccordionCard(
        title = "Histórico de faltas",
        summaryPillText = historySummaryText,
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
            text = if (absenceHistory.isEmpty()) {
                "Nenhuma sessão marcada como falta ou cancelada"
            } else {
                "$historySummaryText em sessões de aula"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (absenceHistory.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(CampusCardRadius),
                color = MaterialTheme.colorScheme.surface,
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (scheduleSlots.size == 1) {
                    "1 horário na semana"
                } else {
                    "${scheduleSlots.size} horários na semana"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )

            FilledTonalButton(
                onClick = onToggleAddSlotForm,
                modifier = Modifier.defaultMinSize(minHeight = secondaryControlHeight),
                shape = RoundedCornerShape(22.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = accentColor.copy(alpha = 0.14f),
                    contentColor = accessibleAccent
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
                    color = if (showAddSlotForm) MaterialTheme.colorScheme.onSurfaceVariant else accessibleAccent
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
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = accentColor,
                fontWeight = FontWeight.Bold
            )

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
                    shape = RoundedCornerShape(22.dp),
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
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = accessibleContentColorOn(accentColor)
                    )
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
