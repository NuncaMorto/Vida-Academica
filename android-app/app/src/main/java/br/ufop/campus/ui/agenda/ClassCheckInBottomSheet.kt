package br.ufop.campus.ui.agenda

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.AttendanceStatus
import br.ufop.campus.core.ffi.ClassCheckInDetail
import br.ufop.campus.core.ffi.CourseScheduleSlotItem
import br.ufop.campus.core.ffi.extractDepartmentAcronym
import br.ufop.campus.core.map.MapMeetingFocusRequest
import br.ufop.campus.core.map.isEadMapLocation
import br.ufop.campus.ui.components.CampusTimePickerField
import br.ufop.campus.ui.components.isEndTimeAfterStart
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.SyncDialogSystemBars
import br.ufop.campus.ui.designsystem.rememberAnimatedSheetDismiss
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.parseHexColor
import br.ufop.campus.ui.theme.tabularNums
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassCheckInBottomSheet(
    detail: ClassCheckInDetail,
    slotItem: CourseScheduleSlotItem? = null,
    workloadHours: Int = 60,
    selectedIsoDate: String = "",
    courseCode: String = "",
    courseSection: String = "",
    currentAbsences: Int? = null,
    maxAbsences: Int? = null,
    editError: String? = null,
    onClearEditError: () -> Unit = {},
    onDismiss: () -> Unit,
    onOpenLocationInMap: ((MapMeetingFocusRequest) -> Unit)? = null,
    onSave: (slotId: String, status: AttendanceStatus) -> Unit,
    onSaveEdit: (
        courseId: String,
        slotId: String,
        courseName: String,
        professor: String,
        departmentId: String,
        workloadHours: Int,
        dayOfWeek: Int,
        startTime: String,
        endTime: String,
        building: String,
        room: String
    ) -> Boolean
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedStatus by rememberSaveable(detail.slotId, detail.status) {
        mutableStateOf(detail.status)
    }
    var observation by rememberSaveable(detail.slotId) { mutableStateOf("") }
    var isEditing by rememberSaveable(detail.slotId) { mutableStateOf(false) }

    val parsedBuildingRoom = remember(detail.buildingAndRoom, slotItem) {
        if (slotItem != null) {
            slotItem.building to slotItem.room
        } else {
            val parts = detail.buildingAndRoom.split("·", limit = 2).map { it.trim() }
            when (parts.size) {
                2 -> parts[0] to parts[1]
                1 -> parts[0] to "Sala 101"
                else -> "Prédio A" to "Sala 101"
            }
        }
    }

    var editCourseName by rememberSaveable(detail.courseId, detail.courseName) {
        mutableStateOf(detail.courseName)
    }
    var editProfessor by rememberSaveable(detail.courseId, detail.professor) {
        mutableStateOf(detail.professor)
    }
    var editStartTime by rememberSaveable(detail.slotId, detail.startTime) {
        mutableStateOf(detail.startTime)
    }
    var editEndTime by rememberSaveable(detail.slotId, detail.endTime) {
        mutableStateOf(detail.endTime)
    }
    var editBuilding by rememberSaveable(detail.slotId, parsedBuildingRoom) {
        mutableStateOf(parsedBuildingRoom.first)
    }
    var editRoom by rememberSaveable(detail.slotId, parsedBuildingRoom) {
        mutableStateOf(parsedBuildingRoom.second)
    }

    val isDark = LocalCampusThemeController.current.isDark
    val a11y = LocalCampusAccessibility.current.settings
    val isExamDay = !detail.examTitle.isNullOrBlank()
    val animatedDismiss = rememberAnimatedSheetDismiss(
        sheetState = sheetState,
        reduceMotion = a11y.reduceMotion,
        onDismiss = onDismiss
    )
    val animatedSaveAndDismiss = rememberAnimatedSheetDismiss(
        sheetState = sheetState,
        reduceMotion = a11y.reduceMotion,
        onDismiss = { onSave(detail.slotId, selectedStatus) }
    )
    val minTouchTarget = if (a11y.largeTouchTargets) 56.dp else 48.dp
    val closeVisualSize = if (a11y.largeTouchTargets) 44.dp else 36.dp
    val minFieldHeight = if (a11y.largeTouchTargets) 56.dp else 50.dp
    val activeAccentColor = parseHexColor(detail.selectedColorHex)
    val themeAccent = campusAccentTextColor()
    val readableErrorText = accessibleTextColor(StatusAbsentRed, isDark)
    val isEditTimeValid = isEndTimeAfterStart(editStartTime, editEndTime)
    val resolvedDayOfWeek = slotItem?.dayOfWeek
        ?: runCatching { LocalDate.parse(selectedIsoDate).dayOfWeek.value }.getOrDefault(1)

    val todayIso = rememberCurrentLocalDate().toString()
    val dayShortLabel = if (selectedIsoDate.isNotBlank() && selectedIsoDate == todayIso) {
        "Hoje"
    } else {
        detail.formattedDate.ifBlank { "Aula" }
    }
    val headerCode = courseCode.trim().ifBlank { extractDepartmentAcronym(detail.departmentName) }
    val headerMetaLine = remember(headerCode, dayShortLabel, detail.startTime, detail.endTime, detail.buildingAndRoom) {
        listOfNotNull(
            headerCode.takeIf { it.isNotBlank() },
            dayShortLabel.takeIf { it.isNotBlank() },
            "${detail.startTime}–${detail.endTime}",
            detail.buildingAndRoom.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.statusBarsPadding(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = CampusRadius.SheetTopShape
    ) {
        SyncDialogSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            // Header: dot da disciplina + linha de metadados + título + ações circulares (>= 48.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(activeAccentColor)
                        )
                        Text(
                            text = headerMetaLine,
                            style = MaterialTheme.typography.labelMedium.tabularNums(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isEditing) "Editar aula" else detail.courseName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!isEditing && detail.courseId.isNotBlank()) {
                        Surface(
                            onClick = {
                                onClearEditError()
                                isEditing = true
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(closeVisualSize),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                            border = if (a11y.highContrastMode) campusCardBorder(1.5.dp) else null
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Editar aula",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = animatedDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(closeVisualSize),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                        border = if (a11y.highContrastMode) campusCardBorder(1.5.dp) else null
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Fechar",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            AnimatedContent(
                targetState = isEditing,
                transitionSpec = { CampusMotion.crossfadeTransform(a11y.reduceMotion) },
                label = "ClassCheckInMode"
            ) { editingMode ->
                if (editingMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!editError.isNullOrBlank()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = CampusRadius.ControlShape,
                                color = StatusAbsentRed.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, StatusAbsentRed.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = editError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = readableErrorText,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = editCourseName,
                            onValueChange = {
                                editCourseName = it
                                onClearEditError()
                            },
                            label = { Text("Nome da disciplina") },
                            singleLine = true,
                            shape = CampusRadius.InputShape,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = editProfessor,
                            onValueChange = {
                                editProfessor = it
                                onClearEditError()
                            },
                            label = { Text("Professor(a)") },
                            singleLine = true,
                            shape = CampusRadius.InputShape,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CampusTimePickerField(
                                label = "Início",
                                time24h = editStartTime,
                                onTimeSelected = {
                                    editStartTime = it
                                    onClearEditError()
                                },
                                minHeight = minFieldHeight,
                                modifier = Modifier.weight(1f)
                            )
                            CampusTimePickerField(
                                label = "Término",
                                time24h = editEndTime,
                                onTimeSelected = {
                                    editEndTime = it
                                    onClearEditError()
                                },
                                isError = !isEditTimeValid,
                                minHeight = minFieldHeight,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (!isEditTimeValid) {
                            Text(
                                text = "O horário de término deve ser após o início.",
                                style = MaterialTheme.typography.bodySmall,
                                color = readableErrorText,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = editBuilding,
                                onValueChange = {
                                    editBuilding = it
                                    onClearEditError()
                                },
                                label = { Text("Prédio") },
                                placeholder = { Text("ICEB") },
                                singleLine = true,
                                shape = CampusRadius.InputShape,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = editRoom,
                                onValueChange = {
                                    editRoom = it
                                    onClearEditError()
                                },
                                label = { Text("Sala") },
                                placeholder = { Text("Sala 204") },
                                singleLine = true,
                                shape = CampusRadius.InputShape,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    editCourseName = detail.courseName
                                    editProfessor = detail.professor
                                    editStartTime = detail.startTime
                                    editEndTime = detail.endTime
                                    editBuilding = parsedBuildingRoom.first
                                    editRoom = parsedBuildingRoom.second
                                    onClearEditError()
                                    isEditing = false
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(minFieldHeight),
                                shape = CampusRadius.ControlShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Text(
                                    text = "Cancelar",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Button(
                                onClick = {
                                    if (!isEndTimeAfterStart(editStartTime, editEndTime)) {
                                        return@Button
                                    }
                                    val ok = onSaveEdit(
                                        detail.courseId,
                                        detail.slotId,
                                        editCourseName,
                                        editProfessor,
                                        detail.departmentId,
                                        workloadHours,
                                        resolvedDayOfWeek,
                                        editStartTime,
                                        editEndTime,
                                        editBuilding,
                                        editRoom
                                    )
                                    if (ok) {
                                        isEditing = false
                                    }
                                },
                                enabled = editCourseName.isNotBlank() && isEditTimeValid,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(minFieldHeight),
                                shape = CampusRadius.ControlShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Text(
                                    text = "Salvar",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // Aviso discreto em dia de prova
                        if (isExamDay) {
                            val examAccent = accessibleTextColor(StatusCancelledAmber, isDark)
                            Text(
                                text = "Dia de prova · ${detail.examTitle}",
                                style = MaterialTheme.typography.labelMedium,
                                color = examAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // Atalho discreto para localização no mapa (quando disponível)
                        val canOpenInMap = onOpenLocationInMap != null &&
                            detail.buildingAndRoom.isNotBlank() &&
                            !isEadMapLocation(detail.buildingAndRoom)
                        if (canOpenInMap) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = minTouchTarget)
                                    .clip(CampusRadius.ControlShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .clickable(role = Role.Button) {
                                        val fallbackLoc = slotItem?.let {
                                            listOf(it.building.trim(), it.room.trim())
                                                .filter { s -> s.isNotEmpty() }
                                                .joinToString(" · ")
                                        }?.ifBlank { detail.buildingAndRoom } ?: detail.buildingAndRoom
                                        val targetWeekday = slotItem?.dayOfWeek ?: resolvedDayOfWeek
                                        val targetStart = slotItem?.startTime?.ifBlank { detail.startTime }
                                            ?: detail.startTime
                                        onDismiss()
                                        onOpenLocationInMap?.invoke(
                                            MapMeetingFocusRequest(
                                                courseCode = courseCode,
                                                section = courseSection,
                                                weekday = targetWeekday,
                                                startTime = targetStart,
                                                fallbackBuildingRaw = fallbackLoc
                                            )
                                        )
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = themeAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = detail.buildingAndRoom,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Mapa",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = themeAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = themeAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Seletor: Situação desta aula (3 cards iguais, radius 12dp)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (isExamDay) "Situação desta prova" else "Situação desta aula",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )

                            val attendanceOptions = if (isExamDay) {
                                listOf(
                                    Triple(AttendanceStatus.ATTENDING, "Vou fazer", StatusAttendingGreen),
                                    Triple(AttendanceStatus.ABSENT, "Substitutiva", StatusCancelledAmber),
                                    Triple(AttendanceStatus.CANCELLED, "Adiada", StatusAbsentRed)
                                )
                            } else {
                                listOf(
                                    Triple(AttendanceStatus.ATTENDING, "Presente", StatusAttendingGreen),
                                    Triple(AttendanceStatus.ABSENT, "Falta", StatusAbsentRed),
                                    Triple(AttendanceStatus.CANCELLED, "Cancelada", StatusCancelledAmber)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                attendanceOptions.forEach { (statusOption, label, semanticColor) ->
                                    val selected = selectedStatus == statusOption
                                    val dotColor = accessibleTextColor(semanticColor, isDark)
                                    val cardInteraction = remember(statusOption) { MutableInteractionSource() }
                                    val isPressed by cardInteraction.collectIsPressedAsState()
                                    val cardScale by animateFloatAsState(
                                        targetValue = when {
                                            a11y.reduceMotion -> 1f
                                            isPressed -> 0.96f
                                            else -> 1f
                                        },
                                        animationSpec = CampusMotion.pressSpring(a11y.reduceMotion),
                                        label = "CheckInCardScale"
                                    )
                                    val cardBg by animateColorAsState(
                                        targetValue = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        },
                                        animationSpec = CampusMotion.fastTween(a11y.reduceMotion),
                                        label = "CheckInCardBg"
                                    )
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = if (a11y.largeTouchTargets) 72.dp else 64.dp)
                                            .graphicsLayer {
                                                scaleX = cardScale
                                                scaleY = cardScale
                                            }
                                            .clip(CampusRadius.ControlShape)
                                            .selectable(
                                                selected = selected,
                                                interactionSource = cardInteraction,
                                                indication = androidx.compose.material3.ripple(),
                                                onClick = { selectedStatus = statusOption },
                                                role = Role.RadioButton
                                            ),
                                        shape = CampusRadius.ControlShape,
                                        color = cardBg,
                                        border = if (selected) {
                                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                        } else {
                                            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                                        }
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) themeAccent else MaterialTheme.colorScheme.onSurface,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Barra horizontal compacta: Saldo após salvar (radius 12dp)
                        val wasAbsent = detail.status == AttendanceStatus.ABSENT && !isExamDay
                        val willBeAbsent = selectedStatus == AttendanceStatus.ABSENT && !isExamDay
                        val projectedAbsences = currentAbsences?.let { base ->
                            (base + (if (willBeAbsent) 1 else 0) - (if (wasAbsent) 1 else 0)).coerceAtLeast(0)
                        }
                        val (balanceDotColor, balanceSummaryText) = if (
                            projectedAbsences != null && maxAbsences != null && maxAbsences > 0
                        ) {
                            val ratio = projectedAbsences.toFloat() / maxAbsences.toFloat()
                            when {
                                projectedAbsences > maxAbsences ->
                                    StatusAbsentRed to "$projectedAbsences/$maxAbsences faltas · Limite excedido"
                                ratio >= 0.75f ->
                                    StatusCancelledAmber to "$projectedAbsences/$maxAbsences faltas · Atenção"
                                else ->
                                    StatusAttendingGreen to "$projectedAbsences/$maxAbsences faltas · Seguro"
                            }
                        } else {
                            when {
                                isExamDay && selectedStatus == AttendanceStatus.ABSENT ->
                                    StatusCancelledAmber to "Substitutiva · não soma falta"
                                selectedStatus == AttendanceStatus.ABSENT ->
                                    StatusAbsentRed to "Soma 1 falta no relatório"
                                selectedStatus == AttendanceStatus.CANCELLED ->
                                    StatusCancelledAmber to "Não conta como falta"
                                else ->
                                    StatusAttendingGreen to "Presença confirmada"
                            }
                        }
                        val readableBalanceDot = accessibleTextColor(balanceDotColor, isDark)

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = CampusRadius.ControlShape,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Saldo após salvar",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(readableBalanceDot)
                                    )
                                    Text(
                                        text = balanceSummaryText,
                                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Campo opcional de observação (radius 12dp)
                        OutlinedTextField(
                            value = observation,
                            onValueChange = { observation = it },
                            label = { Text("Observação (opcional)") },
                            placeholder = { Text("Ex.: Entrega de lista, conteúdo da aula...") },
                            minLines = 1,
                            maxLines = 2,
                            shape = CampusRadius.InputShape,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Botão primário full-width (radius 12dp, >= 48dp)
                        val primaryActionLabel = if (isExamDay) {
                            when (selectedStatus) {
                                AttendanceStatus.ATTENDING -> "Confirmar prova"
                                AttendanceStatus.ABSENT -> "Registrar substitutiva"
                                AttendanceStatus.CANCELLED -> "Marcar adiada"
                            }
                        } else {
                            when (selectedStatus) {
                                AttendanceStatus.ATTENDING -> "Confirmar presença"
                                AttendanceStatus.ABSENT -> "Registrar falta"
                                AttendanceStatus.CANCELLED -> "Marcar cancelada"
                            }
                        }

                        Button(
                            onClick = animatedSaveAndDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(minFieldHeight),
                            shape = CampusRadius.ControlShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = primaryActionLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
