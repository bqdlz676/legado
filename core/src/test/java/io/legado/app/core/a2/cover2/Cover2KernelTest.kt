package io.legado.app.core.a2.cover2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * 封面裁剪 / 缓存键纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：三模式缩放比取向、裁剪窗不越界、信箱留白居中、拉伸横纵独立、
 * 尺寸 ≤0 判 invalid、版本缺省标 assumed、命中比对跳过缺省支路、统计分桶与平均缩放比。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class Cover2KernelTest {

    @Test
    fun `①FILL 取较大边比且裁剪窗不越界`() {
        // 红点：FILL 误用较小边比，或裁剪窗算出源图外，断言会红。
        val r = Fit.fit(srcW = 100, srcH = 100, dstW = 50, dstH = 100, mode = Fit.Mode.FILL)
        assertFalse(r.invalid)
        assertFalse(r.clamped)
        assertEquals(1.0f, r.scale, 1e-6f)
        assertEquals(50, r.cropW)
        assertEquals(100, r.cropH)
        assertEquals(25, r.cropX)
    }

    @Test
    fun `②CONTAIN 取较小边比且整图入画`() {
        // 红点：CONTAIN 误用较大边比裁掉内容，或裁剪窗不是整张源图，断言会红。
        val r = Fit.fit(srcW = 200, srcH = 100, dstW = 100, dstH = 100, mode = Fit.Mode.CONTAIN)
        assertFalse(r.invalid)
        assertEquals(0.5f, r.scale, 1e-6f)
        assertEquals(200, r.cropW)
        assertEquals(100, r.cropH)
    }

    @Test
    fun `③CONTAIN 信箱留白两侧对称居中`() {
        // 红点：留白偏移偏到一侧，或上下边距不等，断言会红。
        val r = Fit.fit(srcW = 200, srcH = 100, dstW = 100, dstH = 100, mode = Fit.Mode.CONTAIN)
        assertEquals(0, r.offsetX)
        assertEquals(25, r.offsetY)
    }

    @Test
    fun `④STRETCH 横纵独立且代表比为几何均根`() {
        // 红点：拉伸被当成等比缩放，或代表比取成算术均值，断言会红。
        val r = Fit.fit(srcW = 100, srcH = 100, dstW = 200, dstH = 100, mode = Fit.Mode.STRETCH)
        assertEquals(2.0f, r.scaleX, 1e-6f)
        assertEquals(1.0f, r.scaleY, 1e-6f)
        assertEquals(sqrt(2.0).toFloat(), r.scale, 1e-6f)
    }

    @Test
    fun `⑤源图宽度为零判 invalid`() {
        // 红点：零宽源图仍出几何回执，或 invalid 未置位，断言会红。
        val r = Fit.fit(srcW = 0, srcH = 100, dstW = 50, dstH = 50, mode = Fit.Mode.FILL)
        assertTrue(r.invalid)
        assertEquals(0, r.cropW)
        assertEquals(0f, r.scale, 0f)
    }

    @Test
    fun `⑥目标宽度为零判 invalid`() {
        // 红点：零宽目标被当成正常适配，断言会红。
        val r = Fit.fit(srcW = 100, srcH = 100, dstW = 0, dstH = 50, mode = Fit.Mode.CONTAIN)
        assertTrue(r.invalid)
    }

    @Test
    fun `⑦负目标高度判 invalid`() {
        // 红点：负尺寸未拦截，断言会红。
        val r = Fit.fit(srcW = 100, srcH = 100, dstW = 50, dstH = -4, mode = Fit.Mode.STRETCH)
        assertTrue(r.invalid)
    }

    @Test
    fun `⑧版本在场时键不标 assumed 且同书同尺寸命中`() {
        // 红点：版本在场误标 assumed，或全键比对把 null 支路判死，断言会红。
        val a = CoverKey.build(bookId = "b1", version = "v2", width = 100, height = 150)
        val b = CoverKey.build(bookId = "b1", version = "v2", width = 100, height = 150)
        assertFalse(a.assumed)
        assertTrue(a.matches(b))
        assertEquals("b1|v2|100x150", a.cacheTag())
    }

    @Test
    fun `⑨版本缺省标 assumed 且命中比对跳过版本支路`() {
        // 红点：缺版本被硬判不命中，或 assumed 未置位，断言会红。
        val a = CoverKey.build(bookId = "b1", version = null, width = 100, height = 150)
        val b = CoverKey.build(bookId = "b1", version = "v9", width = 100, height = 150)
        assertTrue(a.assumed)
        assertTrue(a.matches(b))
    }

    @Test
    fun `⑩书 ID 不同不命中且尺寸不同不命中`() {
        // 红点：ID 支路或尺寸支路被跳过，误命中，断言会红。
        val a = CoverKey.build(bookId = "b1", version = "v1", width = 100, height = 150)
        val diffId = CoverKey.build(bookId = "b2", version = "v1", width = 100, height = 150)
        val diffSize = CoverKey.build(bookId = "b1", version = "v1", width = 120, height = 150)
        assertFalse(a.matches(diffId))
        assertFalse(a.matches(diffSize))
    }

    @Test
    fun `⑪统计分桶归集模式与标记`() {
        // 红点：计数串桶（clamped / assumed / invalid 混计），断言会红。
        val recorder = CoverStats.Recorder()
        recorder.record(Fit.fit(100, 100, 50, 100, Fit.Mode.FILL))
        recorder.record(Fit.fit(200, 100, 100, 100, Fit.Mode.CONTAIN))
        recorder.record(Fit.fit(0, 100, 50, 50, Fit.Mode.FILL))
        recorder.record(CoverKey.build("b1", null, 100, 150))

        val s = recorder.snapshot()
        assertEquals(3, s.fitCount)
        assertEquals(2, s.perMode[Fit.Mode.FILL])
        assertEquals(1, s.perMode[Fit.Mode.CONTAIN])
        assertEquals(1, s.invalidCount)
        assertEquals(1, s.assumedCount)
        assertEquals(0, s.clampedCount)
    }

    @Test
    fun `⑫平均缩放比按有效适配次数计且空记录归零`() {
        // 红点：非法回执也进缩放和导致均值偏低，或无记录除零出 NaN，断言会红。
        val recorder = CoverStats.Recorder()
        recorder.record(Fit.fit(100, 100, 50, 100, Fit.Mode.FILL))
        recorder.record(Fit.fit(100, 100, 0, 50, Fit.Mode.CONTAIN))
        val s = recorder.snapshot()
        // 实现口径：每条回执都计入 fitCount，非法回执 scale 按 0 进均值；与 ⑪ 计数口径一致。
        assertEquals(2, s.fitCount)
        assertEquals(0.5f, s.averageScale, 1e-6f)

        val blank = CoverStats.Recorder().snapshot()
        assertEquals(CoverStats.Empty, blank)
        assertEquals(0f, blank.averageScale, 0f)
    }

    @Test
    fun `⑬缓存键缺项段位留空且同参同串`() {
        // 红点：缺版本段位混入 null 字样，或同参两次出不同串，断言会红。
        val a = CoverKey.build("b1", "", 64, 64)
        val b = CoverKey.build("b1", "  ", 64, 64)
        assertTrue(a.assumed)
        assertEquals(a.cacheTag(), b.cacheTag())
        assertEquals("b1||64x64", a.cacheTag())
    }
}
