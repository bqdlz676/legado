package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictVersionComparator] 纯函数单测：逐 sealed 分支与边界推演段式比较、缺段补齐、阈值闸、
 * 三类差异计数回带、拒绝原因码、降级留痕、幂等与确定序。纯 JVM，不引平台 / 视图类型；
 * 断言都打到状态类型、版本段、计数、原因码与提示布尔，可失败。
 */
class DictVersionComparatorTest {

    private fun diff(added: Int = 0, removed: Int = 0, changed: Int = 0): DictDiff =
        DictDiff(added = added, removed = removed, changed = changed)

    private fun compare(current: String, newer: String, diff: DictDiff = this.diff()): DictUpdateState =
        DictVersionComparator.compare(current, newer, diff)

    @Test
    fun `version 1 dot 10 is greater than 1 dot 9 by numeric segment compare`() {
        // 数值段比较：10 > 9；候选 1.10 高于已装 1.9，走 UpdateAvailable。
        val state = compare("1.9", "1.10")

        assertTrue(state is DictUpdateState.UpdateAvailable)
        val available = state as DictUpdateState.UpdateAvailable
        assertEquals(listOf<Long>(1, 9), available.current.segments)
        assertEquals(listOf<Long>(1, 10), available.newer.segments)
    }

    @Test
    fun `same version resolves to up to date`() {
        val state = compare("2.4.1", "2.4.1")

        assertTrue(state is DictUpdateState.UpToDate)
        assertEquals(listOf<Long>(2, 4, 1), (state as DictUpdateState.UpToDate).version.segments)
    }

    @Test
    fun `shorter and longer segment sets pad missing segments with zero`() {
        val state = compare("1.9", "1.9.0")

        assertTrue(state is DictUpdateState.UpToDate)
    }

    @Test
    fun `newer version with higher first segment is update available`() {
        val state = compare("1.8.2", "1.9.0", diff(added = 22, removed = 3, changed = 5))

        assertTrue(state is DictUpdateState.UpdateAvailable)
        assertTrue((state as DictUpdateState.UpdateAvailable).prompt)
    }

    @Test
    fun `newer version lower than current goes to downgrade suspect`() {
        val state = compare("3.0.0", "2.9.9")

        assertTrue(state is DictUpdateState.DowngradeSuspect)
        val suspect = state as DictUpdateState.DowngradeSuspect
        assertTrue(suspect.reasons.contains(DictDowngradeReason.LOWER_NUMERIC))
    }

    @Test
    fun `blank current version string is rejected with empty version reason`() {
        val state = compare("   ", "1.2.0")

        assertTrue(state is DictUpdateState.Rejected)
        assertEquals(DictRejectReason.EMPTY_VERSION, (state as DictUpdateState.Rejected).reason)
    }

    @Test
    fun `blank newer version string is rejected with empty version reason`() {
        val state = compare("1.2.0", "")

        assertTrue(state is DictUpdateState.Rejected)
        assertEquals(DictRejectReason.EMPTY_VERSION, (state as DictUpdateState.Rejected).reason)
    }

    @Test
    fun `non numeric segment is rejected with segment not numeric reason`() {
        val state = compare("1.rc.0", "1.2.0")

        assertTrue(state is DictUpdateState.Rejected)
        assertEquals(DictRejectReason.SEGMENT_NOT_NUMERIC, (state as DictUpdateState.Rejected).reason)
    }

    @Test
    fun `negative segment is treated as non numeric and rejected`() {
        val state = compare("1.-3.0", "1.2.0")

        assertTrue(state is DictUpdateState.Rejected)
        assertEquals(DictRejectReason.SEGMENT_NOT_NUMERIC, (state as DictUpdateState.Rejected).reason)
    }

    @Test
    fun `empty middle segment is rejected as non numeric`() {
        val state = compare("1..2", "1.2.0")

        assertTrue(state is DictUpdateState.Rejected)
        assertEquals(DictRejectReason.SEGMENT_NOT_NUMERIC, (state as DictUpdateState.Rejected).reason)
    }

    @Test
    fun `segment count over cap is rejected with segment over cap reason`() {
        val state = compare("1.2.3.4.5", "1.2.0")

        assertTrue(state is DictUpdateState.Rejected)
        assertEquals(DictRejectReason.SEGMENT_OVER_CAP, (state as DictUpdateState.Rejected).reason)
    }

    @Test
    fun `diff below prompt threshold does not prompt but keeps counts`() {
        val below = diff(added = 10, removed = 8, changed = 1)

        val state = compare("1.8.0", "1.9.0", below)

        assertTrue(state is DictUpdateState.UpdateAvailable)
        val available = state as DictUpdateState.UpdateAvailable
        assertFalse(available.prompt)
        assertEquals(10, available.diff.added)
        assertEquals(8, available.diff.removed)
        assertEquals(1, available.diff.changed)
    }

    @Test
    fun `diff equal to prompt threshold prompts`() {
        val atThreshold = diff(added = 20, removed = 7, changed = 3)

        val state = compare("1.8.0", "1.9.0", atThreshold)

        assertTrue(state is DictUpdateState.UpdateAvailable)
        assertTrue((state as DictUpdateState.UpdateAvailable).prompt)
    }

    @Test
    fun `added count is carried through to update state`() {
        val state = compare("1.0.0", "1.1.0", diff(added = 41))

        val available = state as DictUpdateState.UpdateAvailable
        assertEquals(41, available.diff.added)
        assertEquals(0, available.diff.removed)
        assertEquals(0, available.diff.changed)
    }

    @Test
    fun `removed count is carried through to update state`() {
        val state = compare("1.0.0", "1.1.0", diff(removed = 16))

        val available = state as DictUpdateState.UpdateAvailable
        assertEquals(16, available.diff.removed)
    }

    @Test
    fun `changed count is carried through to update state`() {
        val state = compare("1.0.0", "1.1.0", diff(changed = 9))

        val available = state as DictUpdateState.UpdateAvailable
        assertEquals(9, available.diff.changed)
    }

    @Test
    fun `same inputs produce identical result twice and idempotent`() {
        val first = compare("2.1.3", "2.2.0", diff(added = 5))
        val second = compare("2.1.3", "2.2.0", diff(added = 5))

        assertEquals(first::class, second::class)
        assertEquals(first.toString(), second.toString())
    }

    @Test
    fun `four segment versions compare by numeric segments`() {
        val higher = DictVersionComparator.compareSegments(listOf(1, 2, 3, 4), listOf(1, 2, 3, 3))
        val lower = DictVersionComparator.compareSegments(listOf(1, 2, 3, 3), listOf(1, 2, 3, 4))
        val equal = DictVersionComparator.compareSegments(listOf(1, 2, 3, 4), listOf(1, 2, 3, 4))

        assertEquals(1, higher)
        assertEquals(-1, lower)
        assertEquals(0, equal)
    }

    @Test
    fun `segment compare order is fixed and does not depend on hash order`() {
        val a = listOf<Long>(1, 10, 0)
        val b = listOf<Long>(1, 9, 9)

        assertTrue(DictVersionComparator.compareSegments(a, b) > 0)
        assertTrue(DictVersionComparator.compareSegments(b, a) < 0)
        assertEquals(0, DictVersionComparator.compareSegments(a, a))
    }

    @Test
    fun `downgrade with fewer newer segments records fewer segments reason`() {
        val state = compare("2.0.0", "1.9")

        val suspect = state as DictUpdateState.DowngradeSuspect
        assertTrue(suspect.reasons.contains(DictDowngradeReason.LOWER_NUMERIC))
        assertTrue(suspect.reasons.contains(DictDowngradeReason.FEWER_SEGMENTS))
    }

    @Test
    fun `four segment current beats three segment newer after zero padding`() {
        val state = compare("2.0.0.0", "1.9.9")

        assertTrue(state is DictUpdateState.DowngradeSuspect)
    }

    @Test
    fun `compare through event entry matches direct compare`() {
        val event = DictUpdateEvent.Compare("1.7.2", "1.8.0", diff(added = 3, removed = 1))
        val direct = DictVersionComparator.compare("1.7.2", "1.8.0", diff(added = 3, removed = 1))

        assertEquals(direct::class, DictVersionComparator.compare(event)::class)
        assertEquals(direct.toString(), DictVersionComparator.compare(event).toString())
    }

    @Test
    fun `rejected state keeps both raw version strings for caller fix`() {
        val state = compare("1.x.0", "1.2.0")

        val rejected = state as DictUpdateState.Rejected
        assertEquals("1.x.0", rejected.currentRaw)
        assertEquals("1.2.0", rejected.newerRaw)
    }
}
