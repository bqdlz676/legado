package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictPackVersionDecider] 纯函数单测：逐 sealed 分支与边界推演三段数值比较、缺段补齐、
 * 构建标记存在性裁决、四类裁决出口、七类拒绝原因码、幂等与确定序。纯 JVM，不引平台 / 视图类型；
 * 断言都打到状态类型、裁决码、概念序、规范化串与原因码，可失败。
 */
class DictPackVersionDeciderTest {

    private fun decide(installed: String, candidate: String): DictPackVersionState =
        DictPackVersionDecider.decide(installed, candidate)

    private fun adjudicated(state: DictPackVersionState): DictPackVersionState.Adjudicated =
        state as DictPackVersionState.Adjudicated

    private fun rejected(state: DictPackVersionState): DictPackVersionState.Rejected =
        state as DictPackVersionState.Rejected

    @Test
    fun `candidate higher patch segment is installable`() {
        val state = decide("1.0.0", "1.0.1")

        val decided = adjudicated(state)
        assertEquals(DictPackVersionVerdict.INSTALLABLE, decided.verdict)
        assertEquals(DictPackVersionOrder.NEWER, decided.order)
        assertEquals("1.0.0", decided.installedNormalized)
        assertEquals("1.0.1", decided.candidateNormalized)
    }

    @Test
    fun `ten versus nine compares numerically not lexicographically`() {
        val state = decide("1.9", "1.10")

        val decided = adjudicated(state)
        assertEquals(DictPackVersionVerdict.INSTALLABLE, decided.verdict)
        assertEquals(DictPackVersionOrder.NEWER, decided.order)
    }

    @Test
    fun `candidate lower than installed rejects downgrade and echoes both versions`() {
        val state = decide("1.0.1", "1.0")

        val decided = adjudicated(state)
        assertEquals(DictPackVersionVerdict.DOWNGRADE_REJECTED, decided.verdict)
        assertEquals(DictPackVersionOrder.OLDER, decided.order)
        assertEquals("1.0.1", decided.installedNormalized)
        assertEquals("1.0.0", decided.candidateNormalized)
    }

    @Test
    fun `same version resolves to skip install`() {
        val state = decide("2.4.1", "2.4.1")

        val decided = adjudicated(state)
        assertEquals(DictPackVersionVerdict.SAME_VERSION_SKIP, decided.verdict)
        assertEquals(DictPackVersionOrder.SAME, decided.order)
    }

    @Test
    fun `build marker does not affect primary core order`() {
        val state = decide("1.0.1-beta", "1.0.2")

        val decided = adjudicated(state)
        assertEquals(DictPackVersionVerdict.INSTALLABLE, decided.verdict)
        assertEquals(DictPackVersionOrder.NEWER, decided.order)
    }

    @Test
    fun `same core with marker split adjudicates conceptual order both directions`() {
        val prereleaseLower = decide("1.0.0", "1.0.0-beta")
        val lower = adjudicated(prereleaseLower)
        assertEquals(DictPackVersionVerdict.CONCEPTUAL_ASCENDING, lower.verdict)
        assertEquals(DictPackVersionOrder.OLDER, lower.order)

        val releaseHigher = decide("1.0.0-beta", "1.0.0")
        val higher = adjudicated(releaseHigher)
        assertEquals(DictPackVersionVerdict.CONCEPTUAL_ASCENDING, higher.verdict)
        assertEquals(DictPackVersionOrder.NEWER, higher.order)
    }

    @Test
    fun `blank version string rejects with fewer segments`() {
        val state = decide("   ", "1.0.0")

        val bad = rejected(state)
        assertEquals(DictPackVersionRejectReason.FEWER_SEGMENTS, bad.reason)
    }

    @Test
    fun `non numeric segment rejects`() {
        val state = decide("1.0.0", "1.x.0")

        val bad = rejected(state)
        assertEquals(DictPackVersionRejectReason.SEGMENT_NOT_NUMERIC, bad.reason)
    }

    @Test
    fun `segment over numeric cap rejects`() {
        val state = decide("1.0.0", "1.2000000.0")

        val bad = rejected(state)
        assertEquals(DictPackVersionRejectReason.SEGMENT_OVER_CAP, bad.reason)
    }

    @Test
    fun `empty segment rejects`() {
        val state = decide("1.0.0", "1..0")

        val bad = rejected(state)
        assertEquals(DictPackVersionRejectReason.EMPTY_SEGMENT, bad.reason)
    }

    @Test
    fun `negative major rejects`() {
        val state = decide("-1.0.0", "1.0.0")

        val bad = rejected(state)
        assertEquals(DictPackVersionRejectReason.NEGATIVE_MAJOR, bad.reason)
    }

    @Test
    fun `oversized version string rejects`() {
        val oversized = buildString {
            append("1.")
            repeat(63) { append('9') }
        }
        assertTrue(oversized.length > DictPackVersionLimits.MAX_VERSION_LENGTH)

        val state = decide("1.0.0", oversized)

        val bad = rejected(state)
        assertEquals(DictPackVersionRejectReason.VERSION_TOO_LONG, bad.reason)
    }

    @Test
    fun `decide is idempotent across repeated calls`() {
        val first = decide("3.2.1", "3.2.2")
        val second = decide("3.2.1", "3.2.2")

        val a = adjudicated(first)
        val b = adjudicated(second)
        assertEquals(a.verdict, b.verdict)
        assertEquals(a.order, b.order)
        assertEquals(a.installedNormalized, b.installedNormalized)
        assertEquals(a.candidateNormalized, b.candidateNormalized)
    }

    @Test
    fun `output order does not depend on hash iteration`() {
        repeat(5) {
            val state = decide("1.10.3", "1.9.9")
            val decided = adjudicated(state)
            assertEquals(DictPackVersionVerdict.DOWNGRADE_REJECTED, decided.verdict)
            assertEquals(DictPackVersionOrder.OLDER, decided.order)
        }
    }

    @Test
    fun `all zero segments compare same and skip`() {
        val state = decide("0.0.0", "0.0.0")

        val decided = adjudicated(state)
        assertEquals(DictPackVersionVerdict.SAME_VERSION_SKIP, decided.verdict)
    }

    @Test
    fun `large sample adjacent pairs stay monotonic in both directions`() {
        val versions = listOf(
            "0.0.1", "1.0.0", "1.9.0", "1.10.0", "2.0.0", "2.0.1-beta", "2.1.0",
        )
        for (index in 0 until versions.size - 1) {
            val ascending = adjudicated(decide(versions[index], versions[index + 1]))
            assertEquals(DictPackVersionVerdict.INSTALLABLE, ascending.verdict)

            val descending = adjudicated(decide(versions[index + 1], versions[index]))
            assertEquals(DictPackVersionVerdict.DOWNGRADE_REJECTED, descending.verdict)
        }
    }

    @Test
    fun `both sides carrying marker skip as same version`() {
        val state = decide("1.0.0-alpha", "1.0.0-beta")

        val decided = adjudicated(state)
        assertEquals(DictPackVersionVerdict.SAME_VERSION_SKIP, decided.verdict)
    }

    @Test
    fun `rejected state echoes both raw strings untouched`() {
        val state = decide("1.0.0", "1.x.0")

        val bad = rejected(state)
        assertEquals("1.0.0", bad.installedRaw)
        assertEquals("1.x.0", bad.candidateRaw)
    }

    @Test
    fun `segment count over cap rejects`() {
        val state = decide("1.0.0", "1.2.3.4.5")

        val bad = rejected(state)
        assertEquals(DictPackVersionRejectReason.SEGMENT_COUNT_OVER_CAP, bad.reason)
    }

    @Test
    fun `reset event reduces to idle and adjudicate event reduces to decided`() {
        val idle = DictPackVersionDecider.reduce(DictPackVersionEvent.Reset)
        assertTrue(idle is DictPackVersionState.Idle)

        val decided = DictPackVersionDecider.reduce(
            DictPackVersionEvent.Adjudicate("1.0.0", "1.0.1"),
        )
        assertTrue(decided is DictPackVersionState.Adjudicated)
        assertEquals(
            DictPackVersionVerdict.INSTALLABLE,
            (decided as DictPackVersionState.Adjudicated).verdict,
        )
    }
}
