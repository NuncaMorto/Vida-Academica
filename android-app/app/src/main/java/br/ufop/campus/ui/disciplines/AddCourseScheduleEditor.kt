package br.ufop.campus.ui.disciplines

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.UfopBuildingOption
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.campusCardBorder

internal data class ScheduleTimeBlock(
    val startTime: String = "08:00",
    val endTime: String = "09:40"
)

internal data class ScheduleSlotDraft(
    val dayOfWeek: Int = 1,
    val startTime: String = "08:00",
    val endTime: String = "09:40",
    val building: String = "ICEB (III)",
    val room: String = "Sala 204",
    val selectedDays: Set<Int> = setOf(dayOfWeek),
    val extraBlocks: List<ScheduleTimeBlock> = emptyList()
) {
    val effectiveDays: List<Int>
        get() = selectedDays.ifEmpty { setOf(dayOfWeek) }.sorted()

    val allTimeBlocks: List<ScheduleTimeBlock>
        get() = listOf(ScheduleTimeBlock(startTime = startTime, endTime = endTime)) + extraBlocks

    val shortLocationPreview: String
        get() = buildShortLocationPreview(building, room)
}

internal val WEEK_DAY_OPTIONS = listOf(
    1 to "SEG",
    2 to "TER",
    3 to "QUA",
    4 to "QUI",
    5 to "SEX",
    6 to "SÁB"
)

internal val DURATION_QUICK_PRESETS = listOf(
    "1 aula · 50m" to 50,
    "2 aulas · 1h40" to 100,
    "3 aulas · 2h30" to 150,
    "4 aulas · 3h20" to 200
)

internal fun parseMinutesFromHHmm(raw: String): Int? {
    val parts = raw.trim().split(":")
    if (parts.size != 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}

internal fun formatMinutesToHHmm(totalMinutes: Int): String {
    val clamped = totalMinutes.coerceIn(0, 23 * 60 + 59)
    val h = clamped / 60
    val m = clamped % 60
    return "%02d:%02d".format(h, m)
}

internal fun computeEndTimeFromStart(startTime: String, durationMinutes: Int): String {
    val startMin = parseMinutesFromHHmm(startTime) ?: (8 * 60)
    return formatMinutesToHHmm(startMin + durationMinutes)
}

internal fun computeDurationMinutes(startTime: String, endTime: String): Int? {
    val startMin = parseMinutesFromHHmm(startTime) ?: return null
    val endMin = parseMinutesFromHHmm(endTime) ?: return null
    return if (endMin > startMin) endMin - startMin else null
}

@Composable
internal fun InitialScheduleSlotSection(
    includeInitialSlot: Boolean,
    slotDraft: ScheduleSlotDraft,
    accentColor: Color,
    onToggleInclude: (Boolean) -> Unit,
    onDraftChange: (ScheduleSlotDraft) -> Unit
) {
    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
    // Horário semanal inicial (opcional)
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Horário semanal inicial",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Opcional · valida conflitos na grade",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Switch(
                    checked = includeInitialSlot,
                    onCheckedChange = onToggleInclude,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        checkedBorderColor = MaterialTheme.colorScheme.primary,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                        uncheckedBorderColor = MaterialTheme.colorScheme.outline
                    )
                )
            }

            AnimatedVisibility(
                visible = includeInitialSlot,
                enter = CampusMotion.expandFadeEnter(reduceMotion),
                exit = CampusMotion.shrinkFadeExit(reduceMotion)
            ) {
                ScheduleSlotEditorFields(
                    draft = slotDraft,
                    accentColor = accentColor,
                    onDraftChange = onDraftChange
                )
            }
        }
    }
}

@Composable
internal fun ScheduleSlotEditorFields(
    draft: ScheduleSlotDraft,
    accentColor: Color,
    onDraftChange: (ScheduleSlotDraft) -> Unit,
    ufopBuildings: List<UfopBuildingOption>? = null
) {
    DetailScheduleSlotEditorFields(
        draft = draft,
        accentColor = accentColor,
        chipMinHeight = 36.dp,
        onDraftChange = onDraftChange,
        ufopBuildings = ufopBuildings,
        allowMultiDay = false,
        allowMultiBlock = false
    )
}
