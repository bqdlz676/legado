package io.legado.app.ui.book.read.ink

import io.legado.app.audio.SfxMode
import io.legado.app.ui.components.InkIconSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读底栏音频三态图标映射单测（切片-24 `AUDIO_STATES` 落点）。
 *
 * 为什么测这条：底栏 SfxToggleButton 原先用 emoji 占位，本轮换成矢量图；断言三态按
 * code 顺序对得上 `AUDIO_STATES` 清单（枚数、顺序、不重复），防以后加态 / 换图时
 * 图标与状态错位。纯 JVM：不构造 Context、不测像素。
 */
class InkSfxIconsTest {

    @Test
    fun ordered_matches_audio_states_group() {
        // 三态陈列序 = SfxMode.entries code 序；与登记表 AUDIO_STATES 逐枚同序。
        assertEquals(InkIconSet.AUDIO_STATES, InkSfxIcons.ordered)
    }

    @Test
    fun three_states_map_to_three_distinct_icons() {
        assertEquals(3, InkSfxIcons.ordered.size)
        assertEquals(3, InkSfxIcons.ordered.toSet().size)
        assertTrue(InkSfxIcons.ordered.all { it > 0 })
    }

    @Test
    fun each_state_maps_to_expected_icon() {
        // 全响 → on；仅音效 → effects；已静音 → off，与 D27 §2.1 三态语义一一对应。
        assertEquals(InkIconSet.AUDIO_ON, InkSfxIcons.iconFor(SfxMode.ALL))
        assertEquals(InkIconSet.AUDIO_EFFECTS, InkSfxIcons.iconFor(SfxMode.SFX_ONLY))
        assertEquals(InkIconSet.AUDIO_OFF, InkSfxIcons.iconFor(SfxMode.MUTED))
    }
}
