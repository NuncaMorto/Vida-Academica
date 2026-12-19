package br.ufop.campus.ui.navigation

import br.ufop.campus.ui.course.CourseHubRouteState
import br.ufop.campus.ui.course.CourseSubView
import br.ufop.campus.ui.course.resolveParentCourseRouteState
import br.ufop.campus.ui.designsystem.computePredictiveBackSettleDurationMs
import br.ufop.campus.ui.designsystem.shouldEnablePredictiveSubViewBack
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
}
