package br.ufop.campus.ui.disciplines

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.DepartmentColorOption
import br.ufop.campus.core.ffi.extractDepartmentAcronym
import br.ufop.campus.ui.designsystem.CampusFilterBar
import br.ufop.campus.ui.designsystem.CampusFilterChip
import br.ufop.campus.ui.designsystem.CampusLimits
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSheetScaffold
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.campusTouchTargetSize
import br.ufop.campus.ui.theme.parseHexColor

/**
 * Conta quantos filtros ativos fogem do padrão (departamento específico e/ou semestre não-padrão).
 */
internal fun countActiveDisciplineFilters(
    selectedDepartmentId: String?,
    selectedSemester: String,
    defaultSemester: String?
): Int {
    var count = 0
    if (!selectedDepartmentId.isNullOrBlank()) count += 1
    if (!defaultSemester.isNullOrBlank() && selectedSemester != defaultSemester) count += 1
    return count
}

internal fun formatDisciplineFiltersChipLabel(activeCount: Int): String =
    if (activeCount > 0) "Filtros ($activeCount)" else "Filtros"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DisciplinesFilterBottomSheet(
    selectedDepartmentId: String?,
    departments: List<DepartmentColorOption>,
    selectedSemester: String,
    availableSemesters: List<String>,
    layoutMode: String,
    onSelectDepartment: (String?) -> Unit,
    onSelectSemester: (String) -> Unit,
    onSelectLayoutMode: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val defaultSemester = availableSemesters.firstOrNull()
    val activeFilterCount = countActiveDisciplineFilters(
        selectedDepartmentId = selectedDepartmentId,
        selectedSemester = selectedSemester,
        defaultSemester = defaultSemester
    )
    val touchTarget = campusTouchTargetSize()

    CampusSheetScaffold(
        title = "Filtros e exibição",
        subtitle = null,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Lg)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)) {
                Text(
                    text = "Departamento",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CampusFilterBar {
                    CampusFilterChip(
                        label = "Todos",
                        selected = selectedDepartmentId == null,
                        onClick = { onSelectDepartment(null) },
                        contentDescription = "Todos os departamentos"
                    )
                    departments.forEach { dept ->
                        val acronym = extractDepartmentAcronym(dept.name)
                            .ifBlank { dept.id.trim().uppercase() }
                        CampusFilterChip(
                            label = acronym,
                            selected = selectedDepartmentId == dept.id,
                            onClick = { onSelectDepartment(dept.id) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(dept.colorHex))
                                )
                            },
                            contentDescription = dept.name
                        )
                    }
                }
            }

            if (availableSemesters.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)) {
                    Text(
                        text = "Semestre",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CampusFilterBar {
                        availableSemesters.forEach { semester ->
                            CampusFilterChip(
                                label = semester,
                                selected = semester == selectedSemester,
                                onClick = { onSelectSemester(semester) }
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)) {
                Text(
                    text = "Visualização",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CampusFilterBar {
                    CampusFilterChip(
                        label = "Grade",
                        selected = layoutMode == "GRID",
                        onClick = { onSelectLayoutMode("GRID") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.GridView,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        contentDescription = "Visualizar disciplinas em grade"
                    )
                    CampusFilterChip(
                        label = "Barras",
                        selected = layoutMode == "LIST",
                        onClick = { onSelectLayoutMode("LIST") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ViewList,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        contentDescription = "Visualizar disciplinas em barras"
                    )
                }
            }
        }

        Spacer(modifier = Modifier.padding(top = CampusSpacing.Lg))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    onSelectDepartment(null)
                    if (defaultSemester != null && selectedSemester != defaultSemester) {
                        onSelectSemester(defaultSemester)
                    }
                },
                enabled = activeFilterCount > 0,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = touchTarget),
                shape = CampusRadius.ChipShape
            ) {
                Text(
                    text = "Limpar",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .weight(1.35f)
                    .defaultMinSize(minHeight = touchTarget),
                shape = CampusRadius.ChipShape
            ) {
                Text(
                    text = "Concluir",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
internal fun CompactDisciplinesSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    height: Dp,
    minTouchTarget: Dp,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = height.coerceAtLeast(CampusLimits.MinTouchTarget)),
        shape = CampusRadius.ChipShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isFocused) 1.5.dp else 1.dp,
            color = if (isFocused) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = height.coerceAtLeast(CampusLimits.MinTouchTarget))
                .padding(start = CampusSpacing.Md, end = if (query.isNotEmpty()) CampusSpacing.Xs else CampusSpacing.Md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = "Buscar",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(CampusSpacing.Sm))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "Buscar disciplina ou professor...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Buscar disciplina ou professor" },
                    singleLine = true,
                    interactionSource = interactionSource,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.defaultMinSize(
                        minWidth = minTouchTarget,
                        minHeight = minTouchTarget
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Limpar busca",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
