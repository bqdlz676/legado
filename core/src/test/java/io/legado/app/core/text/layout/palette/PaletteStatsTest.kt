package io.legado.app.core.text.layout.palette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * [PaletteStats] 四类标记计数、提取色数与对比度均值 / 最低值单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：clamped / empty / neutral / exhausted 分账累计；
 * 对比度样本无记录时均值 / 最低为 null。每条用例标注改坏哪条规则会让它红。
 */
class PaletteStatsTest {

    private companion object {
        /** 浮点比对余量。 */
        const val EPS: Double = 1e-6
    }

    /** 四类标记按来源分账：提取、派生、修正各记各的，不串账。 */
    @Test
    fun `四类标记分账累计`() {
        val stats = PaletteStats()
        stats.recordDominant(empty = true, clamped = false, extracted = 0)
        stats.recordDominant(empty = false, clamped = true, extracted = 5)
        stats.recordDerive(neutral = true)
        stats.recordFix(exhausted = true, clamped = true, ratio = 3.0)

        val snap = stats.snapshot()
        assertEquals(1, snap.emptyCount)
        assertEquals(2, snap.clampedCount)
        assertEquals(1, snap.neutralCount)
        assertEquals(1, snap.exhaustedCount)
        assertEquals(5, snap.extractedColorCount)
    }

    /** 对比度均值与最低值：两条样本 3.0 / 6.0，均值 4.5、最低 3.0。 */
    @Test
    fun `对比度样本取均值与最低`() {
        val stats = PaletteStats()
        stats.recordFix(exhausted = false, clamped = false, ratio = 3.0)
        stats.recordFix(exhausted = false, clamped = false, ratio = 6.0)
        val snap = stats.snapshot()
        assertTrue(abs((snap.averageRatio ?: 0.0) - 4.5) < EPS)
        assertTrue(abs((snap.minRatio ?: 0.0) - 3.0) < EPS)
    }

    /** 无样本时均值 / 最低为 null：不记成 0 误导上层判定。 */
    @Test
    fun `无对比度样本时均值最低为空`() {
        val snap = PaletteStats().snapshot()
        assertNull(snap.averageRatio)
        assertNull(snap.minRatio)
        assertEquals(0, snap.extractedColorCount)
    }
}
