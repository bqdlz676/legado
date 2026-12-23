package io.legado.app.ui.map.hud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MAP-HUD-01 单测：HUD 与 3D 帧解耦、装配失败只隐藏自身、比例尺文案与缩放夹紧。纯 JVM。
 */
class MapHudModelTest {

    private fun model(
        hudEnabled: Boolean = true,
        loadFailed: Boolean = false,
        hasScale: Boolean = true,
        legend: List<LegendEntry> = listOf(LegendEntry("都城", "capital")),
    ) = MapHudModel(
        bearingDeg = 45f,
        scale = if (hasScale) ScaleBar(metersPerPixel = 12.0, screenWidthPx = 1080) else null,
        legend = legend,
        zoom = 6f,
        zoomMin = 1f,
        zoomMax = 12f,
        hudEnabled = hudEnabled,
        loadFailed = loadFailed,
    )

    @Test
    fun `关闭 3D 层后 HUD 仍可独立显示`() {
        // HUD 显隐只看自身开关与装配态，不接受 3D 帧预算传入；本模型不持有 3D 引用。
        val m = model()
        assertTrue(m.visible())
        assertTrue(m.compassVisible())
        assertTrue(m.scaleVisible())
        assertTrue(m.legendVisible())
    }

    @Test
    fun `HUD 装配失败只隐藏自身不遮地图`() {
        val m = model(loadFailed = true)
        assertFalse(m.visible())
        assertFalse(m.compassVisible())
        assertFalse(m.scaleVisible())
        assertFalse(m.legendVisible())
    }

    @Test
    fun `无尺度视图隐藏比例尺但罗盘图例仍在`() {
        val m = model(hasScale = false)
        assertTrue(m.compassVisible())
        assertFalse(m.scaleVisible())
        assertTrue(m.legendVisible())
    }

    @Test
    fun `空图例隐藏图例件`() {
        val m = model(legend = emptyList())
        assertFalse(m.legendVisible())
    }

    @Test
    fun `大比例尺折公里文案`() {
        val scale = ScaleBar(metersPerPixel = 120.0, screenWidthPx = 1080)
        assertTrue(scale.label().endsWith("km"))
    }

    @Test
    fun `缩放值夹紧到上下界`() {
        val m = MapHudModel(
            bearingDeg = 0f, scale = null, legend = emptyList(),
            zoom = 99f, zoomMin = 1f, zoomMax = 12f,
        )
        assertEquals(12f, m.clampedZoom(), 1e-6f)
    }
}
