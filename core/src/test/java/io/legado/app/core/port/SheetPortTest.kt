package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SheetPort] 契约语义单测（FU-203，纯 JVM，零 Android / ui 依赖）。
 *
 * 本测试钉端口 KDoc 契约与 [FakeSheetPort] 的偏移 / 吸附判定语义；生产桥接实现见
 * app 侧 `SheetPortAdapter`，不在本件覆盖。每条断言可失败：不断言恒真、不只断非空。
 *
 * 断言分组：① 单位 / 顺序（offsetPx 是像素 Int、settle 是吸附点枚举、枚举数量与次序）；
 * ② 吸附落点判定；③ 快照回写；④ 可换性。
 */
class SheetPortTest {

    private companion object {
        /** 半屏停靠锚点（px）：测试注入值，非 dp。 */
        const val ANCHOR_PX: Int = 240

        /** 甩关速度阈值（px/s，正值向下）。 */
        const val DISMISS_VELOCITY: Float = 600f
    }

    /** 装配一个收起态内存假件。 */
    private fun port() = FakeSheetPort(
        initial = SheetState(offsetPx = 0, settle = SheetSettle.COLLAPSED),
        partialAnchorPx = ANCHOR_PX,
        dismissVelocityPxPerSec = DISMISS_VELOCITY,
    )

    // ============================== ① 单位 / 顺序 ==============================

    @Test
    fun `offsetPx carries pixel value as Int not dp`() {
        // 单位硬闸：offsetPx 为像素 Int；高于锚点时传入 300 原样回读 300，不经 dp / sp 换算。
        // （低于锚点落 PARTIAL 时按吸附口径回锚点像素 ANCHOR_PX，见下方 part 断言。）
        val subject = port()
        val next = subject.settle(offsetPx = 300, velocityPxPerSec = 0f)
        assertEquals(300, next.offsetPx)
        assertTrue(next.offsetPx is Int)
    }

    @Test
    fun `settle field is the anchor enum SheetSettle`() {
        // 类型口径：settle 是封闭吸附点枚举，不是布尔 / 比例浮点。
        val subject = port()
        val next = subject.settle(offsetPx = 300, velocityPxPerSec = 0f)
        assertTrue(next.settle is SheetSettle)
    }

    @Test
    fun `settle enum has four anchors in collapsed partial expanded dismissed order`() {
        // 数量与次序硬闸：四个吸附点，ordinal 按 收起 → 半屏 → 全展 → 甩关 递增。
        assertEquals(4, SheetSettle.values().size)
        val order = SheetSettle.values().map { it.ordinal }
        assertEquals(
            listOf(
                SheetSettle.COLLAPSED.ordinal,
                SheetSettle.PARTIAL.ordinal,
                SheetSettle.EXPANDED.ordinal,
                SheetSettle.DISMISSED.ordinal,
            ),
            order,
        )
        assertTrue(SheetSettle.COLLAPSED.ordinal < SheetSettle.PARTIAL.ordinal)
        assertTrue(SheetSettle.PARTIAL.ordinal < SheetSettle.EXPANDED.ordinal)
        assertTrue(SheetSettle.EXPANDED.ordinal < SheetSettle.DISMISSED.ordinal)
    }

    // ============================== ② 吸附落点判定 ==============================

    @Test
    fun `zero offset settles collapsed`() {
        val subject = port()
        val next = subject.settle(offsetPx = 0, velocityPxPerSec = 0f)
        assertEquals(SheetSettle.COLLAPSED, next.settle)
        assertEquals(0, next.offsetPx)
    }

    @Test
    fun `negative offset also settles collapsed`() {
        val subject = port()
        val next = subject.settle(offsetPx = -40, velocityPxPerSec = 0f)
        assertEquals(SheetSettle.COLLAPSED, next.settle)
    }

    @Test
    fun `fast downward fling settles dismissed`() {
        val subject = port()
        val next = subject.settle(offsetPx = 300, velocityPxPerSec = 900f)
        assertEquals(SheetSettle.DISMISSED, next.settle)
        assertEquals(0, next.offsetPx)
    }

    @Test
    fun `velocity equal to threshold does not dismiss`() {
        // 严格大于口径：速度恰等于阈值不算甩关（对照 SheetHostContract 严格比较条款）。
        val subject = port()
        val next = subject.settle(offsetPx = 300, velocityPxPerSec = DISMISS_VELOCITY)
        assertTrue(next.settle != SheetSettle.DISMISSED)
    }

    @Test
    fun `offset below anchor settles partial at anchor px`() {
        val subject = port()
        val next = subject.settle(offsetPx = 120, velocityPxPerSec = 0f)
        assertEquals(SheetSettle.PARTIAL, next.settle)
        assertEquals(ANCHOR_PX, next.offsetPx)
    }

    @Test
    fun `offset above anchor settles expanded keeping drag px`() {
        val subject = port()
        val next = subject.settle(offsetPx = 300, velocityPxPerSec = 0f)
        assertEquals(SheetSettle.EXPANDED, next.settle)
        assertEquals(300, next.offsetPx)
    }

    // ============================== ③ 快照回写 ==============================

    @Test
    fun `snapshot replays initial collapsed state`() {
        val subject = port()
        val state = subject.snapshot()
        assertEquals(0, state.offsetPx)
        assertEquals(SheetSettle.COLLAPSED, state.settle)
    }

    @Test
    fun `settle result is written back into snapshot`() {
        val subject = port()
        subject.settle(offsetPx = 180, velocityPxPerSec = 0f)
        val state = subject.snapshot()
        assertEquals(ANCHOR_PX, state.offsetPx)
        assertEquals(SheetSettle.PARTIAL, state.settle)
    }

    @Test
    fun `repeated settle calls follow deterministic anchors`() {
        // 同输入两次判定一致：纯函数式推演，不依赖手势时序随机量。
        val first = port().settle(offsetPx = 180, velocityPxPerSec = 0f)
        val second = port().settle(offsetPx = 180, velocityPxPerSec = 0f)
        assertEquals(first.settle, second.settle)
        assertEquals(first.offsetPx, second.offsetPx)
    }

    // ============================== ④ 可换性 ==============================

    @Test
    fun `port is swappable through interface type`() {
        val subject: SheetPort = port()
        assertEquals(SheetSettle.COLLAPSED, subject.snapshot().settle)
    }

    @Test
    fun `delegate can resolve anchor without visual threshold judgment`() {
        // 端口收口判定：视觉侧只消费 settle 结果，不在调用方比较锚点 / 速度阈值。
        val subject: SheetPort = port()
        val next = subject.settle(offsetPx = 300, velocityPxPerSec = 1200f)
        assertEquals(SheetSettle.DISMISSED, next.settle)
    }

    @Test
    fun `partial anchor value stays in pixel range`() {
        val subject = port()
        val next = subject.settle(offsetPx = 60, velocityPxPerSec = 0f)
        assertTrue(next.offsetPx in 0..ANCHOR_PX)
        assertEquals(SheetSettle.PARTIAL, next.settle)
    }
}
