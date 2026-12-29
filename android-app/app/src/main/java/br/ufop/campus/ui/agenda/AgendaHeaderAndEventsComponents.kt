package br.ufop.campus.ui.agenda

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.agenda.AcademicTermPhase
import br.ufop.campus.core.agenda.AcademicTermStatus
import br.ufop.campus.core.ffi.AcademicCalendarEvent
import br.ufop.campus.ui.components.formatIsoToBrDate
import br.ufop.campus.ui.designsystem.CampusBannerItem
import br.ufop.campus.ui.designsystem.CampusBannerPriority
import br.ufop.campus.ui.designsystem.CampusGroupedList
import br.ufop.campus.ui.designsystem.CampusHeaderIconAction
import br.ufop.campus.ui.designsystem.CampusLeadingIcon
import br.ufop.campus.ui.designsystem.CampusLimits
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusPageHeader
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.CampusStaggeredReveal
import br.ufop.campus.ui.designsystem.CampusSurfaceCard
import br.ufop.campus.ui.theme.DarkStatusCancelledAmber
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.tabularNums
import java.time.LocalDate
import java.util.Locale

internal const val AGENDA_BANNER_ERROR_ID = "agenda_action_error"
internal const val AGENDA_BANNER_SEMESTER_ID = "agenda_semester_range"
internal const val AGENDA_BANNER_STATUS_ID = "agenda_status_info"

private const val COLLAPSED_CALENDAR_EVENTS_LIMIT = 3

private val PT_BR_CALENDAR_MONTHS = arrayOf(
    "jan", "fev", "mar", "abr", "mai", "jun",
    "jul", "ago", "set", "out", "nov", "dez"
)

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

internal fun buildAgendaHeaderSubtitle(
    dayStatusLabel: String,
    campusCity: String,
    weatherTempC: Int
): String {
    val weatherPart = if (campusCity.isNotBlank()) {
        "$campusCity, $weatherTempC °C"
    } else {
        "$weatherTempC °C"
    }
    return if (dayStatusLabel.isNotBlank()) {
        "$dayStatusLabel · $weatherPart"
    } else {
        weatherPart
    }
}

@Composable
internal fun AgendaHeaderSection(
    campusCity: String,
    weatherTempC: Int,
    isDark: Boolean,
    dayStatusLabel: String = "Dia livre",
    onAddCommitmentClick: (() -> Unit)? = null
) {
    val subtitle = buildAgendaHeaderSubtitle(
        dayStatusLabel = dayStatusLabel,
        campusCity = campusCity,
        weatherTempC = weatherTempC
    )
    CampusPageHeader(
        title = "Hoje",
        subtitle = subtitle,
        trailingAction = onAddCommitmentClick?.let { onAdd ->
            {
                CampusHeaderIconAction(
                    icon = Icons.Rounded.Add,
                    contentDescription = "Adicionar compromisso",
                    onClick = onAdd
                )
            }
        }
    )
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
    largeTouchTargets: Boolean,
    staggerIndex: Int? = null,
    staggerKey: Any = Unit
) {
    item(
        key = "${keyPrefix}_academic_events_card",
        contentType = "academic_events_card"
    ) {
        val blockContent: @Composable () -> Unit = {
            UpcomingAcademicEventsSection(
                events = model.displayedEvents,
                expanded = expanded,
                onToggleExpanded = onToggleExpanded,
                reduceMotion = reduceMotion,
                largeTouchTargets = largeTouchTargets
            )
        }
        if (staggerIndex != null) {
            CampusStaggeredReveal(
                index = staggerIndex,
                reduceMotion = reduceMotion,
                key = staggerKey
            ) {
                blockContent()
            }
        } else {
            blockContent()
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
    val model = buildAcademicEventsDisplayModel(
        events = events,
        selectedIsoDate = selectedIsoDate
    )
    UpcomingAcademicEventsSection(
        events = model.displayedEvents,
        expanded = expanded,
        onToggleExpanded = { expanded = !expanded },
        reduceMotion = reduceMotion,
        largeTouchTargets = largeTouchTargets
    )
}

@Composable
private fun UpcomingAcademicEventsSection(
    events: List<AcademicCalendarEvent>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    reduceMotion: Boolean,
    largeTouchTargets: Boolean
) {
    val accentColor = campusAccentTextColor()
    val hasMoreThanCollapsed = events.size > COLLAPSED_CALENDAR_EVENTS_LIMIT
    val visibleEvents = if (expanded || !hasMoreThanCollapsed) {
        events
    } else {
        events.take(COLLAPSED_CALENDAR_EVENTS_LIMIT)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Próximos no calendário",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )

            if (hasMoreThanCollapsed) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (expanded) "Ver menos" else "Ver tudo",
                    style = MaterialTheme.typography.labelLarge,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CampusRadius.ControlShape)
                        .semantics {
                            stateDescription = if (expanded) "Expandido" else "Recolhido"
                        }
                        .clickable(
                            role = Role.Button,
                            onClickLabel = if (expanded) "Mostrar menos eventos" else "Ver todos os eventos do calendário",
                            onClick = onToggleExpanded
                        )
                        .padding(
                            horizontal = 6.dp,
                            vertical = if (largeTouchTargets) 12.dp else 6.dp
                        )
                )
            }
        }

        if (visibleEvents.isEmpty()) {
            CampusSurfaceCard(
                contentPadding = PaddingValues(CampusSpacing.Lg)
            ) {
                Text(
                    text = "Nenhum evento carregado ainda. Feriados, recessos e marcos do calendário acadêmico aparecem aqui quando disponíveis.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            AnimatedContent(
                targetState = visibleEvents,
                transitionSpec = { CampusMotion.crossfadeTransform(reduceMotion) },
                label = "UpcomingAcademicEventsList"
            ) { itemsToShow ->
                CampusGroupedList(
                    items = itemsToShow,
                    showDividers = false,
                    itemSpacing = CampusSpacing.Md,
                    contentPadding = PaddingValues(horizontal = CampusSpacing.Lg, vertical = 14.dp)
                ) { _, event ->
                    AcademicEventRow(event = event)
                }
            }
        }
    }
}

@Composable
private fun AcademicEventRow(
    event: AcademicCalendarEvent
) {
    val accentColor = campusAccentTextColor()
    val monthLower = event.monthShort.trim().lowercase(Locale("pt", "BR"))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = buildString {
                    append("${event.dayNumber} $monthLower: ${event.title}")
                    if (event.category.isNotBlank()) {
                        append(", ${event.category}")
                    }
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
    ) {
        Column(
            modifier = Modifier.width(42.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = event.dayNumber,
                style = MaterialTheme.typography.titleMedium.tabularNums(),
                color = accentColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = monthLower,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (event.category.isNotBlank()) {
                Text(
                    text = event.category,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
    val accentColor = accessibleTextColor(accentBase, isDark, MaterialTheme.colorScheme.surface)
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
        useSurface2 = false,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
        ) {
            CampusLeadingIcon(
                icon = Icons.Outlined.EventAvailable,
                tint = accentColor,
                size = 20.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                ) {
                    Text(
                        text = "Radar de prazos",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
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
                imageVector = Icons.Rounded.ChevronRight,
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
                "As aulas de $nextLabel voltam em $nextDate ($daysPhrase). Seus compromissos seguem ativos."
            } else if (nextLabel != null && nextDate != null) {
                "As aulas de $nextLabel voltam em $nextDate. Seus compromissos seguem ativos."
            } else {
                "Aulas regulares pausadas durante as férias. Seus compromissos seguem ativos."
            }
            AcademicTermBannerCopy(
                badge = "FÉRIAS",
                title = "Semestre ${status.activeSemester} encerrado. Boas férias!",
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

private fun formatIsoToShortDayMonth(isoDate: String?): String? {
    if (isoDate.isNullOrBlank()) return null
    val parsed = runCatching { LocalDate.parse(isoDate.trim()) }.getOrNull() ?: return null
    val monthShort = PT_BR_CALENDAR_MONTHS.getOrElse(parsed.monthValue - 1) { "" }
    return "${parsed.dayOfMonth} $monthShort".trim()
}

private fun formatDaysCounter(days: Int?): String? = when {
    days == null -> null
    days <= 0 -> "Hoje"
    days == 1 -> "1 dia"
    else -> "$days dias"
}

/**
 * Card editorial calmo exibido na Agenda durante férias, recesso, feriados, exames especiais
 * ou reta final (Rodada 3 · Opção A: sem pílula de badge, hairline estrutural e única ação inline).
 */
@Composable
internal fun AcademicTermStatusCard(
    status: AcademicTermStatus,
    isDark: Boolean,
    largeTouchTargets: Boolean,
    onOpenTimetable: () -> Unit,
    onOpenActivities: () -> Unit,
    hasItemsOnDay: Boolean = false
) {
    val copy = resolveAcademicTermBannerCopy(status) ?: return
    val onActionClick = if (copy.isActivitiesAction) onOpenActivities else onOpenTimetable
    val minTouchHeight = if (largeTouchTargets) 56.dp else 48.dp

    val shortReturnDate = formatIsoToShortDayMonth(status.nextSemesterStartIso)
    val accentColor = when (status.phase) {
        AcademicTermPhase.FINALS_STRETCH, AcademicTermPhase.SPECIAL_EXAMS ->
            accessibleTextColor(
                if (isDark) DarkStatusCancelledAmber else StatusCancelledAmber,
                isDarkSurface = isDark
            )
        else -> campusAccentTextColor()
    }

    val eyebrowLeft = when (status.phase) {
        AcademicTermPhase.VACATION_AFTER_TERM ->
            if (shortReturnDate != null) "Férias · volta em $shortReturnDate" else "Férias"
        AcademicTermPhase.PRE_TERM_BREAK ->
            if (shortReturnDate != null) "Recesso · início em $shortReturnDate" else "Recesso"
        AcademicTermPhase.HOLIDAY_OR_RECESS -> "Sem aulas"
        AcademicTermPhase.SPECIAL_EXAMS -> "Exames especiais"
        AcademicTermPhase.FINALS_STRETCH -> "Reta final"
        AcademicTermPhase.IN_TERM -> ""
    }

    val trailingCounter = when (status.phase) {
        AcademicTermPhase.VACATION_AFTER_TERM, AcademicTermPhase.PRE_TERM_BREAK ->
            formatDaysCounter(status.daysUntilNextSemester)
        AcademicTermPhase.SPECIAL_EXAMS, AcademicTermPhase.FINALS_STRETCH ->
            formatDaysCounter(status.daysRemainingInTerm)
        else -> null
    }

    val displayTitle = when (status.phase) {
        AcademicTermPhase.VACATION_AFTER_TERM -> "Semestre ${status.activeSemester} encerrado"
        else -> copy.title
    }

    val displayBody = when (status.phase) {
        AcademicTermPhase.VACATION_AFTER_TERM ->
            if (hasItemsOnDay) {
                "Aulas regulares pausadas. Seus avisos e lembretes seguem ativos."
            } else {
                "Nenhum compromisso hoje. Seus avisos e lembretes seguem ativos."
            }
        AcademicTermPhase.PRE_TERM_BREAK ->
            if (hasItemsOnDay) {
                "Aulas regulares ainda não começaram. Seus avisos e lembretes seguem ativos."
            } else {
                "Nenhum compromisso hoje. Seus avisos e lembretes seguem ativos."
            }
        else -> copy.subtitle
    }

    CampusSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = false) {
                contentDescription = "$eyebrowLeft. $displayTitle. $displayBody"
            },
        useSurface2 = false,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = eyebrowLeft,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (trailingCounter != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = trailingCounter,
                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = displayTitle,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = displayBody,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(14.dp))

        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
            thickness = 1.dp
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = minTouchHeight)
                .clip(CampusRadius.ControlShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = copy.actionLabel,
                    onClick = onActionClick
                )
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = copy.actionLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
