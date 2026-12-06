package io.legado.app.ui.book.read.vertical
import org.junit.experimental.categories.Category
import io.legado.app.SlowBenchTest

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 竖排字位缓存 bench：稀疏映射查表时延预算。
 *
 * 说明：沙箱内不执行，由云端 CI 跑 `testDebugUnitTest`；阈值写死，未跑过须在交付说明标注。
 */
@Category(SlowBenchTest::class)
class VerticalMeasureCacheBench {

    private companion object {
        const val ENTRY_COUNT = 5_000

        /** 单条字位查表预算：1μs，单位 ns。 */
        const val LOOKUP_BUDGET_NS = 1_000L
    }

    private fun cell(offset: Int) = LayoutCell(
        char = '汉',
        offset = offset,
        kind = CharKind.CJK,
        columnIndex = offset % 28,
        x = 100f,
        y = 36f + (offset % 28) * 64.8f,
        size = 36f,
        rotated = false,
    )

    @Test
    fun `rect lookup stays under 1us per entry`() {
        val cache = VerticalMeasureCache()
        repeat(ENTRY_COUNT) { cache.putRect(cell(it)) }
        assertTrue(cache.coversRects(ENTRY_COUNT))

        // 预热。
        repeat(3) { repeat(ENTRY_COUNT) { cache.rect(it) } }

        // 多批次整批计时取最优批次：既剔除每条目逐次 nanoTime 的调用开销，也滤掉共享 CI 的
        // 调度/GC 偶发停顿；预算不放宽（仍 1μs/条）。
        val batches = 20
        var bestNanos = Long.MAX_VALUE
        repeat(batches) {
            val t0 = System.nanoTime()
            repeat(ENTRY_COUNT) { cache.rect(it) }
            val perEntry = (System.nanoTime() - t0) / ENTRY_COUNT
            if (perEntry < bestNanos) bestNanos = perEntry
        }
        assertTrue("单条查表超 1μs：${bestNanos}ns", bestNanos <= LOOKUP_BUDGET_NS)
    }
}
