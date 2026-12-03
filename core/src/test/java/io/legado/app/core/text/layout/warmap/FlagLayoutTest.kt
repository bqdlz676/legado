package io.legado.app.core.text.layout.warmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 旗标避让单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑧–⑨：两旗冲突后者沿 y 顺移；顺移上限用尽标 piled 并保留原位。
 */
class FlagLayoutTest {

    /** ⑧ 同列两旗重叠：低优先级后者沿 y 下移一个行高，落位后不再压。 */
    @Test
    fun `冲突后者沿 y 顺移一行高`() {
        val a = FlagBox(x = 0.0, y = 0.0, widthPx = 40.0, heightPx = 20.0, priority = 10)
        val b = FlagBox(x = 0.0, y = 5.0, widthPx = 40.0, heightPx = 20.0, priority = 5)

        val result = FlagLayout.layout(listOf(a, b), minGapPx = 0.0, maxRounds = 8)

        assertEquals(2, result.flags.size)
        val first = result.flags[0]
        val second = result.flags[1]
        assertFalse(first.shifted)
        assertEquals(0.0, first.y, 1e-9)
        assertTrue(second.shifted)
        assertEquals(25.0, second.y, 1e-9)
        assertEquals(1, result.shiftedCount)
        assertEquals(20.0, result.maxShift, 1e-9)
        assertEquals(0, result.piledCount)
    }

    /** ⑨ 顺移上限用尽仍冲突：标 piled，回退原位保留，不塞重叠位置。 */
    @Test
    fun `上限用尽标 piled 并保留原位`() {
        val a = FlagBox(x = 0.0, y = 0.0, widthPx = 40.0, heightPx = 100.0, priority = 10)
        val b = FlagBox(x = 0.0, y = 0.0, widthPx = 40.0, heightPx = 20.0, priority = 5)

        val result = FlagLayout.layout(listOf(a, b), minGapPx = 0.0, maxRounds = 1)

        val second = result.flags[1]
        assertTrue(second.piled)
        assertFalse(second.shifted)
        assertEquals(0.0, second.y, 1e-9)
        assertEquals(1, result.piledCount)
        assertEquals(0, result.shiftedCount)
        assertEquals(0.0, result.maxShift, 1e-9)
    }

    /** 附：maxRounds ≤0 钳到默认 8 轮并标 clamped。 */
    @Test
    fun `轮次非正回落默认并标 clamped`() {
        val a = FlagBox(x = 0.0, y = 0.0, widthPx = 40.0, heightPx = 20.0, priority = 10)
        val result = FlagLayout.layout(listOf(a), minGapPx = 0.0, maxRounds = 0)

        assertTrue(result.clamped)
        assertEquals(0.0, result.flags.first().y, 1e-9)
    }
}
