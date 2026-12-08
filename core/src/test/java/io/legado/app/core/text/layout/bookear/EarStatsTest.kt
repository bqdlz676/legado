package io.legado.app.core.text.layout.bookear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 书耳统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计与输入一致；附空入账全零、平均量为 null 不抛。
 */
class EarStatsTest {

    @Test
    fun `各标记计数与入账输入一致`() {
        val s1 = EarSpec.of(24f, 48f, 0f, mirror = true, charSizePx = 12f, minCharPx = 10f)
        val s2 = EarSpec.of(0f, 120f, 0f, mirror = false, charSizePx = 14f, minCharPx = 10f)
        val s3 = EarSpec.of(10f, 30f, 0f, mirror = true, charSizePx = 14f, minCharPx = 10f)
        val s4 = EarSpec.of(24f, 20f, 0f, mirror = true, charSizePx = 15f, minCharPx = 10f)
        val s5 = EarSpec.of(24f, 36f, 0f, mirror = true, charSizePx = 12f, minCharPx = 10f)

        val f1 = Fit.fit(s1, "一二三四")
        val f2 = Fit.fit(s2, "x")
        val f3 = Fit.fit(s3, "一二三")
        val f4 = Fit.fit(s4, "甲乙丙丁戊")
        val f5 = Fit.fit(s5, "")

        val m1 = Mirror.mirror(s1, 0)
        val m2 = Mirror.mirror(s2, 1)
        val m3 = Mirror.mirror(s3, 1)
        val m4 = Mirror.mirror(s4, -1)
        val m5 = Mirror.mirror(s5, 2)

        val k1 = LeafMark.leafMark(1, 24f, 12f)
        val k2 = LeafMark.leafMark(10000, 24f, 14f)
        val k3 = LeafMark.leafMark(11, 8f, 14f)
        val k4 = LeafMark.leafMark(20, 40f, 10f)
        val k5 = LeafMark.leafMark(3, 24f, 12f)

        val stats = EarStats()
        stats.record(s1, f1, m1, k1)
        stats.record(s2, f2, m2, k2)
        stats.record(s3, f3, m3, k3)
        stats.record(s4, f4, m4, k4)
        stats.record(s5, f5, m5, k5)
        val snapshot = stats.snapshot()

        assertEquals(5, snapshot.ears)
        assertEquals(1, snapshot.invalidCount)
        assertEquals(1, snapshot.tooTightCount)
        assertEquals(1, snapshot.shrunkCount)
        assertEquals(1, snapshot.truncatedCount)
        assertEquals(1, snapshot.fitsCount)
        assertEquals(1, snapshot.emptyCount)
        assertEquals(1, snapshot.mirroredCount)
        assertEquals(1, snapshot.fixedCount)
        assertEquals(1, snapshot.clampedCount)
        assertEquals(1, snapshot.overCapCount)
        assertEquals(1, snapshot.tooWideCount)
        // 容量：4 + 3 + 2 + 3 = 12，4 条有效（NONE 不计），均值 3。
        val averageCapacity = assertNotNull(snapshot.averageCapacity)
        assertEquals(3.0f, averageCapacity, 0.001f)
        // 字号：12 + 10 + 10 + 12 = 44，4 条有效，均值 11。
        val averageCharSizePx = assertNotNull(snapshot.averageCharSizePx)
        assertEquals(11.0f, averageCharSizePx, 0.001f)
    }

    @Test
    fun `空入账统计全零平均量为 null`() {
        val snapshot = EarStats().snapshot()

        assertEquals(0, snapshot.ears)
        assertEquals(0, snapshot.invalidCount)
        assertEquals(0, snapshot.tooTightCount)
        assertEquals(0, snapshot.shrunkCount)
        assertEquals(0, snapshot.truncatedCount)
        assertEquals(0, snapshot.fitsCount)
        assertEquals(0, snapshot.emptyCount)
        assertEquals(0, snapshot.mirroredCount)
        assertEquals(0, snapshot.fixedCount)
        assertEquals(0, snapshot.clampedCount)
        assertEquals(0, snapshot.overCapCount)
        assertEquals(0, snapshot.tooWideCount)
        assertNull(snapshot.averageCapacity)
        assertNull(snapshot.averageCharSizePx)
    }
}
