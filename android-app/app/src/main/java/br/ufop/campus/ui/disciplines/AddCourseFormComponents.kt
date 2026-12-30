package br.ufop.campus.ui.disciplines

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder

private val WORKLOAD_OPTIONS = listOf(30, 45, 60, 72, 90)

@Composable
internal fun AddCourseHeader(
    semester: String,
    @Suppress("UNUSED_PARAMETER") minTouchTarget: Dp,
    onDismiss: () -> Unit
) {
    val a11y = LocalCampusAccessibility.current.settings
    val closeVisualSize = if (a11y.largeTouchTargets) 44.dp else 36.dp

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "SEMESTRE $semester",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Nova disciplina",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
        }

        Surface(
            onClick = onDismiss,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(closeVisualSize)
                .semantics {
                    role = Role.Button
                    contentDescription = "Fechar cadastro de disciplina"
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
}

@Composable
internal fun AddCourseIdentityFields(
    name: String,
    professor: String,
    onNameChange: (String) -> Unit,
    onProfessorChange: (String) -> Unit
) {
    // Nome e Professor
    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Nome") },
        placeholder = { Text("Ex.: Engenharia de Software I") },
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddCourseWorkloadSection(
    selectedWorkloadHours: Int,
    @Suppress("UNUSED_PARAMETER") accentColor: Color,
    @Suppress("UNUSED_PARAMETER") accessibleAccent: Color,
    minTouchTarget: Dp,
    onSelectPresetWorkload: (Int) -> Unit
) {
    val themeAccent = campusAccentTextColor()
    // Carga horária (30h até 90h) com limite de faltas direto nos chips
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Carga horária",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WORKLOAD_OPTIONS.forEach { hours ->
                val isSelected = selectedWorkloadHours == hours
                val limit = (hours * 3) / 10
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectPresetWorkload(hours) },
                    modifier = Modifier.defaultMinSize(minHeight = minTouchTarget),
                    label = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = "${hours}h",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "$limit faltas",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    },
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
    }
}

@Composable
internal fun InlineErrorBanner(
    message: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CampusRadius.ControlShape,
        color = StatusAbsentRed.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, StatusAbsentRed.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = "Erro de horário",
                tint = StatusAbsentRed,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = StatusAbsentRed
            )
        }
    }
}
