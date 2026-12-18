package io.legado.app.ui.map.hud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 缩放条纯 JVM 模型单测：档位夹取、步进边界、非法边界回落、滑杆比例、LOD 标签显隐。
 * 断言打在 [ZoomBarModel] 真实输出上，无 assume 跳过。
 */
class ZoomBarModelTest {

    @Test
    fun `clamp keeps in range and maps out of range to nearest bound`() {
        assertEquals(0, ZoomBarModel.clampZoom(-5))
        assertEquals(20, ZoomBarModel.clampZoom(27))
        assertEquals(10, ZoomBarModel.clampZoom(10))
    }

    @Test
    fun `invalid bounds fall back to default domain`() {
        // min > max 属于非法边界：回落默认 0..20，不抛异常。
        assertEquals(0, ZoomBarModel.clampZoom(0, minZoom = 20, maxZoom = 0))
        assertEquals(20, ZoomBarModel.clampZoom(20, minZoom = 20, maxZoom = 0))
    }

    @Test
    fun `step in stops at max and step out stops at min`() {
        assertEquals(20, ZoomBarModel.step(20, direction = 1))
        assertEquals(0, ZoomBarModel.step(0, direction = -1))
        assertEquals(11, ZoomBarModel.step(10, direction = 1))
        assertEquals(9, ZoomBarModel.step(10, direction = -1))
    }

    @Test
    fun `step ignores multi digit direction`() {
        assertEquals(1, ZoomBarModel.step(0, direction = 5))
        assertEquals(0, ZoomBarModel.step(0, direction = -5))
        assertEquals(10, ZoomBarModel.step(10, direction = 0))
    }

    @Test
    fun `fraction maps bounds to zero and one`() {
        assertEquals(0f, ZoomBarModel.fraction(0), 1e-6f)
        assertEquals(1f, ZoomBarModel.fraction(20), 1e-6f)
        assertEquals(0.5f, ZoomBarModel.fraction(10), 1e-6f)
    }

    @Test
    fun `fraction invalid bounds returns zero`() {
        assertEquals(0f, ZoomBarModel.fraction(10, minZoom = 8, maxZoom = 8), 1e-6f)
        assertEquals(0f, ZoomBarModel.fraction(10, minZoom = 12, maxZoom = 4), 1e-6f)
    }

    @Test
    fun `lod label follows four level bands`() {
        assertEquals(ZoomBarModel.LOD_STARFIELD, ZoomBarModel.lodLabel(0))
        assertEquals(ZoomBarModel.LOD_STARFIELD, ZoomBarModel.lodLabel(3))
        assertEquals(ZoomBarModel.LOD_GLOBE, ZoomBarModel.lodLabel(4))
        assertEquals(ZoomBarModel.LOD_GLOBE, ZoomBarModel.lodLabel(9))
        assertEquals(ZoomBarModel.LOD_COUNTRY, ZoomBarModel.lodLabel(10))
        assertEquals(ZoomBarModel.LOD_COUNTRY, ZoomBarModel.lodLabel(14))
        assertEquals(ZoomBarModel.LOD_CITY, ZoomBarModel.lodLabel(15))
        assertEquals(ZoomBarModel.LOD_CITY, ZoomBarModel.lodLabel(20))
    }

    @Test
    fun `lod label hidden outside valid zoom`() {
        assertNull(ZoomBarModel.lodLabel(-1))
        assertNull(ZoomBarModel.lodLabel(21))
    }
}
