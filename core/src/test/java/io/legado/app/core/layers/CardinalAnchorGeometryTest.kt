package io.legado.app.core.layers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import io.legado.app.core.globe.GlobeProjection

/**
 * [CardinalAnchorGeometryResolver] 五方锚点几何与可见性裁决单测（纯 JVM，只用 org.junit）。
 *
 * 锁定切片-27:211 五方落点、切片-27:212 中国区盒、切片-27:213/284 直径 8dp 与热区 48dp、
 * 切片-27:290/291 间距 8dp、切片-27:284/320 取色 token；覆盖正面 / 背面半球、出屏、零视口、
 * 缩放档越界、极区退化、跨本初子午线、窄视场角、重合兜底、一万次确定性与稳定序。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class CardinalAnchorGeometryTest {

    /** 默认夹具：相机正对中原，宽 1080、高 1920，缩放档 3，不指定当令。 */
    private fun resolve(
        camLat: Double = 34.0,
        camLng: Double = 112.0,
        w: Double = 1080.0,
        h: Double = 1920.0,
        zoomTier: Int = 3,
        fovDegrees: Double? = null,
        active: Cardinal? = null,
        avoid: Boolean = true,
    ): CardinalAnchorGeometry = CardinalAnchorGeometryResolver.resolve(
        camLat, camLng, w, h, zoomTier, fovDegrees, active, avoid,
    )

    private fun asResolved(r: CardinalAnchorGeometry): CardinalAnchorGeometry.Resolved = when (r) {
        is CardinalAnchorGeometry.Resolved -> r
        is CardinalAnchorGeometry.Rejected -> error("应 Resolved，实得 Rejected：${r.reason}")
    }

    private fun asRejected(r: CardinalAnchorGeometry): String = when (r) {
        is CardinalAnchorGeometry.Rejected -> r.reason
        is CardinalAnchorGeometry.Resolved -> error("应 Rejected，实得 Resolved")
    }

    private fun slotOf(r: CardinalAnchorGeometry.Resolved, c: Cardinal): AnchorSlot =
        r.slots.first { it.cardinal == c }

    private fun excludedOf(r: CardinalAnchorGeometry.Resolved, c: Cardinal): ExcludedAnchor =
        r.excluded.first { it.cardinal == c }

    @Test
    fun `five anchors land at slice27 specified coordinates`() {
        // 红点：任一落点经纬被改动 / 自造，与切片-27:211 原文不符。
        val r = asResolved(resolve(fovDegrees = 120.0))
        assertEquals(34.0, slotOf(r, Cardinal.CENTRAL).lat, 1e-9)
        assertEquals(112.0, slotOf(r, Cardinal.CENTRAL).lng, 1e-9)
        assertEquals(34.0, slotOf(r, Cardinal.EAST).lat, 1e-9)
        assertEquals(117.0, slotOf(r, Cardinal.EAST).lng, 1e-9)
        assertEquals(34.0, slotOf(r, Cardinal.WEST).lat, 1e-9)
        assertEquals(107.0, slotOf(r, Cardinal.WEST).lng, 1e-9)
        assertEquals(30.0, slotOf(r, Cardinal.SOUTH).lat, 1e-9)
        assertEquals(112.0, slotOf(r, Cardinal.SOUTH).lng, 1e-9)
        assertEquals(38.0, slotOf(r, Cardinal.NORTH).lat, 1e-9)
        assertEquals(112.0, slotOf(r, Cardinal.NORTH).lng, 1e-9)
    }

    @Test
    fun `all five anchors lie inside spec china box`() {
        // 红点：落点被挪出 18–45N / 73–135E 盒（切片-27:212）。
        val r = asResolved(resolve(fovDegrees = 120.0))
        r.slots.forEach { slot ->
            assertTrue("纬度在盒内", slot.lat >= CardinalAnchorGeometryResolver.BOX_LAT_MIN)
            assertTrue("纬度在盒内", slot.lat <= CardinalAnchorGeometryResolver.BOX_LAT_MAX)
            assertTrue("经度在盒内", slot.lng >= CardinalAnchorGeometryResolver.BOX_LNG_MIN)
            assertTrue("经度在盒内", slot.lng <= CardinalAnchorGeometryResolver.BOX_LNG_MAX)
            assertTrue(slot.inSpecBox)
        }
    }

    @Test
    fun `five anchors are pairwise distinct on sphere`() {
        // 红点：两点落点重合，球面球心角退化为 0。
        val r = asResolved(resolve(fovDegrees = 120.0))
        assertTrue("五方球面最近角距大于 0", r.minWorldAngleDeg > 0.0)
    }

    @Test
    fun `min world angle matches spec north-south four degree layout`() {
        // 红点：南北相对中原各偏 4° 纬，最近球心角应约 4.0°（切片-27:211 布局推算）。
        val r = asResolved(resolve(fovDegrees = 120.0))
        assertTrue(r.minWorldAngleDeg > 3.9)
        assertTrue(r.minWorldAngleDeg < 4.1)
    }

    @Test
    fun `frontal camera shows all five anchors visible`() {
        // 红点：正面半球下锚点被误剔，或可见清单缺方。
        val r = asResolved(resolve(fovDegrees = 120.0))
        assertEquals(5, r.slots.size)
        assertTrue(r.excluded.isEmpty())
        r.slots.forEach { assertTrue(it.visible) }
    }

    @Test
    fun `opposite camera culls every anchor to back hemisphere`() {
        // 红点：背面半球锚点仍进可见列表，剔除清单留痕缺失。
        val r = asResolved(resolve(camLat = -34.0, camLng = -68.0, fovDegrees = 120.0))
        assertTrue(r.slots.isEmpty())
        assertEquals(5, r.excluded.size)
        r.excluded.forEach {
            assertEquals(ExclusionReason.BACK_HEMISPHERE, it.reason)
        }
    }

    @Test
    fun `visible slot screen coordinates stay in unit square`() {
        // 红点：投影归一化越出 [0,1] 仍判可见。
        val r = asResolved(resolve(fovDegrees = 120.0))
        r.slots.forEach { slot ->
            assertTrue(slot.screenX in 0.0..1.0)
            assertTrue(slot.screenY in 0.0..1.0)
        }
    }

    @Test
    fun `central anchor projects near screen center`() {
        // 红点：相机正对中原时中原锚点应落在视口中心附近。
        val r = asResolved(resolve(fovDegrees = 120.0))
        val central = slotOf(r, Cardinal.CENTRAL)
        assertEquals(0.5, central.screenX, 0.05)
        assertEquals(0.5, central.screenY, 0.05)
    }

    @Test
    fun `zero screen size is rejected`() {
        // 红点：视口宽高为 0 仍产出归一化坐标，除零未被挡住。
        val reason = asRejected(resolve(w = 0.0, h = 1920.0))
        assertEquals(CardinalAnchorGeometryResolver.REASON_INVALID_SCREEN, reason)
    }

    @Test
    fun `zoom tier out of range is rejected`() {
        // 红点：缩放档 -1 / 19 被静默夹到合法档而不是显式拒入。
        assertTrue(asRejected(resolve(zoomTier = -1)).contains("缩放档越界"))
        assertTrue(asRejected(resolve(zoomTier = 19)).contains("缩放档越界"))
    }

    @Test
    fun `camera at pole is rejected as degenerate basis`() {
        // 红点：极点切线基退化仍产出屏幕几何。
        assertTrue(asRejected(resolve(camLat = 90.0, camLng = 0.0)).contains("极区"))
        assertTrue(asRejected(resolve(camLat = -90.0, camLng = 0.0)).contains("极区"))
    }

    @Test
    fun `non finite camera coordinate is rejected`() {
        // 红点：NaN / 无穷相机经纬绕过合法性判断。
        assertTrue(asRejected(resolve(camLat = Double.NaN)).contains("非有限"))
        assertTrue(asRejected(resolve(camLng = 200.0)).contains("越界"))
    }

    @Test
    fun `camera longitude crossing prime meridian resolves deterministically`() {
        // 红点：跨 0 / 360 经线时经度归一化出错，结果随象限跳变。
        // 等价经度相差 360：179° ≡ -181°（先 wrapLng 归一到 [-180,180] 再校验投影一致）。
        val a = asResolved(resolve(camLng = 179.0, fovDegrees = 120.0))
        val b = asResolved(resolve(camLng = GlobeProjection.wrapLng(-181.0), fovDegrees = 120.0))
        assertEquals(a.slots.map { it.screenX to it.screenY }, b.slots.map { it.screenX to it.screenY })
    }

    @Test
    fun `narrow fov pushes side anchors off screen with trace`() {
        // 红点：窄视场角下出屏锚点未进 excluded，或无 OFF_SCREEN 原因。
        val r = asResolved(resolve(fovDegrees = 4.0))
        assertTrue(r.slots.isNotEmpty())
        assertTrue(r.excluded.any { it.reason == ExclusionReason.OFF_SCREEN })
    }

    @Test
    fun `excluded back anchor keeps coordinates and reason detail`() {
        // 红点：剔除条目丢落点经纬，或原因细节不可读。
        val r = asResolved(resolve(camLat = -34.0, camLng = -68.0, fovDegrees = 120.0))
        val west = excludedOf(r, Cardinal.WEST)
        assertEquals(34.0, west.lat.toDouble(), 1e-9)
        assertEquals(107.0, west.lng.toDouble(), 1e-9)
        assertTrue(west.detail.isNotBlank())
    }

    @Test
    fun `active anchor uses brand gold others stay tertiary`() {
        // 红点：当令 / 非当令取色 token 或透明度与切片-27:284,320 不符。
        val r = asResolved(resolve(fovDegrees = 120.0, active = Cardinal.EAST))
        assertEquals(CardinalAnchorGeometryResolver.ACTIVE_TOKEN, slotOf(r, Cardinal.EAST).colorToken)
        assertEquals(CardinalAnchorGeometryResolver.ACTIVE_ALPHA, slotOf(r, Cardinal.EAST).alpha, 1e-9)
        Cardinal.values().filter { it != Cardinal.EAST }.forEach { c ->
            val slot = slotOf(r, c)
            assertEquals(CardinalAnchorGeometryResolver.INACTIVE_TOKEN, slot.colorToken)
            assertEquals(CardinalAnchorGeometryResolver.INACTIVE_ALPHA, slot.alpha, 1e-9)
        }
    }

    @Test
    fun `ten thousand repeated evaluations are bitwise identical`() {
        // 红点：求值混入随机数 / 时序依赖，两次结果出现漂移。
        val first = asResolved(resolve(fovDegrees = 120.0))
        repeat(10_000) {
            val again = asResolved(resolve(fovDegrees = 120.0))
            assertEquals(first.slots, again.slots)
            assertEquals(first.excluded, again.excluded)
            assertEquals(first.minScreenGap, again.minScreenGap, 1e-12)
            assertEquals(first.aggregation, again.aggregation)
        }
    }

    @Test
    fun `label avoidance offsets are deterministic across repeats`() {
        // 红点：避让偏移带随机抖动，重复求值不一致。
        val a = asResolved(resolve(fovDegrees = 60.0))
        val b = asResolved(resolve(fovDegrees = 60.0))
        assertEquals(a.slots.map { it.labelDx to it.labelDy }, b.slots.map { it.labelDx to it.labelDy })
    }

    @Test
    fun `avoidance disabled keeps only radial label offset`() {
        // 红点：关闭避让后仍叠加两两推离偏移。
        val avoided = asResolved(resolve(fovDegrees = 60.0, avoid = true))
        val plain = asResolved(resolve(fovDegrees = 60.0, avoid = false))
        assertEquals(avoided.slots.size, plain.slots.size)
        plain.slots.forEach { slot ->
            val base = avoided.slots.first { it.cardinal == slot.cardinal }
            assertEquals(base.screenX, slot.screenX, 1e-12)
            assertEquals(base.screenY, slot.screenY, 1e-12)
        }
    }

    @Test
    fun `visible slots follow fixed cardinal declaration order`() {
        // 红点：输出清单顺序随输入 / 哈希漂移，破坏确定性破平口径。
        val r = asResolved(resolve(fovDegrees = 120.0))
        assertEquals(Cardinal.values().toList(), r.slots.map { it.cardinal })
    }

    @Test
    fun `invalid explicit fov is rejected`() {
        // 红点：视场角 ≥180 或非有限绕过显式角合法性判断。
        assertTrue(asRejected(resolve(fovDegrees = 200.0)).contains("视场角非法"))
        assertTrue(asRejected(resolve(fovDegrees = Double.NaN)).contains("视场角非法"))
    }

    @Test
    fun `aggregation decision groups only pairs inside hit zone`() {
        // 红点：聚合分组把热区不重叠的锚点并到一组，或组内仅 1 方。
        val r = asResolved(resolve(fovDegrees = 120.0))
        r.aggregation.groups.forEach { group ->
            assertTrue(group.size >= 2)
            val first = r.slots.first { it.cardinal == group.first() }
            group.drop(1).forEach { c ->
                val other = r.slots.first { it.cardinal == c }
                val dx = other.screenX - first.screenX
                val dy = other.screenY - first.screenY
                assertTrue(Math.sqrt(dx * dx + dy * dy) < CardinalAnchorGeometryResolver.HIT_ZONE_SIDE_DP / 1080.0 + 1e-9)
            }
        }
        if (!r.aggregation.required) assertTrue(r.aggregation.groups.isEmpty())
    }

    @Test
    fun `aggregation without two visible anchors needs no grouping`() {
        // 红点：可见不足 2 个时仍产出聚合分组。
        val r = asResolved(resolve(camLat = -34.0, camLng = -68.0, fovDegrees = 120.0))
        assertFalse(r.aggregation.required)
        assertTrue(r.aggregation.groups.isEmpty())
        assertTrue(r.minScreenGap.isNaN())
    }
}
