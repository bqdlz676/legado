package io.legado.app.core.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SolarTermDial] 节气盘与卦条几何单测（纯 JVM，只用 org.junit；不跑编译、不接渲染层）。
 *
 * 断言回源生产件 KDoc 口径：24 点冬至 0°、逆时针 15° 步进；12 段各 30°、无缝无叠覆盖 360°；
 * 角度规范到 [0,360)，0° 与 360° 不重复出点；跨 0° 边界相邻点角距仍为 15°。
 * 角度容差 0.01f。每条用例标注「改坏哪条规则会让它红」。
 */
class SolarTermDialTest {

    /** 角度断言容差（规格要求 0.01f）。 */
    private val tol = 0.01f

    /** 正例 1：24 节点；首点冬至 0°，末点大雪 345°（不补 360° 重复点）。 */
    @Test
    fun `盘面二十四点冬至起末点大雪不重复三百六十度`() {
        val dial = SolarTermDial.dial()
        assertEquals(24, dial.size)
        assertEquals("冬至", dial.first().term)
        assertEquals(0f, dial.first().angleDeg, tol)
        assertEquals("大雪", dial.last().term)
        assertEquals(345f, dial.last().angleDeg, tol)
    }

    /** 正例 2：相邻节点角距恒为 15°；全部角度落在 [0,360)。 */
    @Test
    fun `相邻节点十五度步长角度全部规范半开区间`() {
        val dial = SolarTermDial.dial()
        for (i in 1 until dial.size) {
            val diff = dial[i].angleDeg - dial[i - 1].angleDeg
            assertEquals(15f, diff, tol)
        }
        dial.forEach {
            assertTrue(it.angleDeg >= 0f && it.angleDeg < 360f)
        }
    }

    /** 正例 3：12 卦弧各宽 30°；首尾相接无缝无叠，末段收尾于 360°。 */
    @Test
    fun `十二卦弧各三十度无缝无叠覆盖三百六十度`() {
        val arcs = SolarTermDial.hexagramArcs()
        assertEquals(12, arcs.size)
        arcs.forEach { assertEquals(30f, it.sweepDeg, tol) }
        for (i in 1 until arcs.size) {
            val prevEnd = arcs[i - 1].startDeg + arcs[i - 1].sweepDeg
            assertEquals(prevEnd, arcs[i].startDeg, tol)
        }
        val lastEnd = arcs.last().startDeg + arcs.last().sweepDeg
        assertEquals(360f, lastEnd, tol)
    }

    /** 边界 1：0° 与 360° 同一位置不出重复点；24 个角度两两不重复。 */
    @Test
    fun `零度与三百六十度不重复出点角度唯一`() {
        val dial = SolarTermDial.dial()
        assertEquals(24, dial.map { it.angleDeg }.distinct().size)
        assertTrue(dial.none { it.angleDeg == 360f })
    }

    /** 正例 4：卦名自 0° 起按 复→临→泰→大壮→夬→乾→姤→遁→否→观→剥→坤 排列。 */
    @Test
    fun `十二卦名顺序与消息卦序一致`() {
        val arcs = SolarTermDial.hexagramArcs()
        assertEquals(
            listOf("复", "临", "泰", "大壮", "夬", "乾", "姤", "遁", "否", "观", "剥", "坤"),
            arcs.map { it.hexagram },
        )
    }

    /** 正例 5：夏至与冬至对位 180°。 */
    @Test
    fun `夏至对位冬至一百八十度`() {
        val dial = SolarTermDial.dial()
        val summer = dial.first { it.term == "夏至" }
        assertEquals(180f, summer.angleDeg, tol)
    }

    /** 边界 2：跨 0° 回绕——大雪(345°) 与冬至(0°) 跨零边界角距仍为 15°。 */
    @Test
    fun `跨零度回绕相邻角距仍为十五度`() {
        val dial = SolarTermDial.dial()
        val daxue = dial.first { it.term == "大雪" }
        val dongzhi = dial.first { it.term == "冬至" }
        val wrapDiff = (dongzhi.angleDeg + 360f - daxue.angleDeg) % 360f
        assertEquals(15f, wrapDiff, tol)
    }
}
