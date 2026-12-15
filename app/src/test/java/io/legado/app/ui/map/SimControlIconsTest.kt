package io.legado.app.ui.map

import io.legado.app.ui.components.InkIconSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 推演控制图标映射单测（切片-24 `SIM_CONTROLS` 落点）。
 *
 * 为什么测这条：回放控制条把播放/暂停/单步/自转/路线五槽位摊在同一行，图标与槽位错位会
 * 让用户点错回合；断言五枚齐全、不重复、逐枚对应。纯 JVM，不测像素。
 */
class SimControlIconsTest {

    @Test
    fun five_slots_map_to_five_distinct_icons() {
        assertEquals(5, SimControlIcons.ordered.size)
        assertEquals(5, SimControlIcons.ordered.toSet().size)
        assertTrue(SimControlIcons.ordered.all { it > 0 })
    }

    @Test
    fun each_slot_maps_to_expected_icon() {
        assertEquals(InkIconSet.SIM_PLAY, SimControlIcons.iconFor(SimControl.PLAY))
        assertEquals(InkIconSet.SIM_PAUSE, SimControlIcons.iconFor(SimControl.PAUSE))
        assertEquals(InkIconSet.SIM_NEXT, SimControlIcons.iconFor(SimControl.NEXT))
        assertEquals(InkIconSet.SIM_AUTOROT, SimControlIcons.iconFor(SimControl.AUTOROT))
        assertEquals(InkIconSet.SIM_ROUTE, SimControlIcons.iconFor(SimControl.ROUTE))
    }
}
