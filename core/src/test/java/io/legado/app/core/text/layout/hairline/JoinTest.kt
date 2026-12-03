package io.legado.app.core.text.layout.hairline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 交点吸附单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑩横竖线交点共用同一像素坐标；无法对齐标 loose；重合交点只留一条标 dedup；
 * 附容差 ≤0 钳默认标 clamped。
 */
class JoinTest {

    // 横竖线在交点共用同一吸附坐标：竖线出 x、横线出 y，双方各取像素格。
    @Test
    fun `交点横竖线共用同一像素坐标`() {
        val result = JoinResult.join(
            verticals = listOf(10.2f),
            horizontals = listOf(20.6f),
            tolerance = 1f,
        )

        assertEquals(1, result.joints.size)
        val joint = result.joints.first()
        assertEquals(10f, joint.xPx, 0f)
        assertEquals(21f, joint.yPx, 0f)
        assertFalse(result.loose)
        assertFalse(result.dedup)
    }

    // 线位偏离共享坐标超容差 → 记 loose 序号；不与其他线混成一条。
    @Test
    fun `无法对齐共享坐标的线标 loose`() {
        val result = JoinResult.join(
            verticals = listOf(10.6f),
            horizontals = listOf(20.0f),
            tolerance = 0.2f,
        )

        assertTrue(result.loose)
        assertEquals(listOf(0), result.looseVerticalIndices)
        assertTrue(result.looseHorizontalIndices.isEmpty())
    }

    // 重合线吸附到同一坐标只保留一条，标 dedup；交点列不重复出。
    @Test
    fun `重合线去重只留一条标 dedup`() {
        val result = JoinResult.join(
            verticals = listOf(10.1f, 10.3f),
            horizontals = listOf(20.0f),
            tolerance = 1f,
        )

        assertTrue(result.dedup)
        assertEquals(1, result.joints.size)
        assertEquals(10f, result.joints.first().xPx, 0f)
    }

    // 容差 ≤0 / 非有限钳到默认值并标 clamped。
    @Test
    fun `容差非法钳默认标 clamped`() {
        val result = JoinResult.join(
            verticals = listOf(10.0f),
            horizontals = listOf(20.0f),
            tolerance = -1f,
        )

        assertTrue(result.clamped)
        assertEquals(1, result.joints.size)
    }
}
