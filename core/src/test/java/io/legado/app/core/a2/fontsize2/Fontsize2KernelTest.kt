package io.legado.app.core.a2.fontsize2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字号阶梯 / 缩放纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：六档就近映射、越界就近钳端档标 clamped、非有限 / 非正判 invalid、
 * 缩放乘积超上下限截断标 capped、统计分桶归集。每条用例标注「改坏哪条生产规则会让它红」。
 */
class Fontsize2KernelTest {

    @Test
    fun `①六档常量齐全且严格递增`() {
        // 红点：档位缺一档或次序乱掉，就近映射基准即错，断言会红。
        assertEquals(listOf(12f, 14f, 16f, 18f, 20f, 24f), Ladder.STEPS)
    }

    @Test
    fun `②区间内命中最近档`() {
        // 红点：最近档选错，断言会红。
        val hit = Ladder.resolve(17f)
        assertFalse(hit.invalid)
        assertFalse(hit.clamped)
        // 依主件 KDoc 与兄弟用例⑤：17 与 16/18 等距并列，取靠前（低）档 16，下标 2。
        assertEquals(16f, hit.step, 0f)
        assertEquals(2, hit.index)
    }

    @Test
    fun `③低于最低档钳到十二并标 clamped`() {
        // 红点：低端未钳回端点档，或 clamped 未置位，断言会红。
        val hit = Ladder.resolve(10f)
        assertTrue(hit.clamped)
        assertFalse(hit.invalid)
        assertEquals(12f, hit.step, 0f)
        assertEquals(0, hit.index)
    }

    @Test
    fun `④高于最高档钳到二十四并标 clamped`() {
        // 红点：高端未钳回端点档，或 clamped 未置位，断言会红。
        val hit = Ladder.resolve(30f)
        assertTrue(hit.clamped)
        assertFalse(hit.invalid)
        assertEquals(24f, hit.step, 0f)
        assertEquals(5, hit.index)
    }

    @Test
    fun `⑤等距并列取靠前档`() {
        // 红点：并列取了靠后档，档位在两档间抖动，断言会红。
        val hit = Ladder.resolve(13f)
        assertEquals(12f, hit.step, 0f)
        assertEquals(0, hit.index)
    }

    @Test
    fun `⑥NaN 判 invalid`() {
        // 红点：非有限值仍去就近落档，断言会红。
        val hit = Ladder.resolve(Float.NaN)
        assertTrue(hit.invalid)
        assertEquals(0f, hit.step, 0f)
        assertEquals(-1, hit.index)
    }

    @Test
    fun `⑦无穷大判 invalid`() {
        // 红点：无穷值被当成高端越界钳档，断言会红。
        val hit = Ladder.resolve(Float.POSITIVE_INFINITY)
        assertTrue(hit.invalid)
    }

    @Test
    fun `⑧零字号判 invalid`() {
        // 红点：零字号仍落最低档，断言会红。
        val hit = Ladder.resolve(0f)
        assertTrue(hit.invalid)
    }

    @Test
    fun `⑨负字号判 invalid`() {
        // 红点：负字号被当成低端越界钳档，断言会红。
        val hit = Ladder.resolve(-3f)
        assertTrue(hit.invalid)
    }

    @Test
    fun `⑩基准乘系数区间内原样返回不 capped`() {
        // 红点：区间内乘积被误标 capped，或 size 被改动，断言会红。
        val s = Scale.scale(16f, 1.0f)
        assertFalse(s.invalid)
        assertFalse(s.capped)
        assertEquals(16f, s.size, 0f)
    }

    @Test
    fun `⑪乘积低于下限截断到十二并标 capped`() {
        // 红点：低端未截断，或 capped 未置位，断言会红。
        val s = Scale.scale(16f, 0.5f)
        assertTrue(s.capped)
        assertFalse(s.invalid)
        assertEquals(Scale.MIN_SIZE, s.size, 0f)
    }

    @Test
    fun `⑫乘积高于上限截断到二十四并标 capped`() {
        // 红点：高端未截断，或 capped 未置位，断言会红。
        val s = Scale.scale(16f, 2.0f)
        assertTrue(s.capped)
        assertFalse(s.invalid)
        assertEquals(Scale.MAX_SIZE, s.size, 0f)
    }

    @Test
    fun `⑬系数为零判 invalid`() {
        // 红点：零系数仍走缩放，断言会红。
        val s = Scale.scale(16f, 0f)
        assertTrue(s.invalid)
        assertEquals(0f, s.size, 0f)
    }

    @Test
    fun `⑭负系数判 invalid`() {
        // 红点：负系数被当成低端 capped，断言会红。
        val s = Scale.scale(16f, -1f)
        assertTrue(s.invalid)
    }

    @Test
    fun `⑮统计分桶归集阶梯与缩放回执`() {
        // 红点：clamped / capped / invalid 串桶，或分布漏记档位，断言会红。
        val recorder = FontSizeStats.Recorder()
        recorder.record(Ladder.resolve(17f))
        recorder.record(Ladder.resolve(10f))
        recorder.record(Scale.scale(16f, 2.0f))
        recorder.record(Scale.scale(16f, 0f))
        recorder.record(Ladder.resolve(Float.NaN))

        val s = recorder.snapshot()
        assertEquals(5, s.applyCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.cappedCount)
        assertEquals(2, s.invalidCount)
        assertEquals(1, s.distribution[16f])
        assertEquals(1, s.distribution[12f])
    }

    @Test
    fun `⑯空记录快照归零且等于 Empty`() {
        // 红点：无记录时桶内留残值，或 Empty 口径与快照不一致，断言会红。
        val s = FontSizeStats.Recorder().snapshot()
        assertEquals(FontSizeStats.Empty, s)
        assertEquals(0, s.applyCount)
        assertTrue(s.distribution.isEmpty())
    }
}
