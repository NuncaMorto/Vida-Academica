package br.ufop.campus.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.ufop.campus.core.ffi.CampusRepositoryHolder
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.CampusPillRadius
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.tabularNums

@Composable
internal fun ProfileUpdatesSubView(
    onCheckForUpdates: () -> Unit
) {
    val isDark = LocalCampusThemeController.current.isDark
    val minTouchTarget = campusMinTouchTarget()
    val greenCheckTint = accessibleTextColor(StatusAttendingGreen, isDark, MaterialTheme.colorScheme.surface)
    val appUpdateState by br.ufop.campus.core.update.AppUpdateManager.state.collectAsStateWithLifecycle()
    val cleanVersionLabel = CampusRepositoryHolder.CURRENT_APP_VERSION.substringBefore("-demo")
    val statusText = when (val st = appUpdateState) {
        is br.ufop.campus.core.update.AppUpdateUiState.Checking ->
            "Consultando o GitHub Releases para verificar novas versões..."
        is br.ufop.campus.core.update.AppUpdateUiState.Available ->
            "Nova versão ${st.info.tagName} disponível para download e instalação."
        is br.ufop.campus.core.update.AppUpdateUiState.Downloading ->
            "Baixando atualização ${st.info.tagName} (${(st.progress * 100f).toInt()}%)..."
        is br.ufop.campus.core.update.AppUpdateUiState.Verifying ->
            "Verificando integridade SHA-256 de ${st.info.tagName}..."
        is br.ufop.campus.core.update.AppUpdateUiState.NeedsInstallPermission ->
            "Permissão de instalação necessária para concluir ${st.info.tagName}."
        is br.ufop.campus.core.update.AppUpdateUiState.ReadyToInstall ->
            "Pacote ${st.info.tagName} baixado e verificado. Pronto para instalar."
        is br.ufop.campus.core.update.AppUpdateUiState.Installing ->
            "Instalando ${st.info.tagName}..."
        is br.ufop.campus.core.update.AppUpdateUiState.UpToDate ->
            "Você já está usando a versão mais recente publicada no GitHub."
        is br.ufop.campus.core.update.AppUpdateUiState.Error ->
            st.message
        is br.ufop.campus.core.update.AppUpdateUiState.Idle ->
            "Versão instalada: v$cleanVersionLabel. Toque abaixo para verificar online se há uma nova atualização."
    }
    val actionLabel = when (val st = appUpdateState) {
        is br.ufop.campus.core.update.AppUpdateUiState.Checking -> "Verificando atualizações..."
        is br.ufop.campus.core.update.AppUpdateUiState.Available -> "Baixar ${st.info.tagName}"
        is br.ufop.campus.core.update.AppUpdateUiState.Downloading -> "Baixando ${st.info.tagName} (${(st.progress * 100f).toInt()}%)"
        is br.ufop.campus.core.update.AppUpdateUiState.Verifying -> "Verificando pacote..."
        is br.ufop.campus.core.update.AppUpdateUiState.NeedsInstallPermission -> "Autorizar instalação de ${st.info.tagName}"
        is br.ufop.campus.core.update.AppUpdateUiState.ReadyToInstall -> "Instalar ${st.info.tagName}"
        is br.ufop.campus.core.update.AppUpdateUiState.Installing -> "Instalando..."
        is br.ufop.campus.core.update.AppUpdateUiState.UpToDate -> "Verificar atualizações"
        else -> "Verificar atualizações"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        val hasActionableUpdate = appUpdateState.hasActionableUpdate
        val badgeTag = appUpdateState.availableTagName
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(CampusCardRadius),
            color = MaterialTheme.colorScheme.surface,
            border = if (hasActionableUpdate) {
                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
            } else {
                campusCardBorder()
            },
            shadowElevation = campusCardElevation(if (hasActionableUpdate) 3.dp else 1.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (hasActionableUpdate) "Atualização Disponível" else "Atualizações do Aplicativo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                    Surface(
                        shape = RoundedCornerShape(CampusPillRadius),
                        color = if (hasActionableUpdate) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        }
                    ) {
                        Text(
                            text = if (badgeTag != null) "Nova · $badgeTag" else "v$cleanVersionLabel",
                            style = MaterialTheme.typography.labelSmall.tabularNums(),
                            fontWeight = FontWeight.Bold,
                            color = if (hasActionableUpdate) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = onCheckForUpdates,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minTouchTarget),
                    shape = CampusRadius.ControlShape
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SystemUpdate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Text(
            text = "HISTÓRICO DE PATCHES & NOTAS DE VERSÃO",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .semantics { heading() }
        )

        CampusReleaseNotes.versions.forEach { entry ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(CampusCardRadius),
                color = MaterialTheme.colorScheme.surface,
                border = campusCardBorder(),
                shadowElevation = campusCardElevation(1.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${entry.version} · ${entry.title}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        if (entry.isLatest) {
                            Surface(
                                shape = RoundedCornerShape(CampusPillRadius),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = entry.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        } else {
                            Text(
                                text = entry.badge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    entry.items.forEach { bullet ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = greenCheckTint,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(15.dp)
                            )
                            Text(
                                text = bullet,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
