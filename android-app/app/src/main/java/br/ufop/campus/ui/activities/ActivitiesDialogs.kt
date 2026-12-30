package br.ufop.campus.ui.activities

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.DisciplineSummaryCard
import br.ufop.campus.core.ffi.SyllabusImportReport
import br.ufop.campus.core.ffi.stripLeadingCourseCodePrefix
import br.ufop.campus.core.security.SecurePdfProcessor
import br.ufop.campus.ui.components.CampusDatePickerField
import br.ufop.campus.ui.components.CampusTimePickerField
import br.ufop.campus.ui.components.defaultTodayIsoDate
import br.ufop.campus.ui.designsystem.CampusFilterChip
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.SyncDialogSystemBars
import br.ufop.campus.ui.designsystem.campusTouchTargetSize
import br.ufop.campus.ui.designsystem.rememberAnimatedSheetDismiss
import br.ufop.campus.ui.disciplines.normalizeAssessmentDateInput
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusCancelledAmber
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.parseHexColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun formatSyllabusImportBanner(courseName: String, report: SyllabusImportReport): Pair<String, Boolean> {
    val missingDetails = buildList {
        if (!report.hasGradeDistribution) add("distribuição de notas não identificada")
        if (!report.hasAssessmentDates) add("datas de avaliações não encontradas")
    }
    val hasWarning = !report.warningMessage.isNullOrBlank() || missingDetails.isNotEmpty()
    val parts = buildList {
        if (report.importedCount > 0) {
            val countLabel = if (report.importedCount == 1) {
                "1 avaliação importada"
            } else {
                "${report.importedCount} avaliações importadas"
            }
            add("$countLabel do Plano de Ensino de $courseName.")
        } else {
            add("Plano de Ensino de $courseName analisado (nenhuma nova data pendente).")
        }
        if (report.extractedProfessor.isNotBlank()) {
            add("Docente: ${report.extractedProfessor}.")
        }
        if (!report.warningMessage.isNullOrBlank()) {
            add(report.warningMessage)
        } else if (missingDetails.isNotEmpty()) {
            add("Aviso: ${missingDetails.joinToString(" e ")}.")
        }
    }
    return parts.joinToString(" ") to hasWarning
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CreateAssessmentBottomSheet(
    repository: CampusCoreRepository,
    semester: String,
    disciplines: List<DisciplineSummaryCard>,
    initialCourseId: String,
    onDismiss: () -> Unit,
    onSyllabusImported: (message: String, isWarning: Boolean) -> Unit,
    onSave: (courseId: String, title: String, kind: String, dueDate: String, dueTime: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalCampusThemeController.current.isDark
    val a11y = LocalCampusAccessibility.current.settings
    val minTouchTarget = campusTouchTargetSize()
    val closeVisualSize = if (a11y.largeTouchTargets) 44.dp else 36.dp
    val themeAccent = campusAccentTextColor()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val animatedDismiss = rememberAnimatedSheetDismiss(
        sheetState = sheetState,
        reduceMotion = a11y.reduceMotion,
        onDismiss = onDismiss
    )
    var selectedCourseId by rememberSaveable(initialCourseId) { mutableStateOf(initialCourseId) }
    var title by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf("Trabalho") }
    var dateIso by rememberSaveable { mutableStateOf(defaultTodayIsoDate()) }
    var time24h by rememberSaveable { mutableStateOf("") }
    var isImportingSyllabus by remember { mutableStateOf(false) }
    var syllabusFeedbackMessage by remember { mutableStateOf<String?>(null) }
    var syllabusFeedbackIsError by remember { mutableStateOf(false) }

    val syllabusPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isImportingSyllabus = true
        syllabusFeedbackMessage = null
        syllabusFeedbackIsError = false
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    try {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: throw IllegalStateException("Não foi possível ler o PDF selecionado.")
                        repository.importSyllabusPdfAutoDetectCourse(semester, bytes)
                    } finally {
                        runCatching { SecurePdfProcessor.purgeResidualPdfFiles(context) }
                    }
                }
            }
            isImportingSyllabus = false
            result.onSuccess { report ->
                if (!report.matchedCourse) {
                    syllabusFeedbackIsError = true
                    syllabusFeedbackMessage = report.errorMessage
                        ?: "Não foi possível vincular este PDF a nenhuma disciplina matriculada em $semester. Selecione manualmente abaixo."
                } else {
                    report.matchedCourseId?.let { detectedId ->
                        selectedCourseId = detectedId
                    }
                    val detectedName = report.matchedCourseTitle
                        ?: disciplines.find { it.courseId == report.matchedCourseId }?.name
                        ?: "disciplina identificada"
                    val (msg, isWarning) = formatSyllabusImportBanner(detectedName, report)
                    if (report.importedCount > 0) {
                        onSyllabusImported(msg, isWarning)
                    } else {
                        syllabusFeedbackIsError = false
                        syllabusFeedbackMessage = msg
                    }
                }
            }.onFailure { error ->
                syllabusFeedbackIsError = true
                syllabusFeedbackMessage =
                    error.message ?: "Falha ao processar o Plano de Ensino (PDF)."
            }
        }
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
                .padding(start = CampusSpacing.Xxl, end = CampusSpacing.Xxl, top = 6.dp)
                .navigationBarsPadding()
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Novo prazo · $semester",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Adicionar avaliação",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                Surface(
                    onClick = animatedDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(closeVisualSize)
                        .semantics {
                            role = Role.Button
                            contentDescription = "Fechar"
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

            SyllabusPdfImportCard(
                semester = semester,
                isImportingSyllabus = isImportingSyllabus,
                syllabusFeedbackMessage = syllabusFeedbackMessage,
                syllabusFeedbackIsError = syllabusFeedbackIsError,
                isDark = isDark,
                minTouchTarget = minTouchTarget,
                onPickPdfClick = { syllabusPdfLauncher.launch(arrayOf("application/pdf")) }
            )

            Text(
                text = "Ou cadastre manualmente",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Disciplina",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val density = LocalDensity.current
                var courseMenuExpanded by remember { mutableStateOf(false) }
                var courseAnchorWidthPx by remember { mutableIntStateOf(0) }
                val selectedCourse = remember(disciplines, selectedCourseId) {
                    disciplines.find { it.courseId == selectedCourseId } ?: disciplines.first()
                }
                val selectedCourseColor = parseHexColor(selectedCourse.colorHex)
                val selectedCourseLabel = remember(selectedCourse.name, selectedCourse.code) {
                    val stripped = stripLeadingCourseCodePrefix(selectedCourse.name, selectedCourse.code)
                    if (selectedCourse.code.isNotBlank()) "${selectedCourse.code} · $stripped" else stripped
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = { courseMenuExpanded = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minHeight = minTouchTarget)
                            .onGloballyPositioned { coords ->
                                courseAnchorWidthPx = coords.size.width
                            },
                        shape = CampusRadius.ControlShape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = campusCardBorder(if (a11y.highContrastMode) 1.5.dp else 1.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(selectedCourseColor)
                            )
                            Text(
                                text = selectedCourseLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Selecionar disciplina",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = courseMenuExpanded,
                        onDismissRequest = { courseMenuExpanded = false },
                        modifier = (if (courseAnchorWidthPx > 0) {
                            Modifier.width(with(density) { courseAnchorWidthPx.toDp() })
                        } else {
                            Modifier
                        }).heightIn(max = 320.dp),
                        shape = CampusRadius.CardShape,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        disciplines.forEach { course ->
                            val isSelected = course.courseId == selectedCourseId
                            val courseColor = parseHexColor(course.colorHex)
                            val cleanCourseLabel = remember(course.name, course.code) {
                                val stripped = stripLeadingCourseCodePrefix(course.name, course.code)
                                if (course.code.isNotBlank()) "${course.code} · $stripped" else stripped
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = cleanCourseLabel,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) {
                                            themeAccent
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(courseColor)
                                    )
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = themeAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    selectedCourseId = course.courseId
                                    syllabusFeedbackMessage = null
                                    courseMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Título da atividade") },
                placeholder = { Text("Ex.: Entrega do Projeto Final") },
                singleLine = true,
                shape = CampusRadius.InputShape
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
            ) {
                listOf("Prova", "Trabalho", "Seminário").forEach { option ->
                    CampusFilterChip(
                        label = option,
                        selected = kind == option,
                        onClick = { kind = option }
                    )
                }
            }

            CampusDatePickerField(
                label = "Data",
                isoDate = dateIso,
                onIsoDateSelected = { dateIso = it },
                minHeight = minTouchTarget
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CampusTimePickerField(
                    label = "Horário (opcional)",
                    time24h = time24h,
                    onTimeSelected = { time24h = it },
                    minHeight = minTouchTarget
                )
                if (time24h.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { time24h = "" },
                            modifier = Modifier.defaultMinSize(minHeight = minTouchTarget)
                        ) {
                            Text(
                                text = "Limpar horário",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            val useStackedActions = LocalConfiguration.current.fontScale >= 1.25f
            val cancelButton: @Composable (Modifier) -> Unit = { buttonModifier ->
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = buttonModifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minHeight = minTouchTarget),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    shape = CampusRadius.ControlShape,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Text(
                        text = "Cancelar",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            val saveButton: @Composable (Modifier) -> Unit = { buttonModifier ->
                Button(
                    onClick = {
                        val cleanTitle = title.trim()
                        if (cleanTitle.isNotEmpty()) {
                            onSave(
                                selectedCourseId,
                                cleanTitle,
                                kind,
                                normalizeAssessmentDateInput(dateIso),
                                time24h.trim()
                            )
                        }
                    },
                    enabled = title.isNotBlank(),
                    modifier = buttonModifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minHeight = minTouchTarget),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    shape = CampusRadius.ControlShape
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Salvar",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (useStackedActions) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
                ) {
                    cancelButton(Modifier)
                    saveButton(Modifier)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    cancelButton(Modifier.weight(1f))
                    saveButton(Modifier.weight(1.35f))
                }
            }
        }
    }
}

@Composable
private fun SyllabusPdfImportCard(
    semester: String,
    isImportingSyllabus: Boolean,
    syllabusFeedbackMessage: String?,
    syllabusFeedbackIsError: Boolean,
    isDark: Boolean,
    minTouchTarget: Dp,
    onPickPdfClick: () -> Unit
) {
    val themeAccent = campusAccentTextColor()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.CardShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = campusCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PictureAsPdf,
                    contentDescription = null,
                    tint = themeAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Importar Plano de Ensino",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = onPickPdfClick,
                    enabled = !isImportingSyllabus,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minHeight = minTouchTarget),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    shape = CampusRadius.ControlShape,
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.45f else 0.25f)
                    ),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = themeAccent
                    )
                ) {
                    if (isImportingSyllabus) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = "Importar PDF",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (syllabusFeedbackMessage != null) {
                val rawBannerTone = if (syllabusFeedbackIsError) StatusAbsentRed else StatusCancelledAmber
                val bannerFg = accessibleTextColor(rawBannerTone, isDark)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CampusRadius.ControlShape,
                    color = rawBannerTone.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = syllabusFeedbackMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = bannerFg,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
