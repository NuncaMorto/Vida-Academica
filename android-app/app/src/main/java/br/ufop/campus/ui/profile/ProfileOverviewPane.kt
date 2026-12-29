package br.ufop.campus.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.HowToVote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.AcademicProfileSummary
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.ui.designsystem.CampusGroupedList
import br.ufop.campus.ui.designsystem.CampusPageHeader
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.CampusSurfaceCard
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.tabularNums

private data class ProfileCanonicalEntry(
    val destination: ProfileDestination,
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val badgeText: String? = null,
    val badgeIsNeutral: Boolean = false
)

@Composable
internal fun ProfileOverviewPane(
    activeSemester: String,
    studentProfile: StudentProfile,
    profileSummary: AcademicProfileSummary,
    avatarBitmap: ImageBitmap?,
    useTwoPaneLayout: Boolean,
    activeDestination: ProfileDestination?,
    pendingSurveysCount: Int = 0,
    availableUpdateTag: String? = null,
    onEditProfile: () -> Unit,
    onSelectDestination: (ProfileDestination) -> Unit,
    onRequestLogout: () -> Unit
) {
    CampusPageHeader(
        title = "Perfil",
        subtitle = "Identidade Acadêmica · Semestre $activeSemester"
    )

    val reduceMotion = br.ufop.campus.ui.theme.LocalCampusAccessibility.current.settings.reduceMotion

    br.ufop.campus.ui.designsystem.CampusStaggeredReveal(index = 0, reduceMotion = reduceMotion) {
        AcademicIdentityCard(
            studentProfile = studentProfile,
            activeSemester = activeSemester,
            activeCampus = profileSummary.activeCampus,
            avatarBitmap = avatarBitmap,
            onEditProfile = onEditProfile
        )
    }

    val rightDestination = activeDestination ?: ProfileDestination.SETTINGS
    val canonicalEntries = listOf(
        ProfileCanonicalEntry(
            destination = ProfileDestination.SETTINGS,
            icon = Icons.Outlined.Settings,
            title = "Configurações",
            subtitle = "Aparência, notificações, segurança, backup, acessibilidade e campus"
        ),
        ProfileCanonicalEntry(
            destination = ProfileDestination.SURVEYS,
            icon = Icons.Outlined.HowToVote,
            title = "Pesquisas da Comunidade",
            subtitle = if (pendingSurveysCount > 0) {
                "Voto anônimo por RA · participe agora"
            } else {
                "Enquetes anônimas da comunidade UFOP"
            },
            badgeText = when {
                pendingSurveysCount == 1 -> "1 aberta"
                pendingSurveysCount > 1 -> "$pendingSurveysCount abertas"
                else -> null
            }
        ),
        ProfileCanonicalEntry(
            destination = ProfileDestination.FEEDBACK,
            icon = Icons.Outlined.SupportAgent,
            title = "Feedback & Suporte",
            subtitle = "Relatar bug, sugestão ou enviar prints de tela"
        ),
        ProfileCanonicalEntry(
            destination = ProfileDestination.UPDATES,
            icon = Icons.Outlined.SystemUpdate,
            title = "Atualizações",
            subtitle = if (!availableUpdateTag.isNullOrBlank()) {
                "Nova versão $availableUpdateTag disponível! Toque para baixar e instalar."
            } else {
                "Checar novas versões e histórico de melhorias"
            },
            badgeText = availableUpdateTag?.takeIf { it.isNotBlank() }?.let { "Nova · $it" }
                ?: "v${CampusRepositoryHolder.CURRENT_APP_VERSION.substringBefore("-demo")}",
            badgeIsNeutral = availableUpdateTag.isNullOrBlank()
        ),
        ProfileCanonicalEntry(
            destination = ProfileDestination.FAQ,
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            title = "Ajuda & FAQ",
            subtitle = "Documentação offline, dúvidas frequentes e projeto aberto"
        )
    )

    CampusGroupedList(items = canonicalEntries) { _, entry ->
        val isRowSelected = useTwoPaneLayout && rightDestination == entry.destination
        SettingsMenuRow(
            icon = entry.icon,
            iconTint = MaterialTheme.colorScheme.primary,
            title = entry.title,
            subtitle = entry.subtitle,
            isSelected = isRowSelected,
            trailing = if (!entry.badgeText.isNullOrBlank()) {
                {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (entry.badgeIsNeutral) {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            border = if (entry.badgeIsNeutral) campusCardBorder(1.dp) else null
                        ) {
                            Text(
                                text = entry.badgeText,
                                style = MaterialTheme.typography.labelSmall.tabularNums(),
                                fontWeight = FontWeight.Bold,
                                color = if (entry.badgeIsNeutral) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                },
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Abrir",
                            tint = if (isRowSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            } else {
                null
            },
            onClick = { onSelectDestination(entry.destination) }
        )
    }

    Spacer(modifier = Modifier.height(CampusSpacing.Xs))

    CampusSurfaceCard(
        contentPadding = PaddingValues(0.dp)
    ) {
        SettingsMenuRow(
            icon = Icons.AutoMirrored.Outlined.ExitToApp,
            iconTint = StatusAbsentRed,
            title = "Sair da conta",
            subtitle = "Fazer backup protegido por senha e encerrar sessão neste aparelho",
            onClick = onRequestLogout
        )
    }
}
