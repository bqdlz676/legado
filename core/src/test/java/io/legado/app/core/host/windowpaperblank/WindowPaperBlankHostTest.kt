package io.legado.app.core.host.windowpaperblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// 空态兜底包测试：六种脏入参各一类、合法直通、归一安全值、幂等与空态统计。
// 只用 JUnit4 断言；任何用例都不允许出现 null 或异常逃逸。

class WindowPaperBlankHostTest {

    private fun host() = WindowPaperBlankHost()

    @Test
    fun `横向格数为零判空格格并归一为一`() {
        val verdict = host().probe(WindowPaperBlankInput(100.0, 100.0, 0, 4))
        assertEquals(WindowPaperBlankKind.EMPTY_GRID, verdict.kind)
        assertEquals(1, verdict.normalizedCols)
    }

    @Test
    fun `纵向格数为零判空格格并归一为一`() {
        val verdict = host().probe(WindowPaperBlankInput(100.0, 100.0, 4, 0))
        assertEquals(WindowPaperBlankKind.EMPTY_GRID, verdict.kind)
        assertEquals(1, verdict.normalizedRows)
    }

    @Test
    fun `宽为零判零宽并抬到尺寸下限`() {
        val verdict = host().probe(WindowPaperBlankInput(0.0, 100.0, 4, 4))
        assertEquals(WindowPaperBlankKind.ZERO_WIDTH, verdict.kind)
        assertEquals(WindowPaperBlankConstants.MIN_CM, verdict.normalizedWidthCm, 1.0e-12)
    }

    @Test
    fun `高为零判零宽并抬到尺寸下限`() {
        val verdict = host().probe(WindowPaperBlankInput(100.0, 0.0, 4, 4))
        assertEquals(WindowPaperBlankKind.ZERO_WIDTH, verdict.kind)
        assertEquals(WindowPaperBlankConstants.MIN_CM, verdict.normalizedHeightCm, 1.0e-12)
    }

    @Test
    fun `负横向格数判负格数并归一为一`() {
        val verdict = host().probe(WindowPaperBlankInput(100.0, 100.0, -3, 4))
        assertEquals(WindowPaperBlankKind.NEGATIVE_COLS, verdict.kind)
        assertEquals(1, verdict.normalizedCols)
    }

    @Test
    fun `负纵向格数判负格数并归一为一`() {
        val verdict = host().probe(WindowPaperBlankInput(100.0, 100.0, 4, -2))
        assertEquals(WindowPaperBlankKind.NEGATIVE_COLS, verdict.kind)
        assertEquals(1, verdict.normalizedRows)
    }

    @Test
    fun `宽高全 NaN 判全 NaN 并取默认值`() {
        val verdict = host().probe(
            WindowPaperBlankInput(Double.NaN, Double.NaN, 4, 4)
        )
        assertEquals(WindowPaperBlankKind.ALL_NAN, verdict.kind)
        assertEquals(WindowPaperBlankConstants.DEFAULT_CM, verdict.normalizedWidthCm, 1.0e-12)
        assertEquals(WindowPaperBlankConstants.DEFAULT_COUNT, verdict.normalizedCols)
    }

    @Test
    fun `单维 NaN 同样按全 NaN 兜底`() {
        val verdict = host().probe(
            WindowPaperBlankInput(Double.NaN, 100.0, 4, 4)
        )
        assertEquals(WindowPaperBlankKind.ALL_NAN, verdict.kind)
        assertTrue(verdict.handled)
    }

    @Test
    fun `超上限尺寸判极巨并截断到上限`() {
        val verdict = host().probe(WindowPaperBlankInput(2.0e5, 100.0, 4, 4))
        assertEquals(WindowPaperBlankKind.HUGE, verdict.kind)
        assertEquals(WindowPaperBlankConstants.MAX_CM, verdict.normalizedWidthCm, 1.0e-12)
    }

    @Test
    fun `超上限格数判极巨并截断到格数上限`() {
        val verdict = host().probe(
            WindowPaperBlankInput(100.0, 100.0, 2_000_000, 4)
        )
        assertEquals(WindowPaperBlankKind.HUGE, verdict.kind)
        assertEquals(WindowPaperBlankConstants.MAX_COUNT, verdict.normalizedCols)
    }

    @Test
    fun `低于下限尺寸判极微并抬到下限`() {
        val verdict = host().probe(WindowPaperBlankInput(1.0e-4, 100.0, 4, 4))
        assertEquals(WindowPaperBlankKind.TINY, verdict.kind)
        assertEquals(WindowPaperBlankConstants.MIN_CM, verdict.normalizedWidthCm, 1.0e-12)
    }

    @Test
    fun `合法输入判正常并直通保留`() {
        val verdict = host().probe(WindowPaperBlankInput(120.0, 90.0, 6, 5))
        assertEquals(WindowPaperBlankKind.CLEAN, verdict.kind)
        assertEquals(120.0, verdict.normalizedWidthCm, 1.0e-12)
        assertEquals(6, verdict.normalizedCols)
    }

    @Test
    fun `六种脏输入结果对象均非空`() {
        val inputs = listOf(
            WindowPaperBlankInput(100.0, 100.0, 0, 4),
            WindowPaperBlankInput(0.0, 100.0, 4, 4),
            WindowPaperBlankInput(100.0, 100.0, -3, 4),
            WindowPaperBlankInput(Double.NaN, Double.NaN, 4, 4),
            WindowPaperBlankInput(2.0e5, 100.0, 4, 4),
            WindowPaperBlankInput(1.0e-4, 100.0, 4, 4)
        )
        inputs.forEach { input ->
            assertNotNull(host().probe(input))
        }
    }

    @Test
    fun `同一输入复算结果幂等一致`() {
        val h = host()
        val input = WindowPaperBlankInput(2.0e5, 1.0e-4, 0, -2)
        assertEquals(h.probe(input), h.probe(input))
    }

    @Test
    fun `复位回到空态`() {
        val h = host()
        h.act(WindowPaperBlankAction.Probe(WindowPaperBlankInput(0.0, 100.0, 4, 4)))
        val afterReset = h.act(WindowPaperBlankAction.Reset)
        assertTrue(afterReset is WindowPaperBlankState.Idle)
    }

    @Test
    fun `空态统计快照等于基准空值`() {
        val recorder = WindowPaperBlankStatsRecorder()
        assertEquals(WindowPaperBlankStats.Empty, recorder.snapshot())
    }

    @Test
    fun `统计按类别分列并算脏输入数`() {
        val recorder = WindowPaperBlankStatsRecorder()
        val h = host()
        listOf(
            WindowPaperBlankInput(120.0, 90.0, 6, 5),
            WindowPaperBlankInput(0.0, 100.0, 4, 4),
            WindowPaperBlankInput(100.0, 100.0, -3, 4),
            WindowPaperBlankInput(2.0e5, 100.0, 4, 4)
        ).forEach { recorder.recordVerdict(h.probe(it)) }
        val stats = recorder.snapshot()
        assertEquals(4, stats.totalProbed)
        assertEquals(1, stats.clean)
        assertEquals(1, stats.zeroWidth)
        assertEquals(1, stats.negativeCols)
        assertEquals(1, stats.huge)
        assertEquals(3, stats.dirtyCount())
    }

    @Test
    fun `注记文案含类别名与清洗尺寸`() {
        val h = host()
        val verdict = h.probe(WindowPaperBlankInput(0.0, 100.0, 4, 4))
        val text = h.describe(verdict)
        assertTrue(text.contains("零宽"))
        assertTrue(text.contains("1.0E-3") || text.contains("0.001"))
    }

    // 主路径：尺寸 1e-3、格数 1 压下限等号，不判极微/空格格，合法直通。
    @Test
    fun `lower bound equal input clean`() {
        val verdict = host().probe(
            WindowPaperBlankInput(
                WindowPaperBlankConstants.MIN_CM,
                WindowPaperBlankConstants.MIN_CM,
                WindowPaperBlankConstants.MIN_COUNT,
                WindowPaperBlankConstants.MIN_COUNT
            )
        )
        assertEquals(WindowPaperBlankKind.CLEAN, verdict.kind)
    }

    // 边界：尺寸 1e5、格数 1e6 压上限等号，不判极巨，合法直通。
    @Test
    fun `upper bound equal input clean`() {
        val verdict = host().probe(
            WindowPaperBlankInput(
                WindowPaperBlankConstants.MAX_CM,
                WindowPaperBlankConstants.MAX_CM,
                WindowPaperBlankConstants.MAX_COUNT,
                WindowPaperBlankConstants.MAX_COUNT
            )
        )
        assertEquals(WindowPaperBlankKind.CLEAN, verdict.kind)
    }
}
