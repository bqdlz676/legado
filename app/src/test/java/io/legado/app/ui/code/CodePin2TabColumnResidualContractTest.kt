package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 制表列号映射决策表回归 pin2（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：阈值常量沿用既有实现，不新增口径；与既有
 * [TabColumnMapperTest] 的分工：既有件推演制表位推进 / 宽字符量列 / 软换行断行 / 六类拒绝主路径，
 * 本件只钉既有件未钉的默认配置现值、负向配置拒绝、恰达硬上限放行、制表档恰达上限放行、
 * 机器初始空态与拒绝透传、包围附加字符零列、配置类拒绝无触达码点、软换行关闭时可视行等于逻辑行，
 * 逐条回源 TabColumnMapper.kt / TabColumnState.kt 行号。
 */
class CodePin2TabColumnResidualContractTest {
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

    // ---------- 默认配置常量现状（沿用既有实现，不新增口径） ----------

    @Test
    fun `default tab column config pins four eighty true sixteen twelve thousand`() {
        // 被 pin：TabColumnState.kt:45/53/56/64/75/84 六个默认常量
        assertEquals(4, TabColumnConfig.DEFAULT_TAB_WIDTH)
        assertEquals(80, TabColumnConfig.DEFAULT_MAX_COLUMNS)
        assertTrue(TabColumnConfig.DEFAULT_SOFT_WRAP)
        assertEquals(16, TabColumnConfig.DEFAULT_MAX_TAB_WIDTH)
        assertEquals(12_000, TabColumnConfig.DEFAULT_MAX_TEXT_LENGTH)
        assertEquals(12_000, TabColumnConfig.DEFAULT_MAX_VISUAL_LINES)
        // 被 pin：TabColumnState.kt:87-94 default 由上述常量装配
        assertEquals(TabColumnConfig.DEFAULT_TAB_WIDTH, TabColumnConfig.default.tabWidth)
        assertEquals(TabColumnConfig.DEFAULT_MAX_COLUMNS, TabColumnConfig.default.maxColumns)
        assertEquals(TabColumnConfig.DEFAULT_SOFT_WRAP, TabColumnConfig.default.softWrap)
        assertEquals(TabColumnConfig.DEFAULT_MAX_TAB_WIDTH, TabColumnConfig.default.maxTabWidth)
        assertEquals(TabColumnConfig.DEFAULT_MAX_TEXT_LENGTH, TabColumnConfig.default.maxTextLength)
        assertEquals(TabColumnConfig.DEFAULT_MAX_VISUAL_LINES, TabColumnConfig.default.maxVisualLines)
    }

    // ---------- 配置闸：负向取值拒绝 ----------

    @Test
    fun `negative tab width rejected as non positive`() {
        // 被 pin：TabColumnMapper.kt:35-40 tabWidth <= 0 落 TAB_WIDTH_NON_POSITIVE
        val rejected = asRejected(TabColumnMapper.map("a", config(tabWidth = -1)))
        assertEquals(TabColumnRejectReason.TAB_WIDTH_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `negative column limit rejected as non positive`() {
        // 被 pin：TabColumnMapper.kt:41-46 maxColumns <= 0 落 COLUMN_LIMIT_NON_POSITIVE
        val rejected = asRejected(TabColumnMapper.map("a", config(maxColumns = -1)))
        assertEquals(TabColumnRejectReason.COLUMN_LIMIT_NON_POSITIVE, rejected.reason)
    }

    // ---------- 严格不等号边界：恰达硬上限 / 制表档上限放行 ----------

    @Test
    fun `text at exact hard length limit is mapped`() {
        // 被 pin：TabColumnMapper.kt:61 判定为 codePointCount > config.maxTextLength（严格大于，等于上限不拒绝）
        val mapped = asMapped(TabColumnMapper.map("abcd", config(maxTextLength = 4)))
        assertEquals(4, mapped.mapping.cells.size)
    }

    @Test
    fun `tab width equal to max tab width is accepted`() {
        // 被 pin：TabColumnMapper.kt:47 判定为 tabWidth > maxTabWidth（严格大于，等于上限不拒绝）
        val mapped = asMapped(TabColumnMapper.map("\ta", config(tabWidth = 16, maxTabWidth = 16)))
        assertEquals(16, mapped.mapping.cells[0].displayColumn)
        assertEquals(17, mapped.mapping.cells[1].displayColumn)
    }

    // ---------- 状态机：初始空态与拒绝事件透传 ----------

    @Test
    fun `machine initial state is empty mapped table with zero counts`() {
        // 被 pin：TabColumnState.kt:229-239 initial() 坐标表空、最大列 0、可视 / 逻辑行数 0
        val empty = asMapped(TabColumnMachine.initial())
        assertTrue(empty.mapping.cells.isEmpty())
        assertEquals(0, empty.maxColumn)
        assertEquals(0, empty.mapping.visualLineCount)
        assertEquals(0, empty.mapping.logicalLineCount)
    }

    @Test
    fun `map request event propagates rejected state`() {
        // 被 pin：TabColumnState.kt:251 MapRequest 委托 TabColumnMapper.map，拒绝分支原样上抛
        val state = TabColumnMachine.reduce(
            TabColumnMachine.initial(),
            TabColumnEvent.MapRequest("", config()),
        )
        val rejected = asRejected(state)
        assertEquals(TabColumnRejectReason.EMPTY_TEXT, rejected.reason)
    }

    // ---------- 附加字符口径：包围附加字符零列 ----------

    @Test
    fun `enclosing combining mark occupies zero column`() {
        // 被 pin：TabColumnMapper.kt:187-190 ENCLOSING_MARK 记 0 列，贴在前一基字上
        val mapped = asMapped(TabColumnMapper.map("a\u20DDb", config()))
        assertEquals(listOf(0, 0, 1), mapped.mapping.cells.map { it.displayColumn })
    }

    // ---------- 配置类拒绝不带触达码点 ----------

    @Test
    fun `config reject leaves offending code point null`() {
        // 被 pin：TabColumnState.kt:192 offendingCodePoint 无码点定位时为 null
        val rejected = asRejected(TabColumnMapper.map("a", config(maxColumns = 0)))
        assertEquals(TabColumnRejectReason.COLUMN_LIMIT_NON_POSITIVE, rejected.reason)
        assertNull(rejected.offendingCodePoint)
    }

    // ---------- 软换行关闭：可视行数等于逻辑行数 ----------

    @Test
    fun `soft wrap off keeps visual line count equal to logical line count`() {
        // 被 pin：TabColumnMapper.kt:104 softWrap 关闭时不在列上限断行；TabColumnState.kt:120-121 行数汇总
        val mapped = asMapped(
            TabColumnMapper.map("abcde\nf", config(maxColumns = 3, softWrap = false)),
        )
        assertEquals(2, mapped.mapping.visualLineCount)
        assertEquals(2, mapped.mapping.logicalLineCount)
        assertEquals(listOf(0, 1, 2, 3, 4, 0), mapped.mapping.cells.map { it.displayColumn })
    }
}
