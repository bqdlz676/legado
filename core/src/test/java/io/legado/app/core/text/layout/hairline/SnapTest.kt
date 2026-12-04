package io.legado.app.core.text.layout.hairline

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 线宽与线位置像素吸附单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单③不足最小可渲染宽抬到 1px 标 raised；④超原始两倍钳回标 fat；
 * ⑤横线吸 y、竖线吸 x 两轴落点不同；⑥位移记为 phase 且绝对值 <1px。
 */
class SnapTest {

    // ③ 原始宽不足一个像素 → 抬到最小可渲染宽 1px，标 raised；未超两倍带宽不标 fat。
    @Test
    fun `亚像素线宽抬到最小可渲染宽度标 raised`() {
        val spec = HairSpec.of(0.75f, 1f, HairAxis.HORIZONTAL)
        val snap = HairSnap.snap(spec, xPx = 0f, yPx = 10f)

        assertTrue(snap.raised)
        assertFalse(snap.fat)
        assertEquals(HairSnap.MIN_RENDERABLE_PX, snap.widthPx)
    }

    // ④ 抬后线宽超过原始宽两倍 → 标 fat 并钳回带宽，不允许 0.5dp 糊成 2px 灰带。
    @Test
    fun `超原始两倍线宽钳回并标 fat`() {
        val spec = HairSpec.of(0.4f, 1f, HairAxis.HORIZONTAL)
        val snap = HairSnap.snap(spec, xPx = 0f, yPx = 10f)

        assertTrue(snap.fat)
        val rawPx = 0.4f
        assertTrue(snap.widthPx <= rawPx * HairSnap.FAT_RATIO + 1f)
        assertTrue(snap.widthPx >= HairSnap.MIN_RENDERABLE_PX)
    }

    // ⑤ 横线吸 y（x 保留原值），竖线吸 x（y 保留原值）；同一点两轴吸附结果不同。
    @Test
    fun `横线吸 y 竖线吸 x 两轴落点不同`() {
        val hSpec = HairSpec.of(1f, 2f, HairAxis.HORIZONTAL)
        val hSnap = HairSnap.snap(hSpec, xPx = 10.2f, yPx = 20.6f)
        assertEquals(10.2f, hSnap.xPx, 0f)
        assertEquals(21f, hSnap.yPx, 0f)

        val vSpec = HairSpec.of(1f, 2f, HairAxis.VERTICAL)
        val vSnap = HairSnap.snap(vSpec, xPx = 10.2f, yPx = 20.6f)
        assertEquals(10f, vSnap.xPx, 0f)
        assertEquals(20.6f, vSnap.yPx, 0f)

        assertTrue(hSnap.yPx != vSnap.yPx)
        assertTrue(hSnap.xPx != vSnap.xPx)
    }

    // ⑥ 吸附位移记为 phase；就近取整的位移绝对值恒小于 1px。
    @Test
    fun `吸附位移记为 phase 且绝对值小于一像素`() {
        val spec = HairSpec.of(1f, 2f, HairAxis.HORIZONTAL)
        val snap = HairSnap.snap(spec, xPx = 0f, yPx = 20.6f)

        assertEquals(21f - 20.6f, snap.phase, 0f)
        assertTrue(abs(snap.phase) < 1f)

        val vertical = HairSnap.snap(HairSpec.of(1f, 2f, HairAxis.VERTICAL), 10.2f, 0f)
        assertTrue(abs(vertical.phase) < 1f)
    }
}
