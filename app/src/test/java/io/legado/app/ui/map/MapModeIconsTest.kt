package io.legado.app.ui.map

import io.legado.app.ui.components.InkIconSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地图视图图标映射单测（切片-24 `MAP_MODES` 落点）。
 *
 * 为什么测这条：顶栏五槽 chip 本轮只给 2D / 3D / 地球仪三态接矢量图，穿越 / 星空
 * 无对应图标必须回落纯文字；断言三枚有图标与 `MAP_MODES` 清单一致、两槽为 null，
 * 防错配别域图标或漏挂。纯 JVM：不构造 Context、不测像素。
 */
class MapModeIconsTest {

    @Test
    fun pinned_matches_map_modes_group() {
        assertEquals(InkIconSet.MAP_MODES.size, MapModeIcons.pinned.size)
        assertEquals(InkIconSet.MAP_MODES.toSet(), MapModeIcons.pinned.values.toSet())
        assertTrue(MapModeIcons.pinned.values.all { it > 0 })
    }

    @Test
    fun three_pinned_modes_map_to_expected_icons() {
        assertEquals(InkIconSet.MAP_2D, MapModeIcons.iconFor(MapMode.PLANAR))
        assertEquals(InkIconSet.MAP_3D, MapModeIcons.iconFor(MapMode.SANDBOX))
        assertEquals(InkIconSet.MAP_GLOBE, MapModeIcons.iconFor(MapMode.GLOBE))
    }

    @Test
    fun unpinned_modes_fallback_to_text_only() {
        // 穿越推演 / 星空天球本轮无图标：解析为 null，界面保持原纯文字 chip。
        assertNull(MapModeIcons.iconFor(MapMode.CROSSING))
        assertNull(MapModeIcons.iconFor(MapMode.SKY))
    }
}
