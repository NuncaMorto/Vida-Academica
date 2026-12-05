package br.ufop.campus.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import br.ufop.campus.ui.designsystem.CampusFilterBar
import br.ufop.campus.ui.designsystem.CampusFilterChip
import br.ufop.campus.ui.designsystem.CampusGroupedList
import br.ufop.campus.ui.designsystem.CampusPageHeader
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.designsystem.CampusSurfaceCard
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.tabularNums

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
    onEditProfile: () -> Unit,
    onSelectCampus: (String) -> Unit,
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

    CampusSurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.Sm)
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Campus padrão",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            CampusFilterBar {
                profileSummary.campuses.forEach { campus ->
                    CampusFilterChip(
                        label = campus.city,
                        selected = campus.isActive,
                        onClick = { onSelectCampus(campus.id) },
                        contentDescription = "Selecionar campus padrão ${campus.city}"
                    )
                }
            }

            Text(
                text = "${profileSummary.activeCampus.name} · ${profileSummary.activeCampus.weatherTempC} °C (${profileSummary.activeCampus.weatherCondition})",
                style = MaterialTheme.typography.bodySmall.tabularNums(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    val rightDestination = activeDestination ?: ProfileDestination.SETTINGS
    val canonicalEntries = listOf(
        ProfileCanonicalEntry(
            destination = ProfileDestination.SETTINGS,
            icon = Icons.Outlined.Settings,
            title = "Configurações",
            subtitle = "Aparência, acessibilidade, notificações e segurança"
        ),
        ProfileCanonicalEntry(
            destination = ProfileDestination.BACKUP_STORAGE,
            icon = Icons.Outlined.Storage,
            title = "Backup e Armazenamento",
            subtitle = "Cópia local, pasta de salvamento e restauração offline"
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
            title = "FAQ e Feedback",
            subtitle = "Dúvidas frequentes, funcionamento offline e suporte"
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
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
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
