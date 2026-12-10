package io.legado.app.ui.book.read.view

import io.legado.app.ui.book.read.gesture.Zone
import io.legado.app.ui.book.read.gesture.ZoneConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-301 [GestureZoneVisualPlan] 纯 JVM 单测：常规 / 极窄屏竖横带排布与退化兜底。
 * 断言全部给具体期望值；不依赖 View / Compose 运行时。
 */
class GestureZoneVisualPlanTest {

    private val config = ZoneConfig(sideBand = 60f, topBand = 40f, bottomBand = 40f)

    @Test
    fun `常规屏左竖带宽度取 sideBand`() {
        val (left, _) = GestureZoneVisualPlan.sideBands(w = 300f, config = config)

        assertEquals(60f, left, 0.0001f)
    }

    @Test
    fun `常规屏右竖带宽度取 sideBand`() {
        val (_, right) = GestureZoneVisualPlan.sideBands(w = 300f, config = config)

        assertEquals(60f, right, 0.0001f)
    }

    @Test
    fun `常规屏顶部横带高度取 topBand`() {
        val top = GestureZoneVisualPlan.rectOf(Zone.TOP, 300f, 500f, config)

        assertEquals(0f, top!!.top, 0.0001f)
        assertEquals(40f, top.bottom, 0.0001f)
    }

    @Test
    fun `常规屏底部横带高度取 bottomBand`() {
        val bottom = GestureZoneVisualPlan.rectOf(Zone.BOTTOM, 300f, 500f, config)

        assertEquals(460f, bottom!!.top, 0.0001f)
        assertEquals(500f, bottom.bottom, 0.0001f)
    }

    @Test
    fun `极窄屏左竖带按保底比例折算`() {
        val (left, _) = GestureZoneVisualPlan.sideBands(w = 100f, config = config)

        assertEquals(15f, left, 0.0001f)
    }

    @Test
    fun `极窄屏右竖带按保底比例折算`() {
        val (_, right) = GestureZoneVisualPlan.sideBands(w = 100f, config = config)

        assertEquals(15f, right, 0.0001f)
    }

    @Test
    fun `宽度不足三倍竖带判定为极窄屏`() {
        assertTrue(GestureZoneVisualPlan.isNarrow(100f, 60f))
        assertFalse(GestureZoneVisualPlan.isNarrow(300f, 60f))
    }

    @Test
    fun `保底比例超过 0 点 5 钳制为 0 点 5`() {
        val floorConfig = ZoneConfig(sideBand = 60f, topBand = 40f, bottomBand = 40f, sideFloorRatio = 0.8f)
        val (left, right) = GestureZoneVisualPlan.sideBands(w = 100f, config = floorConfig)

        assertEquals(50f, left, 0.0001f)
        assertEquals(50f, right, 0.0001f)
    }

    @Test
    fun `宽度退化返回空排布`() {
        val zones = GestureZoneVisualPlan.layoutZones(0f, 500f, config)

        assertTrue(zones.isEmpty())
        assertNull(GestureZoneVisualPlan.rectOf(Zone.CENTER, 0f, 500f, config))
    }

    @Test
    fun `高度退化返回空排布`() {
        val zones = GestureZoneVisualPlan.layoutZones(300f, -1f, config)

        assertTrue(zones.isEmpty())
    }

    @Test
    fun `非有限尺寸返回空排布`() {
        val zones = GestureZoneVisualPlan.layoutZones(Float.NaN, 500f, config)

        assertTrue(zones.isEmpty())
    }

    @Test
    fun `常规屏五分区矩形齐全`() {
        val zones = GestureZoneVisualPlan.layoutZones(300f, 500f, config)

        assertEquals(5, zones.size)
        assertEquals(
            listOf(Zone.LEFT, Zone.RIGHT, Zone.TOP, Zone.BOTTOM, Zone.CENTER),
            zones.map { it.zone }
        )
    }

    @Test
    fun `常规屏中央矩形边界对齐竖带内缘`() {
        val center = GestureZoneVisualPlan.rectOf(Zone.CENTER, 300f, 500f, config)

        assertEquals(60f, center!!.left, 0.0001f)
        assertEquals(240f, center.right, 0.0001f)
        assertEquals(40f, center.top, 0.0001f)
        assertEquals(460f, center.bottom, 0.0001f)
    }

    @Test
    fun `顶部矩形左右边界对齐竖带内缘`() {
        val top = GestureZoneVisualPlan.rectOf(Zone.TOP, 300f, 500f, config)

        assertEquals(60f, top!!.left, 0.0001f)
        assertEquals(240f, top.right, 0.0001f)
    }

    @Test
    fun `极窄屏中央区扩占保底之外的宽度`() {
        val center = GestureZoneVisualPlan.rectOf(Zone.CENTER, 100f, 500f, config)

        assertEquals(15f, center!!.left, 0.0001f)
        assertEquals(85f, center.right, 0.0001f)
    }
}
