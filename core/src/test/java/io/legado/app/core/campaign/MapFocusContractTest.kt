package io.legado.app.core.campaign

import io.legado.app.core.campaign.MapFocusContract.CameraBounds
import io.legado.app.core.campaign.MapFocusContract.CameraFrame
import io.legado.app.core.campaign.MapFocusContract.FallbackKind
import io.legado.app.core.campaign.MapFocusContract.FocusAction
import io.legado.app.core.campaign.MapFocusContract.FocusEntity
import io.legado.app.core.campaign.MapFocusContract.FocusSelection
import io.legado.app.core.campaign.MapFocusContract.FocusState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D17 选中与镜头契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定四类口径：半径内点选 / 越界清空、同名消歧（最近 → 上层 → 稳定序）、镜头平移缩放夹取、
 * 飞行落点夹取进边界；无候选命中不留悬空选中。
 */
class MapFocusContractTest {

    private val bounds = CameraBounds(
        minLat = -90.0,
        maxLat = 90.0,
        minLng = -180.0,
        maxLng = 180.0,
        minZoom = 1.0,
        maxZoom = 10.0,
        defaultZoom = 3.0,
        maxPanEastKm = 50.0,
        maxPanNorthKm = 50.0,
        defaultLat = 0.0,
        defaultLng = 0.0,
    )

    private fun state(
        selection: FocusSelection = FocusSelection.NONE,
        camera: CameraFrame = CameraFrame(0.0, 0.0, 3.0, 0.0, 0.0),
    ) = FocusState(selection = selection, camera = camera, bounds = bounds)

    private val e1 = FocusEntity("a", "遵义", 27.70, 106.90, tier = 1)
    private val e2 = FocusEntity("b", "遵义", 27.71, 106.91, tier = 2)
    private val e3 = FocusEntity("c", "赤水", 28.50, 105.70, tier = 1)
    private val e4 = FocusEntity("d", "大同", 30.00, 110.00, tier = 2)
    private val e5 = FocusEntity("e", "大同", 30.00, 110.00, tier = 1)

    @Test
    fun `pick within radius selects nearest candidate`() {
        val next = MapFocusReducer.reduce(
            state(),
            FocusAction.PickAt(27.70, 106.90, listOf(e1, e3), hitRadiusDeg = 0.5),
        )
        assertEquals("命中半径内唯一候选被选中", "a", next.selection.selectedId)
        assertFalse("唯一命中不标歧义", next.selection.ambiguous)
    }

    @Test
    fun `pick outside radius clears selection with none fallback`() {
        val next = MapFocusReducer.reduce(
            state(),
            FocusAction.PickAt(27.70, 106.90, listOf(e3), hitRadiusDeg = 0.05),
        )
        assertNull("半径外无候选：清空选中", next.selection.selectedId)
        assertEquals("无候选降级路径 NONE", FallbackKind.NONE, next.selection.fallback)
    }

    @Test
    fun `same name disambiguation picks nearest candidate`() {
        // 同名多实体：落点距离近者胜出，标歧义，降级路径 NEAREST。
        val result = MapFocusContract.Contract.resolveByName(
            name = "遵义",
            candidates = listOf(e1, e2),
            lat = 27.70,
            lng = 106.90,
        )
        assertEquals("同名取最近", "a", result.selectedId)
        assertTrue("多候选标歧义", result.ambiguous)
        assertEquals("距离最近降级", FallbackKind.NEAREST, result.fallback)
        assertEquals("候选计数 2", 2, result.candidateCount)
    }

    @Test
    fun `same distance tie broken by upper tier`() {
        // 同坐标同距：层级序号小者（上层）胜出，降级路径 UPPER_TIER。
        val result = MapFocusContract.Contract.resolvePick(
            candidates = listOf(e4, e5),
            lat = 30.00,
            lng = 110.00,
            hitRadiusDeg = 1.0,
        )
        assertEquals("同距取上层", "e", result.selectedId)
        assertEquals("上层降级路径", FallbackKind.UPPER_TIER, result.fallback)
    }

    @Test
    fun `clear selection resets to none and keeps camera`() {
        val selected = state(selection = FocusSelection("a", false, FallbackKind.EXACT, 1))
        val next = MapFocusReducer.reduce(selected, FocusAction.ClearSelection)
        assertNull("取消选中后 selectedId 为空", next.selection.selectedId)
        assertEquals("取消选中降级路径 NONE", FallbackKind.NONE, next.selection.fallback)
        assertEquals("镜头帧不随选中清空", 3.0, next.camera.zoom, 1e-9)
    }

    @Test
    fun `zoom factor clamps within bounds`() {
        val far = MapFocusReducer.reduce(state(), FocusAction.ZoomBy(100.0))
        assertEquals("倍率拉远夹取上界", 10.0, far.camera.zoom, 1e-9)
        val near = MapFocusReducer.reduce(far, FocusAction.ZoomBy(0.0001))
        assertEquals("倍率拉近夹取下界", 1.0, near.camera.zoom, 1e-9)
    }

    @Test
    fun `pan delta clamps to horizontal extent`() {
        val next = MapFocusReducer.reduce(state(), FocusAction.PanBy(999.0, -999.0))
        assertEquals("东向平移夹取 +50km", 50.0, next.camera.panEastKm, 1e-9)
        assertEquals("北向平移夹取 -50km", -50.0, next.camera.panNorthKm, 1e-9)
    }

    @Test
    fun `fly to entity clamps center into bounds and resets pan`() {
        val outOfBounds = FocusEntity("x", "关外", 999.0, -999.0, tier = 1)
        val next = MapFocusReducer.reduce(state(), FocusAction.FlyTo(outOfBounds))
        assertEquals("纬度夹取上界", 90.0, next.camera.centerLat, 1e-9)
        assertEquals("经度夹取下界", -180.0, next.camera.centerLng, 1e-9)
        assertEquals("飞行后平移量清零", 0.0, next.camera.panEastKm, 1e-9)
        assertEquals("飞行后北向平移清零", 0.0, next.camera.panNorthKm, 1e-9)
    }
}
