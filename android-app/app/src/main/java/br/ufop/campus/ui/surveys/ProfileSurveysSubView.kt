package br.ufop.campus.ui.surveys

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.HowToVote
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.core.surveys.CommunitySurvey
import br.ufop.campus.core.surveys.CommunitySurveyController
import br.ufop.campus.core.surveys.SurveyRaIdentity
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.CampusSurfaceCard
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.tabularNums
import kotlinx.coroutines.launch

@Composable
fun ProfileSurveysSubView(
    studentProfile: StudentProfile,
    onEditProfileForRa: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val a11y = LocalCampusAccessibility.current.settings
    val isDark = LocalCampusThemeController.current.isDark
    val surfaceColor = MaterialTheme.colorScheme.surface
    val accentText = campusAccentTextColor()
    val safeGreen = accessibleTextColor(StatusAttendingGreen, isDark, surfaceColor)
    val minTouch = if (a11y.largeTouchTargets) 56.dp else 48.dp

    val uiState by CommunitySurveyController.uiState.collectAsStateWithLifecycle()
    var selectedSurveyId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(studentProfile.registrationNumber, studentProfile.campusName) {
        CommunitySurveyController.refreshIfNeeded(
            context = context,
            profile = studentProfile,
            force = false
        )
    }

    val hasValidRa = SurveyRaIdentity.isValidRa(studentProfile.registrationNumber)
    val activeUnanswered = uiState.surveys.filter { it.isActive && !it.hasVoted }
    val answeredOrClosed = uiState.surveys.filter { it.hasVoted || it.isClosed }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CampusSpacing.Md)
    ) {
        // Cartão de status do RA anônimo + botão atualizar
        CampusSurfaceCard(contentPadding = PaddingValues(CampusSpacing.Lg)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (hasValidRa) Icons.Outlined.VerifiedUser else Icons.Outlined.Badge,
                        contentDescription = null,
                        tint = if (hasValidRa) safeGreen else accentText,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (hasValidRa) {
                                "RA pronto para votar anonimamente"
                            } else {
                                "Complete seu RA para participar"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (hasValidRa) {
                                "Seu RA é transformado em um código anônimo no aparelho para garantir 1 voto único por pesquisa."
                            } else {
                                "Adicione sua matrícula UFOP (ex.: 26.1.4018) no Perfil para liberar o envio de votos."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!hasValidRa) {
                        FilledTonalButton(
                            onClick = onEditProfileForRa,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = minTouch),
                            shape = CampusRadius.ControlShape
                        ) {
                            Text("Informar RA")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                CommunitySurveyController.refreshIfNeeded(
                                    context = context,
                                    profile = studentProfile,
                                    force = true
                                )
                            }
                        },
                        enabled = !uiState.isLoading && uiState.isConfigured,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = minTouch),
                        shape = CampusRadius.ControlShape
                    ) {
                        if (uiState.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Atualizando...")
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Atualizar pesquisas")
                        }
                    }
                }
            }
        }

        if (!uiState.isConfigured) {
            CampusSurfaceCard(contentPadding = PaddingValues(CampusSpacing.Lg)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Serviço de pesquisas indisponível nesta compilação",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Esta versão do aplicativo foi compilada sem o endereço do servidor de pesquisas da comunidade.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            uiState.errorMessage?.let { err ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CampusRadius.ControlShape,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (activeUnanswered.isNotEmpty()) {
                Text(
                    text = "Abertas para resposta (${activeUnanswered.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                activeUnanswered.forEach { survey ->
                    SurveyListItemCard(
                        survey = survey,
                        minTouch = minTouch,
                        onOpen = { selectedSurveyId = survey.id }
                    )
                }
            }

            if (answeredOrClosed.isNotEmpty()) {
                Text(
                    text = "Respondidas e encerradas (${answeredOrClosed.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                answeredOrClosed.forEach { survey ->
                    SurveyListItemCard(
                        survey = survey,
                        minTouch = minTouch,
                        onOpen = { selectedSurveyId = survey.id }
                    )
                }
            }

            if (!uiState.isLoading && uiState.surveys.isEmpty() && uiState.errorMessage == null) {
                CampusSurfaceCard(contentPadding = PaddingValues(CampusSpacing.Lg)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.HowToVote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = "Nenhuma pesquisa ativa no momento",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Quando novas consultas da comunidade UFOP forem abertas, elas aparecerão aqui.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    val activeSurvey = selectedSurveyId?.let { id -> uiState.surveys.firstOrNull { it.id == id } }
    if (activeSurvey != null) {
        SurveyParticipationSheet(
            survey = activeSurvey,
            studentProfile = studentProfile,
            onDismiss = { selectedSurveyId = null },
            onRequestCompleteRa = onEditProfileForRa
        )
    }
}

@Composable
private fun SurveyListItemCard(
    survey: CommunitySurvey,
    minTouch: androidx.compose.ui.unit.Dp,
    onOpen: () -> Unit
) {
    val isDark = LocalCampusThemeController.current.isDark
    val surfaceColor = MaterialTheme.colorScheme.surface
    val accentText = campusAccentTextColor()
    val safeGreen = accessibleTextColor(StatusAttendingGreen, isDark, surfaceColor)
    CampusSurfaceCard(
        onClick = onOpen,
        contentPadding = PaddingValues(CampusSpacing.Lg)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val badgeText = when {
                    survey.hasVoted -> "Respondida"
                    survey.isClosed -> "Encerrada"
                    else -> "Aberta"
                }
                val badgeContainerColor = when {
                    survey.hasVoted -> StatusAttendingGreen
                    survey.isClosed -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.primary
                }
                val badgeContentColor = when {
                    survey.hasVoted -> safeGreen
                    survey.isClosed -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> accentText
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeContainerColor.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (survey.hasVoted) Icons.Outlined.CheckCircle else Icons.Outlined.Poll,
                            contentDescription = null,
                            tint = badgeContentColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeContentColor
                        )
                    }
                }
                Text(
                    text = "${survey.totalVotes} voto(s)",
                    style = MaterialTheme.typography.labelSmall.tabularNums(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = survey.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (survey.description.isNotBlank()) {
                Text(
                    text = survey.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (survey.hasVoted || survey.isClosed) {
                    FilledTonalButton(
                        onClick = onOpen,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = minTouch),
                        shape = CampusRadius.ControlShape
                    ) {
                        Text(
                            text = "Ver resultados",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Button(
                        onClick = onOpen,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = minTouch),
                        shape = CampusRadius.ControlShape
                    ) {
                        Text(
                            text = "Responder",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
