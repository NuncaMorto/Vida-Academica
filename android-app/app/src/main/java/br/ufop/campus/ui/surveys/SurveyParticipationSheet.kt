package br.ufop.campus.ui.surveys

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.core.surveys.CommunitySurvey
import br.ufop.campus.core.surveys.CommunitySurveyController
import br.ufop.campus.core.surveys.QuestionResultSummary
import br.ufop.campus.core.surveys.SurveyAnswerDraft
import br.ufop.campus.core.surveys.SurveyQuestion
import br.ufop.campus.core.surveys.SurveyQuestionKind
import br.ufop.campus.core.surveys.SurveyRaIdentity
import br.ufop.campus.core.surveys.SurveyResultsSummary
import br.ufop.campus.core.surveys.SurveyVoteOutcome
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.SyncDialogSystemBars
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.tabularNums
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SurveyParticipationSheet(
    survey: CommunitySurvey,
    studentProfile: StudentProfile,
    onDismiss: () -> Unit,
    onRequestCompleteRa: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val a11y = LocalCampusAccessibility.current.settings
    val isDark = LocalCampusThemeController.current.isDark
    val surfaceColor = MaterialTheme.colorScheme.surface
    val accentText = campusAccentTextColor()
    val safeGreen = accessibleTextColor(StatusAttendingGreen, isDark, surfaceColor)
    val minTouch = if (a11y.largeTouchTargets) 56.dp else 48.dp
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val drafts = remember(survey.id) { mutableStateMapOf<String, SurveyAnswerDraft>() }
    var includeCampusCourse by remember(survey.id) { mutableStateOf(true) }
    var isSubmitting by remember(survey.id) { mutableStateOf(false) }
    var errorMessage by remember(survey.id) { mutableStateOf<String?>(null) }
    var statusNotice by remember(survey.id) { mutableStateOf<String?>(null) }
    var localHasVoted by remember(survey.id, survey.hasVoted) { mutableStateOf(survey.hasVoted) }
    var activeResults by remember(survey.id, survey.results) { mutableStateOf(survey.results) }

    val hasValidRa = SurveyRaIdentity.isValidRa(studentProfile.registrationNumber)
    val showResultsMode = localHasVoted || survey.isClosed

    val allRequiredAnswered = survey.questions.all { q ->
        if (!q.required) return@all true
        when (val draft = drafts[q.id]) {
            is SurveyAnswerDraft.SingleChoice -> draft.optionId.isNotBlank()
            is SurveyAnswerDraft.MultipleChoice -> draft.optionIds.isNotEmpty()
            is SurveyAnswerDraft.Rating -> true
            is SurveyAnswerDraft.OpenText -> draft.text.trim().isNotEmpty()
            null -> false
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        sheetState = sheetState,
        shape = CampusRadius.SheetTopShape,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        SyncDialogSystemBars()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = CampusSpacing.Xl)
                    .padding(bottom = CampusSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (showResultsMode) "Resultados da Pesquisa" else "Pesquisa da Comunidade",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = accentText
                        )
                        Text(
                            text = survey.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                    IconButton(
                        onClick = { if (!isSubmitting) onDismiss() },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Fechar pesquisa"
                        )
                    }
                }

                if (survey.description.isNotBlank()) {
                    Text(
                        text = survey.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                statusNotice?.let { notice ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = StatusAttendingGreen.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, StatusAttendingGreen.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = safeGreen,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                errorMessage?.let { err ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = StatusAbsentRed.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, StatusAbsentRed.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                when {
                    showResultsMode -> {
                        if (activeResults != null) {
                            SurveyResultsContent(results = activeResults!!)
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(CampusSpacing.Lg),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        tint = safeGreen,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Text(
                                        text = if (localHasVoted) {
                                            "Sua resposta já foi registrada!"
                                        } else {
                                            "Pesquisa encerrada"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "Obrigado por participar. Os resultados consolidados desta pesquisa serão divulgados pela equipe do app.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    !hasValidRa -> {
                        SurveyMissingRaGuardCard(
                            minTouch = minTouch,
                            onCompleteRa = {
                                onDismiss()
                                onRequestCompleteRa()
                            }
                        )
                    }

                    else -> {
                        // Formulário interativo (sem linhas divisórias 1px entre perguntas)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            survey.questions.forEachIndexed { idx, question ->
                                SurveyQuestionBlock(
                                    index = idx + 1,
                                    question = question,
                                    draft = drafts[question.id],
                                    minTouch = minTouch,
                                    onDraftChanged = { updated ->
                                        drafts[question.id] = updated
                                        errorMessage = null
                                    }
                                )
                            }
                        }

                        // Aviso de privacidade + opt-out de metadados agregados
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = accentText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Voto anônimo protegido por RA único",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "Seu RA é convertido em um código irreversível no próprio aparelho apenas para garantir 1 voto por estudante. Seu nome e sua matrícula nunca são enviados.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(
                                            role = Role.Switch,
                                            onClick = { includeCampusCourse = !includeCampusCourse }
                                        )
                                        .heightIn(min = minTouch),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Incluir campus e curso nas estatísticas agregadas",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 12.dp)
                                    )
                                    Switch(
                                        checked = includeCampusCourse,
                                        onCheckedChange = { includeCampusCourse = it }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Rodapé sticky fora do verticalScroll
            if (showResultsMode || hasValidRa) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CampusSpacing.Xl, vertical = CampusSpacing.Md)
                ) {
                    if (showResultsMode) {
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minTouch),
                            shape = CampusRadius.ControlShape
                        ) {
                            Text("Concluir")
                        }
                    } else {
                        Button(
                            onClick = {
                                if (!allRequiredAnswered) {
                                    errorMessage = "Responda todas as perguntas obrigatórias (*) antes de enviar."
                                    return@Button
                                }
                                isSubmitting = true
                                errorMessage = null
                                scope.launch {
                                    val outcome = CommunitySurveyController.submitVote(
                                        context = context,
                                        profile = studentProfile,
                                        surveyId = survey.id,
                                        answers = drafts.toMap(),
                                        includeCampusAndCourseMetadata = includeCampusCourse
                                    )
                                    isSubmitting = false
                                    when (outcome) {
                                        is SurveyVoteOutcome.Recorded -> {
                                            localHasVoted = true
                                            activeResults = outcome.results
                                            statusNotice = "Voto registrado com sucesso! Obrigado por contribuir."
                                        }

                                        is SurveyVoteOutcome.AlreadyVoted -> {
                                            localHasVoted = true
                                            activeResults = outcome.results
                                            statusNotice = outcome.message
                                        }

                                        is SurveyVoteOutcome.SurveyClosed -> {
                                            errorMessage = outcome.message
                                        }

                                        is SurveyVoteOutcome.ValidationFailed -> {
                                            errorMessage = outcome.message
                                        }

                                        is SurveyVoteOutcome.NetworkError -> {
                                            errorMessage = outcome.message
                                        }
                                    }
                                }
                            },
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minTouch),
                            shape = CampusRadius.ControlShape
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Enviando resposta...")
                            } else {
                                Text(
                                    text = "Enviar resposta anônima",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SurveyMissingRaGuardCard(
    minTouch: androidx.compose.ui.unit.Dp,
    onCompleteRa: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CampusSpacing.Lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Badge,
                contentDescription = null,
                tint = campusAccentTextColor(),
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = "Informe seu RA UFOP para participar",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Para garantir que cada estudante vote apenas uma vez, precisamos de um RA válido (ex.: 26.1.4018) no seu Perfil. O número nunca sai do celular — ele é convertido localmente em um código anônimo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            FilledTonalButton(
                onClick = onCompleteRa,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minTouch),
                shape = CampusRadius.ControlShape
            ) {
                Text("Completar RA no Perfil", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SurveyQuestionBlock(
    index: Int,
    question: SurveyQuestion,
    draft: SurveyAnswerDraft?,
    minTouch: androidx.compose.ui.unit.Dp,
    onDraftChanged: (SurveyAnswerDraft) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = buildString {
                append("$index. ${question.prompt}")
                if (question.required) append(" *")
            },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )

        when (question.kind) {
            SurveyQuestionKind.SINGLE_CHOICE -> {
                val selectedId = (draft as? SurveyAnswerDraft.SingleChoice)?.optionId
                question.options.forEach { option ->
                    val isSelected = selectedId == option.id
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.RadioButton) {
                                onDraftChanged(SurveyAnswerDraft.SingleChoice(option.id))
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minTouch)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RadioButton(selected = isSelected, onClick = null)
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            SurveyQuestionKind.MULTIPLE_CHOICE -> {
                val selectedIds = (draft as? SurveyAnswerDraft.MultipleChoice)?.optionIds.orEmpty()
                Text(
                    text = "Você pode marcar mais de uma opção",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                question.options.forEach { option ->
                    val isChecked = option.id in selectedIds
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Checkbox) {
                                val next = if (isChecked) selectedIds - option.id else selectedIds + option.id
                                onDraftChanged(SurveyAnswerDraft.MultipleChoice(next))
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isChecked) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        },
                        border = BorderStroke(
                            width = if (isChecked) 1.5.dp else 1.dp,
                            color = if (isChecked) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minTouch)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Checkbox(checked = isChecked, onCheckedChange = null)
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            SurveyQuestionKind.RATING -> {
                val cfg = question.rating
                val min = cfg?.min ?: 1
                val max = cfg?.max ?: 5
                val selectedScore = (draft as? SurveyAnswerDraft.Rating)?.value

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (score in min..max) {
                        val isSelected = selectedScore == score
                        if (isSelected) {
                            Button(
                                onClick = { onDraftChanged(SurveyAnswerDraft.Rating(score)) },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = minTouch)
                                    .semantics { contentDescription = "Nota $score de $max" },
                                shape = CampusRadius.ControlShape
                            ) {
                                Text(
                                    text = "$score",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleSmall.tabularNums()
                                )
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onDraftChanged(SurveyAnswerDraft.Rating(score)) },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = minTouch)
                                    .semantics { contentDescription = "Nota $score de $max" },
                                shape = CampusRadius.ControlShape
                            ) {
                                Text(
                                    text = "$score",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleSmall.tabularNums()
                                )
                            }
                        }
                    }
                }

                if (!cfg?.minLabel.isNullOrBlank() || !cfg?.maxLabel.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = cfg?.minLabel.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = cfg?.maxLabel.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            SurveyQuestionKind.OPEN_TEXT -> {
                val currentText = (draft as? SurveyAnswerDraft.OpenText)?.text.orEmpty()
                OutlinedTextField(
                    value = currentText,
                    onValueChange = { next ->
                        if (next.length <= question.maxLength) {
                            onDraftChanged(SurveyAnswerDraft.OpenText(next))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 5,
                    shape = CampusRadius.InputShape,
                    placeholder = { Text("Escreva sua resposta aqui...") },
                    supportingText = {
                        Text(
                            text = "${currentText.length}/${question.maxLength}",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.End,
                            style = MaterialTheme.typography.labelSmall.tabularNums()
                        )
                    }
                )
            }
        }
    }
}

@Composable
internal fun SurveyResultsContent(results: SurveyResultsSummary) {
    val accentText = campusAccentTextColor()
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Poll,
                contentDescription = null,
                tint = accentText,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (results.totalVotes == 1) {
                    "1 estudante participou"
                } else {
                    "${results.totalVotes} estudantes participaram"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = accentText
            )
        }

        results.questions.forEach { q ->
            SurveyQuestionResultCard(question = q)
        }
    }
}

@Composable
private fun SurveyQuestionResultCard(question: QuestionResultSummary) {
    val accentText = campusAccentTextColor()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = question.prompt,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            when (question.kind) {
                SurveyQuestionKind.SINGLE_CHOICE,
                SurveyQuestionKind.MULTIPLE_CHOICE -> {
                    question.options.forEach { opt ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = opt.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                )
                                Text(
                                    text = String.format(
                                        Locale.forLanguageTag("pt-BR"),
                                        "%.1f%% (%d)",
                                        opt.percentage,
                                        opt.count
                                    ),
                                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentText
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (opt.percentage / 100.0).toFloat().coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }
                }

                SurveyQuestionKind.RATING -> {
                    val avgText = question.average?.let {
                        String.format(Locale.forLanguageTag("pt-BR"), "%.2f", it)
                    } ?: "—"
                    Text(
                        text = "Média geral: $avgText (${question.count} avaliações)",
                        style = MaterialTheme.typography.bodyMedium.tabularNums(),
                        fontWeight = FontWeight.Bold,
                        color = accentText
                    )
                    if (question.distribution.isNotEmpty()) {
                        val total = question.count.coerceAtLeast(1)
                        question.distribution.forEach { (score, count) ->
                            val ratio = count.toFloat() / total.toFloat()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .width(38.dp)
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "$score estrelas"
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "$score",
                                        style = MaterialTheme.typography.labelSmall.tabularNums(),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = accentText,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { ratio.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(28.dp),
                                    textAlign = TextAlign.End
                                )
                            }
                        }
                    }
                }

                SurveyQuestionKind.OPEN_TEXT -> {
                    Text(
                        text = "${question.count} resposta(s) aberta(s) enviada(s). Comentários abertos são analisados de forma privada pela equipe do aplicativo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
