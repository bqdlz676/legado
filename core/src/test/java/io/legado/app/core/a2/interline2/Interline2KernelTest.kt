package io.legado.app.core.a2.interline2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行距系数 / 联动纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：系数 1.0–2.0 区间钳制标 clamped、非有限 / 非正判 invalid、
 * 行高 = 字号 × 系数、超页标 tooTall 并反解最大可行系数、统计分桶与平均行高不除零。
 */
class Interline2KernelTest {

    @Test
    fun `①区间内系数原样保留`() {
        // 红点：区间内系数被改动，或 clamped 误置 true，断言会红。
        val hit = Ratio.resolve(1.5f)
        assertFalse(hit.invalid)
        assertFalse(hit.clamped)
        assertEquals(1.5f, hit.ratio, 0f)
    }

    @Test
    fun `②低于下限钳到一点零并标 clamped`() {
        // 红点：低端未钳回下限，或 clamped 未置位，断言会红。
        val hit = Ratio.resolve(0.8f)
        assertTrue(hit.clamped)
        assertFalse(hit.invalid)
        assertEquals(Ratio.MIN, hit.ratio, 0f)
    }

    @Test
    fun `③高于上限钳到二点零并标 clamped`() {
        // 红点：高端未钳回上限，或 clamped 未置位，断言会红。
        val hit = Ratio.resolve(2.5f)
        assertTrue(hit.clamped)
        assertFalse(hit.invalid)
        assertEquals(Ratio.MAX, hit.ratio, 0f)
    }

    @Test
    fun `④系数为零判 invalid`() {
        // 红点：零系数仍钳到下限，断言会红。
        val hit = Ratio.resolve(0f)
        assertTrue(hit.invalid)
        assertEquals(0f, hit.ratio, 0f)
    }

    @Test
    fun `⑤负系数判 invalid`() {
        // 红点：负系数被当成低端 clamped，断言会红。
        val hit = Ratio.resolve(-1f)
        assertTrue(hit.invalid)
    }

    @Test
    fun `⑥NaN 系数判 invalid`() {
        // 红点：非有限值仍走区间钳制，断言会红。
        val hit = Ratio.resolve(Float.NaN)
        assertTrue(hit.invalid)
    }

    @Test
    fun `⑦行高等于字号乘系数且未超页`() {
        // 红点：行高算错，或未超页误标 tooTall，断言会红。
        val r = Fit.fit(size = 16f, ratio = 1.5f, pageHeight = 40f)
        assertFalse(r.invalid)
        assertFalse(r.tooTall)
        assertEquals(24f, r.lineHeight, 0f)
        assertEquals(1.5f, r.maxRatio, 0f)
    }

    @Test
    fun `⑧行高超页标 tooTall 并反解最大可行系数`() {
        // 红点：超页未标 tooTall，或最大可行系数未按版心高反解，断言会红。
        val r = Fit.fit(size = 16f, ratio = 2.0f, pageHeight = 24f)
        assertTrue(r.tooTall)
        assertFalse(r.invalid)
        assertEquals(32f, r.lineHeight, 0f)
        assertEquals(24f / 16f, r.maxRatio, 1e-6f)
    }

    @Test
    fun `⑨字号大于版心时最大可行系数小于一仍如实带回`() {
        // 红点：maxRatio 被抬到下限或丢成零，断言会红。
        val r = Fit.fit(size = 30f, ratio = 1.0f, pageHeight = 24f)
        assertTrue(r.tooTall)
        assertEquals(24f / 30f, r.maxRatio, 1e-6f)
        assertTrue(r.maxRatio < 1f)
    }

    @Test
    fun `⑩字号为零判 invalid`() {
        // 红点：零字号仍算行高，断言会红。
        val r = Fit.fit(size = 0f, ratio = 1.5f, pageHeight = 40f)
        assertTrue(r.invalid)
        assertEquals(0f, r.lineHeight, 0f)
    }

    @Test
    fun `⑪版心高为零判 invalid`() {
        // 红点：零版心仍判未超页，断言会红。
        val r = Fit.fit(size = 16f, ratio = 1.5f, pageHeight = 0f)
        assertTrue(r.invalid)
    }

    @Test
    fun `⑫统计分桶并按有效联动求平均行高`() {
        // 红点：clamped / tooTall / invalid 串桶，或均值把 invalid 摊进分母，断言会红。
        val recorder = InterlineStats.Recorder()
        recorder.record(Ratio.resolve(0.8f))
        recorder.record(Ratio.resolve(1.5f))
        recorder.record(Fit.fit(size = 16f, ratio = 2.0f, pageHeight = 24f))
        recorder.record(Fit.fit(size = 16f, ratio = 1.5f, pageHeight = 40f))
        recorder.record(Fit.fit(size = 0f, ratio = 1.5f, pageHeight = 40f))
        recorder.record(Ratio.resolve(-1f))

        val s = recorder.snapshot()
        assertEquals(6, s.computeCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.tooTallCount)
        assertEquals(2, s.invalidCount)
        assertEquals((32f + 24f) / 2.0, s.avgLineHeight, 1e-6)
    }

    @Test
    fun `⑬空记录快照归零且等于 Empty`() {
        // 红点：无记录时均值留残值，或 Empty 口径与快照不一致，断言会红。
        val s = InterlineStats.Recorder().snapshot()
        assertEquals(InterlineStats.Empty, s)
        assertEquals(0, s.computeCount)
        assertEquals(0.0, s.avgLineHeight, 0.0)
    }
}
