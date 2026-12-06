package io.legado.app.core.emptystate.ornament.dot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨点几何纯 JVM 校验（只用 org.junit）：散布确定性与越界反射、半径分档与总数上限、
 * 衰减钳制。每条用例标注改坏哪条规则会让它红。
 */
class OrnamentDotTest {

    @Test
    fun `同序号两次散布结果完全一致可复现`() {
        // 红点：散布混入随机源，两次点位漂移，本用例红。
        val first = DotScatter.place(7, 320, 240)
        val second = DotScatter.place(7, 320, 240)
        assertEquals(first, second)
        assertEquals(DotScatter.offset(7, 320), DotScatter.offset(7, 320))
    }

    @Test
    fun `散布点位恒落在画框内`() {
        // 红点：点位越界画到框外，本用例红。
        repeat(20) { i ->
            val dot = DotScatter.place(i, 120, 80)
            assertTrue(dot.cx in 0 until 120)
            assertTrue(dot.cy in 0 until 80)
        }
    }

    @Test
    fun `越界坐标镜面反射回框内正负越界同效`() {
        // 红点：越界被裁到边界成排，或反射出负坐标，本用例红。
        assertEquals(DotScatter.reflect(300, 100), DotScatter.reflect(-300, 100))
        assertTrue(DotScatter.reflect(300, 100) in 0 until 100)
        assertTrue(DotScatter.reflect(-1, 100) in 0 until 100)
        assertEquals(0, DotScatter.reflect(0, 0))
    }

    @Test
    fun `半径按深度档递增档三最大`() {
        // 红点：档位半径倒挂，近景小点远景大点，本用例红。
        assertTrue(DotScale.radiusOf(3) > DotScale.radiusOf(2))
        assertTrue(DotScale.radiusOf(2) > DotScale.radiusOf(1))
        assertEquals(1, DotScale.tierOf(0))
        assertEquals(3, DotScale.tierOf(9))
    }

    @Test
    fun `墨点总数有上限超出截断非法计数返空`() {
        // 红点：总数无上限堆出满屏，或负计数出点，本用例红。
        assertEquals(DotScale.MAX_DOTS, DotScale.assignTiers(50).size)
        assertTrue(DotScale.assignTiers(0).isEmpty())
        assertTrue(DotScale.assignTiers(-5).isEmpty())
    }

    @Test
    fun `大点少小点多各档计数递减`() {
        // 红点：大小点配比倒挂，本用例红。
        val tiers = DotScale.assignTiers(30)
        val big = tiers.count { it == 3 }
        val mid = tiers.count { it == 2 }
        val small = tiers.count { it == 1 }
        assertTrue(big <= mid)
        assertTrue(mid <= small)
        assertEquals(30, tiers.size)
        // 红点：极小点数占比倒挂，本用例红。
        val tiny = DotScale.assignTiers(2)
        assertTrue(tiny.count { it == 3 } <= tiny.count { it == 2 })
        assertTrue(tiny.count { it == 2 } <= tiny.count { it == 1 })
    }

    @Test
    fun `不透明度中心最浓向外衰减`() {
        // 红点：衰减方向反了，或中心点被压淡，本用例红。
        assertEquals(1.0f, DotFade.opacityAt(0, 100), 1e-6f)
        assertTrue(DotFade.opacityAt(50, 100) < 1.0f)
        assertEquals(DotFade.MIN_OPACITY, DotFade.opacityAt(100, 100), 1e-6f)
    }

    @Test
    fun `不透明度钳在上下限之间中心点不低于下限`() {
        // 红点：远点开成全透明，或负值距离出超浓点，本用例红。
        val far = DotFade.opacityAt(500, 100)
        assertTrue(far >= DotFade.MIN_OPACITY)
        assertTrue(far <= 1.0f)
        assertEquals(1.0f, DotFade.opacityAt(-10, 100), 1e-6f)
        assertTrue(DotFade.opacityAt(10, 0) >= DotFade.MIN_OPACITY)
    }
}
