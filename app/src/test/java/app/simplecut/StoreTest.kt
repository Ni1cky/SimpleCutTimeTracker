package app.simplecut

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class StoreTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private var t = 0L
    private val day0 = Days.startOf(java.time.LocalDate.of(2026, 12, 7))

    private fun at(h: Int, m: Int = 0) = day0 + h * HOUR + m * MINUTE
    private fun setTime(ms: Long) { t = ms }

    @Before fun setUp() {
        Store.clock = { t }
        setTime(at(9))
        Store.resetForTests(ctx)
    }

    @After fun tearDown() { Store.clock = null }

    @Test fun firstPressStartsSegment() {
        Store.cut(ctx)
        val r = Store.running()
        assertNotNull(r)
        assertEquals(at(9), r!!.start)
        assertNull(r.label)
    }

    @Test fun eachPressClosesPreviousAndStartsNextAtSameMoment() {
        Store.cut(ctx)
        setTime(at(10)); Store.cut(ctx)
        setTime(at(11, 30)); Store.cut(ctx)
        assertEquals(3, Store.segments.size)
        assertEquals(at(10), Store.segments[0].end)
        assertEquals(at(10), Store.segments[1].start)
        assertEquals(at(11, 30), Store.segments[1].end)
        assertEquals(at(11, 30), Store.segments[2].start)
        assertNull(Store.segments[2].end)
        assertEquals(1, Store.segments.count { it.end == null })
    }

    @Test fun clockGoingBackNeverMakesNegativeSegment() {
        Store.cut(ctx)
        setTime(at(8)); Store.cut(ctx)
        assertTrue(Store.segments.all { it.end == null || it.end!! >= it.start })
    }

    @Test fun stopNeedsTwoPressesWithinWindow() {
        Store.cut(ctx)
        setTime(at(10))
        assertFalse(Store.stopTap(ctx))
        assertTrue(Store.isArmed())
        assertNotNull(Store.running())
        setTime(at(10) + 2_000)
        assertTrue(Store.stopTap(ctx))
        assertNull(Store.running())
        assertEquals(at(10) + 2_000, Store.segments.last().end)
    }

    @Test fun stopPressAfterWindowOnlyArmsAgain() {
        Store.cut(ctx)
        setTime(at(10)); Store.stopTap(ctx)
        setTime(at(10) + 4_000)
        assertFalse(Store.stopTap(ctx))
        assertNotNull(Store.running())
    }

    @Test fun armedStopIsResetForEverySurfaceAfterWindow() {
        Store.cut(ctx)
        setTime(at(10)); Store.stopTap(ctx)
        val v = Store.version.value
        setTime(at(10) + 3_200)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4))
        assertFalse(Store.isArmed())
        assertEquals(0L, Store.armedUntil)
        assertTrue("screens are told to redraw", Store.version.value > v)
    }

    @Test fun pressAfterStopStartsFreshSegmentWithGap() {
        Store.cut(ctx)
        setTime(at(10)); Store.stopTap(ctx); Store.stopTap(ctx)
        setTime(at(12)); Store.cut(ctx)
        assertEquals(2, Store.segments.size)
        assertEquals(at(10), Store.segments[0].end)
        assertEquals(at(12), Store.segments[1].start)
    }

    @Test fun autoStopClosesExactlyAtLimit() {
        Store.cut(ctx)
        setTime(at(9) + 30 * HOUR)
        assertTrue(Store.autoStop(ctx))
        assertEquals(at(9) + 24 * HOUR, Store.segments[0].end)
        assertNull(Store.running())
    }

    @Test fun autoStopAlarmIsScheduledAtLimit() {
        Store.cut(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val alarm = shadowOf(am).nextScheduledAlarm
        assertNotNull(alarm)
        assertEquals(at(9) + 24 * HOUR, alarm!!.triggerAtMs)
    }

    @Test fun dataSurvivesRestart() {
        Store.cut(ctx)
        setTime(at(10)); Store.cut(ctx)
        val l = Store.createLabel(ctx, "Работа", pinned = true)
        Store.assign(ctx, Store.segments[0].id, l.id)
        Store.reloadForTests(ctx)
        assertEquals(2, Store.segments.size)
        assertEquals(l.id, Store.segments[0].label)
        assertNull(Store.segments[1].end)
        assertTrue(Store.label(l.id)!!.pinned)
    }

    @Test fun deleteAndRestore() {
        Store.cut(ctx); setTime(at(10)); Store.cut(ctx)
        val first = Store.segments[0]
        val removed = Store.delete(ctx, first.id)!!
        assertEquals(1, Store.segments.size)
        Store.restore(ctx, removed)
        assertEquals(2, Store.segments.size)
        assertEquals(at(9), Store.segments[0].start)
    }

    @Test fun restoredRunningSegmentDoesNotOverlapNewOne() {
        Store.cut(ctx)
        val running = Store.delete(ctx, Store.running()!!.id)!!
        setTime(at(10)); Store.cut(ctx)
        setTime(at(10, 5)); Store.restore(ctx, running)
        assertEquals(1, Store.segments.count { it.end == null })
        assertEquals(at(10), running.end)
    }

    @Test fun editTimeMovesSharedBoundary() {
        Store.cut(ctx); setTime(at(10)); Store.cut(ctx); setTime(at(11)); Store.cut(ctx)
        val mid = Store.segments[1]
        val r = Store.editTime(ctx, mid.id, at(9, 30), at(10, 45), moveNeighbours = true)
        assertTrue(r is Result.Ok)
        assertEquals(at(9, 30), Store.segments[0].end)
        assertEquals(at(10, 45), Store.segments[2].start)
    }

    @Test fun editTimeRefusesOverlapWithoutMoving() {
        Store.cut(ctx); setTime(at(10)); Store.cut(ctx); setTime(at(11)); Store.cut(ctx)
        val mid = Store.segments[1]
        val r = Store.editTime(ctx, mid.id, at(9, 30), at(11), moveNeighbours = false)
        assertTrue(r is Result.Error)
        assertEquals(at(10), Store.segments[1].start)
    }

    /** The case from real use: the previous one ended at 14:49:37, the new one is moved to start at 14:49. */
    @Test fun pickedMinuteDocksOntoPreviousEnd() {
        setTime(at(9)); Store.cut(ctx)
        setTime(at(14, 49) + 37_000); Store.stopTap(ctx); Store.stopTap(ctx)
        setTime(at(14, 59) + 12_000); Store.cut(ctx)
        setTime(at(15) + 5_000); Store.stopTap(ctx); Store.stopTap(ctx)
        setTime(at(16))
        val late = Store.segments[1]
        val r = Store.editTime(ctx, late.id, at(14, 49), late.end, moveNeighbours = false)
        assertTrue(r is Result.Ok)
        assertEquals(at(14, 49) + 37_000, late.start)
        assertEquals(Store.segments[0].end, late.start)
    }

    @Test fun pickedMinuteDocksOntoNextStart() {
        setTime(at(9)); Store.cut(ctx)
        setTime(at(10) + 20_000); Store.stopTap(ctx); Store.stopTap(ctx)
        setTime(at(11) + 40_000); Store.cut(ctx)
        setTime(at(12))
        val first = Store.segments[0]
        val r = Store.editTime(ctx, first.id, first.start, at(11), moveNeighbours = false)
        assertTrue(r is Result.Ok)
        assertEquals(at(11) + 40_000, first.end)
    }

    @Test fun realOverlapIsStillRefused() {
        setTime(at(9)); Store.cut(ctx)
        setTime(at(14, 49) + 37_000); Store.stopTap(ctx); Store.stopTap(ctx)
        setTime(at(14, 59)); Store.cut(ctx)
        setTime(at(15)); Store.stopTap(ctx); Store.stopTap(ctx)
        val late = Store.segments[1]
        val r = Store.editTime(ctx, late.id, at(14, 48), late.end, moveNeighbours = false)
        assertTrue(r is Result.Error)
        assertEquals(at(14, 59), late.start)
    }

    @Test fun editTimeRefusesFuture() {
        Store.cut(ctx); setTime(at(10)); Store.cut(ctx)
        val r = Store.editTime(ctx, Store.segments[0].id, at(9), at(13), moveNeighbours = true)
        assertTrue(r is Result.Error)
    }

    @Test fun splitMakesTwoTouchingSegments() {
        Store.cut(ctx); setTime(at(11)); Store.cut(ctx)
        val l = Store.createLabel(ctx, "Работа", false)
        Store.assign(ctx, Store.segments[0].id, l.id)
        val id = Store.split(ctx, Store.segments[0].id, at(10))
        assertNotNull(id)
        assertEquals(3, Store.segments.size)
        assertEquals(at(10), Store.segments[0].end)
        assertEquals(l.id, Store.segments[0].label)
        assertEquals(at(10), Store.segments[1].start)
        assertNull(Store.segments[1].label)
        assertNull(Store.split(ctx, Store.segments[0].id, at(12)))
    }

    @Test fun labelColourCanBeChangedAndIsKept() {
        val l = Store.createLabel(ctx, "Работа", false)
        Store.setColor(ctx, l.id, PICKER_COLORS[12])
        Store.reloadForTests(ctx)
        assertEquals(PICKER_COLORS[12], Store.label(l.id)!!.color)
    }

    @Test fun labelsAreNotDuplicated() {
        val a = Store.createLabel(ctx, "Работа", false)
        val b = Store.createLabel(ctx, "  работа ", false)
        assertEquals(a.id, b.id)
        assertEquals(1, Store.labels.size)
    }

    @Test fun statsSplitSegmentAcrossMidnight() {
        setTime(at(23)); Store.cut(ctx)
        setTime(at(24 + 7)); Store.cut(ctx)
        setTime(at(24 + 8))
        val d1 = Stats.breakdown(at(0), at(24))
        val d2 = Stats.breakdown(at(24), at(48))
        assertEquals(1 * HOUR, d1.tracked)
        assertEquals(8 * HOUR, d2.tracked)
        assertEquals(24 * HOUR - HOUR, d1.untracked)
    }

    @Test fun statsPercentAndAverage() {
        val work = Store.createLabel(ctx, "Работа", false)
        Store.cut(ctx); setTime(at(12)); Store.cut(ctx); setTime(at(13)); Store.stopTap(ctx); Store.stopTap(ctx)
        Store.assign(ctx, Store.segments[0].id, work.id)
        setTime(at(24 + 12))
        val g = Stats.breakdown(at(0), at(24 * 7))
        assertEquals(4 * HOUR, g.tracked)
        assertEquals(3 * HOUR, g.items.first { it.labelId == work.id }.ms)
        assertEquals(HOUR, g.unlabeled)
        assertEquals("only started days count", 2, g.days)
    }

    @Test fun chipsOfferClosestLabelFirst() {
        val a = Store.createLabel(ctx, "Работа", false)
        val b = Store.createLabel(ctx, "Еда", false)
        Store.cut(ctx); setTime(at(10)); Store.cut(ctx); setTime(at(11)); Store.cut(ctx); setTime(at(12)); Store.cut(ctx)
        Store.assign(ctx, Store.segments[0].id, a.id)
        Store.assign(ctx, Store.segments[1].id, b.id)
        val cs = chipSets(Store.segments[2])
        assertEquals(listOf(b.id, a.id), cs.day)
    }

    @Test fun notificationShownWhenAllowedAndOngoing() {
        shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Store.cut(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val posted = shadowOf(nm).allNotifications
        assertEquals(1, posted.size)
        assertTrue(posted[0].flags and android.app.Notification.FLAG_ONGOING_EVENT != 0)
    }

    @Test fun notificationRemovedWhenSwitchedOff() {
        shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Store.cut(ctx)
        Store.updateSettings(ctx) { lockScreen = false }
        val nm = ctx.getSystemService(NotificationManager::class.java)
        assertEquals(0, shadowOf(nm).allNotifications.size)
    }

    @Test fun notificationComesBackAfterPermissionGrantedLater() {
        shadowOf(ctx).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Store.cut(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        assertEquals(0, shadowOf(nm).allNotifications.size)
        assertFalse(Surfaces.canNotify(ctx))
        shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Surfaces.refresh(ctx) // what onResume does
        assertEquals(1, shadowOf(nm).allNotifications.size)
    }
}
