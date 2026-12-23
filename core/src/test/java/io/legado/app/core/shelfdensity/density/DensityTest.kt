package io.legado.app.core.shelfdensity.density

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DensityAnalyzer] 书架密度单测（纯 JVM，只用 org.junit，不引 Android / ui / 系统钟类型）。
 *
 * 断言回源生产件 KDoc 口径：条宽闸、非法窄脊剔除、单位宽度折算、三档判定、过密色带、
 * 稀疏留白、溢出钳 0、批量次序与确定性；每条用例标注「改坏哪条规则会让它红」。浮点容差 1e-6。
 */
class DensityTest {

    private fun spine(id: String, widthPx: Int) = DensitySpine(id = id, widthPx = widthPx)

    private fun computed(result: DensityResult) = result as DensityResult.Computed

    @Test
    fun `strip width below minimum goes to insufficient data branch`() {
        // 红点：条宽未就绪被做除法兜底，分支断言会红。
        val result = DensityAnalyzer.compute(listOf(spine("a", 20)), stripWidthPx = 0)
        assertTrue(result is DensityResult.InsufficientData)
    }

    @Test
    fun `negative strip width goes to insufficient data branch`() {
        // 红点：负条宽被钳成 0 静默兜底，分支断言会红。
        val result = DensityAnalyzer.compute(listOf(spine("a", 20)), stripWidthPx = -5)
        assertTrue(result is DensityResult.InsufficientData)
    }

    @Test
    fun `middle density strip lands in normal tier`() {
        // 红点：密度折算或分档阈值错位，档位 / 密度断言会红。
        val spines = List(30) { spine("s$it", 20) }
        val row = computed(DensityAnalyzer.compute(spines, stripWidthPx = 1000)).row
        assertEquals(DensityTier.NORMAL, row.tier)
        assertEquals(3.0f, row.spinesPerUnit, DensityConstants.DENSITY_EPS)
    }

    @Test
    fun `over dense strip downgrades to color band`() {
        // 红点：过密未出色带，或段数 / 总宽取错，色带断言会红。
        val spines = List(80) { spine("s$it", 5) }
        val row = computed(DensityAnalyzer.compute(spines, stripWidthPx = 1000)).row
        assertEquals(DensityTier.CROWDED, row.tier)
        assertTrue(row.band != null)
        assertEquals(80, row.band!!.segmentCount)
        assertEquals(400, row.band!!.totalWidthPx)
    }

    @Test
    fun `sparse strip keeps gap and no band`() {
        // 红点：稀疏档残留色带或留白余量算错，档位 / 留白断言会红。
        val spines = List(5) { spine("s$it", 40) }
        val row = computed(DensityAnalyzer.compute(spines, stripWidthPx = 1000)).row
        assertEquals(DensityTier.SPARSE, row.tier)
        assertNull(row.band)
        assertEquals(800, row.reservedGapPx)
    }

    @Test
    fun `illegal narrow spines are dropped from count and occupied width`() {
        // 红点：宽度 ≤0 的脊混入计数或占宽合计，计数 / 占宽断言会红。
        val spines = listOf(spine("bad0", 0), spine("bad1", -3), spine("good", 20))
        val row = computed(DensityAnalyzer.compute(spines, stripWidthPx = 500)).row
        assertEquals(1, row.spineCount)
        assertEquals(20, row.occupiedWidthPx)
        val report = DensityAnalyzer.computeAll(listOf(DensityStrip(spines, 500)))
        assertEquals(2, report.droppedCount)
    }

    @Test
    fun `overflow occupied width clamps reserved gap to zero`() {
        // 红点：占宽超条宽留下负留白，留白钳制断言会红。
        val spines = List(10) { spine("s$it", 200) }
        val row = computed(DensityAnalyzer.compute(spines, stripWidthPx = 500)).row
        assertEquals(0, row.reservedGapPx)
    }

    @Test
    fun `empty spine list falls into sparse tier with full strip gap`() {
        // 红点：空条抛空或留零留白，档位 / 留白断言会红。
        val row = computed(DensityAnalyzer.compute(emptyList(), stripWidthPx = 400)).row
        assertEquals(DensityTier.SPARSE, row.tier)
        assertEquals(400, row.reservedGapPx)
    }

    @Test
    fun `computeAll keeps valid strip order and skips invalid strip`() {
        // 红点：非法条半成品混入报告或次序被打乱，行数 / 次序断言会红。
        val strips = listOf(
            DensityStrip(List(30) { spine("a$it", 20) }, stripWidthPx = 1000),
            DensityStrip(List(5) { spine("b$it", 40) }, stripWidthPx = 0),
            DensityStrip(List(30) { spine("c$it", 20) }, stripWidthPx = 1000),
        )
        val report = DensityAnalyzer.computeAll(strips)
        assertEquals(2, report.rows.size)
        assertEquals(DensityTier.NORMAL, report.rows[0].tier)
        assertEquals(DensityTier.NORMAL, report.rows[1].tier)
    }

    @Test
    fun `same input twice yields identical row deterministically`() {
        // 红点：密度混入随机 / 时间抖动导致两次结果发散，相等断言会红。
        val spines = List(12) { spine("s$it", 30) }
        val first = DensityAnalyzer.compute(spines, stripWidthPx = 600)
        val second = DensityAnalyzer.compute(spines, stripWidthPx = 600)
        assertEquals(first, second)
    }
}
