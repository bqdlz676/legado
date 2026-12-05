package io.legado.app.ui.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [VersionCompareJudger] 纯函数单测：逐 sealed 分支与边界推演核心段数值比较、缺段补齐、
 * 预发布链优先级、构建元数据隔离、六类拒绝原因码、幂等与确定序。纯 JVM，不引平台 / 视图类型；
 * 断言都打到状态类型、裁决码、概念序、规范化串与原因码，可失败。
 */
class VersionCompareJudgerTest {

    private fun decide(current: String, candidate: String): VersionCompareState =
        VersionCompareJudger.compare(current, candidate)

    private fun adjudicated(state: VersionCompareState): VersionCompareState.Adjudicated =
        state as VersionCompareState.Adjudicated

    private fun rejected(state: VersionCompareState): VersionCompareState.Rejected =
        state as VersionCompareState.Rejected

    @Test
    fun `candidate higher patch segment prompts update`() {
        val state = decide("1.0.0", "1.0.1")

        val decided = adjudicated(state)
        assertEquals(VersionCompareOrder.NEWER, decided.order)
        assertEquals(VersionCompareVerdict.UPDATE_AVAILABLE, decided.verdict)
        assertEquals("1.0.0", decided.currentNormalized)
        assertEquals("1.0.1", decided.candidateNormalized)
    }

    @Test
    fun `ten versus nine compares numerically not lexicographically`() {
        val state = decide("1.9", "1.10")

        val decided = adjudicated(state)
        assertEquals(VersionCompareOrder.NEWER, decided.order)
        assertEquals(VersionCompareVerdict.UPDATE_AVAILABLE, decided.verdict)
    }

    @Test
    fun `fewer segments are zero filled and match dotted zero`() {
        val state = decide("1.9", "1.9.0")

        val decided = adjudicated(state)
        assertEquals(VersionCompareOrder.SAME, decided.order)
        assertEquals(VersionCompareVerdict.UP_TO_DATE, decided.verdict)
    }

    @Test
    fun `two dot zero beats one dot nine`() {
        val state = decide("1.9", "2.0.0")

        val decided = adjudicated(state)
        assertEquals(VersionCompareOrder.NEWER, decided.order)
    }

    @Test
    fun `candidate lower than installed rejects downgrade suspect`() {
        val state = decide("1.0.1", "1.0")

        val decided = adjudicated(state)
        assertEquals(VersionCompareOrder.OLDER, decided.order)
        assertEquals(VersionCompareVerdict.DOWNGRADE_SUSPECT, decided.verdict)
        assertEquals("1.0.1", decided.currentNormalized)
        // 归一化展示串不补尾段零；缺段补 0 仅用于比较口径。
        assertEquals("1.0", decided.candidateNormalized)
    }

    @Test
    fun `same version resolves up to date`() {
        val state = decide("2.4.1", "2.4.1")

        val decided = adjudicated(state)
        assertEquals(VersionCompareOrder.SAME, decided.order)
        assertEquals(VersionCompareVerdict.UP_TO_DATE, decided.verdict)
    }

    @Test
    fun `release beats same core prerelease`() {
        val state = decide("1.0.0-alpha", "1.0.0")

        val decided = adjudicated(state)
        assertEquals(VersionCompareOrder.NEWER, decided.order)
        assertEquals(VersionCompareVerdict.UPDATE_AVAILABLE, decided.verdict)
    }

    @Test
    fun `prerelease numeric identifiers compare numerically`() {
        val state = decide("1.0.0-alpha.1", "1.0.0-alpha.2")

        val decided = adjudicated(state)
        assertEquals(VersionCompareOrder.NEWER, decided.order)
    }

    @Test
    fun `prerelease alphabetic identifiers compare by ascii order`() {
        val state = decide("1.0.0-alpha", "1.0.0-beta")

        val decided = adjudicated(state)
        assertEquals(VersionCompareOrder.NEWER, decided.order)
    }

    @Test
    fun `numeric identifier ranks below alphanumeric identifier`() {
        val state = decide("1.0.0-alpha.1", "1.0.0-alpha.beta")

        val decided = adjudicated(state)
        assertEquals(VersionCompareOrder.NEWER, decided.order)
    }

    @Test
    fun `shorter prerelease chain ranks below longer prefix chain`() {
        val state = decide("1.0.0-alpha", "1.0.0-alpha.1")

        val decided = adjudicated(state)
        assertEquals(VersionCompareOrder.NEWER, decided.order)
    }

    @Test
    fun `build metadata does not affect precedence but echoes through normalization`() {
        val state = decide("1.0.0+build.1", "1.0.0+build.2")

        val decided = adjudicated(state)
        assertEquals(VersionCompareOrder.SAME, decided.order)
        assertEquals("1.0.0+build.1", decided.currentNormalized)
        assertEquals("1.0.0+build.2", decided.candidateNormalized)
    }

    @Test
    fun `prerelease candidate below release current stays older`() {
        val state = decide("1.0.0", "1.0.0-alpha")

        val decided = adjudicated(state)
        assertEquals(VersionCompareOrder.OLDER, decided.order)
        assertEquals(VersionCompareVerdict.DOWNGRADE_SUSPECT, decided.verdict)
    }

    @Test
    fun `empty current version rejected as empty`() {
        val state = decide("", "1.0.0")

        val rejected = rejected(state)
        assertEquals(VersionCompareRejectReason.EMPTY_VERSION, rejected.reason)
        assertEquals("", rejected.currentRaw)
        assertEquals("1.0.0", rejected.candidateRaw)
    }

    @Test
    fun `non numeric segment rejected`() {
        val state = decide("1.0.x", "1.0.1")

        val rejected = rejected(state)
        assertEquals(VersionCompareRejectReason.SEGMENT_NOT_NUMERIC, rejected.reason)
    }

    @Test
    fun `segment count over cap rejected`() {
        val state = decide("1.2.3.4.5", "1.0.0")

        val rejected = rejected(state)
        assertEquals(VersionCompareRejectReason.SEGMENT_COUNT_OVER_CAP, rejected.reason)
    }

    @Test
    fun `overlong segment rejected as overflow`() {
        val state = decide("1.0.1234567890", "1.0.0")

        val rejected = rejected(state)
        assertEquals(VersionCompareRejectReason.SEGMENT_OVERFLOW, rejected.reason)
    }

    @Test
    fun `non ascii prerelease suffix rejected`() {
        val state = decide("1.0.0-测试", "1.0.0")

        val rejected = rejected(state)
        assertEquals(VersionCompareRejectReason.NON_ASCII_SUFFIX, rejected.reason)
    }

    @Test
    fun `leading zero normalized equal to plain segment`() {
        val state = decide("1.01", "1.1")

        val decided = adjudicated(state)
        assertEquals(VersionCompareOrder.SAME, decided.order)
        assertEquals("1.1", decided.currentNormalized)
        assertEquals("1.1", decided.candidateNormalized)
    }

    @Test
    fun `empty core segment rejected`() {
        val state = decide("1..0", "1.0.0")

        val rejected = rejected(state)
        assertEquals(VersionCompareRejectReason.EMPTY_SEGMENT, rejected.reason)
    }

    @Test
    fun `compare is idempotent for same inputs`() {
        val first = decide("1.10.3-beta.2", "1.10.3")
        val second = VersionCompareJudger.compare(
            VersionCompareEvent.Compare("1.10.3-beta.2", "1.10.3")
        )

        val firstDecided = adjudicated(first)
        val secondDecided = adjudicated(second)
        assertEquals(firstDecided.order, secondDecided.order)
        assertEquals(firstDecided.verdict, secondDecided.verdict)
        assertEquals(firstDecided.currentNormalized, secondDecided.currentNormalized)
        assertEquals(firstDecided.candidateNormalized, secondDecided.candidateNormalized)
        assertEquals(VersionCompareOrder.NEWER, firstDecided.order)
    }

    @Test
    fun `rejected candidate side echoes raw input without parsing`() {
        val state = decide("1.0.0", "2.0.0-非法")

        val rejected = rejected(state)
        assertEquals(VersionCompareRejectReason.NON_ASCII_SUFFIX, rejected.reason)
        assertEquals("1.0.0", rejected.currentRaw)
        assertEquals("2.0.0-非法", rejected.candidateRaw)
    }

    @Test
    fun `rejected state never yields null version fields on legal side`() {
        val state = decide("1.0.0", "1.0.0-rc.1+meta")

        val decided = adjudicated(state)
        assertTrue(decided.current.segments.isNotEmpty())
        assertTrue(decided.candidate.segments.isNotEmpty())
        assertEquals("1.0.0-rc.1+meta", decided.candidateNormalized)
    }
}
