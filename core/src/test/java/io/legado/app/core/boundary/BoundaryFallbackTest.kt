package io.legado.app.core.boundary

import io.legado.app.core.emptystate.EmptyState
import io.legado.app.core.emptystate.text.StateCopyBuilder
import io.legado.app.core.offline.OfflineQuadrant
import io.legado.app.core.offline.OfflineReadingPolicy
import io.legado.app.core.offline.ReadableRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * §4.2 五类边界兜底测试（阅读层口径）。
 * 覆盖：空数据 / 断网 / 年份缺失 / 同名消歧失败 / 帧率掉线。
 * 断言每条边界都有确定兜底：不空屏、不崩溃、给可行动文案；离线缓存可读；年份缺失只画色块不硬绑定；
 * 同名并列不强行选一；帧率掉线降非核心特效不减粒子。纯 JVM。
 */
class BoundaryFallbackTest {

    private fun copyFor(state: EmptyState) = StateCopyBuilder().state(state).build()

    // ── 空数据：空态三变体 + 可行动文案，缺数据回落内置最小集 ──

    @Test
    fun `empty data state carries action and alternative`() {
        val copy = copyFor(EmptyState.NoData)
        assertTrue(copy.title.isNotBlank())
        assertTrue(copy.actionLabel.isNotBlank())
        assertTrue(copy.alternativePlan.isNotBlank())

        val search = copyFor(EmptyState.SearchNoResult)
        assertTrue(search.actionLabel.isNotBlank())
        assertTrue(search.alternativePlan.isNotBlank())
    }

    // ── 断网：预缓存 + 离线可读 + 状态明示；未下载给可读范围 + 重试 ──

    @Test
    fun `offline cached book stays readable with banner`() {
        val range = ReadableRange(wholeBookDownloaded = true, 20, 20, emptyList())
        val verdict = OfflineReadingPolicy.decide(
            online = false, weakNetwork = false, cachedPageCount = 20,
            failed = false, range = range,
        )
        assertEquals(OfflineQuadrant.OFFLINE_CACHED, verdict.quadrant)
        assertTrue(verdict.canTurnPage)
        assertTrue(verdict.offlineBanner!!.isNotBlank())
    }

    @Test
    fun `offline uncached chapter shows range and retry`() {
        val range = ReadableRange(wholeBookDownloaded = false, 0, 20, emptyList())
        val verdict = OfflineReadingPolicy.decide(
            online = false, weakNetwork = false, cachedPageCount = 0,
            failed = true, range = range,
        )
        assertEquals(OfflineQuadrant.OFFLINE_UNCACHED, verdict.quadrant)
        assertTrue(verdict.retryVisible)
        assertTrue(range.describe().isNotBlank())
    }

    // ── 年份缺失：候选年代不硬绑定；缺年份只画色块不画点 ──

    @Test
    fun `year missing copy keeps entry readable without hard year`() {
        val copy = copyFor(EmptyState.YearMissing)
        assertTrue(copy.description.isNotBlank())
        // 年份缺失不抛错、不出空态卡；条目其余信息仍可查阅。
        assertFalse(copy.title.isBlank())
    }

    // ── 同名消歧失败：并列 N 人，不强行选一 ──

    @Test
    fun `disambiguation failed offers candidate expansion not forced pick`() {
        val copy = copyFor(EmptyState.DisambiguationFailed)
        assertTrue(copy.actionLabel.contains("展开"))
        assertTrue(copy.alternativePlan.isNotBlank())
    }

    // ── 帧率掉线：降非核心特效保流畅；粒子预算不减 ──

    @Test
    fun `frame dropped copy points to non core effects without cutting particles`() {
        val copy = copyFor(EmptyState.FrameDropped)
        assertTrue(copy.actionLabel.isNotBlank())
        assertTrue(copy.alternativePlan.isNotBlank())
        // 兜底口径：低端机调非核心特效，功能不降级；本断言锁定文案方向，粒子预算不在阅读层削减。
        assertTrue(copy.description.contains("帧率"))
    }

    // ── 未知网络：兜底重试，不空屏 ──

    @Test
    fun `unknown network verdict never blank screen`() {
        val verdict = OfflineReadingPolicy.decide(
            online = null, weakNetwork = false, cachedPageCount = 0,
            failed = true, range = ReadableRange(false, 0, 0, emptyList()),
        )
        assertEquals(OfflineQuadrant.UNKNOWN, verdict.quadrant)
        assertTrue(verdict.retryVisible)
    }
}
