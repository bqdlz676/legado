package io.legado.app.ui2.perf

import io.legado.app.core.bubble.BubbleTimeBudget
import io.legado.app.core.render.RenderBudgetContract
import io.legado.app.ui2.perf.PerformanceRedlineTokens
import io.legado.app.ui.font.FontRole
import io.legado.app.ui.perf.contract.PerfTierParams
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * GUARDPERF D 组「缺实现常量」补钉守卫（纯 JVM 单测，离线；不触 Android / Compose / 真机探针）。
 *
 * 〔本件干什么〕把 D1 / D2 / D3 / D9 / D12 / D16 六条规格红线新立的单源常量逐条钉死：
 * 实现常量 == 规格值，谁改宽 / 改窄 / 删常量都会红。每条用例注释回源到「切片:行号」。
 *
 * 〔本件不干什么〕
 *  - 不接渲染消费点：这些常量当前只锚口径，页面 / 渲染层引用归后续单，本件不替接线；
 *  - 不改产品代码的值：本件只读常量，不写回生产实现；
 *  - 不动既有守卫：[PerformanceCeilingGuardTest] 及其元断言计数不在本件改动范围内，本类独立成件。
 *
 * 〔口径冲突留痕〕切片-08:78「首触气泡 ≤50ms」与切片-02:21 / 切片-04:25「冷 ≤300ms / 热 ≤80ms」
 * 并存，三条线如何统一待立项裁决；本件只钉新锚常量，不改既有 300/80 口径。
 */
class PerfRedlineConstantsGuardTest {

    // ───────────────────── 一、帧率红线 ─────────────────────

    @Test
    fun `滚动目标帧率六十 对齐切片08 10`() {
        // 切片-08 L10：「滚动 60fps 不抖动」；RenderBudgetContract.kt Contract.SCROLL_TARGET_FPS。
        assertEquals(60, RenderBudgetContract.Contract.SCROLL_TARGET_FPS)
    }

    @Test
    fun `翻页帧率下限五十八 对齐切片08 79`() {
        // 切片-08 L79：「稳定 58-60fps」；基线 PerformanceRedlineTokens.PAGE_TURN_FPS_FLOOR（PERFD 不重复立，改钉既有单源）。
        assertEquals(58, PerformanceRedlineTokens.PAGE_TURN_FPS_FLOOR)
    }

    @Test
    fun `低端机帧率保底五十 对齐切片08 34`() {
        // 切片-08 L34：「50fps 保底」；基线 PerformanceRedlineTokens.LOW_END_TARGET_FPS（PERFD 不重复立，改钉既有单源）。
        assertEquals(50, PerformanceRedlineTokens.LOW_END_TARGET_FPS)
    }

    // ───────────────────── 二、时延红线 ─────────────────────

    @Test
    fun `首触气泡五十毫秒 对齐切片08 78`() {
        // 切片-08 L78：「首触气泡 ≤50ms」；BubbleTimeBudget.BUBBLE_FIRST_TOUCH_MS。
        assertEquals(50L, BubbleTimeBudget.BUBBLE_FIRST_TOUCH_MS)
    }

    @Test
    fun `首屏字体渲染四百毫秒 对齐切片08 52`() {
        // 切片-08 L52：「首屏渲染 <400ms」；FontRole.FIRST_FRAME_FONT_RENDER_MS。
        assertEquals(400L, FontRole.FIRST_FRAME_FONT_RENDER_MS)
    }

    // ───────────────────── 三、低端机判据 ─────────────────────

    @Test
    fun `低端机核数阈值小于四 对齐切片03 329`() {
        // 切片-03 L329：「hardwareConcurrency < 4」；PerfTierParams.LOW_TIER_CORES_LT。
        assertEquals(4, PerfTierParams.LOW_TIER_CORES_LT)
    }

    @Test
    fun `低端机版本阈值小于等于八 对齐切片03 329`() {
        // 切片-03 L329：「或 Android ≤ 8」；PerfTierParams.LOW_TIER_API_LE。
        assertEquals(8, PerfTierParams.LOW_TIER_API_LE)
    }
}
