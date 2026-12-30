package br.ufop.campus.ui.disciplines

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.components.CampusDatePickerField
import br.ufop.campus.ui.components.CampusTimePickerField
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.accessibleContentColorOn
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DisciplineEditCourseDialog(
    name: String,
    professor: String,
    workloadText: String,
    parsedWorkload: Int?,
    @Suppress("UNUSED_PARAMETER") accentColor: Color,
    @Suppress("UNUSED_PARAMETER") accessibleAccent: Color,
    chipMinHeight: Dp,
    minTouchTarget: Dp,
    onNameChange: (String) -> Unit,
    onProfessorChange: (String) -> Unit,
    onWorkloadTextChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    val themeAccent = campusAccentTextColor()
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CampusRadius.CardShape,
        title = {
            Text(
                text = "Editar disciplina",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = onNameChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nome da disciplina") },
                    singleLine = true,
                    shape = CampusRadius.InputShape
                )
                OutlinedTextField(
                    value = professor,
                    onValueChange = onProfessorChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Professor(a)") },
                    placeholder = { Text("Opcional · deixe em branco para preencher depois") },
                    singleLine = true,
                    shape = CampusRadius.InputShape
                )
                Text(
                    text = "Carga horária (h)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EDIT_WORKLOAD_PRESETS.forEach { preset ->
                        val isSelected = parsedWorkload == preset
                        FilterChip(
                            selected = isSelected,
                            onClick = { onWorkloadTextChange(preset.toString()) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = chipMinHeight),
                            label = { Text("${preset}h") },
                            shape = CampusRadius.ControlShape,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurface,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = themeAccent
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f),
                                selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = workloadText,
                    onValueChange = { raw ->
                        onWorkloadTextChange(raw.filter { it.isDigit() }.take(3))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Carga horária personalizada") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = CampusRadius.InputShape
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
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
                onClick = onSave,
                enabled = name.isNotBlank() && parsedWorkload != null,
                modifier = Modifier.defaultMinSize(minHeight = minTouchTarget),
                shape = CampusRadius.ControlShape
            ) {
                Text("Salvar")
            }
        }
    )
}

@Composable
internal fun DisciplineEditAbsencesDialog(
    courseName: String,
    currentAbsences: Int,
    maxAbsences: Int,
    absencesInputDraft: String,
    @Suppress("UNUSED_PARAMETER") accentColor: Color,
    @Suppress("UNUSED_PARAMETER") accessibleAccent: Color,
    minTouchTarget: Dp,
    onDraftChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit
) {
    val themeAccent = campusAccentTextColor()
    val parsedDraft = absencesInputDraft.toIntOrNull()?.coerceAtLeast(0)
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CampusRadius.CardShape,
        title = {
            Text(
                text = "Editar total de faltas",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "$courseName · limite de $maxAbsences faltas",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            val next = ((parsedDraft ?: currentAbsences) - 1).coerceAtLeast(0)
                            onDraftChange(next.toString())
                        },
                        enabled = (parsedDraft ?: currentAbsences) > 0,
                        modifier = Modifier.size(minTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "Diminuir falta"
                        )
                    }

                    OutlinedTextField(
                        value = absencesInputDraft,
                        onValueChange = { raw ->
                            onDraftChange(raw.filter { it.isDigit() }.take(3))
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text("Total de faltas") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = CampusRadius.InputShape
                    )

                    FilledTonalIconButton(
                        onClick = {
                            val next = ((parsedDraft ?: currentAbsences) + 1).coerceAtMost(999)
                            onDraftChange(next.toString())
                        },
                        modifier = Modifier.size(minTouchTarget),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = themeAccent
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Adicionar falta"
                        )
                    }
                }

                Text(
                    text = "O ajuste manual é somado ou descontado sem apagar seu histórico de marcações na Agenda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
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
                onClick = { onApply(parsedDraft ?: currentAbsences) },
                enabled = parsedDraft != null,
                modifier = Modifier.defaultMinSize(minHeight = minTouchTarget),
                shape = CampusRadius.ControlShape
            ) {
                Text("Aplicar")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DisciplineAddAssessmentFormCard(
    courseName: String,
    newTitle: String,
    newKind: String,
    newDateText: String,
    newTimeText: String,
    @Suppress("UNUSED_PARAMETER") accentColor: Color,
    @Suppress("UNUSED_PARAMETER") accessibleAccent: Color,
    secondaryControlHeight: Dp,
    secondaryChipHeight: Dp,
    minTouchTarget: Dp,
    onTitleChange: (String) -> Unit,
    onKindChange: (String) -> Unit,
    onDateChange: (String) -> Unit,
    onTimeChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    val themeAccent = campusAccentTextColor()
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
            Text(
                text = "Novo prazo em $courseName",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = newTitle,
                onValueChange = onTitleChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Título da avaliação ou entrega") },
                placeholder = { Text("Ex.: Lista 3 de Exercícios") },
                singleLine = true,
                shape = CampusRadius.InputShape
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Prova", "Trabalho", "Seminário").forEach { kindOption ->
                    val selected = newKind == kindOption
                    FilterChip(
                        selected = selected,
                        onClick = { onKindChange(kindOption) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = secondaryChipHeight),
                        label = { Text(kindOption) },
                        shape = CampusRadius.ControlShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = themeAccent
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f),
                            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        )
                    )
                }
            }

            CampusDatePickerField(
                label = "Data da entrega/avaliação",
                isoDate = newDateText,
                onIsoDateSelected = onDateChange,
                minHeight = minTouchTarget
            )

            CampusTimePickerField(
                label = "Horário (opcional)",
                time24h = newTimeText,
                onTimeSelected = onTimeChange,
                minHeight = minTouchTarget
            )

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
                    enabled = newTitle.isNotBlank(),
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
                    Text("Salvar prazo")
                }
            }
        }
    }
}

@Composable
internal fun DisciplineDeleteCourseSection(
    courseName: String,
    confirmDeleteCourse: Boolean,
    accessibleDeleteRed: Color,
    secondaryControlHeight: Dp,
    minTouchTarget: Dp,
    onRequestConfirm: () -> Unit,
    onCancelConfirm: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    if (!confirmDeleteCourse) {
        OutlinedButton(
            onClick = onRequestConfirm,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = secondaryControlHeight),
            shape = CampusRadius.ControlShape,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            border = BorderStroke(1.dp, StatusAbsentRed.copy(alpha = 0.50f)),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = accessibleDeleteRed
            )
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Remover disciplina",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    } else {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CampusRadius.CardShape,
            color = StatusAbsentRed.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, StatusAbsentRed.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Remover $courseName?",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = StatusAbsentRed
                )
                Text(
                    text = "Esta ação exclui a disciplina, seus horários semanais e avaliações vinculadas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onCancelConfirm,
                        modifier = Modifier.defaultMinSize(minHeight = minTouchTarget),
                        shape = CampusRadius.ControlShape,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Text("Cancelar")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onConfirmDelete,
                        modifier = Modifier.defaultMinSize(minHeight = minTouchTarget),
                        shape = CampusRadius.ControlShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StatusAbsentRed,
                            contentColor = accessibleContentColorOn(StatusAbsentRed)
                        )
                    ) {
                        Text("Confirmar remoção")
                    }
                }
            }
        }
    }
}
