package io.legado.app.ui.config.diag

import io.legado.app.core.host.prefetchcalc.EstimateRule
import io.legado.app.core.host.prefetchblank.PfbKind
import io.legado.app.core.host.prefetchwin.WinDirection
import io.legado.app.ui.config.diag.bridge.PrefetchblankBridge
import io.legado.app.ui.config.diag.bridge.PrefetchbudgetBridge
import io.legado.app.ui.config.diag.bridge.PrefetchcalcBridge
import io.legado.app.ui.config.diag.bridge.PrefetchwinBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 网络与抓取诊断域桥接缝单测（纯 JVM，无容器 / 时钟依赖）。
 *
 * 四类等价断言：
 *  - 状态：core Ready / Degraded / Empty / Failed 四态经桥回读一致；
 *  - 边界：超长上下文、空规则、越界中心章等边界由 core 收口；
 *  - 桥确实被调：core 累计统计可观测（eventTotal / allocatedCount 等）；
 *  - 空态：无有效规则 / 未输入参数时落 Empty，不产生伪造结果。
 */
class NetworkFetchDiagTest {

    @Test
    fun `budget ready abundant tier and bridge calls core`() {
        val bridge = PrefetchbudgetBridge()
        // 4096 - 256 = 3840KB ≥ 3072，落充裕档：5 章 / 不压缩。
        bridge.allocate(freeMemKb = 4096, reservedKb = 256, nowMs = 1000L)
        assertEquals("Ready", bridge.stageName())
        val stats = bridge.stats()
        assertEquals(1L, stats["allocatedCount"])
        assertEquals(5L, stats["lastCap"])
        assertTrue((stats["eventTotal"] ?: 0L) >= 1L)
        assertEquals("Abundant", bridge.diag().summary.substringAfter("档位 ").substringBefore(" ·"))
    }

    @Test
    fun `calc ranks uncached chapter by saved ms and keeps cached at zero`() {
        val bridge = PrefetchcalcBridge()
        bridge.estimate(
            rules = listOf(EstimateRule(0, 900, false), EstimateRule(1, 300, true)),
            speedPagesPerMin = 10,
            nowMs = 1000L,
        )
        assertEquals("Ready", bridge.stageName())
        val state = bridge.diag()
        assertTrue(state.summary.contains("累计节省 18000ms"))
        val stats = bridge.stats()
        assertEquals(1L, stats["estimatedCount"])
        assertEquals(1L, stats["cachedCount"])
    }

    @Test
    fun `win resolves bounded candidates in fixed priority order`() {
        val bridge = PrefetchwinBridge()
        bridge.resolve(center = 2, totalChapters = 8, direction = WinDirection.Both, nowMs = 1000L)
        assertEquals("Ready", bridge.stageName())
        val summary = bridge.diag().summary
        assertTrue(summary.contains("候选 [3, 1, 4, 0]"))
        // core 口径：resolvedCount = 被接受并改了状态的 Resolve 事件数；本趟仅一条 Resolve，计 1。
        assertEquals(1L, bridge.stats()["resolvedCount"])
    }

    @Test
    fun `blank rejects overlong context as failed with core reason`() {
        val bridge = PrefetchblankBridge()
        bridge.show(kind = PfbKind.SingleChapter, context = "x".repeat(65), customSuggestions = emptyList())
        assertEquals("Failed", bridge.stageName())
        assertEquals("context too long", bridge.reason())
        assertEquals(1L, bridge.stats()["invalid"])
    }

    @Test
    fun `calc empty rules lands empty state`() {
        val bridge = PrefetchcalcBridge()
        bridge.estimate(rules = emptyList(), speedPagesPerMin = 10, nowMs = 1000L)
        assertEquals("Empty", bridge.stageName())
        assertTrue(bridge.reason().isBlank())
        assertTrue(bridge.diag().summary.contains("尚未输入章节字数表"))
    }

    @Test
    fun `win clamps out of range center and degrades`() {
        val bridge = PrefetchwinBridge()
        // 中心章越界：core 钳位到 [0, total-1]，落 Degraded 并留痕 clamped。
        bridge.resolve(center = 99, totalChapters = 8, direction = WinDirection.Both, nowMs = 1000L)
        assertEquals("Degraded", bridge.stageName())
        assertTrue(bridge.reason().contains("中心章越界已钳位"))
        assertEquals(1L, bridge.stats()["clampedCount"])
    }
}
