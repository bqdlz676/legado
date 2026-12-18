package io.legado.app.ui.map.build.kit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 组件库注册表单测（MAP-BUILD-01 单 B）：占格尺寸、类型齐全、清单稳定有序、未知 id 安全。
 * 纯 JVM，不引 Android / Compose。
 */
class BuildingKitTest {

    /** 占格枚举与规格三档逐格对应：1x1 / 1x2 / 2x2。 */
    @Test
    fun footprintDimensionsMatchSpec() {
        assertEquals(1, Footprint.ONE_BY_ONE.cols)
        assertEquals(1, Footprint.ONE_BY_ONE.rows)
        assertEquals(1, Footprint.ONE_BY_TWO.cols)
        assertEquals(2, Footprint.ONE_BY_TWO.rows)
        assertEquals(2, Footprint.TWO_BY_TWO.cols)
        assertEquals(2, Footprint.TWO_BY_TWO.rows)
        assertEquals(1, Footprint.ONE_BY_ONE.area)
        assertEquals(2, Footprint.ONE_BY_TWO.area)
        assertEquals(4, Footprint.TWO_BY_TWO.area)
        assertEquals("1x1", Footprint.ONE_BY_ONE.wire)
        assertEquals("1x2", Footprint.ONE_BY_TWO.wire)
        assertEquals("2x2", Footprint.TWO_BY_TWO.wire)
    }

    /** 组件类型齐全：屋顶 / 墙角 / 墙面 / 走廊 / 入口连接件，五类 wire 均可回解析。 */
    @Test
    fun componentKindsCoverAllFive() {
        assertEquals(5, ComponentKind.entries.size)
        assertNotNull(ComponentKind.fromWire("roof"))
        assertNotNull(ComponentKind.fromWire("corner"))
        assertNotNull(ComponentKind.fromWire("wall"))
        assertNotNull(ComponentKind.fromWire("corridor"))
        assertNotNull(ComponentKind.fromWire("entrance_link"))
        assertNull(ComponentKind.fromWire("no_such_kind"))
    }

    /** 内置清单稳定有序：id 序列固定、无重复、重复读取顺序一致。 */
    @Test
    fun builtInListIsStableOrdered() {
        val first = BuildingKit.components.map { it.id }
        val second = BuildingKit.components.map { it.id }
        assertEquals(first, second)
        assertEquals(first.size, first.toSet().size)
        assertEquals("roof_1x1", first.first())
        assertEquals("roof_2x2", first.last())
        assertTrue(first.indexOf("wall_1x2") < first.indexOf("corridor_2x2"))
    }

    /** 未知 / 空白 / null id 安全返回 null，不抛异常。 */
    @Test
    fun unknownIdReturnsNullSafely() {
        assertNull(BuildingKit.findById("no_such_component"))
        assertNull(BuildingKit.findById(""))
        assertNull(BuildingKit.findById("   "))
        assertNull(BuildingKit.findById(null))
        assertNotNull(BuildingKit.findById("roof_1x1"))
    }

    /** 按类型过滤：同类型条目顺序与主清单一致。 */
    @Test
    fun byKindFilterKeepsOrder() {
        val walls = BuildingKit.byKind(ComponentKind.WALL)
        assertEquals(2, walls.size)
        assertEquals("wall_1x2", walls.first().id)
        assertEquals("wall_2x2", walls.last().id)
    }
}
