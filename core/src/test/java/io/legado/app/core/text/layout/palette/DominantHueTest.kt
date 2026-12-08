package io.legado.app.core.text.layout.palette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DominantHue] 空样本、桶数钳制与权重最大桶平均色单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：空列表返回 null 标 empty；buckets <1 钳默认 12 标 clamped；
 * 主色取成员最多桶的通道平均色。每条用例标注改坏哪条规则会让它红。
 */
class DominantHueTest {

    private val red = Argb.pack(255, 200, 40, 40)
    private val blue = Argb.pack(255, 40, 40, 200)

    /** ④空列表返 null 标 empty：无样本时不得猜一个默认色顶上。 */
    @Test
    fun `空样本返回 null 并标 empty`() {
        val outcome = DominantHue.dominant(emptyList())
        assertNull(outcome.color)
        assertTrue(outcome.empty)
        assertEquals(0, outcome.members)
    }

    /** ⑤buckets <1 钳制标 clamped：桶数非法回落到默认档，仍正常出主色。 */
    @Test
    fun `桶数小于一钳到默认档并标 clamped`() {
        val outcome = DominantHue.dominant(listOf(red, blue), buckets = 0)
        assertTrue(outcome.clamped)
        assertFalse(outcome.empty)
        // 红、蓝分属不同桶，主色桶成员数为 1（members 指命中桶成员，非样本总数）。
        assertEquals(1, outcome.members)
    }

    /** ⑥主色取权重最大桶的平均色：三个红压一个蓝，平均色偏红而非蓝。 */
    @Test
    fun `权重最大桶回桶内平均色`() {
        val outcome = DominantHue.dominant(listOf(red, red, red, blue), buckets = 12)
        assertFalse(outcome.empty)
        val dominant = assertNotNull(outcome.color)
        assertTrue(dominant.red > dominant.green)
        assertTrue(dominant.red > dominant.blue)
        assertEquals(3, outcome.members)
    }

    /** 全灰度样本仍出结果：灰度色相无定义，按入列顺序归桶，不抛异常。 */
    @Test
    fun `灰度样本不抛异常`() {
        val gray = Argb.pack(255, 128, 128, 128)
        val outcome = DominantHue.dominant(listOf(gray, gray))
        assertFalse(outcome.empty)
        assertEquals(2, outcome.members)
    }
}
