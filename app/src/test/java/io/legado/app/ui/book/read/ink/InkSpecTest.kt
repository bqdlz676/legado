package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 设备档位与粒子数单测：粒子数减半、低端机启发式、标题字识别。
 * 纯 JVM 断言，不触 Android。
 *
 * 收敛口径（budget2）：帧预算 streak / 降级判定已全部归 [OpenBudget] 单源，
 * 本件只保留硬件档位启发式，不再测超预算计数与降级阈值。
 */
class InkSpecTest {

    @Test
    fun `常规机粒子取满配`() {
        assertEquals(28, InkSpec.particleCount(full = 28, low = 14, lowSpec = false))
    }

    @Test
    fun `低端机粒子减半`() {
        assertEquals(14, InkSpec.particleCount(full = 28, low = 14, lowSpec = true))
    }

    @Test
    fun `启发式按核数与堆上限判低端`() {
        assertTrue(InkSpec.heuristicLowSpec(cores = 2, heapGb = 1.0))
        assertTrue(InkSpec.heuristicLowSpec(cores = 8, heapGb = 2.0))
        assertTrue(!InkSpec.heuristicLowSpec(cores = 8, heapGb = 8.0))
    }

    @Test
    fun `显式覆盖档位优先于启发式`() {
        InkSpec.overrideLowSpec = true
        assertTrue(InkSpec.isLowSpec())
        InkSpec.overrideLowSpec = false
        assertTrue(!InkSpec.isLowSpec())
        InkSpec.overrideLowSpec = null
    }

    @Test
    fun `标题字按字号中点阈值识别`() {
        // 正文 18px、标题 20px，阈值 19px；严格大于才判标题。
        assertTrue(!InkSpec.isTitleCellSize(cellHeightPx = 18f, bodySizePx = 18f, titleSizePx = 20f))
        assertTrue(!InkSpec.isTitleCellSize(cellHeightPx = 19f, bodySizePx = 18f, titleSizePx = 20f))
        assertTrue(InkSpec.isTitleCellSize(cellHeightPx = 20f, bodySizePx = 18f, titleSizePx = 20f))
    }

    @Test
    fun `帧预算红线常量达标`() {
        // 翻页帧预算 16ms（60fps），气泡热路径预算 80ms，点字墨爆 100ms
        assertEquals(16.0, InkTokens.FRAME_BUDGET_MS, 0.0)
        assertEquals(80.0, InkTokens.BUBBLE_HOT_BUDGET_MS, 0.0)
        assertEquals(100, InkTokens.BURST_DURATION_MS)
    }

    @Test
    fun `启发式读取失败非正核数堆内存按低端兜底`() {
        assertTrue(InkSpec.heuristicLowSpec(cores = 0, heapGb = 0.0))
        assertTrue(InkSpec.heuristicLowSpec(cores = -1, heapGb = -2.0))
    }

    @Test
    fun `粒子数负输入回落零颗不抛异常`() {
        assertEquals(0, InkSpec.particleCount(full = -5, low = -3, lowSpec = false))
        assertEquals(0, InkSpec.particleCount(full = -5, low = -3, lowSpec = true))
    }

    @Test
    fun `字号非正时不判标题回落正文口径`() {
        assertTrue(!InkSpec.isTitleCellSize(18f, 0f, 20f))
        assertTrue(!InkSpec.isTitleCellSize(18f, 18f, 0f))
        assertTrue(!InkSpec.isTitleCellSize(18f, -1f, 20f))
    }
}
