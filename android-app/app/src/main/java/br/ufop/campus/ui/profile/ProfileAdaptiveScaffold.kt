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
import br.ufop.campus.ui.designsystem.CampusPredictiveSubViewHost
import br.ufop.campus.ui.theme.CampusAdaptiveLayoutInfo
import br.ufop.campus.ui.theme.CampusFoldPosture
import br.ufop.campus.ui.theme.CampusWindowWidthClass
import br.ufop.campus.ui.theme.LocalCampusAccessibility

internal data class ProfileSubViewRouteState(
    val destination: ProfileDestination?,
    val settingsSection: SettingsSection?
) {
    val depth: Int
        get() = when {
            destination == null -> 0
            destination == ProfileDestination.SETTINGS && settingsSection != null -> 2
            else -> 1
        }
}

internal fun resolveParentProfileRouteState(
    state: ProfileSubViewRouteState,
    useTwoPaneLayout: Boolean
): ProfileSubViewRouteState? {
    return if (useTwoPaneLayout) {
        if (state.destination == ProfileDestination.SETTINGS && state.settingsSection != null) {
            ProfileSubViewRouteState(destination = ProfileDestination.SETTINGS, settingsSection = null)
        } else {
            null
        }
    } else {
        when {
            state.destination == ProfileDestination.SETTINGS && state.settingsSection != null ->
                ProfileSubViewRouteState(destination = ProfileDestination.SETTINGS, settingsSection = null)
            state.destination != null ->
                ProfileSubViewRouteState(destination = null, settingsSection = null)
            else -> null
        }
    }
}

@Composable
internal fun ProfileAdaptiveScaffold(
    adaptive: CampusAdaptiveLayoutInfo,
    activeDestination: ProfileDestination?,
    activeSettingsSection: SettingsSection?,
    contentScrollState: ScrollState,
    hasModalOverlay: Boolean,
    onSelectDestination: (ProfileDestination?) -> Unit,
    onSelectSettingsSection: (SettingsSection?) -> Unit,
    renderOverviewPane: @Composable () -> Unit,
    renderDestinationPane: @Composable (ProfileDestination, SettingsSection?) -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
    val overviewScrollState = rememberScrollState()
    val settingsRootScrollState = rememberScrollState()

    if (adaptive.useTwoPaneLayout) {
        val rightDestination = activeDestination ?: ProfileDestination.SETTINGS
        val twoPaneRouteState = ProfileSubViewRouteState(
            destination = rightDestination,
            settingsSection = if (rightDestination == ProfileDestination.SETTINGS) activeSettingsSection else null
        )

        Row(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.38f)
                    .fillMaxHeight()
                    .verticalScroll(overviewScrollState)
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

            CampusPredictiveSubViewHost(
                currentState = twoPaneRouteState,
                parentStateOf = { resolveParentProfileRouteState(it, useTwoPaneLayout = true) },
                depthOf = { it.depth },
                hasModalOverlay = hasModalOverlay,
                reduceMotion = reduceMotion,
                useTwoPaneLayout = true,
                allowInTwoPane = true,
                onBackCommit = { onSelectSettingsSection(null) },
                label = "ProfileTwoPaneDetailPredictiveHost",
                modifier = Modifier
                    .weight(0.62f)
                    .fillMaxHeight()
            ) { routeState ->
                val paneDestination = routeState.destination ?: ProfileDestination.SETTINGS
                val paneSection = routeState.settingsSection
                val hasSettingsSubSection =
                    paneDestination == ProfileDestination.SETTINGS && paneSection != null
                val showDetailBackButton = shouldShowProfileDetailBackButton(
                    useTwoPaneLayout = true,
                    hasSettingsSubSection = hasSettingsSubSection
                )
                val paneScroll = if (hasSettingsSubSection) contentScrollState else settingsRootScrollState

                Column(modifier = Modifier.fillMaxSize()) {
                    if (hasSettingsSubSection) {
                        SettingsSubViewHeader(
                            title = paneSection.title,
                            backLabel = "Voltar para Configurações",
                            showBackButton = showDetailBackButton,
                            onBack = { onSelectSettingsSection(null) }
                        )
                    } else {
                        SettingsSubViewHeader(
                            title = paneDestination.title,
                            showBackButton = showDetailBackButton,
                            onBack = {}
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(paneScroll)
                            .padding(start = 12.dp, end = 20.dp, top = 14.dp)
                            .navigationBarsPadding()
                            .padding(bottom = adaptive.bottomContentPaddingDp.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        renderDestinationPane(paneDestination, paneSection)
                    }
                }
            }
        }
    } else {
        val compactRouteState = ProfileSubViewRouteState(
            destination = activeDestination,
            settingsSection = if (activeDestination == ProfileDestination.SETTINGS) activeSettingsSection else null
        )

        CampusPredictiveSubViewHost(
            currentState = compactRouteState,
            parentStateOf = { resolveParentProfileRouteState(it, useTwoPaneLayout = false) },
            depthOf = { it.depth },
            hasModalOverlay = hasModalOverlay,
            reduceMotion = reduceMotion,
            useTwoPaneLayout = false,
            onBackCommit = {
                if (activeSettingsSection != null) {
                    onSelectSettingsSection(null)
                } else {
                    onSelectDestination(null)
                }
            },
            label = "ProfileSinglePanePredictiveHost",
            modifier = modifier.fillMaxSize()
        ) { routeState ->
            val dest = routeState.destination
            val section = routeState.settingsSection
            val layerScrollState = when {
                dest == null -> overviewScrollState
                dest == ProfileDestination.SETTINGS && section == null -> settingsRootScrollState
                else -> contentScrollState
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when {
                    dest == ProfileDestination.METRICS_CRE -> {
                        SettingsSubViewHeader(
                            title = ProfileDestination.METRICS_CRE.title,
                            backLabel = "Voltar para Perfil",
                            onBack = { onSelectDestination(null) }
                        )
                    }
                    dest == ProfileDestination.SETTINGS && section == null -> {
                        SettingsSubViewHeader(
                            title = ProfileDestination.SETTINGS.title,
                            backLabel = "Voltar para Perfil",
                            onBack = { onSelectDestination(null) }
                        )
                    }
                    dest == ProfileDestination.SETTINGS && section != null -> {
                        SettingsSubViewHeader(
                            title = section.title,
                            backLabel = "Voltar para Configurações",
                            onBack = { onSelectSettingsSection(null) }
                        )
                    }
                    dest == ProfileDestination.FEEDBACK -> {
                        SettingsSubViewHeader(
                            title = ProfileDestination.FEEDBACK.title,
                            backLabel = "Voltar para Perfil",
                            onBack = { onSelectDestination(null) }
                        )
                    }
                    dest == ProfileDestination.SURVEYS -> {
                        SettingsSubViewHeader(
                            title = ProfileDestination.SURVEYS.title,
                            backLabel = "Voltar para Perfil",
                            onBack = { onSelectDestination(null) }
                        )
                    }
                    dest == ProfileDestination.UPDATES -> {
                        SettingsSubViewHeader(
                            title = ProfileDestination.UPDATES.title,
                            backLabel = "Voltar para Perfil",
                            onBack = { onSelectDestination(null) }
                        )
                    }
                    dest == ProfileDestination.FAQ -> {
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
                        .verticalScroll(layerScrollState)
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = if (dest == null) 20.dp else 14.dp
                        )
                        .navigationBarsPadding()
                        .padding(
                            bottom = if (dest == null) adaptive.bottomContentPaddingDp.dp else 24.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (dest == null) {
                        renderOverviewPane()
                    } else {
                        renderDestinationPane(dest, section)
                    }
                }
            }
        }
    }
}
