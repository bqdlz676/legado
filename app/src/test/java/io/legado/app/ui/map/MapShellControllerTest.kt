package io.legado.app.ui.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 三模宿主状态机纯 JVM 验收（无 Compose / Android 依赖，同包直测 [MapShellController]）。
 *
 * 把守口径：
 * 1. 切换保留状态：切走再切回，原模读数不重置，保留标记仍在。
 * 2. 切走不清其他模：切换只改当前模，其他模读数与结果原样保留。
 * 3. 单模失败隔离：某模装配失败只记自己 Failed，另两模仍可选中、不被连带判坏。
 * 4. 读数随模式：三模读数各自独立回填，当前模读数随选中模式变化。
 */
class MapShellControllerTest {

    @Test
    fun `switching away and back keeps previous mode readout`() {
        val controller = MapShellController()

        // 球面模进入并回填读数 42。
        controller.select(MapMode.GLOBE)
        controller.recordReadout(MapMode.GLOBE, 42)

        // 切到平面再切回球面：球面读数不得被重置，保留标记仍在。
        controller.select(MapMode.PLANAR)
        controller.select(MapMode.CROSSING)
        controller.select(MapMode.GLOBE)

        assertEquals(42, controller.readoutFor(MapMode.GLOBE))
        assertTrue("球面切回后应保留", controller.isRetained(MapMode.GLOBE))
        assertTrue("平面已进入过应保留", controller.isRetained(MapMode.PLANAR))
        assertTrue("穿越已进入过应保留", controller.isRetained(MapMode.CROSSING))
    }

    @Test
    fun `switching does not clear other modes readouts`() {
        val controller = MapShellController()

        controller.recordReadout(MapMode.GLOBE, 10)
        controller.recordReadout(MapMode.PLANAR, 20)

        // 切到穿越：球面 / 平面读数原样不动。
        controller.select(MapMode.CROSSING)

        assertEquals(10, controller.readoutFor(MapMode.GLOBE))
        assertEquals(20, controller.readoutFor(MapMode.PLANAR))
        assertEquals(MapMode.CROSSING, controller.current)
    }

    @Test
    fun `single mode failure does not break the other two modes`() {
        val controller = MapShellController()
        controller.markOutcome(MapMode.GLOBE, ModeOutcome.Ok)
        controller.markOutcome(MapMode.CROSSING, ModeOutcome.Ok)
        controller.markOutcome(
            MapMode.PLANAR,
            ModeOutcome.Failed("瓦片链初始化异常"),
        )

        // 失败集合只含平面；另两模未被连带判坏。
        assertEquals(setOf(MapMode.PLANAR), controller.failedModes())
        assertTrue("平面失败时球面 / 穿越仍可用", controller.siblingsStillUsable(MapMode.PLANAR))

        // 失败模之外的两模照常可切、可渲染。
        controller.select(MapMode.GLOBE)
        assertEquals(MapMode.GLOBE, controller.current)
        controller.select(MapMode.CROSSING)
        assertEquals(MapMode.CROSSING, controller.current)
        assertFalse("穿越结果不得为 Failed", controller.outcomeFor(MapMode.CROSSING) is ModeOutcome.Failed)
    }

    @Test
    fun `readout follows selected mode`() {
        val controller = MapShellController()

        controller.recordReadout(MapMode.GLOBE, 10)
        controller.recordReadout(MapMode.PLANAR, 20)
        controller.recordReadout(MapMode.CROSSING, 30)

        // 三模读数各自独立，互不串值。
        assertEquals(10, controller.readoutFor(MapMode.GLOBE))
        assertEquals(20, controller.readoutFor(MapMode.PLANAR))
        assertEquals(30, controller.readoutFor(MapMode.CROSSING))

        // 当前模读数随选中模式变化。
        controller.select(MapMode.GLOBE)
        assertEquals(10, controller.currentReadout())
        controller.select(MapMode.PLANAR)
        assertEquals(20, controller.currentReadout())
        controller.select(MapMode.CROSSING)
        assertEquals(30, controller.currentReadout())
    }
}
