package br.ufop.campus.ui.curriculum

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import br.ufop.campus.core.curriculum.DynamicConsecutiveWindowInfo
import br.ufop.campus.core.curriculum.DynamicCourseEvaluation
import br.ufop.campus.core.curriculum.DynamicCourseNode
import br.ufop.campus.core.curriculum.DynamicCourseOverride
import br.ufop.campus.core.curriculum.DynamicCourseRoleOverride
import br.ufop.campus.core.curriculum.DynamicCourseStatus
import br.ufop.campus.core.curriculum.DynamicCurriculumMatrix
import br.ufop.campus.core.curriculum.DynamicEnrollmentRequestStatus
import br.ufop.campus.core.curriculum.DynamicGridEngine
import br.ufop.campus.core.curriculum.DynamicGridRuleSettings
import br.ufop.campus.core.curriculum.DynamicSeatRequestType
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.campusTouchTargetSize
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.tabularNums

internal fun amberBadgeColors(isDark: Boolean): Pair<Color, Color> = if (isDark) {
    Color(0xFFF5C26B) to Color(0xFF3A2B14)
} else {
    Color(0xFF8A5608) to Color(0xFFFEF5E7)
}

internal fun slateBlueBadgeColors(isDark: Boolean): Pair<Color, Color> = if (isDark) {
    Color(0xFF9CC8F2) to Color(0xFF18293A)
} else {
    Color(0xFF1E4D7B) to Color(0xFFE9F2FA)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdaptiveRulesContainer(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val configuration = LocalConfiguration.current
    val isCompactLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
        configuration.screenHeightDp < 500

    if (isCompactLandscape) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .safeDrawingPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .widthIn(max = 580.dp)
                    .heightIn(max = 360.dp)
                    .fillMaxWidth(),
                shape = CampusRadius.SheetShape,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                border = campusCardBorder()
            ) {
                Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                    content()
                }
            }
        }
    } else {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = CampusRadius.SheetTopShape
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 20.dp)
            ) {
                content()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DynamicCourseExceptionsSheet(
    course: DynamicCourseNode,
    evaluation: DynamicCourseEvaluation,
    existingOverride: DynamicCourseOverride?,
    isDark: Boolean,
    onSave: (DynamicCourseOverride) -> Unit,
    onToggleCompletion: (DynamicCourseOverride) -> Unit,
    onDismiss: () -> Unit
) {
    val upperCode = course.code.trim().uppercase()
    var prereqWaived by remember(upperCode) {
        mutableStateOf(existingOverride?.prerequisiteWaived ?: false)
    }
    var pcWaived by remember(upperCode) {
        mutableStateOf(existingOverride?.consecutivePeriodWaived ?: false)
    }
    var seatRequest by remember(upperCode) {
        mutableStateOf(existingOverride?.seatOrClassRequest ?: DynamicSeatRequestType.NONE)
    }
    var requestStatus by remember(upperCode) {
        mutableStateOf(existingOverride?.requestStatus ?: DynamicEnrollmentRequestStatus.PLANNED)
    }
    var roleOverride by remember(upperCode) {
        mutableStateOf(existingOverride?.roleOverride ?: DynamicCourseRoleOverride.MATRIX_DEFAULT)
    }
    var countsAsPrereqWhenWaived by remember(upperCode) {
        mutableStateOf(existingOverride?.countsAsPrereqWhenWaived ?: true)
    }
    var note by remember(upperCode) {
        mutableStateOf(existingOverride?.note ?: "")
    }

    val buildOverride = {
        DynamicCourseOverride(
            code = upperCode,
            prerequisiteWaived = prereqWaived,
            consecutivePeriodWaived = pcWaived,
            seatOrClassRequest = seatRequest,
            requestStatus = requestStatus,
            roleOverride = roleOverride,
            countsAsPrereqWhenWaived = countsAsPrereqWhenWaived,
            note = note.trim()
        )
    }

    val (amberText, amberBg) = amberBadgeColors(isDark)
    val isCompleted = evaluation.status == DynamicCourseStatus.COMPLETED
    val hasRequirementGap = evaluation.missingPrerequisites.isNotEmpty() || evaluation.missingHours > 0
    val canToggleComplete = isCompleted || evaluation.status == DynamicCourseStatus.AVAILABLE || prereqWaived
    val anyRequestActive = prereqWaived || pcWaived || seatRequest != DynamicSeatRequestType.NONE
    val minTouch = campusTouchTargetSize()

    val effectiveRoleLabel = when (roleOverride) {
        DynamicCourseRoleOverride.MATRIX_DEFAULT -> if (course.isElective) "Eletiva" else "Obrigatória"
        else -> roleOverride.label
    }

    AdaptiveRulesContainer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Cabeçalho
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${course.code} · ${course.period}º período · ${course.workloadHours}h · $effectiveRoleLabel",
                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = course.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Fechar detalhes da disciplina"
                    )
                }
            }

            // Banner âmbar de bloqueio de pré-requisito / CH mínima
            if (hasRequirementGap && !isCompleted) {
                val gapParts = buildList {
                    if (evaluation.missingHours > 0) {
                        add("Requer ${course.minHoursRequired}h concluídas · faltam ${evaluation.missingHours}h")
                    }
                    if (evaluation.missingPrerequisites.isNotEmpty()) {
                        add("Pré-requisitos pendentes: ${evaluation.missingPrerequisites.joinToString(", ")}")
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = amberBg,
                    border = BorderStroke(1.dp, amberText.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = amberText,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = gapParts.joinToString("\n"),
                            style = MaterialTheme.typography.bodySmall.tabularNums(),
                            fontWeight = FontWeight.Medium,
                            color = amberText
                        )
                    }
                }
            } else if (evaluation.exceedsConsecutivePeriods && !pcWaived && !isCompleted) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = amberBg,
                    border = BorderStroke(1.dp, amberText.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timeline,
                            contentDescription = null,
                            tint = amberText,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Além da janela de períodos consecutivos (PC). Ative a quebra abaixo se for solicitar ao Colegiado.",
                            style = MaterialTheme.typography.bodySmall,
                            color = amberText
                        )
                    }
                }
            }

            // 3 switches UFOP
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Requerimentos UFOP",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                ExceptionSwitchRow(
                    icon = Icons.Rounded.VpnKey,
                    title = "Quebra de pré-requisito / CH mínima",
                    subtitle = "Libera a disciplina na simulação e no Planejador mesmo com pendência",
                    checked = prereqWaived,
                    onCheckedChange = { prereqWaived = it }
                )

                ExceptionSwitchRow(
                    icon = Icons.Rounded.Timeline,
                    title = "Quebra de período consecutivo (PC)",
                    subtitle = "Registra autorização para cursar fora da janela regular de períodos",
                    checked = pcWaived,
                    onCheckedChange = { pcWaived = it }
                )

                ExceptionSwitchRow(
                    icon = Icons.Rounded.GroupAdd,
                    title = "Abertura de vaga ou turma",
                    subtitle = "Incluir no checklist de pedidos ao Departamento no 1º ajuste",
                    checked = seatRequest != DynamicSeatRequestType.NONE,
                    onCheckedChange = { enabled ->
                        seatRequest = if (enabled) DynamicSeatRequestType.SEAT_OPENING else DynamicSeatRequestType.NONE
                    }
                )

                if (seatRequest != DynamicSeatRequestType.NONE) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(start = 34.dp)
                    ) {
                        FilterChip(
                            selected = seatRequest == DynamicSeatRequestType.SEAT_OPENING,
                            onClick = { seatRequest = DynamicSeatRequestType.SEAT_OPENING },
                            label = { Text("Vaga") },
                            shape = CampusRadius.ControlShape,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                        FilterChip(
                            selected = seatRequest == DynamicSeatRequestType.CLASS_OPENING,
                            onClick = { seatRequest = DynamicSeatRequestType.CLASS_OPENING },
                            label = { Text("Turma") },
                            shape = CampusRadius.ControlShape,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }

                if (anyRequestActive) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Status do protocolo",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DynamicEnrollmentRequestStatus.entries.forEach { st ->
                                FilterChip(
                                    selected = requestStatus == st,
                                    onClick = { requestStatus = st },
                                    label = { Text(st.label) },
                                    shape = CampusRadius.ControlShape,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                        }
                    }
                }
            }

            // Adaptação de caráter na grade
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Caráter na grade",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DynamicCourseRoleOverride.entries.forEach { option ->
                        FilterChip(
                            selected = roleOverride == option,
                            onClick = { roleOverride = option },
                            label = { Text(option.label) },
                            shape = CampusRadius.ControlShape,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }

                if (roleOverride == DynamicCourseRoleOverride.WAIVED) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Conta como pré-requisito",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Mantém liberadas as disciplinas que dependem desta",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = countsAsPrereqWhenWaived,
                            onCheckedChange = { countsAsPrereqWhenWaived = it }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(180) },
                label = { Text("Observação (opcional)") },
                placeholder = { Text("Ex.: aguardando parecer do colegiado") },
                singleLine = true,
                shape = CampusRadius.ControlShape,
                modifier = Modifier.fillMaxWidth()
            )

            // Nota discreta UFOP
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp).padding(top = 2.dp)
                )
                Text(
                    text = "Norma PROGRAD/UFOP: disciplinas obtidas por requerimento excepcional não permitem trancamento parcial.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Ações diretas
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canToggleComplete) {
                    OutlinedButton(
                        onClick = { onToggleCompletion(buildOverride()) },
                        shape = CampusRadius.ControlShape,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = minTouch)
                    ) {
                        Text(
                            text = if (isCompleted) "Desmarcar" else "Marcar concluída",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Button(
                    onClick = { onSave(buildOverride()) },
                    shape = CampusRadius.ControlShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = minTouch)
                ) {
                    Text("Salvar")
                }
            }

            Spacer(modifier = Modifier.height(16.dp).navigationBarsPadding())
        }
    }
}

@Composable
private fun ExceptionSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
        border = BorderStroke(
            width = 1.dp,
            color = if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = null
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DynamicSemesterRulesSheet(
    matrix: DynamicCurriculumMatrix,
    completedCodes: Set<String>,
    overridesByCode: Map<String, DynamicCourseOverride>,
    ruleSettings: DynamicGridRuleSettings,
    isDark: Boolean,
    onSaveRuleSettings: (DynamicGridRuleSettings) -> Unit,
    onOpenCourse: (DynamicCourseNode) -> Unit,
    onResetAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val defaultWeeklyLimit = remember(matrix.courseCode, matrix.courseName) {
        DynamicGridEngine.ufopDefaultWeeklyHoursLimit(matrix.courseCode, matrix.courseName)
    }
    var draftSettings by remember(ruleSettings) { mutableStateOf(ruleSettings) }
    val effectiveLimit = draftSettings.effectiveWeeklyLimitFor(matrix.courseCode, defaultWeeklyLimit)
    val isIncreaseActive = effectiveLimit > defaultWeeklyLimit
    val limitOptions = remember(defaultWeeklyLimit, effectiveLimit) {
        val maxOption = maxOf(defaultWeeklyLimit + 10, effectiveLimit)
        buildSet {
            var h = defaultWeeklyLimit
            while (h <= maxOption) {
                add(h)
                h += 2
            }
            add(effectiveLimit)
        }.sorted()
    }

    val windowInfo: DynamicConsecutiveWindowInfo = remember(matrix, completedCodes, overridesByCode, draftSettings) {
        DynamicGridEngine.consecutiveWindowInfo(
            matrix = matrix,
            completedCodes = completedCodes,
            overrides = overridesByCode,
            ruleSettings = draftSettings
        )
    }

    val courseByCode = remember(matrix) {
        matrix.courses.associateBy { it.code.trim().uppercase() }
    }
    val colegiadoItems = remember(overridesByCode, courseByCode) {
        overridesByCode.values
            .filter { it.prerequisiteWaived || it.consecutivePeriodWaived }
            .mapNotNull { ov -> courseByCode[ov.code.trim().uppercase()]?.let { it to ov } }
            .sortedBy { it.first.code }
    }
    val departamentoItems = remember(overridesByCode, courseByCode) {
        overridesByCode.values
            .filter { it.seatOrClassRequest != DynamicSeatRequestType.NONE }
            .mapNotNull { ov -> courseByCode[ov.code.trim().uppercase()]?.let { it to ov } }
            .sortedBy { it.first.code }
    }
    val adaptationItems = remember(overridesByCode, courseByCode) {
        overridesByCode.values
            .filter { it.roleOverride != DynamicCourseRoleOverride.MATRIX_DEFAULT }
            .mapNotNull { ov -> courseByCode[ov.code.trim().uppercase()]?.let { it to ov } }
            .sortedBy { it.first.code }
    }
    val hasAnythingCustom = overridesByCode.isNotEmpty() ||
        draftSettings.weeklyHoursLimitByCourse.isNotEmpty() ||
        draftSettings.weeklyHoursLimitOverride != null ||
        draftSettings.weeklyHoursIncreaseRequested ||
        draftSettings.consecutivePeriodsWindow != 4 ||
        !draftSettings.showConsecutivePeriodsAlert

    val (amberText, amberBg) = amberBadgeColors(isDark)
    val (slateText, slateBg) = slateBlueBadgeColors(isDark)
    val minTouch = campusTouchTargetSize()

    AdaptiveRulesContainer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Regras & Requerimentos UFOP",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${matrix.courseName} · ${matrix.curriculumLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Fechar regras e requerimentos"
                    )
                }
            }

            // Card Carga horária semanal (CEPE UFOP)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Carga horária semanal (CEPE UFOP)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Teto padrão do curso: ${defaultWeeklyLimit}h/sem · Atual: ${effectiveLimit}h/sem",
                                style = MaterialTheme.typography.labelSmall.tabularNums(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Aumento de hora-aula semanal",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Switch(
                            checked = isIncreaseActive,
                            onCheckedChange = { checked ->
                                val nextLimit = if (checked && effectiveLimit <= defaultWeeklyLimit) {
                                    defaultWeeklyLimit + 4
                                } else if (!checked) {
                                    null
                                } else {
                                    effectiveLimit
                                }
                                val next = draftSettings.withWeeklyLimitFor(
                                    courseCode = matrix.courseCode,
                                    limit = nextLimit,
                                    defaultLimit = defaultWeeklyLimit
                                )
                                draftSettings = next
                                onSaveRuleSettings(next)
                            }
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        limitOptions.forEach { hours ->
                            val isSelected = effectiveLimit == hours
                            val label = when {
                                hours == defaultWeeklyLimit -> "${hours}h (padrão)"
                                hours > defaultWeeklyLimit -> "${hours}h (+${hours - defaultWeeklyLimit}h)"
                                else -> "${hours}h (${hours - defaultWeeklyLimit}h)"
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    val next = draftSettings.withWeeklyLimitFor(
                                        courseCode = matrix.courseCode,
                                        limit = if (hours == defaultWeeklyLimit) null else hours,
                                        defaultLimit = defaultWeeklyLimit
                                    )
                                    draftSettings = next
                                    onSaveRuleSettings(next)
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall.tabularNums()) },
                                shape = CampusRadius.ControlShape,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                }
            }

            // Card Períodos Consecutivos (PC)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timeline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "Períodos consecutivos (PC)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Alerta visual não-bloqueante para disciplinas adiantadas",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = draftSettings.showConsecutivePeriodsAlert,
                            onCheckedChange = { checked ->
                                val next = draftSettings.copy(showConsecutivePeriodsAlert = checked)
                                draftSettings = next
                                onSaveRuleSettings(next)
                            }
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(3, 4, 5, 6).forEach { window ->
                            FilterChip(
                                selected = draftSettings.consecutivePeriodsWindow == window,
                                onClick = {
                                    val next = draftSettings.copy(consecutivePeriodsWindow = window)
                                    draftSettings = next
                                    onSaveRuleSettings(next)
                                },
                                label = { Text("$window períodos", style = MaterialTheme.typography.labelSmall.tabularNums()) },
                                shape = CampusRadius.ControlShape,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }

                    val earliest = windowInfo.earliestPendingMandatoryPeriod
                    val maxRegular = windowInfo.maxRegularPeriod
                    val infoLine = when {
                        !draftSettings.showConsecutivePeriodsAlert -> "Alerta de períodos consecutivos desativado."
                        earliest == null -> "Todas as obrigatórias desta matriz estão concluídas."
                        maxRegular != null -> "Pendência mais antiga: ${earliest}º período · Faixa regular: ${earliest}º ao ${maxRegular}º"
                        else -> "Pendência mais antiga: ${earliest}º período"
                    }
                    Text(
                        text = infoLine,
                        style = MaterialTheme.typography.labelSmall.tabularNums(),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Checklist do 1º Ajuste (Minha UFOP)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Checklist do 1º Ajuste (Minha UFOP)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                val hasIncreaseRequest = isIncreaseActive
                if (colegiadoItems.isEmpty() && departamentoItems.isEmpty() && adaptationItems.isEmpty() && !hasIncreaseRequest) {
                    Text(
                        text = "Nenhum requerimento ativo nesta matriz. Toque em uma disciplina bloqueada ou mantenha pressionado qualquer card para registrar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    if (colegiadoItems.isNotEmpty() || hasIncreaseRequest) {
                        ChecklistGroupLabel("Colegiado do Curso")
                        Surface(
                            shape = CampusRadius.CardShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = campusCardBorder(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (hasIncreaseRequest) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(amberText)
                                        )
                                        Text(
                                            text = "Aumento de carga horária: ${defaultWeeklyLimit}h → ${effectiveLimit}h (+${effectiveLimit - defaultWeeklyLimit}h)",
                                            style = MaterialTheme.typography.bodySmall.tabularNums(),
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                colegiadoItems.forEach { (course, ov) ->
                                    val tags = buildList {
                                        if (ov.prerequisiteWaived) add("Quebra pré-req/CH")
                                        if (ov.consecutivePeriodWaived) add("Quebra PC")
                                    }.joinToString(" · ")
                                    ChecklistCourseRow(
                                        course = course,
                                        detail = tags,
                                        statusLabel = ov.requestStatus.label,
                                        accentColor = amberText,
                                        onClick = { onOpenCourse(course) }
                                    )
                                }
                            }
                        }
                    }

                    if (departamentoItems.isNotEmpty()) {
                        ChecklistGroupLabel("Departamentos")
                        Surface(
                            shape = CampusRadius.CardShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = campusCardBorder(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                departamentoItems.forEach { (course, ov) ->
                                    ChecklistCourseRow(
                                        course = course,
                                        detail = ov.seatOrClassRequest.label,
                                        statusLabel = ov.requestStatus.label,
                                        accentColor = slateText,
                                        onClick = { onOpenCourse(course) }
                                    )
                                }
                            }
                        }
                    }

                    if (adaptationItems.isNotEmpty()) {
                        ChecklistGroupLabel("Adaptações de matriz")
                        Surface(
                            shape = CampusRadius.CardShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = campusCardBorder(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                adaptationItems.forEach { (course, ov) ->
                                    ChecklistCourseRow(
                                        course = course,
                                        detail = if (ov.roleOverride == DynamicCourseRoleOverride.WAIVED) {
                                            "Dispensada" + if (ov.countsAsPrereqWhenWaived) " · conta como pré-req" else ""
                                        } else {
                                            "Reclassificada como ${ov.roleOverride.label}"
                                        },
                                        statusLabel = "Editar",
                                        accentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        onClick = { onOpenCourse(course) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (hasAnythingCustom) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onResetAll,
                        modifier = Modifier.heightIn(min = minTouch)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restaurar padrão")
                    }
                    Button(
                        onClick = onDismiss,
                        shape = CampusRadius.ControlShape,
                        modifier = Modifier.heightIn(min = minTouch)
                    ) {
                        Text("Concluir")
                    }
                }
            } else {
                Button(
                    onClick = onDismiss,
                    shape = CampusRadius.ControlShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minTouch)
                ) {
                    Text("Fechar")
                }
            }

            Spacer(modifier = Modifier.height(16.dp).navigationBarsPadding())
        }
    }
}

@Composable
private fun ChecklistGroupLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun ChecklistCourseRow(
    course: DynamicCourseNode,
    detail: String,
    statusLabel: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(CampusRadius.ControlShape)
            .clickable(
                onClickLabel = "Abrir requerimentos de ${course.code}",
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "${course.code}, ${course.name}. $detail · $statusLabel. Toque para editar."
            }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "${course.code} · ${course.name}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
