package io.legado.app.core.text.layout.ladder2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阶梯裁决单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖⑤同级同 size、下级严格小于上级；⑥下级不小于上级倒挂强制下一档标 forced；
 * ⑦间距倒挂标 inverted 并交换；⑧末级低于下限标 tooSmall 抬到下限。
 */
class LadderTest {

    @Test
    fun `同级同 size 下级倍率严格小于上级`() {
        // 改坏：同级取了不同 size，或下级倍率未严格小于上级，即红。
        val levels = listOf(
            Level.of(1, 1.5f, 3, 1),
            Level.of(1, 1.4f, 3, 1), // 同级重复，应取首条
            Level.of(2, 1.3f, 2, 1),
            Level.of(3, 1.15f, 1, 1),
        )
        val ladder = Ladder.ladder(levels)
        assertEquals(3, ladder.rungs.size)

        val sizes = ladder.rungs.map { it.sizeScale }
        assertTrue(sizes[1] < sizes[0])
        assertTrue(sizes[2] < sizes[1])
        assertFalse(ladder.forcedCount > 0)
        assertFalse(ladder.invertedCount > 0)
    }

    @Test
    fun `下级不小于上级倒挂强制下一档标 forced`() {
        // 改坏：倒挂未压到下一档，或未标 forced，即红。
        val levels = listOf(
            Level.of(1, 1.3f, 3, 1),
            Level.of(2, 1.4f, 2, 1), // 倒挂：下级倍率更大
            Level.of(3, 1.0f, 1, 1),
        )
        val ladder = Ladder.ladder(levels)
        assertEquals(1, ladder.forcedCount)

        val lower = ladder.rungs[1]
        assertTrue(lower.forced)
        assertTrue(lower.sizeScale < ladder.rungs[0].sizeScale)
    }

    @Test
    fun `间距倒挂标 inverted 并交换两档间距`() {
        // 改坏：倒挂未交换间距，或未标 inverted，即红。
        val levels = listOf(
            Level.of(1, 1.5f, 1, 1), // 上级间距反而小
            Level.of(2, 1.3f, 3, 1), // 下级间距大
        )
        val ladder = Ladder.ladder(levels)
        assertEquals(1, ladder.invertedCount)
        assertTrue(ladder.rungs[1].inverted)

        // 交换后上级间距 ≥ 下级间距，两档原值互换。
        assertEquals(3, ladder.rungs[0].gapBeforeLines)
        assertEquals(1, ladder.rungs[1].gapBeforeLines)
    }

    @Test
    fun `末档倍率跌破下限抬到下限标 tooSmall`() {
        // 改坏：末档未抬到下限，或未标 tooSmall，即红。
        val levels = listOf(
            Level.of(1, 1.5f, 3, 1),
            Level.of(2, 1.3f, 2, 1),
            Level.of(3, 0.7f, 1, 1),
        )
        val ladder = Ladder.ladder(levels)
        assertEquals(1, ladder.tooSmallCount)
        assertTrue(ladder.rungs.last().tooSmall)
        assertEquals(Ladder.MIN_BODY_SCALE, ladder.rungs.last().sizeScale, 0.001f)
    }
}
