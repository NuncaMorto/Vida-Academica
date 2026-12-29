package br.ufop.campus.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.ufop.campus.core.ffi.TranscriptCourseEntry
import br.ufop.campus.core.ffi.stripLeadingCourseCodePrefix
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.tabularNums

internal fun formatTranscriptCourseGrade(grade: Double?, isCreHidden: Boolean): String = when {
    isCreHidden -> "••"
    grade != null -> formatScore(grade, 1)
    else -> "--"
}

@Composable
internal fun TranscriptCourseRow(
    entry: TranscriptCourseEntry,
    isCreHidden: Boolean = false,
    onClick: () -> Unit
) {
    val isDark = LocalCampusThemeController.current.isDark
    val surfaceColor = MaterialTheme.colorScheme.surface
    val minTouchTarget = campusMinTouchTarget()
    val (statusBg, statusFg) = when (entry.status.uppercase()) {
        "AP", "AE", "DE", "DJ" -> StatusAttendingGreen.copy(alpha = 0.14f) to accessibleTextColor(StatusAttendingGreen, isDark, surfaceColor)
        "CS" -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        "RN", "RF", "NF" -> StatusAbsentRed.copy(alpha = 0.14f) to accessibleTextColor(StatusAbsentRed, isDark, surfaceColor)
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minTouchTarget),
        shape = CampusRadius.ControlShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = campusCardBorder()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CampusSpacing.Md, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(CampusSpacing.Xs)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (entry.code.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = entry.code,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusBg
                    ) {
                        Text(
                            text = entry.status,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    Text(
                        text = "${entry.workloadHours}h",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val cleanCourseTitle = remember(entry.name, entry.code) {
                    stripLeadingCourseCodePrefix(entry.name, entry.code)
                }
                Text(
                    text = cleanCourseTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val profPrefix = if (entry.professor.isNotBlank()) "${entry.professor} · " else ""
                Text(
                    text = "$profPrefix${entry.absences} faltas",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = campusCardBorder()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = CampusSpacing.Md, vertical = CampusSpacing.Sm),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Nota",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatTranscriptCourseGrade(entry.grade, isCreHidden),
                        style = MaterialTheme.typography.titleMedium.tabularNums(),
                        fontWeight = FontWeight.Bold,
                        color = if (!isCreHidden && entry.grade != null) {
                            accessibleTextColor(
                                if (entry.grade >= 6.0) StatusAttendingGreen else StatusAbsentRed,
                                isDark,
                                surfaceColor
                            )
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}
@Composable
internal fun TranscriptGradeSimulatorDialog(
    entry: TranscriptCourseEntry,
    onDismiss: () -> Unit,
    onSave: (Double?, Int) -> Unit
) {
    val isDark = LocalCampusThemeController.current.isDark
    val minTouchTarget = campusMinTouchTarget()
    var gradeText by remember(entry) {
        mutableStateOf(entry.grade?.let { formatScore(it, 1) } ?: "")
    }
    var absences by remember(entry) { mutableIntStateOf(entry.absences.coerceAtLeast(0)) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "SIMULADOR DE NOTA & FALTAS · ${entry.semester}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val cleanSimulatorName = remember(entry.name, entry.code) {
                    stripLeadingCourseCodePrefix(entry.name, entry.code)
                }
                Text(
                    text = if (entry.code.isNotBlank()) "${entry.code} — $cleanSimulatorName" else cleanSimulatorName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)) {
                Text(
                    text = "Carga horária: ${entry.workloadHours}h · Status atual: ${entry.status}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = gradeText,
                    onValueChange = {
                        gradeText = it
                        validationError = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nota (0.0 a 10.0)") },
                    placeholder = { Text("Ex.: 7.5 (ou vazio para sem nota)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    trailingIcon = {
                        if (gradeText.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    gradeText = ""
                                    validationError = null
                                },
                                modifier = Modifier.size(minTouchTarget)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Limpar nota"
                                )
                            }
                        }
                    },
                    shape = CampusRadius.ControlShape
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("6.0", "7.5", "8.5", "10.0").forEach { preset ->
                        FilterChip(
                            selected = gradeText.replace(",", ".") == preset,
                            onClick = {
                                gradeText = preset
                                validationError = null
                            },
                            label = { Text(preset, maxLines = 1, softWrap = false) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = minTouchTarget),
                            shape = CampusRadius.ControlShape
                        )
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CampusRadius.ControlShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = CampusSpacing.Md, vertical = CampusSpacing.Sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Faltas registradas",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Ajuste para o semestre",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                        ) {
                            FilledTonalIconButton(
                                onClick = { if (absences > 0) absences -= 1 },
                                enabled = absences > 0,
                                modifier = Modifier.size(minTouchTarget)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Remove,
                                    contentDescription = "Diminuir faltas",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = "$absences",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            FilledTonalIconButton(
                                onClick = { absences += 1 },
                                modifier = Modifier.size(minTouchTarget)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Aumentar faltas",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = accessibleTextColor(StatusAbsentRed, isDark, MaterialTheme.colorScheme.surface)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = gradeText.trim()
                    if (trimmed.isEmpty()) {
                        onSave(null, absences)
                    } else {
                        val parsed = trimmed.replace(",", ".").toDoubleOrNull()
                        if (parsed == null || !parsed.isFinite() || parsed < 0.0 || parsed > 10.0) {
                            validationError = "Informe uma nota válida entre 0.0 e 10.0."
                        } else {
                            onSave(parsed, absences)
                        }
                    }
                },
                modifier = Modifier.heightIn(min = minTouchTarget),
                shape = RoundedCornerShape(22.dp)
            ) {
                Text("Aplicar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = minTouchTarget),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Text("Cancelar")
            }
        }
    )
}
