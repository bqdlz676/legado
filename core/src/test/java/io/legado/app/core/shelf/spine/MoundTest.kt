package io.legado.app.core.shelf.spine

import io.legado.app.core.shelf.spine.mound.SpineMoundAnalyzer
import io.legado.app.core.shelf.spine.mound.SpineMoundBook
import io.legado.app.core.shelf.spine.mound.SpineMoundConstants
import io.legado.app.core.shelf.spine.mound.SpineMoundResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SpineMoundAnalyzer] 地形隆起单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：空列表 / 负值闸、平坦区不产伪丘、邻域平滑、采样序列保序、
 * 峰值取最高书、并列按 x 兜底、确定性；每条用例标注「改坏哪条规则会让它红」。浮点带容差 1e-6。
 */
class MoundTest {

    private fun book(id: String, x: Float, height: Float) = SpineMoundBook(id = id, x = x, height = height)

    private fun mounded(result: SpineMoundResult) = result as SpineMoundResult.Mounded

    @Test
    fun `empty book list goes to insufficient data branch`() {
        // 红点：空列表被兜底成空丘 / 空采样壳，分支断言会红。
        val result = SpineMoundAnalyzer.analyze(emptyList())
        assertTrue(result is SpineMoundResult.InsufficientData)
    }

    @Test
    fun `negative spine height goes to insufficient data branch`() {
        // 红点：负脊高被钳成 0 高静默兜底，分支断言会红。
        val result = SpineMoundAnalyzer.analyze(listOf(book("a", 0f, -1f)))
        assertTrue(result is SpineMoundResult.InsufficientData)
    }

    @Test
    fun `single book is flat without a pseudo mound`() {
        // 红点：单本书被隆起成孤丘，平坦态断言会红。
        val result = SpineMoundAnalyzer.analyze(listOf(book("a", 0f, 20f)))
        assertTrue(result is SpineMoundResult.Flat)
    }

    @Test
    fun `flat shelf within delta yields flat result without peak`() {
        // 红点：平坦高差被造出伪丘，分支断言会红。
        val result = SpineMoundAnalyzer.analyze(
            listOf(book("a", 0f, 12f), book("b", 1f, 13f), book("c", 2f, 14f)),
        )
        assertTrue(result is SpineMoundResult.Flat)
    }

    @Test
    fun `relief exactly at flat delta boundary stays flat`() {
        // 红点：阈值边界被当成成丘，边界分支断言会红。
        val result = SpineMoundAnalyzer.analyze(listOf(book("a", 0f, 10f), book("b", 1f, 12f)))
        assertTrue(result is SpineMoundResult.Flat)
        assertEquals(SpineMoundConstants.FLAT_DELTA, 2f, 1e-6f)
    }

    @Test
    fun `pronounced relief produces mounded result with sample count equal to books`() {
        // 红点：成丘判定反了，或采样序列丢条目，态 / 长度断言会红。
        val result = SpineMoundAnalyzer.analyze(
            listOf(book("a", 0f, 12f), book("b", 1f, 30f), book("c", 2f, 12f)),
        )
        assertTrue(result is SpineMoundResult.Mounded)
        val mound = mounded(result)
        assertEquals(3, mound.samples.size)
    }

    @Test
    fun `peak points to the highest original book`() {
        // 红点：峰位被平滑挪到架缘，或取了次高书，峰标识 / 峰高断言会红。
        val result = SpineMoundAnalyzer.analyze(
            listOf(book("a", 0f, 12f), book("b", 1f, 30f), book("c", 2f, 12f)),
        )
        val mound = mounded(result)
        assertEquals("b", mound.peak.bookId)
        assertEquals(30f, mound.peak.peakHeight, 1e-6f)
        assertEquals(1f, mound.peak.centerX, 1e-6f)
    }

    @Test
    fun `tied peak resolves deterministically to smaller x`() {
        // 红点：并列峰值随次序抖动换峰，峰标识断言会红。
        val result = SpineMoundAnalyzer.analyze(
            listOf(book("a", 0f, 30f), book("b", 1f, 12f), book("c", 2f, 30f)),
        )
        val mound = mounded(result)
        assertEquals("a", mound.peak.bookId)
    }

    @Test
    fun `samples carry original x positions back`() {
        // 红点：采样位置被重排或改写，x 序列断言会红。
        val result = SpineMoundAnalyzer.analyze(
            listOf(book("a", 0.5f, 12f), book("b", 1.5f, 30f), book("c", 2.5f, 12f)),
        )
        val mound = mounded(result)
        assertEquals(0.5f, mound.samples[0].x, 1e-6f)
        assertEquals(1.5f, mound.samples[1].x, 1e-6f)
        assertEquals(2.5f, mound.samples[2].x, 1e-6f)
    }

    @Test
    fun `slope smoothing averages neighborhood without edge zero padding`() {
        // 红点：架缘补零把边缘平滑值拉低，或窗口半径错位，平滑值断言会红。
        val result = SpineMoundAnalyzer.analyze(
            listOf(book("a", 0f, 12f), book("b", 1f, 30f), book("c", 2f, 12f)),
        )
        val mound = mounded(result)
        // 中点三点平均：(12+30+12)/3 = 18；边缘两点平均：(12+30)/2 = 21。
        assertEquals(18f, mound.samples[1].smoothedHeight, 1e-6f)
        assertEquals(21f, mound.samples[0].smoothedHeight, 1e-6f)
        assertEquals(21f, mound.samples[2].smoothedHeight, 1e-6f)
    }

    @Test
    fun `relief equals raw max minus min`() {
        // 红点：高差用平滑值或算错上下界，relief 断言会红。
        val result = SpineMoundAnalyzer.analyze(
            listOf(book("a", 0f, 12f), book("b", 1f, 30f), book("c", 2f, 12f)),
        )
        assertEquals(18f, mounded(result).relief, 1e-6f)
    }

    @Test
    fun `highest book in asymmetric ridge is picked as peak`() {
        // 红点：非对称山脊峰位认错，峰标识断言会红。
        val result = SpineMoundAnalyzer.analyze(
            listOf(book("a", 0f, 12f), book("b", 1f, 20f), book("c", 2f, 30f), book("d", 3f, 20f), book("e", 4f, 12f)),
        )
        assertEquals("c", mounded(result).peak.bookId)
    }

    @Test
    fun `same input twice yields identical mound result deterministically`() {
        // 红点：地形推演混入随机 / 次序抖动导致两次结果发散，相等断言会红。
        val input = listOf(book("a", 0f, 12f), book("b", 1f, 30f), book("c", 2f, 12f))
        assertEquals(SpineMoundAnalyzer.analyze(input), SpineMoundAnalyzer.analyze(input))
    }
}
