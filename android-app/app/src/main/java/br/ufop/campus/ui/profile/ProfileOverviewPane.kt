package br.ufop.campus.ui.profile

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.HowToVote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import br.ufop.campus.core.ffi.AcademicProfileSummary
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.ui.designsystem.CampusGroupedList
import br.ufop.campus.ui.designsystem.CampusPageHeader
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.CampusSurfaceCard
import br.ufop.campus.ui.theme.StatusAbsentRed

private data class ProfileCanonicalEntry(
    val destination: ProfileDestination,
    val icon: ImageVector,
    val title: String,
    val subtitle: String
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
    onEditProfile: () -> Unit,
    onSelectDestination: (ProfileDestination) -> Unit,
    onRequestLogout: () -> Unit
) {
    CampusPageHeader(
        title = "Perfil",
        subtitle = "Identidade Acadêmica · Semestre $activeSemester"
    )

    AcademicIdentityCard(
        studentProfile = studentProfile,
        activeSemester = activeSemester,
        activeCampus = profileSummary.activeCampus,
        avatarBitmap = avatarBitmap,
        onEditProfile = onEditProfile
    )

    val rightDestination = activeDestination ?: ProfileDestination.SETTINGS
    val canonicalEntries = listOf(
        ProfileCanonicalEntry(
            destination = ProfileDestination.SETTINGS,
            icon = Icons.Outlined.Settings,
            title = "Configurações",
            subtitle = "Aparência, notificações, segurança, acessibilidade, campus e backup"
        ),
        ProfileCanonicalEntry(
            destination = ProfileDestination.SURVEYS,
            icon = Icons.Outlined.HowToVote,
            title = "Pesquisas da Comunidade",
            subtitle = if (pendingSurveysCount > 0) {
                "$pendingSurveysCount pesquisa(s) aberta(s) aguardando sua opinião (voto anônimo por RA)"
            } else {
                "Enquetes e consultas anônimas da comunidade UFOP com 1 voto por RA"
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
            subtitle = "Checar novas versões no GitHub e histórico de patches (v${CampusRepositoryHolder.CURRENT_APP_VERSION})"
        ),
        ProfileCanonicalEntry(
            destination = ProfileDestination.FAQ,
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            title = "FAQ & Sobre",
            subtitle = "Dúvidas frequentes, funcionamento offline e projeto aberto"
        )
    )

    CampusGroupedList(items = canonicalEntries) { _, entry ->
        SettingsMenuRow(
            icon = entry.icon,
            iconTint = MaterialTheme.colorScheme.primary,
            title = entry.title,
            subtitle = entry.subtitle,
            isSelected = useTwoPaneLayout && rightDestination == entry.destination,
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
