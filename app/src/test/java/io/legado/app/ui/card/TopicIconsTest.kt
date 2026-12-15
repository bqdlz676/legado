package io.legado.app.ui.card

import io.legado.app.ui.components.InkIconSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 专题入口图标映射单测（切片-24 `TOPIC_MARX` / `TOPIC_BATTLE` / `CAT_ALLUSION` 落点）。
 *
 * 为什么测这条：马克思卡、战役横卡、典故通栏卡三个宿主共用一套槽位枚举，断言三枚齐全、
 * 不重复、逐枚对应，防战役双剑挂到典故卡上。纯 JVM，不测像素。
 */
class TopicIconsTest {

    @Test
    fun three_slots_map_to_three_distinct_icons() {
        assertEquals(3, TopicIcons.ordered.size)
        assertEquals(3, TopicIcons.ordered.toSet().size)
        assertTrue(TopicIcons.ordered.all { it > 0 })
    }

    @Test
    fun each_slot_maps_to_expected_icon() {
        assertEquals(InkIconSet.TOPIC_MARX, TopicIcons.iconFor(TopicSlot.MARX))
        assertEquals(InkIconSet.TOPIC_BATTLE, TopicIcons.iconFor(TopicSlot.BATTLE))
        assertEquals(InkIconSet.CAT_ALLUSION, TopicIcons.iconFor(TopicSlot.ALLUSION))
    }
}
