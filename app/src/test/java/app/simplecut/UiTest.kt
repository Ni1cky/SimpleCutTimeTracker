package app.simplecut

import android.app.Application
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class UiTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private var t = 0L
    private val today get() = Days.dateOf(System.currentTimeMillis())
    private fun at(h: Int, m: Int = 0) = Days.startOf(today) + h * HOUR + m * MINUTE

    @Before fun setUp() {
        t = at(12)
        Store.clock = { t }
        Store.resetForTests(ctx)
        org.robolectric.Shadows.shadowOf(ctx).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    @After fun tearDown() { Store.clock = null }

    /** The switch must follow the setting both ways (it once looked stuck). */
    @Test fun lockScreenSwitchTurnsOffAndOn() {
        rule.setContent { SimplestCutTheme { SettingsScreen() } }
        val sw = rule.onNode(isToggleable())
        sw.performScrollTo()
        sw.assertIsOn()
        sw.performClick()
        rule.waitForIdle()
        assertFalse(Store.settings.lockScreen)
        sw.assertIsOff()
        sw.performClick()
        rule.waitForIdle()
        assertTrue(Store.settings.lockScreen)
        sw.assertIsOn()
    }

    private fun threeSegments() {
        t = at(9); Store.cut(ctx)
        t = at(10); Store.cut(ctx)
        t = at(11); Store.cut(ctx)
        t = at(12)
    }

    /** First swipe shows "Удалить"; a second swipe that starts on the red part deletes (it once did nothing). */
    @Test fun secondSwipeOnRedPartDeletes() {
        threeSegments()
        val ui = UiState().apply { day = today }
        rule.setContent { SimplestCutTheme { DayScreen(ui) } }

        rule.onNodeWithText("09:00 – 10:00").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(3, Store.segments.size)

        // The red layer of the first row; start at its right edge, which is uncovered once the row is open.
        rule.onAllNodesWithText("Удалить · ещё свайп")[0].performTouchInput {
            swipeLeft(startX = right - 4f, endX = right - width * 0.6f)
        }
        rule.waitForIdle()
        assertEquals(2, Store.segments.size)
        assertTrue(Store.segments.none { it.start == at(9) })
    }

    /** The second swipe also works when it starts on the grey part of the row. */
    @Test fun secondSwipeOnGreyPartDeletes() {
        threeSegments()
        val ui = UiState().apply { day = today }
        rule.setContent { SimplestCutTheme { DayScreen(ui) } }
        rule.onNodeWithText("09:00 – 10:00").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.onNodeWithText("09:00 – 10:00").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(2, Store.segments.size)
    }

    /** A single swipe alone never deletes. */
    @Test fun singleSwipeDoesNotDelete() {
        t = at(9); Store.cut(ctx)
        t = at(10); Store.cut(ctx)
        t = at(12)
        val ui = UiState().apply { day = today }
        rule.setContent { SimplestCutTheme { DayScreen(ui) } }
        rule.onNodeWithText("09:00 – 10:00").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(2, Store.segments.size)
    }

    /** Tapping the big button cuts, and the screen shows the new running segment at once. */
    @Test fun cutButtonWorksAndScreenUpdates() {
        val ui = UiState()
        rule.setContent { SimplestCutTheme { NowScreen(ui) } }
        rule.onNodeWithText("Начать").performClick()
        rule.waitForIdle()
        assertEquals(1, Store.segments.size)
        rule.onNodeWithText("Отрезать").assertExists()
        t = at(12, 30)
        rule.onNodeWithText("Отрезать").performClick()
        rule.waitForIdle()
        assertEquals(2, Store.segments.size)
    }

    /** Stop in the app: first press arms, second stops; the screen reflects both. */
    @Test fun stopStripTwoPresses() {
        t = at(11); Store.cut(ctx); t = at(12)
        val ui = UiState()
        rule.setContent { SimplestCutTheme { NowScreen(ui) } }
        rule.onNodeWithText("Стоп").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Нажми ещё раз, чтобы остановить").assertExists()
        rule.onNodeWithText("Нажми ещё раз, чтобы остановить").performClick()
        rule.waitForIdle()
        assertTrue(Store.running() == null)
        rule.onNodeWithText("Таймер остановлен").assertExists()
    }
}
