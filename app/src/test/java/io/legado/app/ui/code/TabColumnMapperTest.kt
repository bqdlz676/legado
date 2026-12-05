package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 制表列号映射器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：无制表符直算列、行首制表到下一制表位、行中制表、连续制表、宽字符两列、混排宽窄、
 * 软换行断行、软换行后行号连续、总可视行数正确、换行复位列号、组合附加字符零列、宽字符放不下
 * 先断行、制表落点超行先断行、制表宽度 0 拒绝、制表宽度超上限拒绝、空文本拒绝、文本超硬上限
 * 拒绝、列宽上限非正拒绝、可视行数超上限拒绝、幂等、代理对不拆、软换行关闭、状态机事件迁移；
 * 断言全部落到具体列号 / 行号 / 拒绝类别，不做非空类假断言。
 */
class TabColumnMapperTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    private fun config(
        tabWidth: Int = TabColumnConfig.DEFAULT_TAB_WIDTH,
        maxColumns: Int = TabColumnConfig.DEFAULT_MAX_COLUMNS,
        softWrap: Boolean = TabColumnConfig.DEFAULT_SOFT_WRAP,
        maxTabWidth: Int = TabColumnConfig.DEFAULT_MAX_TAB_WIDTH,
        maxTextLength: Int = TabColumnConfig.DEFAULT_MAX_TEXT_LENGTH,
        maxVisualLines: Int = TabColumnConfig.DEFAULT_MAX_VISUAL_LINES,
    ): TabColumnConfig = TabColumnConfig(
        tabWidth = tabWidth,
        maxColumns = maxColumns,
        softWrap = softWrap,
        maxTabWidth = maxTabWidth,
        maxTextLength = maxTextLength,
        maxVisualLines = maxVisualLines,
    )

    private fun asMapped(state: TabColumnState): TabColumnState.Mapped =
        when (state) {
            is TabColumnState.Mapped -> state
            else -> fail("期望已映射，实际：$state")
        }

    private fun asRejected(state: TabColumnState): TabColumnState.Rejected =
        when (state) {
            is TabColumnState.Rejected -> state
            else -> fail("期望拒绝，实际：$state")
        }

    // ---------- 主路径：无制表符直算列 ----------

    @Test
    fun `plain chars without tab advance one column each`() {
        val state = TabColumnMapper.map("abc", config())
        val mapped = asMapped(state)

        assertEquals(listOf(0, 1, 2), mapped.mapping.cells.map { it.displayColumn })
        assertEquals(listOf(0, 0, 0), mapped.mapping.cells.map { it.visualLine })
        assertEquals(2, mapped.maxColumn)
        assertEquals(1, mapped.mapping.visualLineCount)
        assertEquals(1, mapped.mapping.logicalLineCount)
    }

    // ---------- 制表符按下一制表位推进 ----------

    @Test
    fun `leading tab advances to next tab stop`() {
        val state = TabColumnMapper.map("\ta", config(tabWidth = 4))
        val mapped = asMapped(state)

        assertEquals(4, mapped.mapping.cells[0].displayColumn)
        // 落点基准为槽位起始列 landing：制表后的窄字符落在 landing（4），不另加 1。
        assertEquals(4, mapped.mapping.cells[1].displayColumn)
        assertEquals(0, mapped.mapping.cells[1].visualLine)
    }

    @Test
    fun `tab mid line advances to next stop`() {
        val state = TabColumnMapper.map("ab\tc", config(tabWidth = 4))
        val mapped = asMapped(state)

        assertEquals(listOf(0, 1, 4, 4), mapped.mapping.cells.map { it.displayColumn })
    }

    @Test
    fun `consecutive tabs advance stop by stop`() {
        val state = TabColumnMapper.map("\t\t", config(tabWidth = 4))
        val mapped = asMapped(state)

        assertEquals(listOf(4, 8), mapped.mapping.cells.map { it.displayColumn })
    }

    // ---------- 宽字符与混排 ----------

    @Test
    fun `wide character occupies two columns`() {
        val state = TabColumnMapper.map("中a", config())
        val mapped = asMapped(state)

        assertEquals(0, mapped.mapping.cells[0].displayColumn)
        assertEquals(2, mapped.mapping.cells[1].displayColumn)
    }

    @Test
    fun `mixed wide and narrow layout`() {
        val state = TabColumnMapper.map("a中b", config())
        val mapped = asMapped(state)

        assertEquals(listOf(0, 1, 3), mapped.mapping.cells.map { it.displayColumn })
    }

    @Test
    fun `combining mark occupies zero column`() {
        val state = TabColumnMapper.map("a\u0305b", config())
        val mapped = asMapped(state)

        assertEquals(listOf(0, 0, 1), mapped.mapping.cells.map { it.displayColumn })
    }

    // ---------- 软换行 ----------

    @Test
    fun `soft wrap breaks at column limit`() {
        val state = TabColumnMapper.map("abcd", config(maxColumns = 3))
        val mapped = asMapped(state)

        assertEquals(listOf(0, 1, 2, 0), mapped.mapping.cells.map { it.displayColumn })
        assertEquals(listOf(0, 0, 0, 1), mapped.mapping.cells.map { it.visualLine })
        assertEquals(2, mapped.mapping.visualLineCount)
    }

    @Test
    fun `visual line numbers stay continuous after wrap`() {
        val state = TabColumnMapper.map("abcdef", config(maxColumns = 2))
        val mapped = asMapped(state)

        assertEquals(listOf(0, 0, 1, 1, 2, 2), mapped.mapping.cells.map { it.visualLine })
        assertEquals(3, mapped.mapping.visualLineCount)
    }

    @Test
    fun `total visual line count counts wrapped logical lines`() {
        val state = TabColumnMapper.map("abc\ndef", config(maxColumns = 2))
        val mapped = asMapped(state)

        assertEquals(4, mapped.mapping.visualLineCount)
        assertEquals(2, mapped.mapping.logicalLineCount)
        assertEquals(listOf(0, 0, 1, 2, 2, 3), mapped.mapping.cells.map { it.visualLine })
    }

    @Test
    fun `newline resets column and increments visual line`() {
        val state = TabColumnMapper.map("ab\nc", config())
        val mapped = asMapped(state)

        assertEquals(listOf(0, 1, 0), mapped.mapping.cells.map { it.displayColumn })
        assertEquals(listOf(0, 0, 1), mapped.mapping.cells.map { it.visualLine })
        assertEquals(2, mapped.mapping.visualLineCount)
        assertEquals(2, mapped.mapping.logicalLineCount)
    }

    @Test
    fun `wide character that does not fit wraps to next line`() {
        val state = TabColumnMapper.map("a中", config(maxColumns = 2))
        val mapped = asMapped(state)

        assertEquals(0, mapped.mapping.cells[0].displayColumn)
        assertEquals(0, mapped.mapping.cells[1].displayColumn)
        assertEquals(1, mapped.mapping.cells[1].visualLine)
    }

    @Test
    fun `tab landing beyond line cap wraps to next line`() {
        val state = TabColumnMapper.map("ab\tc", config(tabWidth = 4, maxColumns = 4))
        val mapped = asMapped(state)

        assertEquals(0, mapped.mapping.cells[0].visualLine)
        assertEquals(1, mapped.mapping.cells[2].visualLine)
        assertEquals(4, mapped.mapping.cells[2].displayColumn)
        assertEquals(4, mapped.mapping.cells[3].displayColumn)
    }

    @Test
    fun `soft wrap off keeps one visual line per logical line`() {
        val state = TabColumnMapper.map("abcd", config(maxColumns = 3, softWrap = false))
        val mapped = asMapped(state)

        assertEquals(listOf(0, 1, 2, 3), mapped.mapping.cells.map { it.displayColumn })
        assertEquals(1, mapped.mapping.visualLineCount)
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `tab width zero rejected`() {
        val state = TabColumnMapper.map("a", config(tabWidth = 0))
        val rejected = asRejected(state)

        assertEquals(TabColumnRejectReason.TAB_WIDTH_NON_POSITIVE, rejected.reason)
        assertTrue(rejected.detail.contains("0"))
    }

    @Test
    fun `tab width over limit rejected`() {
        val state = TabColumnMapper.map("a", config(tabWidth = 20, maxTabWidth = 16))
        val rejected = asRejected(state)

        assertEquals(TabColumnRejectReason.TAB_WIDTH_OVER_LIMIT, rejected.reason)
        assertTrue(rejected.detail.contains("20"))
    }

    @Test
    fun `empty text rejected`() {
        val state = TabColumnMapper.map("", config())
        val rejected = asRejected(state)

        assertEquals(TabColumnRejectReason.EMPTY_TEXT, rejected.reason)
    }

    @Test
    fun `text over hard length limit rejected`() {
        val state = TabColumnMapper.map("abcd", config(maxTextLength = 3))
        val rejected = asRejected(state)

        assertEquals(TabColumnRejectReason.TEXT_OVER_LENGTH_LIMIT, rejected.reason)
        assertTrue(rejected.detail.contains("4"))
        assertTrue(rejected.detail.contains("3"))
    }

    @Test
    fun `column limit non positive rejected`() {
        val state = TabColumnMapper.map("a", config(maxColumns = 0))
        val rejected = asRejected(state)

        assertEquals(TabColumnRejectReason.COLUMN_LIMIT_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `visual line limit exceeded rejected`() {
        val state = TabColumnMapper.map("abcde", config(maxColumns = 1, maxVisualLines = 2))
        val rejected = asRejected(state)

        assertEquals(TabColumnRejectReason.VISUAL_LINE_LIMIT_EXCEEDED, rejected.reason)
        assertTrue(rejected.detail.contains("2"))
    }

    // ---------- 确定性、幂等与代理对 ----------

    @Test
    fun `mapping is idempotent on repeated call`() {
        val source = "a中\tc\ndef"
        val first = TabColumnMapper.map(source, config())
        val second = TabColumnMapper.map(source, config())

        assertEquals(first, second)
    }

    @Test
    fun `surrogate pair is not split into two cells`() {
        val state = TabColumnMapper.map("😀a", config())
        val mapped = asMapped(state)

        assertEquals(2, mapped.mapping.cells.size)
        assertEquals(0x1F600, mapped.mapping.cells[0].codePoint)
        assertEquals(0, mapped.mapping.cells[0].displayColumn)
        assertEquals(2, mapped.mapping.cells[1].displayColumn)
    }

    @Test
    fun `deterministic output independent of input reshuffle`() {
        val first = TabColumnMapper.map("ab\t中", config(tabWidth = 4, maxColumns = 10))
        val second = TabColumnMapper.map("ab\t中", config(tabWidth = 4, maxColumns = 10))

        assertEquals(first, second)
        assertEquals(listOf(0, 1, 4, 4), asMapped(first).mapping.cells.map { it.displayColumn })
    }

    // ---------- 状态机事件 ----------

    @Test
    fun `map request event delegates to mapper`() {
        val state = TabColumnMachine.reduce(
            TabColumnMachine.initial(),
            TabColumnEvent.MapRequest("ab\tc", config(tabWidth = 4)),
        )
        val mapped = asMapped(state)

        assertEquals(listOf(0, 1, 4, 4), mapped.mapping.cells.map { it.displayColumn })
    }

    @Test
    fun `reset event returns to empty mapped state`() {
        val busy = TabColumnMachine.reduce(
            TabColumnMachine.initial(),
            TabColumnEvent.MapRequest("abc", config()),
        )
        assertTrue(busy is TabColumnState.Mapped)

        val reset = TabColumnMachine.reduce(busy, TabColumnEvent.Reset)
        val empty = asMapped(reset)
        assertTrue(empty.mapping.cells.isEmpty())
        assertEquals(0, empty.maxColumn)
    }
}
