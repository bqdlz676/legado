package io.legado.app.ui.book.read.vertical

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 当前页快照缓存：同一页序 / 同一页表内反复取 currentPage，复用缓存快照，
 * 两次结果必须等价（字段值逐字一致），不能因为缓存错位返回别的页。
 */
class VerticalLayoutEngineCacheTest {

    private companion object {
        const val W = 1080
        const val H = 1920
    }

    @Test
    fun repeatedCurrentPageAccessReturnsEquivalentSnapshot() {
        val engine = VerticalLayoutEngine(
            bodySizePx = 36f,
            titleSizePx = 40f,
            metrics = DefaultTypefaceMetrics(),
        )
        engine.layout("城濮之战晋师败楚", W, H)
        val first = engine.currentPage
        val second = engine.currentPage
        assertEquals(first, second)
        assertEquals(first?.pageIndex, second?.pageIndex)
    }
}
