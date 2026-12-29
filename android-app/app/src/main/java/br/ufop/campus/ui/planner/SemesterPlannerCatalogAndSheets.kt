package br.ufop.campus.ui.planner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import br.ufop.campus.core.curriculum.DynamicGridRuleSettings
import br.ufop.campus.core.curriculum.DynamicSeatRequestType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.planner.PlannerAvailabilityStatus
import br.ufop.campus.core.planner.PlannerCatalogFilter
import br.ufop.campus.core.planner.PlannerCurriculumEvaluation
import br.ufop.campus.core.planner.PlannerDepartment
import br.ufop.campus.core.planner.PlannerItem
import br.ufop.campus.core.planner.PlannerItemStatus
import br.ufop.campus.core.planner.PlannerOccupiedEntry
import br.ufop.campus.core.planner.PlannerOffering
import br.ufop.campus.core.planner.PlannerScenario
import br.ufop.campus.core.planner.PlannerSlotFilter
import br.ufop.campus.core.planner.PlannerTurma
import br.ufop.campus.core.planner.SemesterPlannerEngine
import br.ufop.campus.core.planner.UfopOfferingsCatalog
import br.ufop.campus.core.planner.UfopOfferingsCatalogData
import br.ufop.campus.ui.designsystem.CampusEmptyState
import br.ufop.campus.ui.designsystem.CampusFilterChip
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSheetScaffold
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.CampusSurfaceCard
import br.ufop.campus.ui.designsystem.campusTouchTargetSize
import br.ufop.campus.ui.theme.DepartmentCompPurple
import br.ufop.campus.ui.theme.DepartmentGeomGreen
import br.ufop.campus.ui.theme.DepartmentMathBlue
import br.ufop.campus.ui.theme.DepartmentPhysAmber
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.tabularNums
import java.util.Locale
import kotlin.math.abs

private val DEPARTMENT_STRIPE_PALETTE = listOf(
    DepartmentCompPurple,
    DepartmentGeomGreen,
    DepartmentMathBlue,
    DepartmentPhysAmber,
    Color(0xFF126E7B),
    Color(0xFFA62660),
    Color(0xFF734A34),
    Color(0xFF8C1D35)
)

internal fun departmentAccentColor(departmentCode: String): Color {
    return when (departmentCode.trim().uppercase(Locale.ROOT)) {
        "DECOM", "DECSI" -> DepartmentCompPurple
        "DECAT", "DEELT" -> DepartmentGeomGreen
        "DEMAT", "DEEST" -> DepartmentMathBlue
        "DEFIS", "DEQUI" -> DepartmentPhysAmber
        else -> {
            val hash = abs(departmentCode.trim().uppercase(Locale.ROOT).hashCode())
            DEPARTMENT_STRIPE_PALETTE[hash % DEPARTMENT_STRIPE_PALETTE.size]
        }
    }
}

internal enum class PlannerCatalogScopeFilter(val label: String) {
    MATRIX_PENDING("Pendentes da matriz"),
    AVAILABLE("Disponíveis (UFOP)"),
    NO_CONFLICT("Sem conflito"),
    SELECTED("No plano"),
    ALL("Todas as disciplinas")
}

@Composable
internal fun SemesterPlannerCatalogPane(
    offerings: List<PlannerOffering>,
    departments: List<PlannerDepartment>,
    scenario: PlannerScenario,
    occupancy: Map<String, List<PlannerOccupiedEntry>>,
    evaluationsByCode: Map<String, PlannerCurriculumEvaluation>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    catalogScopeFilter: PlannerCatalogScopeFilter,
    onCatalogScopeFilterChange: (PlannerCatalogScopeFilter) -> Unit,
    hasStudentMatrix: Boolean,
    matrixCourseCodes: Set<String>,
    completedCodes: Set<String>,
    enrolledCourseCodes: Set<String>,
    deptFilter: String,
    onDeptFilterChange: (String) -> Unit,
    slotFilter: PlannerSlotFilter?,
    onClearSlotFilter: () -> Unit,
    expandedDisciplineCode: String?,
    onToggleExpand: (String) -> Unit,
    onToggleTurma: (code: String, turmaId: String) -> Unit,
    onSetSeatOrClassRequest: (code: String, requestType: DynamicSeatRequestType) -> Unit = { _, _ -> },
    onOpenRefreshSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalCampusThemeController.current.isDark
    val minTouch = campusTouchTargetSize()
    val canFilterByStudentMatrix = hasStudentMatrix && matrixCourseCodes.isNotEmpty()
    val effectiveScopeFilter = if (catalogScopeFilter == PlannerCatalogScopeFilter.MATRIX_PENDING && !canFilterByStudentMatrix) {
        PlannerCatalogScopeFilter.AVAILABLE
    } else {
        catalogScopeFilter
    }
    val availableScopeOptions = remember(canFilterByStudentMatrix) {
        if (canFilterByStudentMatrix) {
            PlannerCatalogScopeFilter.entries
        } else {
            PlannerCatalogScopeFilter.entries.filter { it != PlannerCatalogScopeFilter.MATRIX_PENDING }
        }
    }

    val filtered = remember(
        offerings,
        scenario,
        occupancy,
        evaluationsByCode,
        searchQuery,
        effectiveScopeFilter,
        matrixCourseCodes,
        completedCodes,
        enrolledCourseCodes,
        deptFilter,
        slotFilter
    ) {
        val engineFilter = when (effectiveScopeFilter) {
            PlannerCatalogScopeFilter.MATRIX_PENDING -> PlannerCatalogFilter.ALL
            PlannerCatalogScopeFilter.AVAILABLE -> PlannerCatalogFilter.AVAILABLE
            PlannerCatalogScopeFilter.NO_CONFLICT -> PlannerCatalogFilter.NO_CONFLICT
            PlannerCatalogScopeFilter.SELECTED -> PlannerCatalogFilter.SELECTED
            PlannerCatalogScopeFilter.ALL -> PlannerCatalogFilter.ALL
        }
        val baseFiltered = SemesterPlannerEngine.filterOfferings(
            offerings = offerings,
            scenario = scenario,
            occupancy = occupancy,
            evaluationsByCode = evaluationsByCode,
            query = searchQuery,
            catalogFilter = engineFilter,
            deptFilter = deptFilter,
            slotFilter = slotFilter
        )
        if (effectiveScopeFilter == PlannerCatalogScopeFilter.MATRIX_PENDING) {
            baseFiltered.filter { offering ->
                val normCode = SemesterPlannerEngine.normalizeCode(offering.code)
                val evalStatus = evaluationsByCode[normCode]?.status
                normCode in matrixCourseCodes &&
                    normCode !in completedCodes &&
                    normCode !in enrolledCourseCodes &&
                    evalStatus != PlannerAvailabilityStatus.COMPLETED
            }
        } else {
            baseFiltered
        }
    }

    val itemsByCode = remember(scenario.items) {
        scenario.items.associateBy { SemesterPlannerEngine.normalizeCode(it.code) }
    }

    var showStatusMenu by remember { mutableStateOf(false) }
    var showDeptMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
    ) {
        // Campo de busca em pílula com filtro de horário livre embutido
        PlannerSearchPillBar(
            searchQuery = searchQuery,
            onSearchQueryChange = onSearchQueryChange,
            slotFilter = slotFilter,
            onClearSlotFilter = onClearSlotFilter,
            minTouch = minTouch
        )

        // Seletores compactos de status e departamento
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                CompactSelectorPill(
                    label = effectiveScopeFilter.label,
                    onClick = { showStatusMenu = true },
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownMenu(
                    expanded = showStatusMenu,
                    onDismissRequest = { showStatusMenu = false },
                    shape = RoundedCornerShape(22.dp),
                    containerColor = MaterialTheme.colorScheme.surface,
                    border = campusCardBorder()
                ) {
                    availableScopeOptions.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = option.label,
                                    fontWeight = if (option == effectiveScopeFilter) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                onCatalogScopeFilterChange(option)
                                showStatusMenu = false
                            }
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                val deptLabel = if (deptFilter == "ALL") {
                    "Todos os depts."
                } else {
                    deptFilter
                }
                CompactSelectorPill(
                    label = deptLabel,
                    onClick = { showDeptMenu = true },
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownMenu(
                    expanded = showDeptMenu,
                    onDismissRequest = { showDeptMenu = false },
                    modifier = Modifier.heightIn(max = 320.dp),
                    shape = RoundedCornerShape(22.dp),
                    containerColor = MaterialTheme.colorScheme.surface,
                    border = campusCardBorder()
                ) {
                    DropdownMenuItem(
                        text = { Text("Todos os departamentos") },
                        onClick = {
                            onDeptFilterChange("ALL")
                            showDeptMenu = false
                        }
                    )
                    departments.forEach { dept ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${dept.code} · ${dept.name}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            onClick = {
                                onDeptFilterChange(dept.code)
                                showDeptMenu = false
                            }
                        )
                    }
                }
            }
        }

        val countLabel = if (effectiveScopeFilter == PlannerCatalogScopeFilter.MATRIX_PENDING) {
            if (filtered.size == 1) {
                "1 disciplina pendente da sua matriz"
            } else {
                "${filtered.size} disciplinas pendentes da sua matriz"
            }
        } else {
            if (filtered.size == 1) {
                "1 disciplina encontrada"
            } else {
                "${filtered.size} disciplinas encontradas"
            }
        }
        Text(
            text = countLabel,
            style = MaterialTheme.typography.labelSmall.tabularNums(),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (filtered.isEmpty()) {
            CampusEmptyState(
                icon = Icons.Outlined.Search,
                title = if (offerings.isEmpty()) "Catálogo ainda não carregado" else "Nenhuma turma encontrada",
                message = if (offerings.isEmpty()) {
                    "Atualize as ofertas da UFOP para carregar as turmas disponíveis."
                } else {
                    "Ajuste os filtros ou limpe a busca para visualizar outras disciplinas."
                },
                actionLabel = if (offerings.isEmpty()) "Atualizar ofertas" else null,
                onAction = if (offerings.isEmpty()) onOpenRefreshSheet else null
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
                contentPadding = PaddingValues(bottom = CampusSpacing.Lg)
            ) {
                items(
                    items = filtered,
                    key = { it.code },
                    contentType = { "planner_catalog_offering" }
                ) { offering ->
                    val normCode = SemesterPlannerEngine.normalizeCode(offering.code)
                    val selectedItem = itemsByCode[normCode]
                    val evaluation = evaluationsByCode[normCode]
                        ?: PlannerCurriculumEvaluation(status = PlannerAvailabilityStatus.AVAILABLE)
                    val inConflict = selectedItem != null &&
                        SemesterPlannerEngine.isDisciplineInConflict(offering.code, occupancy)
                    val isExpanded = expandedDisciplineCode.equals(offering.code, ignoreCase = true)

                    CatalogOfferingCard(
                        offering = offering,
                        selectedItem = selectedItem,
                        evaluation = evaluation,
                        inConflict = inConflict,
                        isExpanded = isExpanded,
                        occupancy = occupancy,
                        blockedSlots = scenario.blockedSlots,
                        isDark = isDark,
                        onToggleExpand = { onToggleExpand(offering.code) },
                        onToggleTurma = { turmaId -> onToggleTurma(offering.code, turmaId) },
                        onSetSeatOrClassRequest = { nextType -> onSetSeatOrClassRequest(offering.code, nextType) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PlannerSearchPillBar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    slotFilter: PlannerSlotFilter?,
    onClearSlotFilter: () -> Unit,
    minTouch: androidx.compose.ui.unit.Dp
) {
    var isFocused by remember { mutableStateOf(false) }
    val borderColor = if (isFocused) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = CampusRadius.ChipShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(if (isFocused) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minTouch)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = if (searchQuery.isNotBlank()) 4.dp else 14.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )

            if (slotFilter != null) {
                Surface(
                    onClick = onClearSlotFilter,
                    shape = CampusRadius.ChipShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .semantics {
                            contentDescription = "Remover filtro de horário livre ${SemesterPlannerEngine.dayLabel(slotFilter.day)} às ${slotFilter.time}"
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${SemesterPlannerEngine.dayLabel(slotFilter.day)} · ${slotFilter.time}",
                            style = MaterialTheme.typography.labelSmall.tabularNums(),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = if (slotFilter != null) "Filtrar..." else "Buscar código, disciplina ou docente",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused }
                )
            }

            if (searchQuery.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minWidth = minTouch, minHeight = minTouch)
                        .clip(CampusRadius.ChipShape)
                        .clickable(
                            role = Role.Button,
                            onClick = { onSearchQueryChange("") }
                        )
                        .semantics { contentDescription = "Limpar busca" },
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
}

@Composable
private fun CompactSelectorPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CampusRadius.ChipShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = campusCardBorder() ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogOfferingCard(
    offering: PlannerOffering,
    selectedItem: PlannerItem?,
    evaluation: PlannerCurriculumEvaluation,
    inConflict: Boolean,
    isExpanded: Boolean,
    occupancy: Map<String, List<PlannerOccupiedEntry>>,
    blockedSlots: Set<String>,
    isDark: Boolean,
    onToggleExpand: () -> Unit,
    onToggleTurma: (String) -> Unit,
    onSetSeatOrClassRequest: (DynamicSeatRequestType) -> Unit = {}
) {
    val deptColor = departmentAccentColor(offering.department)
    val deptText = accessibleTextColor(deptColor, isDark, MaterialTheme.colorScheme.surface)
    val isBlocked = evaluation.status == PlannerAvailabilityStatus.BLOCKED
    val isCompleted = evaluation.status == PlannerAvailabilityStatus.COMPLETED
    val amberText = if (isDark) Color(0xFFF5C26B) else Color(0xFF8A5608)
    val amberBg = if (isDark) Color(0xFF3A2B14) else Color(0xFFFEF5E7)
    val slateText = if (isDark) Color(0xFF9CC8F2) else Color(0xFF1E4D7B)
    val slateBg = if (isDark) Color(0xFF18293A) else Color(0xFFE9F2FA)

    val (badgeLabel, badgeColor) = when {
        isBlocked -> "Bloqueada" to plannerConflictColor(isDark)
        inConflict -> "Conflito" to plannerConflictColor(isDark)
        selectedItem != null && selectedItem.status == PlannerItemStatus.ENROLLED ->
            "Na grade · T${selectedItem.turmaId}" to plannerEnrolledColor(isDark)
        selectedItem != null ->
            "Inclusão · T${selectedItem.turmaId}" to plannerPlannedColor(isDark)
        isCompleted -> "Concluída" to MaterialTheme.colorScheme.onSurfaceVariant
        evaluation.unlockedByWaiver -> "Liberada · Quebra" to amberText
        else -> "Disponível" to MaterialTheme.colorScheme.onSurfaceVariant
    }

    val cardBorderColor = when {
        inConflict -> plannerConflictColor(isDark).copy(alpha = 0.7f)
        selectedItem?.status == PlannerItemStatus.ENROLLED -> plannerEnrolledColor(isDark).copy(alpha = 0.65f)
        selectedItem?.status == PlannerItemStatus.PLANNED -> plannerPlannedColor(isDark).copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = CampusRadius.CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, cardBorderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Faixa colorida de departamento
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(deptColor)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onToggleExpand),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = CampusRadius.ChipShape,
                                color = deptColor.copy(alpha = if (isDark) 0.20f else 0.12f)
                            ) {
                                Text(
                                    text = offering.code,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = deptText,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = "${offering.hoursWeek}h/sem",
                                style = MaterialTheme.typography.labelSmall.tabularNums(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Surface(
                                shape = CampusRadius.ChipShape,
                                color = badgeColor.copy(alpha = if (isDark) 0.20f else 0.12f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    if (isBlocked) {
                                        Icon(
                                            imageVector = Icons.Outlined.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(11.dp),
                                            tint = badgeColor
                                        )
                                    } else if (inConflict) {
                                        Icon(
                                            imageVector = Icons.Outlined.WarningAmber,
                                            contentDescription = null,
                                            modifier = Modifier.size(11.dp),
                                            tint = badgeColor
                                        )
                                    }
                                    Text(
                                        text = badgeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = badgeColor,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Text(
                            text = offering.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (evaluation.unlockedByWaiver ||
                            evaluation.exceedsConsecutivePeriods ||
                            evaluation.consecutivePeriodWaived ||
                            evaluation.seatOrClassRequest != DynamicSeatRequestType.NONE
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (evaluation.unlockedByWaiver && selectedItem != null) {
                                    Surface(shape = CampusRadius.ChipShape, color = amberBg) {
                                        Text(
                                            text = "Liberada · Quebra",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = amberText,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (evaluation.consecutivePeriodWaived || evaluation.exceedsConsecutivePeriods) {
                                    Surface(shape = CampusRadius.ChipShape, color = amberBg) {
                                        Text(
                                            text = if (evaluation.consecutivePeriodWaived) "Quebra PC" else "Além PC",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = amberText,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (evaluation.seatOrClassRequest != DynamicSeatRequestType.NONE) {
                                    Surface(shape = CampusRadius.ChipShape, color = slateBg) {
                                        Text(
                                            text = evaluation.seatOrClassRequest.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = slateText,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (isExpanded) "Recolher turmas" else "Expandir turmas",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (isExpanded) {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(8.dp))

                    if (isBlocked && !evaluation.note.isNullOrBlank()) {
                        Text(
                            text = evaluation.note,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = plannerConflictColor(isDark),
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    } else if (evaluation.unlockedByWaiver && !evaluation.note.isNullOrBlank()) {
                        Text(
                            text = evaluation.note,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = amberText,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    } else if (isCompleted) {
                        Text(
                            text = evaluation.note ?: "Disciplina já concluída na Grade Dinâmica.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }

                    // Ação rápida para marcar/desmarcar pedido de abertura de vaga ou turma
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        FilterChip(
                            selected = evaluation.seatOrClassRequest == DynamicSeatRequestType.SEAT_OPENING,
                            onClick = {
                                val next = if (evaluation.seatOrClassRequest == DynamicSeatRequestType.SEAT_OPENING) {
                                    DynamicSeatRequestType.NONE
                                } else {
                                    DynamicSeatRequestType.SEAT_OPENING
                                }
                                onSetSeatOrClassRequest(next)
                            },
                            label = { Text("Abertura de vaga", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                        FilterChip(
                            selected = evaluation.seatOrClassRequest == DynamicSeatRequestType.CLASS_OPENING,
                            onClick = {
                                val next = if (evaluation.seatOrClassRequest == DynamicSeatRequestType.CLASS_OPENING) {
                                    DynamicSeatRequestType.NONE
                                } else {
                                    DynamicSeatRequestType.CLASS_OPENING
                                }
                                onSetSeatOrClassRequest(next)
                            },
                            label = { Text("Abertura de turma", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        offering.turmas.forEach { turma ->
                            val isPicked = selectedItem != null &&
                                selectedItem.turmaId.equals(turma.id, ignoreCase = true)
                            val conflicts = SemesterPlannerEngine.getTurmaConflictsWithPlan(
                                code = offering.code,
                                turma = turma,
                                occupancy = occupancy,
                                blockedSlots = blockedSlots
                            )
                            val hasConflict = conflicts.isNotEmpty()
                            val rowBorder = when {
                                isPicked -> plannerPlannedColor(isDark)
                                hasConflict -> plannerConflictColor(isDark).copy(alpha = 0.7f)
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, rowBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "Turma ${turma.displayLabel}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = SemesterPlannerEngine.formatSlotsCompact(turma.slots),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (turma.professorSummary.isNotBlank()) {
                                            Text(
                                                text = turma.professorSummary,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (hasConflict) {
                                            Text(
                                                text = "Conflita com ${conflicts.joinToString(", ")}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = plannerConflictColor(isDark)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    val btnLabel = when {
                                        isBlocked -> "Bloq."
                                        isPicked -> "Remover"
                                        hasConflict -> "Incluir (!)"
                                        else -> "Incluir"
                                    }
                                    val btnColor = when {
                                        isBlocked -> MaterialTheme.colorScheme.surfaceVariant
                                        isPicked -> plannerConflictColor(isDark)
                                        hasConflict -> plannerConflictColor(isDark).copy(alpha = 0.85f)
                                        else -> plannerPlannedColor(isDark)
                                    }

                                    Surface(
                                        onClick = { onToggleTurma(turma.id) },
                                        enabled = !isBlocked,
                                        shape = CampusRadius.ChipShape,
                                        color = if (isBlocked) {
                                            btnColor
                                        } else {
                                            btnColor.copy(alpha = if (isDark) 0.24f else 0.16f)
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text(
                                            text = btnLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isBlocked) {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                            } else {
                                                accessibleTextColor(btnColor, isDark, MaterialTheme.colorScheme.surface)
                                            },
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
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
}

// =========================================================================
// BOTTOM SHEETS
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlannerTurmaDetailSheet(
    offering: PlannerOffering,
    turma: PlannerTurma,
    planItem: PlannerItem?,
    occupancy: Map<String, List<PlannerOccupiedEntry>>,
    blockedSlots: Set<String>,
    onSwitchTurma: (String) -> Unit,
    onToggleStatus: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = LocalCampusThemeController.current.isDark
    val minTouch = campusTouchTargetSize()
    val otherTurmas = remember(offering.turmas, turma.id) {
        offering.turmas.filterNot { it.id.equals(turma.id, ignoreCase = true) }
    }

    CampusSheetScaffold(
        title = "${offering.code} · Turma ${turma.displayLabel}",
        subtitle = offering.name,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            CampusSurfaceCard(useSurface2 = true, contentPadding = PaddingValues(CampusSpacing.Md)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailLineRow("Horários", SemesterPlannerEngine.formatSlotsCompact(turma.slots))
                    DetailLineRow("Carga horária", "${offering.hoursWeek}h/sem (${offering.hoursTotal}h)")
                    if (turma.professorSummary.isNotBlank()) {
                        DetailLineRow("Docente", turma.professorSummary)
                    }
                    if (turma.building.isNotBlank()) {
                        DetailLineRow("Local", turma.building)
                    }
                    if (offering.modality.isNotBlank()) {
                        DetailLineRow("Modalidade", offering.modality)
                    }
                    if (turma.vacanciesTotal > 0) {
                        DetailLineRow(
                            "Vagas",
                            "${turma.vacanciesRemaining} livres · ${turma.enrolledCount} matriculados"
                        )
                    }
                }
            }

            if (otherTurmas.isNotEmpty()) {
                Text(
                    text = "Trocar para outra turma",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)) {
                    otherTurmas.forEach { alt ->
                        val conflicts = SemesterPlannerEngine.getTurmaConflictsWithPlan(
                            code = offering.code,
                            turma = alt,
                            occupancy = occupancy,
                            blockedSlots = blockedSlots
                        )
                        CampusSurfaceCard(
                            onClick = { onSwitchTurma(alt.id) },
                            useSurface2 = true,
                            contentPadding = PaddingValues(CampusSpacing.Md)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Turma ${alt.displayLabel} · ${SemesterPlannerEngine.formatSlotsCompact(alt.slots)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (conflicts.isEmpty()) {
                                            "Sem conflitos"
                                        } else {
                                            "Conflita com ${conflicts.joinToString(", ")}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (conflicts.isEmpty()) {
                                            plannerPlannedColor(isDark)
                                        } else {
                                            plannerConflictColor(isDark)
                                        }
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Trocar",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            if (planItem != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                ) {
                    OutlinedButton(
                        onClick = onToggleStatus,
                        shape = CampusRadius.ControlShape,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = minTouch)
                    ) {
                        Text(
                            text = if (planItem.status == PlannerItemStatus.ENROLLED) {
                                "Marcar como Inclusão"
                            } else {
                                "Marcar como Matriculada"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = onRemove,
                        shape = CampusRadius.ControlShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.heightIn(min = minTouch)
                    ) {
                        Text("Remover")
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailLineRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlannerConflictResolutionSheet(
    day: String,
    time: String,
    entries: List<PlannerOccupiedEntry>,
    occupancy: Map<String, List<PlannerOccupiedEntry>>,
    blockedSlots: Set<String>,
    onSwitchTurma: (code: String, turmaId: String) -> Unit,
    onRemoveDiscipline: (code: String) -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = LocalCampusThemeController.current.isDark
    val minTouch = campusTouchTargetSize()
    val dayLabel = SemesterPlannerEngine.dayLabel(day)

    CampusSheetScaffold(
        title = "Resolver conflito",
        subtitle = "$dayLabel · $time — escolha qual turma manter ou mover",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            entries.forEach { entry ->
                val altTurma = entry.offering.turmas.firstOrNull { candidate ->
                    !candidate.id.equals(entry.item.turmaId, ignoreCase = true) &&
                        SemesterPlannerEngine.getTurmaConflictsWithPlan(
                            code = entry.item.code,
                            turma = candidate,
                            occupancy = occupancy,
                            blockedSlots = blockedSlots
                        ).isEmpty()
                }
                CampusSurfaceCard(useSurface2 = true, contentPadding = PaddingValues(CampusSpacing.Md)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "${entry.item.code} · Turma ${entry.turma.displayLabel}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = entry.offering.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (altTurma != null) {
                                Button(
                                    onClick = { onSwitchTurma(entry.item.code, altTurma.id) },
                                    shape = CampusRadius.ControlShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = minTouch)
                                ) {
                                    Text(
                                        text = "Mover p/ T${altTurma.displayLabel}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { onRemoveDiscipline(entry.item.code) },
                                shape = CampusRadius.ControlShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = minTouch)
                            ) {
                                Text(
                                    text = "Remover ${entry.item.code}",
                                    color = plannerConflictColor(isDark),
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PlannerOptionsSheet(
    plannedCount: Int,
    canDeleteScenario: Boolean,
    courseCode: String = "",
    defaultWeeklyHoursLimit: Int = 32,
    ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings(),
    onSaveRuleSettings: (DynamicGridRuleSettings) -> Unit = {},
    onCreateNewScenario: () -> Unit,
    onApplyToStudies: () -> Unit,
    onOpenRefresh: () -> Unit,
    onOpenImportJson: () -> Unit,
    onClearPlan: () -> Unit,
    onDeleteScenario: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = LocalCampusThemeController.current.isDark
    val effectiveLimit = ruleSettings.effectiveWeeklyLimitFor(courseCode, defaultWeeklyHoursLimit)
    val isIncreaseActive = effectiveLimit > defaultWeeklyHoursLimit
    val limitOptions = remember(defaultWeeklyHoursLimit, effectiveLimit) {
        val maxOption = maxOf(defaultWeeklyHoursLimit + 10, effectiveLimit)
        buildSet {
            var h = defaultWeeklyHoursLimit
            while (h <= maxOption) {
                add(h)
                h += 2
            }
            add(effectiveLimit)
        }.sorted()
    }

    CampusSheetScaffold(
        title = "Opções do Planejador",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
        ) {
            CampusSurfaceCard(useSurface2 = true, contentPadding = PaddingValues(CampusSpacing.Md)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Limite semanal (CEPE UFOP)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Padrão: ${defaultWeeklyHoursLimit}h/sem · Atual: ${effectiveLimit}h/sem",
                                style = MaterialTheme.typography.labelSmall.tabularNums(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isIncreaseActive,
                            onCheckedChange = { checked ->
                                val nextLimit = if (checked && effectiveLimit <= defaultWeeklyHoursLimit) {
                                    defaultWeeklyHoursLimit + 4
                                } else if (!checked) {
                                    null
                                } else {
                                    effectiveLimit
                                }
                                onSaveRuleSettings(
                                    ruleSettings.withWeeklyLimitFor(
                                        courseCode = courseCode,
                                        limit = nextLimit,
                                        defaultLimit = defaultWeeklyHoursLimit
                                    )
                                )
                            }
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        limitOptions.forEach { hours ->
                            FilterChip(
                                selected = effectiveLimit == hours,
                                onClick = {
                                    onSaveRuleSettings(
                                        ruleSettings.withWeeklyLimitFor(
                                            courseCode = courseCode,
                                            limit = if (hours == defaultWeeklyHoursLimit) null else hours,
                                            defaultLimit = defaultWeeklyHoursLimit
                                        )
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (hours == defaultWeeklyHoursLimit) "${hours}h (padrão)" else "${hours}h",
                                        style = MaterialTheme.typography.labelSmall.tabularNums()
                                    )
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                }
            }

            SheetActionRow(
                icon = Icons.AutoMirrored.Outlined.PlaylistAddCheck,
                iconTint = plannerPlannedColor(isDark),
                title = "Aplicar inclusões nas minhas matérias",
                subtitle = if (plannedCount > 0) {
                    "$plannedCount ${if (plannedCount == 1) "turma planejada pronta" else "turmas planejadas prontas"} para cadastrar em Estudos"
                } else {
                    "Inclua turmas no plano para cadastrar direto na aba Estudos"
                },
                enabled = plannedCount > 0,
                onClick = onApplyToStudies
            )

            SheetActionRow(
                icon = Icons.Outlined.AddCircleOutline,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "Criar novo cenário de grade",
                subtitle = "Compare alternativas de horários sem perder o plano atual",
                onClick = onCreateNewScenario
            )

            SheetActionRow(
                icon = Icons.Outlined.Refresh,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "Atualizar ofertas UFOP",
                subtitle = "Baixar catálogo completo ou consultar um departamento ao vivo",
                onClick = onOpenRefresh
            )

            SheetActionRow(
                icon = Icons.Outlined.FileUpload,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "Importar ofertas (JSON)",
                subtitle = "Adicionar turmas extras a partir de arquivo ou texto JSON",
                onClick = onOpenImportJson
            )

            SheetActionRow(
                icon = Icons.Outlined.DeleteOutline,
                iconTint = plannerConflictColor(isDark),
                title = "Limpar turmas deste plano",
                subtitle = "Remove as disciplinas e bloqueios do cenário selecionado",
                onClick = onClearPlan
            )

            if (canDeleteScenario) {
                SheetActionRow(
                    icon = Icons.Outlined.DeleteOutline,
                    iconTint = plannerConflictColor(isDark),
                    title = "Excluir cenário atual",
                    subtitle = "Remove este cenário e retorna ao plano principal",
                    onClick = onDeleteScenario
                )
            }
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val minTouch = campusTouchTargetSize()
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CampusRadius.ControlShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.55f else 0.25f),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minTouch)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) iconTint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    }
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlannerRefreshOfferingsSheet(
    catalog: UfopOfferingsCatalogData,
    isRefreshing: Boolean,
    refreshStatusMessage: String?,
    refreshIsError: Boolean,
    onRefreshConsolidated: () -> Unit,
    onRefreshDepartmentLive: (PlannerDepartment) -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = LocalCampusThemeController.current.isDark
    val minTouch = campusTouchTargetSize()
    var deptQuery by remember { mutableStateOf("") }

    val filteredDepts = remember(catalog.departments, deptQuery) {
        val norm = UfopOfferingsCatalog.normalizeSearch(deptQuery)
        if (norm.isEmpty()) {
            catalog.departments
        } else {
            catalog.departments.filter { dept ->
                UfopOfferingsCatalog.normalizeSearch(dept.code).contains(norm) ||
                    UfopOfferingsCatalog.normalizeSearch(dept.name).contains(norm)
            }
        }
    }

    CampusSheetScaffold(
        title = "Atualizar ofertas",
        subtitle = "${catalog.semester} · ${catalog.courseCount} disciplinas · ${UfopOfferingsCatalog.formatUpdatedTimestampPtBr(catalog.generatedAt)}",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            if (!refreshStatusMessage.isNullOrBlank()) {
                val msgColor = if (refreshIsError) plannerConflictColor(isDark) else plannerPlannedColor(isDark)
                Surface(
                    shape = CampusRadius.ControlShape,
                    color = msgColor.copy(alpha = if (isDark) 0.18f else 0.12f),
                    border = BorderStroke(1.dp, msgColor.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (refreshIsError) Icons.Outlined.WarningAmber else Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = msgColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = refreshStatusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Button(
                onClick = onRefreshConsolidated,
                enabled = !isRefreshing,
                shape = CampusRadius.ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minTouch)
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Atualizando ofertas...")
                } else {
                    Icon(
                        imageVector = Icons.Outlined.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Atualizar catálogo consolidado")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Text(
                text = "Ou atualizar um departamento ao vivo (Portal UFOP)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = deptQuery,
                onValueChange = { deptQuery = it },
                placeholder = { Text("Filtrar departamento (ex.: DECOM, DECAT, DEMAT)") },
                singleLine = true,
                shape = CampusRadius.ControlShape,
                modifier = Modifier.fillMaxWidth()
            )

            if (filteredDepts.isEmpty()) {
                Text(
                    text = "Atualize o catálogo consolidado primeiro para listar todos os departamentos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(
                        items = filteredDepts,
                        key = { it.code }
                    ) { dept ->
                        Surface(
                            onClick = { onRefreshDepartmentLive(dept) },
                            enabled = !isRefreshing,
                            shape = CampusRadius.ControlShape,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minTouch)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dept.code,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = dept.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Atualizar ${dept.code} ao vivo",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlannerImportJsonSheet(
    onImportJson: (String) -> String?,
    onDismiss: () -> Unit
) {
    val defaultSample = remember {
        """[
  {
    "semestre": "2026/2",
    "departamento_sigla": "DECAT",
    "codigo": "CAT190",
    "disciplina": "Robótica Industrial",
    "turma": "11",
    "horario": "SEG 17:10-18:50(T) / QUA 17:10-18:50(T)",
    "local": "Escola de Minas",
    "professor": "Docente UFOP"
  }
]"""
    }
    var rawText by remember { mutableStateOf(defaultSample) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    CampusSheetScaffold(
        title = "Importar ofertas (JSON)",
        subtitle = "Cole a lista de ofertas para adicionar disciplinas extras ao catálogo local",
        onDismiss = onDismiss,
        primaryActionLabel = "Importar para o catálogo",
        primaryActionEnabled = rawText.isNotBlank(),
        onPrimaryAction = {
            val err = onImportJson(rawText)
            if (err != null) {
                errorMessage = err
            } else {
                onDismiss()
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
        ) {
            OutlinedTextField(
                value = rawText,
                onValueChange = {
                    rawText = it
                    errorMessage = null
                },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                minLines = 6,
                maxLines = 10,
                shape = CampusRadius.ControlShape,
                modifier = Modifier.fillMaxWidth()
            )
            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
