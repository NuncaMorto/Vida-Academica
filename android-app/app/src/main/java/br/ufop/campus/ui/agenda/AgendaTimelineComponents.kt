package br.ufop.campus.ui.agenda

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import br.ufop.campus.ui.theme.LocalCampusAccessibility

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import java.time.ZoneId
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.ufop.campus.core.agenda.AcademicTermPhase
import br.ufop.campus.core.agenda.AcademicTermStatus
import br.ufop.campus.core.ffi.AgendaTimelineItem
import br.ufop.campus.core.ffi.AttendanceStatus
import br.ufop.campus.core.ffi.TimelineItemKind
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.CampusPillRadius
import br.ufop.campus.ui.theme.DarkStatusAbsentRed
import br.ufop.campus.ui.theme.DarkStatusAttendingGreen
import br.ufop.campus.ui.theme.DarkStatusCancelledAmber
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.parseHexColor
import br.ufop.campus.ui.theme.tabularNums
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import java.util.Locale

internal data class CompactDaySummary(
    val dateToken: String,
    val countsToken: String,
    val compactLine: String,
    val spokenDescription: String
)

private val PT_BR_SHORT_MONTHS = arrayOf(
    "jan", "fev", "mar", "abr", "mai", "jun",
    "jul", "ago", "set", "out", "nov", "dez"
)

private fun ptBrShortWeekday(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
    DayOfWeek.MONDAY -> "Seg"
    DayOfWeek.TUESDAY -> "Ter"
    DayOfWeek.WEDNESDAY -> "Qua"
    DayOfWeek.THURSDAY -> "Qui"
    DayOfWeek.FRIDAY -> "Sex"
    DayOfWeek.SATURDAY -> "Sáb"
    DayOfWeek.SUNDAY -> "Dom"
}

internal fun buildCompactDaySummary(
    selectedIsoDate: String,
    formattedDate: String,
    classesCount: Int,
    commitmentsCount: Int,
    todayIsoDate: String = LocalDate.now().toString()
): CompactDaySummary {
    val parsedSelected = runCatching { LocalDate.parse(selectedIsoDate.trim()) }.getOrNull()
    val parsedToday = runCatching { LocalDate.parse(todayIsoDate.trim()) }.getOrNull()

    val dateToken = when {
        parsedSelected == null -> formatDaySummaryDateNoOrphan(formattedDate)
        parsedToday != null && parsedSelected == parsedToday -> "Hoje"
        parsedToday != null &&
            parsedSelected.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) ==
            parsedToday.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) ->
            "${ptBrShortWeekday(parsedSelected.dayOfWeek)}, ${parsedSelected.dayOfMonth}"
        else -> {
            val monthShort = PT_BR_SHORT_MONTHS.getOrElse(parsedSelected.monthValue - 1) { "" }
            "${parsedSelected.dayOfMonth} $monthShort".trim()
        }
    }

    val safeClasses = classesCount.coerceAtLeast(0)
    val safeCommitments = commitmentsCount.coerceAtLeast(0)
    val classesLabel = if (safeClasses == 1) "1 aula" else "$safeClasses aulas"
    val commitmentsFullLabel = if (safeCommitments == 1) "1 compromisso" else "$safeCommitments compromissos"

    val countsToken = when {
        safeClasses > 0 && safeCommitments > 0 -> "$classesLabel • $commitmentsFullLabel"
        safeClasses > 0 -> classesLabel
        safeCommitments > 0 -> commitmentsFullLabel
        else -> "Dia livre"
    }

    val spokenCounts = when {
        safeClasses > 0 && safeCommitments > 0 -> "$classesLabel e $commitmentsFullLabel"
        safeClasses > 0 -> classesLabel
        safeCommitments > 0 -> commitmentsFullLabel
        else -> "nenhuma aula nem compromisso"
    }

    val spokenDate = formattedDate.trim().ifBlank { dateToken }
    return CompactDaySummary(
        dateToken = dateToken,
        countsToken = countsToken,
        compactLine = "$dateToken · $countsToken",
        spokenDescription = "$spokenDate, $spokenCounts"
    )
}

@Composable
internal fun rememberCurrentLocalDate(): LocalDate {
    val lifecycleOwner = LocalLifecycleOwner.current
    var today by remember { mutableStateOf(LocalDate.now()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val current = LocalDate.now()
                if (current != today) {
                    today = current
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(today) {
        val nextMidnightMs = today.plusDays(1)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val delayMs = (nextMidnightMs - System.currentTimeMillis() + 1_000L).coerceAtLeast(1_000L)
        delay(delayMs)
        val current = LocalDate.now()
        if (current != today) {
            today = current
        }
    }

    return today
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DaySummaryHeader(
    selectedIsoDate: String,
    formattedDate: String,
    classesCount: Int,
    commitmentsCount: Int,
    largeTouchTargets: Boolean,
    onAddCommitmentClick: () -> Unit
) {
    val todayIso = rememberCurrentLocalDate().toString()
    val summary = remember(selectedIsoDate, formattedDate, classesCount, commitmentsCount, todayIso) {
        buildCompactDaySummary(
            selectedIsoDate = selectedIsoDate,
            formattedDate = formattedDate,
            classesCount = classesCount,
            commitmentsCount = commitmentsCount,
            todayIsoDate = todayIso
        )
    }
    val allowWrap = LocalConfiguration.current.fontScale >= 1.3f
    val onBackgroundColor = MaterialTheme.colorScheme.onBackground
    val secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant
    val styledLine = remember(summary, onBackgroundColor, secondaryColor) {
        buildAnnotatedString {
            withStyle(
                SpanStyle(
                    color = onBackgroundColor,
                    fontWeight = FontWeight.Bold
                )
            ) {
                append(summary.dateToken)
            }
            withStyle(
                SpanStyle(
                    color = secondaryColor,
                    fontWeight = FontWeight.Medium
                )
            ) {
                append(" · ")
                append(summary.countsToken)
            }
        }
    }

    val summaryText: @Composable (Modifier) -> Unit = { textModifier ->
        Text(
            text = styledLine,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 15.sp,
                lineHeight = 20.sp
            ).tabularNums(),
            maxLines = if (allowWrap) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = textModifier.semantics(mergeDescendants = true) {
                heading()
                contentDescription = summary.spokenDescription
            }
        )
    }

    val addButtonVisualSize = if (largeTouchTargets) 48.dp else 40.dp
    val addButton: @Composable () -> Unit = {
        Surface(
            onClick = onAddCommitmentClick,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(addButtonVisualSize)
                .clip(CircleShape)
                .semantics { role = Role.Button },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            border = campusCardBorder()
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Adicionar compromisso",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }

    if (allowWrap) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.Start),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            summaryText(Modifier.align(Alignment.CenterVertically))
            addButton()
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            summaryText(Modifier.weight(1f))
            Spacer(modifier = Modifier.width(10.dp))
            addButton()
        }
    }
}

@Composable
internal fun NextClassHeroCard(
    preview: NextClassPreview,
    isSameSelectedDay: Boolean,
    isDark: Boolean,
    largeTouchTargets: Boolean,
    onJumpToNextClass: () -> Unit
) {
    val accentBase = if (preview.isHappeningNow) StatusAttendingGreen else MaterialTheme.colorScheme.primary
    val accentTextColor = accessibleTextColor(accentBase, isDark)
    val cleanLocation = remember(preview.location) { sanitizeAgendaLocation(preview.location) }
    val statusBadgeLabel = if (preview.isHappeningNow) {
        "Em andamento agora"
    } else {
        "Próxima aula · ${preview.dayLabel}"
    }
    val isNavigable = !isSameSelectedDay
    val cardDescription = buildString {
        append(statusBadgeLabel)
        append(": ${preview.courseName}")
        append(", das ${preview.startTime} às ${preview.endTime}")
        if (cleanLocation.isNotBlank()) append(", local $cleanLocation")
        if (isNavigable) append(". Toque para abrir este dia na agenda")
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (largeTouchTargets) 64.dp else 56.dp)
            .clip(RoundedCornerShape(CampusCardRadius))
            .semantics(mergeDescendants = true) {
                contentDescription = cardDescription
                if (isNavigable) role = Role.Button
            }
            .then(
                if (isNavigable) {
                    Modifier.clickable(
                        onClickLabel = "Ir para o dia da próxima aula",
                        onClick = onJumpToNextClass
                    )
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(CampusCardRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = campusCardBorder(1.5.dp),
        shadowElevation = campusCardElevation()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
                    val liveDotAlphaState = if (preview.isHappeningNow && !reduceMotion) {
                        val pulseTransition = rememberInfiniteTransition(label = "AgendaLiveClassPulse")
                        pulseTransition.animateFloat(
                            initialValue = 1f,
                            targetValue = 0.35f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 1200),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "AgendaLiveClassAlpha"
                        )
                    } else {
                        null
                    }
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .graphicsLayer { alpha = liveDotAlphaState?.value ?: 1f }
                            .clip(CircleShape)
                            .background(accentTextColor)
                    )
                    Text(
                        text = statusBadgeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = accentTextColor,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = preview.courseName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append("${preview.startTime}–${preview.endTime}")
                        if (cleanLocation.isNotBlank()) {
                            append(" · $cleanLocation")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isNavigable) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = accentTextColor,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AgendaEmptyStateCard(
    hasCoursesInSemester: Boolean,
    nextClassPreview: NextClassPreview?,
    largeTouchTargets: Boolean,
    onJumpToNextClass: () -> Unit,
    onAddCommitmentClick: () -> Unit,
    academicTermStatus: AcademicTermStatus? = null,
    isDark: Boolean = false,
    onOpenTimetable: () -> Unit = {},
    onOpenActivities: () -> Unit = {}
) {
    val embeddedTermCopy = academicTermStatus
        ?.takeIf { it.shouldSuppressRegularClasses }
        ?.let { resolveAcademicTermBannerCopy(it) }
    val actionableNextClass = if (hasCoursesInSemester && embeddedTermCopy == null) {
        nextClassPreview
    } else {
        null
    }

    val badgeAccentBase = when (academicTermStatus?.phase) {
        AcademicTermPhase.SPECIAL_EXAMS, AcademicTermPhase.FINALS_STRETCH ->
            if (isDark) DarkStatusCancelledAmber else StatusCancelledAmber
        else -> MaterialTheme.colorScheme.primary
    }
    val badgeAccentColor = accessibleTextColor(badgeAccentBase, isDark)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(CampusCardRadius),
        color = MaterialTheme.colorScheme.surface,
        border = campusCardBorder(),
        shadowElevation = campusCardElevation()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (embeddedTermCopy != null) {
                Surface(
                    shape = RoundedCornerShape(CampusPillRadius),
                    color = badgeAccentBase.copy(alpha = if (isDark) 0.20f else 0.12f)
                ) {
                    Text(
                        text = embeddedTermCopy.badge,
                        style = MaterialTheme.typography.labelSmall.tabularNums(),
                        color = badgeAccentColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = embeddedTermCopy.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = embeddedTermCopy.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minHeight = if (largeTouchTargets) 54.dp else 42.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(
                                role = Role.Button,
                                onClick = onAddCommitmentClick
                            ),
                        shape = RoundedCornerShape(CampusPillRadius),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = campusCardBorder()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "+ Adicionar compromisso",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(
                                    horizontal = 16.dp,
                                    vertical = if (largeTouchTargets) 12.dp else 9.dp
                                )
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minHeight = if (largeTouchTargets) 54.dp else 42.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(
                                role = Role.Button,
                                onClick = if (embeddedTermCopy.isActivitiesAction) onOpenActivities else onOpenTimetable
                            ),
                        shape = RoundedCornerShape(CampusPillRadius),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = campusCardBorder()
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = embeddedTermCopy.actionLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(
                                    horizontal = 16.dp,
                                    vertical = if (largeTouchTargets) 12.dp else 9.dp
                                )
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = if (hasCoursesInSemester) {
                        "Dia livre no campus"
                    } else {
                        "Sua agenda está pronta para começar"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (hasCoursesInSemester) {
                        "Nenhuma aula ou compromisso agendado para este dia."
                    } else {
                        "Adicione um compromisso aqui ou importe seu Atestado de Matrícula (PDF) na aba Estudos (Matérias) ou Perfil para preencher suas aulas."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minHeight = if (largeTouchTargets) 54.dp else 42.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            role = Role.Button,
                            onClick = if (actionableNextClass != null) onJumpToNextClass else onAddCommitmentClick
                        ),
                    shape = RoundedCornerShape(CampusPillRadius),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = campusCardBorder()
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (actionableNextClass != null) {
                                "Ver próxima aula (${actionableNextClass.dayLabel})"
                            } else {
                                "+ Adicionar compromisso"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(
                                horizontal = 16.dp,
                                vertical = if (largeTouchTargets) 12.dp else 9.dp
                            )
                        )
                    }
                }
            }
        }
    }
}

private fun sanitizeAgendaLocation(raw: String): String {
    return raw
        .replace('•', '·')
        .replace(Regex("\\s+[–—-]\\s+"), " · ")
        .split("·")
        .map { segment ->
            segment.trim().trim { ch ->
                ch == '-' || ch == '–' || ch == '—' || ch == '·' || ch == '/' || ch == ',' || ch == ':' || ch == '.'
            }.trim()
        }
        .filter { it.isNotEmpty() }
        .distinct()
        .joinToString(" · ")
}

private fun sanitizeAgendaSubtitle(raw: String): String {
    return raw.split("·")
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.equals("Docente UFOP", ignoreCase = true) }
        .joinToString(" · ")
}

private fun attendanceStatusLabel(status: AttendanceStatus, isExamDay: Boolean = false): String =
    if (isExamDay) {
        when (status) {
            AttendanceStatus.ATTENDING -> "Vou à prova"
            AttendanceStatus.ABSENT -> "Fazer substitutiva"
            AttendanceStatus.CANCELLED -> "Prova adiada"
        }
    } else {
        when (status) {
            AttendanceStatus.ATTENDING -> "Vou à aula"
            AttendanceStatus.ABSENT -> "Vou faltar"
            AttendanceStatus.CANCELLED -> "Aula cancelada"
        }
    }

private fun attendanceStatusBorderColor(
    status: AttendanceStatus,
    isDark: Boolean,
    isExamDay: Boolean = false
) = when (status) {
    AttendanceStatus.ATTENDING -> if (isDark) DarkStatusAttendingGreen else StatusAttendingGreen
    AttendanceStatus.ABSENT -> if (isExamDay) {
        if (isDark) DarkStatusCancelledAmber else StatusCancelledAmber
    } else {
        if (isDark) DarkStatusAbsentRed else StatusAbsentRed
    }
    AttendanceStatus.CANCELLED -> if (isDark) DarkStatusCancelledAmber else StatusCancelledAmber
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AgendaTimelineCard(
    item: AgendaTimelineItem,
    isDark: Boolean,
    largeTouchTargets: Boolean,
    inlineNextClassLabel: String? = null,
    onClick: () -> Unit
) {
    val themeController = LocalCampusThemeController.current
    val highContrast = LocalCampusAccessibility.current.settings.highContrastMode
    val isExamDay = !item.examTitle.isNullOrBlank()
    val statusBorderColor = if (themeController.attendanceIndicatorStyle == "CARD_BORDER") {
        item.status?.let { attendanceStatusBorderColor(it, isDark, isExamDay = isExamDay) }
    } else {
        null
    }
    val useBorderIndicator = statusBorderColor != null
    val accentColor = parseHexColor(item.colorHex)
    val isClickable = (item.kind == TimelineItemKind.CLASS_SESSION && item.slotId != null) ||
        item.kind == TimelineItemKind.COMMITMENT
    val cleanLocation = remember(item.location) { sanitizeAgendaLocation(item.location) }
    val cleanSubtitle = remember(item.subtitle) { sanitizeAgendaSubtitle(item.subtitle) }
    val cardBorder = if (statusBorderColor != null) {
        BorderStroke(
            width = if (highContrast) 2.dp else 1.75.dp,
            color = statusBorderColor
        )
    } else {
        campusCardBorder(if (inlineNextClassLabel != null) 1.5.dp else 1.dp)
    }

    val cardContentDescription = remember(item, cleanLocation, cleanSubtitle, inlineNextClassLabel) {
        buildString {
            if (item.kind == TimelineItemKind.COMMITMENT) {
                append("Compromisso: ")
            } else if (isExamDay) {
                append("Dia de prova (${item.examTitle}): ")
            } else {
                append("Aula: ")
            }
            append(item.title)
            if (inlineNextClassLabel != null) append(". $inlineNextClassLabel")
            append(". Horário: ${item.startTime} às ${item.endTime}")
            item.status?.let { append(". Status: ${attendanceStatusLabel(it, isExamDay = isExamDay)}") }
            if (cleanLocation.isNotBlank()) append(". Local: $cleanLocation")
            if (cleanSubtitle.isNotBlank()) append(". $cleanSubtitle")
            item.weatherTempC?.let { append(". Previsão: $it graus Celsius") }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (largeTouchTargets) 56.dp else 0.dp)
            .clip(RoundedCornerShape(CampusCardRadius))
            .semantics(mergeDescendants = true) {
                contentDescription = cardContentDescription
                if (isClickable) role = Role.Button
            }
            .then(
                if (isClickable) {
                    Modifier.clickable(
                        onClickLabel = if (item.kind == TimelineItemKind.CLASS_SESSION) {
                            "Registrar presença ou editar aula"
                        } else {
                            "Abrir detalhes do compromisso"
                        },
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(CampusCardRadius),
        color = if (inlineNextClassLabel != null) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = cardBorder,
        shadowElevation = campusCardElevation()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Barra vertical colorida à esquerda (4dp de largura, cantos arredondados)
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(CampusPillRadius))
                    .background(accentColor)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Pílula destacada em Dia de Prova (unifica os horários da matéria)
                if (isExamDay) {
                    val examBadgeColor = accessibleTextColor(StatusCancelledAmber, isDark)
                    Surface(
                        shape = RoundedCornerShape(CampusPillRadius),
                        color = StatusCancelledAmber.copy(alpha = if (isDark) 0.22f else 0.16f),
                        border = BorderStroke(1.dp, examBadgeColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "Dia de prova · ${item.examTitle}",
                            style = MaterialTheme.typography.labelSmall,
                            color = examBadgeColor,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                // Linha superior: Título com até 2 linhas para nomes longos
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )

                // Horário tabular + badge de status + pílula viva (AGORA / EM X MIN) ou compromisso
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${item.startTime}–${item.endTime}",
                        style = MaterialTheme.typography.labelLarge.tabularNums(),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )

                    if (!useBorderIndicator) {
                        item.status?.let { status ->
                            Box(modifier = Modifier.align(Alignment.CenterVertically)) {
                                AttendanceStatusBadge(
                                    status = status,
                                    isDark = isDark,
                                    isExamDay = isExamDay
                                )
                            }
                        }
                    }

                    if (inlineNextClassLabel != null) {
                        val isNowBadge = inlineNextClassLabel.equals("AGORA", ignoreCase = true)
                        Surface(
                            modifier = Modifier.align(Alignment.CenterVertically),
                            shape = RoundedCornerShape(CampusPillRadius),
                            color = if (isNowBadge) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            }
                        ) {
                            Text(
                                text = inlineNextClassLabel.uppercase(Locale("pt", "BR")),
                                style = MaterialTheme.typography.labelSmall.tabularNums(),
                                color = if (isNowBadge) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (item.kind == TimelineItemKind.COMMITMENT) {
                        Surface(
                            modifier = Modifier.align(Alignment.CenterVertically),
                            shape = RoundedCornerShape(CampusPillRadius),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = "Compromisso",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // Localização / EAD
                if (cleanLocation.isNotBlank()) {
                    Text(
                        text = cleanLocation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Subtítulo / Docente (oculta se vazio, sem separador solto nem fallback "Docente UFOP")
                if (cleanSubtitle.isNotBlank()) {
                    Text(
                        text = cleanSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun AttendanceStatusBadge(
    status: AttendanceStatus,
    isDark: Boolean,
    isExamDay: Boolean = false
) {
    val (label, badgeColor) = if (isExamDay) {
        when (status) {
            AttendanceStatus.ATTENDING -> "Vou à prova" to StatusAttendingGreen
            AttendanceStatus.ABSENT -> "Substitutiva" to StatusCancelledAmber
            AttendanceStatus.CANCELLED -> "Prova adiada" to StatusCancelledAmber
        }
    } else {
        when (status) {
            AttendanceStatus.ATTENDING -> "Vou à aula" to StatusAttendingGreen
            AttendanceStatus.ABSENT -> "Vou faltar" to StatusAbsentRed
            AttendanceStatus.CANCELLED -> "Aula cancelada" to StatusCancelledAmber
        }
    }
    val readableColor = accessibleTextColor(badgeColor, isDark)

    Surface(
        shape = RoundedCornerShape(50),
        color = badgeColor.copy(alpha = if (isDark) 0.20f else 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(readableColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = readableColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun FreeWindowDivider(gapMinutes: Int) {
    val label = remember(gapMinutes) { "Janela livre · ${formatFreeWindowDuration(gapMinutes)}" }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
        }
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )
    }
}

internal fun resolveTodayClassHighlightLabel(
    item: AgendaTimelineItem,
    nextClassOnSelectedDay: NextClassPreview?
): String? {
    val nextClass = nextClassOnSelectedDay ?: return null
    if (item.kind != TimelineItemKind.CLASS_SESSION || item.status == AttendanceStatus.CANCELLED) {
        return null
    }
    val matches = (nextClass.slotId != null && item.slotId == nextClass.slotId) ||
        (item.title == nextClass.courseName && item.startTime == nextClass.startTime)
    if (!matches) return null
    if (nextClass.isHappeningNow) return "AGORA"

    val now = LocalTime.now()
    val nowMin = now.hour * 60 + now.minute
    val startMin = parseAgendaMinutesOrNull(item.startTime) ?: return "PRÓXIMA"
    val diff = startMin - nowMin
    return when {
        diff <= 0 -> "AGORA"
        diff < 60 -> "EM $diff MIN"
        diff < 360 -> {
            val h = diff / 60
            val m = diff % 60
            if (m == 0) "EM ${h}H" else String.format(Locale.ROOT, "EM %dH%02d", h, m)
        }
        else -> "PRÓXIMA"
    }
}

internal fun computeFreeWindowMinutesBetween(
    previousItem: AgendaTimelineItem?,
    currentItem: AgendaTimelineItem
): Int? {
    val prev = previousItem ?: return null
    if (prev.kind != TimelineItemKind.CLASS_SESSION || currentItem.kind != TimelineItemKind.CLASS_SESSION) {
        return null
    }
    if (prev.status == AttendanceStatus.CANCELLED || currentItem.status == AttendanceStatus.CANCELLED) {
        return null
    }
    val prevEnd = parseAgendaMinutesOrNull(prev.endTime) ?: return null
    val currStart = parseAgendaMinutesOrNull(currentItem.startTime) ?: return null
    val gap = currStart - prevEnd
    return if (gap >= 50) gap else null
}

internal fun formatFreeWindowDuration(gapMinutes: Int): String {
    val hours = gapMinutes / 60
    val mins = gapMinutes % 60
    return when {
        hours == 0 -> "${mins}min"
        mins == 0 -> "${hours}h"
        else -> String.format(Locale.ROOT, "%dh%02d", hours, mins)
    }
}

private fun parseAgendaMinutesOrNull(hhmm: String): Int? {
    val parts = hhmm.trim().split(":")
    if (parts.size < 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    return h * 60 + m
}

private fun formatDaySummaryDateNoOrphan(raw: String): String {
    val idx = raw.lastIndexOf(" de ")
    if (idx < 0) return raw
    return raw.substring(0, idx) + " de\u00A0" + raw.substring(idx + 4)
}
