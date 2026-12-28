package br.ufop.campus.ui.agenda

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import br.ufop.campus.ui.designsystem.CampusAccordionChevronCapsule
import br.ufop.campus.ui.designsystem.CampusMotion
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.AcademicCalendarEvent
import br.ufop.campus.core.agenda.AcademicTermPhase
import br.ufop.campus.core.agenda.AcademicTermStatus
import br.ufop.campus.ui.components.formatIsoToBrDate
import br.ufop.campus.ui.designsystem.CampusBannerItem
import br.ufop.campus.ui.designsystem.CampusBannerPriority
import br.ufop.campus.ui.designsystem.CampusLimits
import br.ufop.campus.ui.designsystem.CampusPageHeader
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.CampusSurfaceCard
import br.ufop.campus.ui.theme.DarkStatusCancelledAmber
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.tabularNums
import java.time.LocalDate

internal const val AGENDA_BANNER_ERROR_ID = "agenda_action_error"
internal const val AGENDA_BANNER_SEMESTER_ID = "agenda_semester_range"
internal const val AGENDA_BANNER_STATUS_ID = "agenda_status_info"

/**
 * Mapeia os estados de aviso da Agenda para itens ordenados por prioridade no `CampusBannerHost`,
 * garantindo exibição de no máximo 1 banner simultâneo (`ERROR > WARNING > INFO`).
 */
internal fun buildAgendaBannerItems(
    actionErrorMessage: String?,
    semesterRangeNotice: String?,
    statusBannerMessage: String?
): List<CampusBannerItem> = buildList {
    actionErrorMessage?.takeIf { it.isNotBlank() }?.let { message ->
        add(
            CampusBannerItem(
                id = AGENDA_BANNER_ERROR_ID,
                priority = CampusBannerPriority.ERROR,
                title = "Não foi possível concluir",
                message = message,
                dismissible = true
            )
        )
    }
    semesterRangeNotice?.takeIf { it.isNotBlank() }?.let { notice ->
        add(
            CampusBannerItem(
                id = AGENDA_BANNER_SEMESTER_ID,
                priority = CampusBannerPriority.WARNING,
                title = "Fora do período letivo",
                message = notice,
                dismissible = true
            )
        )
    }
    statusBannerMessage?.takeIf { it.isNotBlank() }?.let { status ->
        add(
            CampusBannerItem(
                id = AGENDA_BANNER_STATUS_ID,
                priority = CampusBannerPriority.INFO,
                title = "Atualização",
                message = status,
                dismissible = true
            )
        )
    }
}

@Composable
internal fun AgendaHeaderSection(
    campusCity: String,
    weatherTempC: Int,
    isDark: Boolean
) {
    CampusPageHeader(
        title = "Hoje",
        trailingAction = {
            WeatherPillBadge(
                tempC = weatherTempC,
                isDark = isDark,
                campusCity = campusCity,
                modifier = Modifier
                    .padding(top = CampusSpacing.Xs)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "Clima em $campusCity: $weatherTempC graus Celsius"
                    }
            )
        }
    )
}

@Composable
internal fun WeatherPillBadge(
    tempC: Int,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    campusCity: String? = null
) {
    val label = if (!campusCity.isNullOrBlank()) {
        "$campusCity · $tempC °C"
    } else {
        "☀ $tempC °C"
    }

    Surface(
        modifier = modifier,
        shape = CampusRadius.ChipShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.72f else 0.85f),
        border = campusCardBorder()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = CampusSpacing.Md, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal data class AcademicEventsDisplayModel(
    val displayedEvents: List<AcademicCalendarEvent>,
    val badgeLabel: String,
    val rangeSummary: String?
)

internal fun buildAcademicEventsDisplayModel(
    events: List<AcademicCalendarEvent>,
    selectedIsoDate: String
): AcademicEventsDisplayModel {
    val referenceIso = runCatching { LocalDate.parse(selectedIsoDate) }
        .getOrDefault(LocalDate.now())
        .toString()
    val sortedEvents = events.sortedBy { it.eventDate }
    val upcomingEvents = sortedEvents.filter { it.eventDate >= referenceIso }
    val displayedEvents = upcomingEvents.ifEmpty { sortedEvents }
    val badgeLabel = when (displayedEvents.size) {
        0 -> "UFOP"
        1 -> "1 evento"
        else -> "${displayedEvents.size} eventos"
    }
    val rangeSummary = when {
        displayedEvents.isEmpty() -> null
        displayedEvents.size > 1 -> {
            val first = displayedEvents.first()
            val last = displayedEvents.last()
            val scopeLabel = if (upcomingEvents.isNotEmpty()) "Próximos marcos" else "Calendário do semestre"
            "$scopeLabel · ${first.dayNumber} ${first.monthShort} – ${last.dayNumber} ${last.monthShort}"
        }
        else -> "Ordem cronológica do semestre"
    }
    return AcademicEventsDisplayModel(
        displayedEvents = displayedEvents,
        badgeLabel = badgeLabel,
        rangeSummary = rangeSummary
    )
}

internal fun LazyListScope.academicEventsAccordionItems(
    keyPrefix: String,
    model: AcademicEventsDisplayModel,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    isDark: Boolean,
    reduceMotion: Boolean,
    largeTouchTargets: Boolean
) {
    val outerCorner = br.ufop.campus.ui.theme.CampusCardRadius
    val innerCorner = 8.dp
    val headerShape = if (expanded) {
        RoundedCornerShape(
            topStart = outerCorner,
            topEnd = outerCorner,
            bottomStart = innerCorner,
            bottomEnd = innerCorner
        )
    } else {
        CampusRadius.CardShape
    }

    item(
        key = "${keyPrefix}_academic_events_header",
        contentType = "academic_events_header"
    ) {
        val headerInteractionSource = remember { MutableInteractionSource() }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = headerShape,
            color = MaterialTheme.colorScheme.surface,
            border = campusCardBorder(),
            shadowElevation = campusCardElevation()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = if (largeTouchTargets) 56.dp else 48.dp)
                        .semantics(mergeDescendants = true) {
                            heading()
                            stateDescription = if (expanded) "Expandido" else "Recolhido"
                        }
                        .clickable(
                            interactionSource = headerInteractionSource,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = if (expanded) "Recolher próximos eventos" else "Expandir próximos eventos",
                            onClick = onToggleExpanded
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Próximos eventos do Calendário Acadêmico",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = model.badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    CampusAccordionChevronCapsule(
                        expanded = expanded,
                        interactionSource = headerInteractionSource,
                        reduceMotion = reduceMotion
                    )
                }
                if (expanded && model.rangeSummary != null) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    )
                    Text(
                        text = model.rangeSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (expanded) {
        if (model.displayedEvents.isEmpty()) {
            item(
                key = "${keyPrefix}_academic_event_empty",
                contentType = "academic_event_empty"
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(
                        topStart = innerCorner,
                        topEnd = innerCorner,
                        bottomStart = outerCorner,
                        bottomEnd = outerCorner
                    ),
                    color = MaterialTheme.colorScheme.surface,
                    border = campusCardBorder(),
                    shadowElevation = campusCardElevation()
                ) {
                    Text(
                        text = "Nenhum evento carregado ainda. Feriados, recessos e marcos do calendário acadêmico de referência aparecem aqui quando o calendário é atualizado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            itemsIndexed(
                items = model.displayedEvents,
                key = { index, event -> "academic_event_${keyPrefix}_${event.id}_$index" },
                contentType = { _, _ -> "academic_event_row" }
            ) { index, event ->
                val isLast = index == model.displayedEvents.lastIndex
                val rowShape = if (isLast) {
                    RoundedCornerShape(
                        topStart = innerCorner,
                        topEnd = innerCorner,
                        bottomStart = outerCorner,
                        bottomEnd = outerCorner
                    )
                } else {
                    RoundedCornerShape(innerCorner)
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = rowShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = campusCardBorder(),
                    shadowElevation = campusCardElevation()
                ) {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        AcademicEventRow(event = event, isDark = isDark)
                    }
                }
            }
        }
    }
}

@Composable
internal fun AcademicEventsAccordionCard(
    events: List<AcademicCalendarEvent>,
    selectedIsoDate: String,
    isDark: Boolean,
    reduceMotion: Boolean,
    largeTouchTargets: Boolean
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val headerInteractionSource = remember { MutableInteractionSource() }

    val referenceIso = remember(selectedIsoDate) {
        runCatching { LocalDate.parse(selectedIsoDate) }.getOrDefault(LocalDate.now()).toString()
    }
    val sortedEvents = remember(events) { events.sortedBy { it.eventDate } }
    val upcomingEvents = remember(sortedEvents, referenceIso) {
        sortedEvents.filter { it.eventDate >= referenceIso }
    }
    val displayedEvents = upcomingEvents.ifEmpty { sortedEvents }
    val badgeLabel = when (displayedEvents.size) {
        0 -> "UFOP"
        1 -> "1 evento"
        else -> "${displayedEvents.size} eventos"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = if (largeTouchTargets) 56.dp else 48.dp)
                    .semantics(mergeDescendants = true) {
                        heading()
                        stateDescription = if (expanded) "Expandido" else "Recolhido"
                    }
                    .clickable(
                        interactionSource = headerInteractionSource,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = if (expanded) "Recolher próximos eventos" else "Expandir próximos eventos"
                    ) { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Próximos eventos do Calendário Acadêmico",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                CampusAccordionChevronCapsule(
                    expanded = expanded,
                    interactionSource = headerInteractionSource,
                    reduceMotion = reduceMotion
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = CampusMotion.expandFadeEnter(reduceMotion),
                exit = CampusMotion.shrinkFadeExit(reduceMotion)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (displayedEvents.isEmpty()) {
                        Text(
                            text = "Nenhum evento carregado ainda. Feriados, recessos e marcos do calendário acadêmico de referência aparecem aqui quando o calendário é atualizado.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val rangeSummary = if (displayedEvents.size > 1) {
                            val first = displayedEvents.first()
                            val last = displayedEvents.last()
                            val scopeLabel = if (upcomingEvents.isNotEmpty()) "Próximos marcos" else "Calendário do semestre"
                            "$scopeLabel · ${first.dayNumber} ${first.monthShort} – ${last.dayNumber} ${last.monthShort}"
                        } else {
                            "Ordem cronológica do semestre"
                        }
                        Text(
                            text = rangeSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            displayedEvents.forEach { event ->
                                AcademicEventRow(event = event, isDark = isDark)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AcademicEventRow(
    event: AcademicCalendarEvent,
    isDark: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Column(
                modifier = Modifier
                    .width(52.dp)
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = event.dayNumber,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = event.monthShort.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = accessibleTextColor(MaterialTheme.colorScheme.primary, isDark),
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (event.category.isNotBlank()) {
                Text(
                    text = event.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun UrgentDeadlinesRadarCard(
    items: List<UrgentDeadlineItem>,
    isDark: Boolean,
    largeTouchTargets: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val lead = items.first()
    val extraCount = items.size - 1
    val accentBase = if (isDark) DarkStatusCancelledAmber else StatusCancelledAmber
    val accentColor = accessibleTextColor(accentBase, isDark, MaterialTheme.colorScheme.surfaceVariant)
    val whenLabel = if (lead.isDueToday) "Hoje" else "Amanhã"
    val timeLabel = lead.dueTime.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
    val countLabel = if (items.size == 1) "1 prazo urgente" else "${items.size} prazos urgentes"
    val previewLine = buildString {
        append("$whenLabel$timeLabel · ${lead.title}")
        if (extraCount > 0) {
            append(" (+$extraCount)")
        }
    }

    CampusSurfaceCard(
        modifier = modifier
            .defaultMinSize(
                minHeight = if (largeTouchTargets) CampusLimits.LargeTouchTarget else CampusLimits.MinTouchTarget
            )
            .semantics(mergeDescendants = true) {
                contentDescription = "Radar de prazos urgentes: $countLabel. $previewLine. Toque para abrir em Estudos."
            },
        useSurface2 = true,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            Surface(
                shape = CampusRadius.ChipShape,
                color = accentBase.copy(alpha = if (isDark) 0.20f else 0.14f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.EventAvailable,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier
                        .padding(CampusSpacing.Sm)
                        .size(18.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                ) {
                    Text(
                        text = "Radar de Prazos",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    Text(
                        text = countLabel,
                        style = MaterialTheme.typography.labelSmall.tabularNums(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = lead.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val extraSuffix = when {
                    extraCount == 1 -> " · +1 prazo"
                    extraCount > 1 -> " · +$extraCount prazos"
                    else -> ""
                }
                Text(
                    text = "$whenLabel$timeLabel$extraSuffix",
                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

internal data class AcademicTermBannerCopy(
    val badge: String,
    val title: String,
    val subtitle: String,
    val actionLabel: String,
    val isActivitiesAction: Boolean
)

internal fun resolveAcademicTermBannerCopy(status: AcademicTermStatus): AcademicTermBannerCopy? {
    return when (status.phase) {
        AcademicTermPhase.VACATION_AFTER_TERM -> {
            val nextLabel = status.nextSemesterLabel
            val nextDate = status.nextSemesterStartIso?.let { formatIsoToBrDate(it) }
            val days = status.daysUntilNextSemester
            val subtitle = if (nextLabel != null && nextDate != null && days != null) {
                val daysPhrase = when (days) {
                    0 -> "começam hoje"
                    1 -> "falta 1 dia"
                    else -> "faltam $days dias"
                }
                "As aulas de $nextLabel voltam em $nextDate ($daysPhrase).\nSeus compromissos seguem ativos."
            } else if (nextLabel != null && nextDate != null) {
                "As aulas de $nextLabel voltam em $nextDate.\nSeus compromissos seguem ativos."
            } else {
                "Aulas regulares pausadas durante as férias.\nSeus compromissos seguem ativos."
            }
            AcademicTermBannerCopy(
                badge = "FÉRIAS",
                title = "Semestre ${status.activeSemester} encerrado\nBoas férias!",
                subtitle = subtitle,
                actionLabel = if (nextLabel != null) "Ver grade de $nextLabel" else "Ver grade",
                isActivitiesAction = false
            )
        }
        AcademicTermPhase.PRE_TERM_BREAK -> {
            val startDate = status.nextSemesterStartIso?.let { formatIsoToBrDate(it) }
            val days = status.daysUntilNextSemester
            val subtitle = if (startDate != null && days != null) {
                val daysPhrase = when (days) {
                    0 -> "começam hoje"
                    1 -> "falta 1 dia"
                    else -> "faltam $days dias"
                }
                "As aulas de ${status.activeSemester} voltam em $startDate ($daysPhrase). Seus compromissos pessoais seguem ativos."
            } else {
                "As aulas regulares ainda não começaram; seus compromissos pessoais seguem ativos."
            }
            AcademicTermBannerCopy(
                badge = "RECESSO",
                title = "Aguardando ${status.activeSemester}",
                subtitle = subtitle,
                actionLabel = "Ver grade",
                isActivitiesAction = false
            )
        }
        AcademicTermPhase.SPECIAL_EXAMS -> {
            val days = status.daysRemainingInTerm
            val suffix = when {
                days == null -> ""
                days == 0 -> " · último dia hoje"
                days == 1 -> " · falta 1 dia"
                else -> " · faltam $days dias"
            }
            val nextLabel = status.nextSemesterLabel
            val nextDate = status.nextSemesterStartIso?.let { formatIsoToBrDate(it) }
            val returnPhrase = if (nextLabel != null && nextDate != null) {
                " As aulas de $nextLabel voltam em $nextDate."
            } else {
                ""
            }
            AcademicTermBannerCopy(
                badge = "EXAMES ESPECIAIS",
                title = "Aulas regulares de ${status.activeSemester} encerradas",
                subtitle = "Período de exames especiais$suffix.$returnPhrase Compromissos pessoais seguem visíveis.",
                actionLabel = "Ver atividades",
                isActivitiesAction = true
            )
        }
        AcademicTermPhase.FINALS_STRETCH -> {
            val days = status.daysRemainingInTerm ?: 0
            val title = when (days) {
                0 -> "Último dia de aulas regulares (${status.activeSemester})"
                1 -> "Falta 1 dia para encerrar as aulas (${status.activeSemester})"
                else -> "Faltam $days dias para encerrar as aulas (${status.activeSemester})"
            }
            AcademicTermBannerCopy(
                badge = "RETA FINAL",
                title = title,
                subtitle = "Revise provas, entregas e faltas antes do encerramento do período letivo.",
                actionLabel = "Ver atividades",
                isActivitiesAction = true
            )
        }
        AcademicTermPhase.HOLIDAY_OR_RECESS -> {
            AcademicTermBannerCopy(
                badge = "SEM AULAS",
                title = status.activeEventTitle ?: "Feriado ou recesso acadêmico",
                subtitle = "Aulas regulares suspensas nesta data; compromissos pessoais seguem normalmente.",
                actionLabel = "Ver grade",
                isActivitiesAction = false
            )
        }
        AcademicTermPhase.IN_TERM -> null
    }
}

/**
 * Card editorial contextual exibido na Agenda durante reta final de semestre, período de
 * exames especiais, feriados/recessos ou férias — oferecendo contagem regressiva e atalho discreto.
 */
@Composable
internal fun AcademicTermStatusCard(
    status: AcademicTermStatus,
    isDark: Boolean,
    largeTouchTargets: Boolean,
    onOpenTimetable: () -> Unit,
    onOpenActivities: () -> Unit
) {
    val copy = resolveAcademicTermBannerCopy(status) ?: return
    val badgeLabel = copy.badge
    val titleText = copy.title
    val subtitleText = copy.subtitle
    val actionLabel = copy.actionLabel
    val onActionClick = if (copy.isActivitiesAction) onOpenActivities else onOpenTimetable

    val accentBase = when (status.phase) {
        AcademicTermPhase.FINALS_STRETCH, AcademicTermPhase.SPECIAL_EXAMS ->
            if (isDark) DarkStatusCancelledAmber else StatusCancelledAmber
        else -> MaterialTheme.colorScheme.primary
    }
    val accentColor = accessibleTextColor(accentBase, isDarkSurface = isDark)
    val minTouchHeight = if (largeTouchTargets) 56.dp else 48.dp

    CampusSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = minTouchHeight)
            .semantics(mergeDescendants = true) {
                contentDescription = "$badgeLabel: $titleText. $subtitleText Toque para $actionLabel."
            },
        useSurface2 = true,
        onClick = onActionClick
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
