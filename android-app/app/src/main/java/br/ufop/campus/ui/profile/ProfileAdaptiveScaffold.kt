package br.ufop.campus.ui.profile

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import br.ufop.campus.ui.theme.CampusAdaptiveLayoutInfo
import br.ufop.campus.ui.theme.CampusFoldPosture
import br.ufop.campus.ui.theme.CampusWindowWidthClass

@Composable
internal fun ProfileAdaptiveScaffold(
    adaptive: CampusAdaptiveLayoutInfo,
    activeDestination: ProfileDestination?,
    activeSettingsSection: SettingsSection?,
    contentScrollState: ScrollState,
    onSelectDestination: (ProfileDestination?) -> Unit,
    onSelectSettingsSection: (SettingsSection?) -> Unit,
    renderOverviewPane: @Composable () -> Unit,
    renderDestinationPane: @Composable (ProfileDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    if (adaptive.useTwoPaneLayout) {
        val rightDestination = activeDestination ?: ProfileDestination.SETTINGS
        Row(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.38f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 12.dp, top = 20.dp)
                    .navigationBarsPadding()
                    .padding(bottom = adaptive.bottomContentPaddingDp.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                renderOverviewPane()
            }

            if (adaptive.foldPosture == CampusFoldPosture.BOOK_VERTICAL_HINGE) {
                Spacer(modifier = Modifier.width(adaptive.hingeWidthDp.coerceAtLeast(16).dp))
            }

            Column(
                modifier = Modifier
                    .weight(0.62f)
                    .fillMaxHeight()
            ) {
                val hasSettingsSubSection =
                    rightDestination == ProfileDestination.SETTINGS && activeSettingsSection != null
                val showDetailBackButton = shouldShowProfileDetailBackButton(
                    useTwoPaneLayout = true,
                    hasSettingsSubSection = hasSettingsSubSection
                )
                if (hasSettingsSubSection) {
                    SettingsSubViewHeader(
                        title = activeSettingsSection!!.title,
                        backLabel = "Voltar para Configurações",
                        showBackButton = showDetailBackButton,
                        onBack = { onSelectSettingsSection(null) }
                    )
                } else {
                    SettingsSubViewHeader(
                        title = rightDestination.title,
                        showBackButton = showDetailBackButton,
                        onBack = {}
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(contentScrollState)
                        .padding(start = 12.dp, end = 20.dp, top = 14.dp)
                        .navigationBarsPadding()
                        .padding(bottom = adaptive.bottomContentPaddingDp.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    renderDestinationPane(rightDestination)
                }
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when {
                activeDestination == ProfileDestination.METRICS_CRE -> {
                    SettingsSubViewHeader(
                        title = ProfileDestination.METRICS_CRE.title,
                        backLabel = "Voltar para Perfil",
                        onBack = { onSelectDestination(null) }
                    )
                }
                activeDestination == ProfileDestination.SETTINGS && activeSettingsSection == null -> {
                    SettingsSubViewHeader(
                        title = ProfileDestination.SETTINGS.title,
                        backLabel = "Voltar para Perfil",
                        onBack = { onSelectDestination(null) }
                    )
                }
                activeDestination == ProfileDestination.SETTINGS && activeSettingsSection != null -> {
                    SettingsSubViewHeader(
                        title = activeSettingsSection.title,
                        backLabel = "Voltar para Configurações",
                        onBack = { onSelectSettingsSection(null) }
                    )
                }
                activeDestination == ProfileDestination.BACKUP_STORAGE -> {
                    SettingsSubViewHeader(
                        title = ProfileDestination.BACKUP_STORAGE.title,
                        backLabel = "Voltar para Perfil",
                        onBack = { onSelectDestination(null) }
                    )
                }
                activeDestination == ProfileDestination.UPDATES -> {
                    SettingsSubViewHeader(
                        title = ProfileDestination.UPDATES.title,
                        backLabel = "Voltar para Perfil",
                        onBack = { onSelectDestination(null) }
                    )
                }
                activeDestination == ProfileDestination.FAQ -> {
                    SettingsSubViewHeader(
                        title = ProfileDestination.FAQ.title,
                        backLabel = "Voltar para Perfil",
                        onBack = { onSelectDestination(null) }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (adaptive.widthClass == CampusWindowWidthClass.MEDIUM) {
                            Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxWidth()
                        } else {
                            Modifier.fillMaxWidth()
                        }
                    )
                    .verticalScroll(contentScrollState)
                    .padding(
                        start = 20.dp,
                        end = 20.dp,
                        top = if (activeDestination == null) 20.dp else 14.dp
                    )
                    .navigationBarsPadding()
                    .padding(bottom = adaptive.bottomContentPaddingDp.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (val dest = activeDestination) {
                    null -> renderOverviewPane()
                    else -> renderDestinationPane(dest)
                }
            }
        }
    }
}
