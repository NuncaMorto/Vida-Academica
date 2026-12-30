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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.AssessmentItem
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder

internal fun formatDisciplineAssessmentsPreview(
    assessments: List<AssessmentItem>,
    completedCount: Int
): String {
    val nextPending = assessments
        .filterNot { it.completed }
        .sortedWith(
            compareBy<AssessmentItem>(
                { normalizeAssessmentDateInput(it.dueDate).ifBlank { "9999-99-99" } },
                { it.dueTime.ifBlank { "99:99" } },
                { it.title }
            )
        )
        .firstOrNull()

    return nextPending?.let { next ->
        val shortDate = formatCompactDayMonth(next.dueDate, "${next.dayNumber}/${next.monthShort}")
        val cleanTitle = next.title.trim()
        val headTitle = if (cleanTitle.length > 22) {
            cleanTitle.substringBefore(" — ").substringBefore(" - ").trim()
        } else {
            cleanTitle
        }
        val compactTitle = if (headTitle.length > 22) "${headTitle.take(21).trimEnd()}…" else headTitle
        "Próx: $compactTitle · $shortDate"
    } ?: if (assessments.isEmpty()) {
        "Nenhuma avaliação cadastrada"
    } else {
        "$completedCount de ${assessments.size} concluídas"
    }
}

@Composable
internal fun DisciplineAssessmentsAccordion(
    courseName: String,
    assessments: List<AssessmentItem>,
    completedCount: Int,
    assessmentsSummaryPill: String,
    accentColor: Color,
    accessibleAccent: Color,
    isDark: Boolean,
    expanded: Boolean,
    reduceMotion: Boolean,
    minTouchTarget: Dp,
    secondaryControlHeight: Dp,
    secondaryChipHeight: Dp,
    showAddForm: Boolean,
    newTitle: String,
    newKind: String,
    newDateText: String,
    newTimeText: String,
    isImportingSyllabus: Boolean,
    syllabusFeedbackMessage: String?,
    syllabusFeedbackTone: SyllabusFeedbackTone,
    onToggleExpanded: () -> Unit,
    onToggleAddForm: () -> Unit,
    onLaunchSyllabusPdf: () -> Unit,
    onDismissSyllabusFeedback: () -> Unit,
    onTitleChange: (String) -> Unit,
    onKindChange: (String) -> Unit,
    onDateChange: (String) -> Unit,
    onTimeChange: (String) -> Unit,
    onCancelAddForm: () -> Unit,
    onSaveAssessment: () -> Unit,
    onToggleAssessmentCompleted: (AssessmentItem) -> Unit,
    onSelectAssessment: (String) -> Unit
) {
    val assessmentsPreview = formatDisciplineAssessmentsPreview(assessments, completedCount)

    DisciplineAccordionCard(
        title = "Prazos e avaliações",
        summaryPillText = assessmentsSummaryPill,
        accentColor = accentColor,
        accessibleAccent = accessibleAccent,
        expanded = expanded,
        previewSubtitle = assessmentsPreview,
        reduceMotion = reduceMotion,
        minTouchTarget = minTouchTarget,
        grouped = true,
        onToggle = onToggleExpanded
    ) {
        val themeAccent = campusAccentTextColor()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$completedCount de ${assessments.size} concluídas",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )

            FilledTonalButton(
                onClick = onToggleAddForm,
                modifier = Modifier.defaultMinSize(minHeight = secondaryControlHeight),
                shape = CampusRadius.ControlShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = themeAccent
                )
            ) {
                Icon(
                    imageVector = if (showAddForm) Icons.Default.Close else Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (showAddForm) "Fechar" else "Adicionar prazo",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (showAddForm) MaterialTheme.colorScheme.onSurfaceVariant else themeAccent
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = onLaunchSyllabusPdf,
            enabled = !isImportingSyllabus,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = secondaryControlHeight),
            shape = CampusRadius.ControlShape,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            border = campusCardBorder(),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = themeAccent
            )
        ) {
            if (isImportingSyllabus) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = themeAccent
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isImportingSyllabus) {
                    "Importando Plano de Ensino..."
                } else {
                    "Importar Plano de Ensino (PDF)"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }

        syllabusFeedbackMessage?.let { feedback ->
            Spacer(modifier = Modifier.height(10.dp))
            val bannerColor = when (syllabusFeedbackTone) {
                SyllabusFeedbackTone.ERROR -> StatusAbsentRed
                SyllabusFeedbackTone.WARNING -> StatusCancelledAmber
                SyllabusFeedbackTone.SUCCESS -> StatusAttendingGreen
            }
            val bannerTextColor = accessibleTextColor(bannerColor, isDark)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CampusRadius.ControlShape,
                color = bannerColor.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = feedback,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = bannerTextColor,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 6.dp)
                    )
                    IconButton(
                        onClick = onDismissSyllabusFeedback,
                        modifier = Modifier.size(minTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Fechar aviso",
                            tint = bannerTextColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (showAddForm) {
            Spacer(modifier = Modifier.height(12.dp))
            DisciplineAddAssessmentFormCard(
                courseName = courseName,
                newTitle = newTitle,
                newKind = newKind,
                newDateText = newDateText,
                newTimeText = newTimeText,
                accentColor = accentColor,
                accessibleAccent = accessibleAccent,
                secondaryControlHeight = secondaryControlHeight,
                secondaryChipHeight = secondaryChipHeight,
                minTouchTarget = minTouchTarget,
                onTitleChange = onTitleChange,
                onKindChange = onKindChange,
                onDateChange = onDateChange,
                onTimeChange = onTimeChange,
                onCancel = onCancelAddForm,
                onSave = onSaveAssessment
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (assessments.isEmpty()) {
            Text(
                text = "Nenhuma avaliação cadastrada para esta disciplina.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                assessments.forEach { item ->
                    AssessmentRowCard(
                        item = item,
                        accentColor = accentColor,
                        isDark = isDark,
                        minTouchTarget = minTouchTarget,
                        onToggleCompleted = { onToggleAssessmentCompleted(item) },
                        onDelete = null,
                        onClick = { onSelectAssessment(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun DisciplineNotesAccordion(
    notesDraft: String,
    notesSummaryPill: String,
    hasUnsavedNotesChanges: Boolean,
    savedConfirmation: Boolean,
    accentColor: Color,
    accessibleAccent: Color,
    expanded: Boolean,
    reduceMotion: Boolean,
    minTouchTarget: Dp,
    secondaryControlHeight: Dp,
    onToggleExpanded: () -> Unit,
    onSaveClick: () -> Unit,
    onNotesChange: (String) -> Unit
) {
    val notesPreview = notesDraft.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() }
        ?: "Links, bibliografia e lembretes"

    DisciplineAccordionCard(
        title = "Anotações",
        summaryPillText = notesSummaryPill,
        accentColor = accentColor,
        accessibleAccent = accessibleAccent,
        expanded = expanded,
        previewSubtitle = notesPreview,
        reduceMotion = reduceMotion,
        minTouchTarget = minTouchTarget,
        grouped = true,
        onToggle = onToggleExpanded
    ) {
        val themeAccent = campusAccentTextColor()
        if (hasUnsavedNotesChanges || savedConfirmation) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilledTonalButton(
                    onClick = onSaveClick,
                    modifier = Modifier.defaultMinSize(minHeight = secondaryControlHeight),
                    shape = CampusRadius.ControlShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = themeAccent
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (hasUnsavedNotesChanges) "Salvar anotação" else "Salvo",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        OutlinedTextField(
            value = notesDraft,
            onValueChange = onNotesChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text("Adicione lembretes, tópicos de revisão ou observações da disciplina...")
            },
            minLines = 3,
            maxLines = 5,
            shape = CampusRadius.InputShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface
            ),
            textStyle = MaterialTheme.typography.bodyMedium
        )
    }
}
