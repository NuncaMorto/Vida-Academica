package br.ufop.campus.ui.navigation

import br.ufop.campus.ui.course.CourseHubRouteState
import br.ufop.campus.ui.course.CourseSubView
import br.ufop.campus.ui.course.resolveParentCourseRouteState
import br.ufop.campus.ui.designsystem.PREDICTIVE_GESTURE_ACTIVATION_THRESHOLD
import br.ufop.campus.ui.designsystem.PredictiveBackPhase
import br.ufop.campus.ui.designsystem.computePredictiveBackSettleDurationMs
import br.ufop.campus.ui.designsystem.isPredictiveBackHandoffReady
import br.ufop.campus.ui.designsystem.isPredictiveOverlayHandoffReady
import br.ufop.campus.ui.designsystem.resolveInstantTransitionTargetZIndex
import br.ufop.campus.ui.designsystem.shouldActivatePredictivePreview
import br.ufop.campus.ui.designsystem.shouldAnimatePredictiveCancelSettle
import br.ufop.campus.ui.designsystem.shouldEnablePredictiveSubViewBack
import br.ufop.campus.ui.designsystem.shouldFinalizePredictiveCancelSettle
import br.ufop.campus.ui.designsystem.shouldResetPredictiveOverlayOnExternalHide
import br.ufop.campus.ui.designsystem.shouldResetPredictiveSubViewOnExternalChange
import br.ufop.campus.ui.designsystem.shouldSuppressSubViewTransition
import br.ufop.campus.ui.profile.ProfileDestination
import br.ufop.campus.ui.profile.ProfileSubViewRouteState
import br.ufop.campus.ui.profile.SettingsSection
import br.ufop.campus.ui.profile.resolveParentProfileRouteState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationAndPredictiveBackTest {

    @Test
    fun courseHubSubViewsAlwaysHaveNonNullParentAndEnablePredictiveBack() {
        for (subView in CourseSubView.entries) {
            val state = CourseHubRouteState(subView = subView)
            val parent = resolveParentCourseRouteState(state)
            assertEquals(CourseHubRouteState(subView = null), parent)
            assertEquals(1, state.depth)
            assertTrue(
                shouldEnablePredictiveSubViewBack(
                    hasParentState = parent != null,
                    useTwoPaneLayout = false,
                    allowInTwoPane = false,
                    hasModalOverlay = false
                )
            )
        }

        val root = CourseHubRouteState(subView = null)
        assertNull(resolveParentCourseRouteState(root))
        assertEquals(0, root.depth)
        assertFalse(
            shouldEnablePredictiveSubViewBack(
                hasParentState = false,
                useTwoPaneLayout = false,
                allowInTwoPane = false,
                hasModalOverlay = false
            )
        )
    }

    @Test
    fun settingsSubSectionReturnsToSettingsRootBeforeProfileRoot() {
        assertTrue(SettingsSection.entries.isNotEmpty())
        for (section in SettingsSection.entries) {
            val subSectionState = ProfileSubViewRouteState(
                destination = ProfileDestination.SETTINGS,
                settingsSection = section
            )
            val settingsRoot = resolveParentProfileRouteState(subSectionState, useTwoPaneLayout = false)
            assertEquals(
                ProfileSubViewRouteState(destination = ProfileDestination.SETTINGS, settingsSection = null),
                settingsRoot
            )

            val profileRoot = resolveParentProfileRouteState(settingsRoot!!, useTwoPaneLayout = false)
            assertEquals(
                ProfileSubViewRouteState(destination = null, settingsSection = null),
                profileRoot
            )
            assertNull(resolveParentProfileRouteState(profileRoot!!, useTwoPaneLayout = false))
        }
    }

    @Test
    fun tabBackStackReturnsToPreviousTabsInOrderAndExitsOnlyAtTodayRoot() {
        var stack = emptyList<CampusTab>()
        stack = pushTabBackStack(stack, fromTab = CampusTab.TODAY, toTab = CampusTab.STUDIES)
        stack = pushTabBackStack(stack, fromTab = CampusTab.STUDIES, toTab = CampusTab.COURSE)
        stack = pushTabBackStack(stack, fromTab = CampusTab.COURSE, toTab = CampusTab.PROFILE)

        assertEquals(listOf(CampusTab.TODAY, CampusTab.STUDIES, CampusTab.COURSE), stack)

        val pop1 = popTabBackStack(stack, currentTab = CampusTab.PROFILE)
        assertEquals(CampusTab.COURSE to listOf(CampusTab.TODAY, CampusTab.STUDIES), pop1)

        val pop2 = popTabBackStack(pop1!!.second, currentTab = pop1.first)
        assertEquals(CampusTab.STUDIES to listOf(CampusTab.TODAY), pop2)

        val pop3 = popTabBackStack(pop2!!.second, currentTab = pop2.first)
        assertEquals(CampusTab.TODAY to emptyList<CampusTab>(), pop3)

        val pop4 = popTabBackStack(pop3!!.second, currentTab = pop3.first)
        assertNull(pop4)
    }

    @Test
    fun tabBackStackDeduplicatesCyclesAndClearsWhenReturningToToday() {
        var stack = emptyList<CampusTab>()
        stack = pushTabBackStack(stack, fromTab = CampusTab.TODAY, toTab = CampusTab.STUDIES)
        stack = pushTabBackStack(stack, fromTab = CampusTab.STUDIES, toTab = CampusTab.CAMPUS)
        stack = pushTabBackStack(stack, fromTab = CampusTab.CAMPUS, toTab = CampusTab.STUDIES)

        assertEquals(listOf(CampusTab.TODAY, CampusTab.CAMPUS), stack)

        stack = pushTabBackStack(stack, fromTab = CampusTab.STUDIES, toTab = CampusTab.TODAY)
        assertTrue(stack.isEmpty())
    }

    @Test
    fun predictiveBackSettleDurationScalesSmoothlyWithinBounds() {
        val earlyRelease = computePredictiveBackSettleDurationMs(0.1f)
        val midRelease = computePredictiveBackSettleDurationMs(0.5f)
        val lateRelease = computePredictiveBackSettleDurationMs(0.95f)

        assertTrue(earlyRelease in 110..200)
        assertTrue(midRelease in 110..200)
        assertTrue(lateRelease in 110..200)
        assertTrue(earlyRelease > midRelease)
        assertTrue(midRelease >= lateRelease)
    }

    @Test
    fun predictivePreviewActivationUsesSingleThresholdWithoutDeadZone() {
        assertFalse(
            shouldActivatePredictivePreview(
                progress = PREDICTIVE_GESTURE_ACTIVATION_THRESHOLD - 0.001f,
                reduceMotion = false,
                hasParentState = true
            )
        )
        assertTrue(
            shouldActivatePredictivePreview(
                progress = PREDICTIVE_GESTURE_ACTIVATION_THRESHOLD,
                reduceMotion = false,
                hasParentState = true
            )
        )
        assertFalse(
            shouldActivatePredictivePreview(
                progress = 0.5f,
                reduceMotion = true,
                hasParentState = true
            )
        )
        assertFalse(
            shouldActivatePredictivePreview(
                progress = 0.5f,
                reduceMotion = false,
                hasParentState = false
            )
        )
    }

    @Test
    fun suppressedTransitionMatchesOnlyExactCommittedPairOrReduceMotion() {
        val settings = ProfileSubViewRouteState(ProfileDestination.SETTINGS, null)
        val profileRoot = ProfileSubViewRouteState(null, null)
        val faq = ProfileSubViewRouteState(ProfileDestination.FAQ, null)

        assertTrue(
            shouldSuppressSubViewTransition(
                reduceMotion = false,
                suppressedFrom = settings,
                suppressedTo = profileRoot,
                initialState = settings,
                targetState = profileRoot
            )
        )
        assertFalse(
            shouldSuppressSubViewTransition(
                reduceMotion = false,
                suppressedFrom = settings,
                suppressedTo = profileRoot,
                initialState = profileRoot,
                targetState = faq
            )
        )
        assertFalse(
            shouldSuppressSubViewTransition(
                reduceMotion = false,
                suppressedFrom = null,
                suppressedTo = null,
                initialState = settings,
                targetState = profileRoot
            )
        )
        assertTrue(
            shouldSuppressSubViewTransition(
                reduceMotion = true,
                suppressedFrom = null,
                suppressedTo = null,
                initialState = profileRoot,
                targetState = settings
            )
        )
    }

    @Test
    fun instantTransitionTargetZIndexAlwaysSitsAboveExitingLayer() {
        assertTrue(resolveInstantTransitionTargetZIndex(initialDepth = 1, targetDepth = 0) > 1f)
        assertTrue(resolveInstantTransitionTargetZIndex(initialDepth = 2, targetDepth = 1) > 2f)
        assertTrue(resolveInstantTransitionTargetZIndex(initialDepth = 0, targetDepth = 1) > 1f)
    }

    @Test
    fun subViewHandoffWaitsUntilStateChangedAndTransitionSettled() {
        val settings = ProfileSubViewRouteState(ProfileDestination.SETTINGS, null)
        val profileRoot = ProfileSubViewRouteState(null, null)

        // Ainda não mudou currentState após onBackCommit
        assertFalse(
            isPredictiveBackHandoffReady(
                phase = PredictiveBackPhase.AWAITING_COMMIT_HANDOFF,
                awaitingFromState = settings,
                currentState = settings,
                transitionCurrentState = settings,
                transitionTargetState = settings,
                transitionIsRunning = false
            )
        )

        // currentState mudou, mas Transition ainda está rodando no frame 0
        assertFalse(
            isPredictiveBackHandoffReady(
                phase = PredictiveBackPhase.AWAITING_COMMIT_HANDOFF,
                awaitingFromState = settings,
                currentState = profileRoot,
                transitionCurrentState = settings,
                transitionTargetState = profileRoot,
                transitionIsRunning = true
            )
        )

        // Transition assentou completamente no estado pai -> pronto para handoff sem piscada
        assertTrue(
            isPredictiveBackHandoffReady(
                phase = PredictiveBackPhase.AWAITING_COMMIT_HANDOFF,
                awaitingFromState = settings,
                currentState = profileRoot,
                transitionCurrentState = profileRoot,
                transitionTargetState = profileRoot,
                transitionIsRunning = false
            )
        )

        // Fora da fase de handoff nunca dispara
        assertFalse(
            isPredictiveBackHandoffReady(
                phase = PredictiveBackPhase.SETTLING_COMMIT,
                awaitingFromState = settings,
                currentState = profileRoot,
                transitionCurrentState = profileRoot,
                transitionTargetState = profileRoot,
                transitionIsRunning = false
            )
        )
    }

    @Test
    fun overlayHandoffWaitsUntilAnimatedVisibilityFullyDismissed() {
        assertFalse(
            isPredictiveOverlayHandoffReady(
                phase = PredictiveBackPhase.AWAITING_COMMIT_HANDOFF,
                visible = true,
                transitionCurrentState = true,
                transitionTargetState = true,
                transitionIsIdle = true
            )
        )
        assertFalse(
            isPredictiveOverlayHandoffReady(
                phase = PredictiveBackPhase.AWAITING_COMMIT_HANDOFF,
                visible = false,
                transitionCurrentState = true,
                transitionTargetState = false,
                transitionIsIdle = false
            )
        )
        assertTrue(
            isPredictiveOverlayHandoffReady(
                phase = PredictiveBackPhase.AWAITING_COMMIT_HANDOFF,
                visible = false,
                transitionCurrentState = false,
                transitionTargetState = false,
                transitionIsIdle = true
            )
        )
    }

    @Test
    fun displayedNonMapTabUpdatesImmediatelyWhenLeavingCampusMap() {
        assertEquals(
            CampusTab.PROFILE,
            resolveDisplayedNonMapTab(selectedTab = CampusTab.PROFILE, lastNonMapTab = CampusTab.STUDIES)
        )
        assertEquals(
            CampusTab.STUDIES,
            resolveDisplayedNonMapTab(selectedTab = CampusTab.CAMPUS, lastNonMapTab = CampusTab.STUDIES)
        )
    }

    @Test
    fun externalHideResetsOverlayAcrossDraggingCancelAndSettlingCommit() {
        assertTrue(shouldResetPredictiveOverlayOnExternalHide(visible = false, phase = PredictiveBackPhase.DRAGGING))
        assertTrue(shouldResetPredictiveOverlayOnExternalHide(visible = false, phase = PredictiveBackPhase.SETTLING_CANCEL))
        assertTrue(shouldResetPredictiveOverlayOnExternalHide(visible = false, phase = PredictiveBackPhase.SETTLING_COMMIT))

        assertFalse(shouldResetPredictiveOverlayOnExternalHide(visible = false, phase = PredictiveBackPhase.IDLE))
        assertFalse(shouldResetPredictiveOverlayOnExternalHide(visible = false, phase = PredictiveBackPhase.AWAITING_COMMIT_HANDOFF))
        assertFalse(shouldResetPredictiveOverlayOnExternalHide(visible = true, phase = PredictiveBackPhase.SETTLING_COMMIT))
    }

    @Test
    fun externalRouteChangeResetsSubViewAcrossDraggingCancelAndSettlingCommit() {
        val settings = ProfileSubViewRouteState(ProfileDestination.SETTINGS, null)
        val faq = ProfileSubViewRouteState(ProfileDestination.FAQ, null)

        assertTrue(shouldResetPredictiveSubViewOnExternalChange(PredictiveBackPhase.DRAGGING, settings, faq))
        assertTrue(shouldResetPredictiveSubViewOnExternalChange(PredictiveBackPhase.SETTLING_CANCEL, settings, faq))
        assertTrue(shouldResetPredictiveSubViewOnExternalChange(PredictiveBackPhase.SETTLING_COMMIT, settings, faq))

        assertFalse(shouldResetPredictiveSubViewOnExternalChange(PredictiveBackPhase.SETTLING_COMMIT, settings, settings))
        assertFalse(shouldResetPredictiveSubViewOnExternalChange(PredictiveBackPhase.AWAITING_COMMIT_HANDOFF, settings, faq))
        assertFalse(shouldResetPredictiveSubViewOnExternalChange(PredictiveBackPhase.DRAGGING, null, faq))
    }

    @Test
    fun cancelSettleSkipsSpringBackWhenDismissedExternallyOrSupersededByNewGesture() {
        assertTrue(
            shouldAnimatePredictiveCancelSettle(
                activatedPreview = true,
                reduceMotion = false,
                gestureProgress = 0.35f,
                stillOnSource = true,
                isCurrentGestureToken = true
            )
        )
        assertFalse(
            shouldAnimatePredictiveCancelSettle(
                activatedPreview = true,
                reduceMotion = false,
                gestureProgress = 0.35f,
                stillOnSource = false,
                isCurrentGestureToken = true
            )
        )
        assertFalse(
            shouldAnimatePredictiveCancelSettle(
                activatedPreview = true,
                reduceMotion = false,
                gestureProgress = 0.35f,
                stillOnSource = true,
                isCurrentGestureToken = false
            )
        )
    }

    @Test
    fun staleCancelSettleFinallyDoesNotFinalizeNewGestureToken() {
        assertTrue(shouldFinalizePredictiveCancelSettle(currentGestureToken = 4L, settleGestureToken = 4L))
        assertFalse(shouldFinalizePredictiveCancelSettle(currentGestureToken = 5L, settleGestureToken = 4L))
    }
}
