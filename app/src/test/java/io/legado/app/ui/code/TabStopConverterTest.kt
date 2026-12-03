package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 制表位宽度 × 缩进层级换算器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：层级 0 列位 0、层级 × 制表宽落档、单 Tab 前缀硬风格、空前缀空风格、空格前缀软风格、
 * 下一制表位取整（含整除点跳档）、超列上限夹取且保留原始列位、同请求幂等；制表宽非正、
 * 制表宽超上限、列位上限非正、层级上限非法、层级为负、层级超上限、混用空格与制表符、
 * 多制表符拒绝及触发下标；状态机初始态 / 换算事件迁移 / 复位；默认常量锚点。断言全部落到
 * 具体列位 / 层级 / 拒绝类别 / 下标，不做非空类假断言。
 */
class TabStopConverterTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    private fun config(
        tabWidth: Int = TabStopConfig.DEFAULT_TAB_WIDTH,
        maxColumns: Int = TabStopConfig.DEFAULT_MAX_COLUMNS,
        maxLevel: Int = TabStopConfig.DEFAULT_MAX_LEVEL,
        maxTabWidth: Int = TabStopConfig.DEFAULT_MAX_TAB_WIDTH,
    ): TabStopConfig = TabStopConfig(
        tabWidth = tabWidth,
        maxColumns = maxColumns,
        maxLevel = maxLevel,
        maxTabWidth = maxTabWidth,
    )

    private fun request(
        level: Int,
        prefix: String,
        config: TabStopConfig = config(),
    ): TabStopRequest = TabStopRequest(
        indentLevel = level,
        leadingPrefix = prefix,
        config = config,
    )

    private fun asResolved(state: TabStopState): TabStopState.Resolved =
        when (state) {
            is TabStopState.Resolved -> state
            else -> fail("期望已换算，实际：$state")
        }

    private fun asRejected(state: TabStopState): TabStopState.Rejected =
        when (state) {
            is TabStopState.Rejected -> state
            else -> fail("期望拒绝，实际：$state")
        }

    // ---------- 主路径：层级到列位正算 ----------

    @Test
    fun `level zero resolves to column zero`() {
        val state = TabStopConverter.resolve(request(level = 0, prefix = ""))
        val resolved = asResolved(state)

        assertEquals(0, resolved.indentLevel)
        assertEquals(0, resolved.rawColumn)
        assertEquals(0, resolved.column)
        assertEquals(false, resolved.clamped)
        assertEquals(TabStopPrefixStyle.EMPTY, resolved.prefixStyle)
    }

    @Test
    fun `level multiplied by tab width lands on tab stop`() {
        val state = TabStopConverter.resolve(request(level = 2, prefix = "        "))
        val resolved = asResolved(state)

        assertEquals(2, resolved.indentLevel)
        assertEquals(8, resolved.rawColumn)
        assertEquals(8, resolved.column)
        assertEquals(false, resolved.clamped)
        assertEquals(TabStopPrefixStyle.SOFT_SPACES, resolved.prefixStyle)
    }

    @Test
    fun `single tab prefix resolves hard tab style`() {
        val state = TabStopConverter.resolve(request(level = 1, prefix = "\t"))
        val resolved = asResolved(state)

        assertEquals(1, resolved.indentLevel)
        assertEquals(4, resolved.column)
        assertEquals(TabStopPrefixStyle.HARD_TAB, resolved.prefixStyle)
    }

    @Test
    fun `empty prefix resolves empty style`() {
        val state = TabStopConverter.resolve(request(level = 1, prefix = ""))
        val resolved = asResolved(state)

        assertEquals(TabStopPrefixStyle.EMPTY, resolved.prefixStyle)
        assertEquals(4, resolved.column)
    }

    @Test
    fun `soft spaces prefix resolves soft spaces style`() {
        val state = TabStopConverter.resolve(request(level = 1, prefix = "    "))
        val resolved = asResolved(state)

        assertEquals(TabStopPrefixStyle.SOFT_SPACES, resolved.prefixStyle)
        assertEquals(4, resolved.column)
    }

    @Test
    fun `stopAfter rounds to next multiple above current column`() {
        assertEquals(4, TabStopConverter.stopAfter(currentColumn = 3, tabWidth = 4))
        assertEquals(8, TabStopConverter.stopAfter(currentColumn = 5, tabWidth = 4))
    }

    @Test
    fun `stopAfter at exact multiple advances to next stop`() {
        assertEquals(8, TabStopConverter.stopAfter(currentColumn = 4, tabWidth = 4))
        assertEquals(4, TabStopConverter.stopAfter(currentColumn = 0, tabWidth = 4))
    }

    @Test
    fun `column over limit clamps and keeps raw value`() {
        val state = TabStopConverter.resolve(request(level = 21, prefix = ""))
        val resolved = asResolved(state)

        assertEquals(84, resolved.rawColumn)
        assertEquals(80, resolved.column)
        assertEquals(true, resolved.clamped)
    }

    @Test
    fun `same request resolves identically on repeated calls`() {
        val first = TabStopConverter.resolve(request(level = 3, prefix = "            "))
        val second = TabStopConverter.resolve(request(level = 3, prefix = "            "))

        assertEquals(first, second)
        assertEquals(12, asResolved(second).column)
    }

    // ---------- 拒绝分支：配置与层级边界 ----------

    @Test
    fun `tab width non positive is rejected`() {
        val state = TabStopConverter.resolve(
            request(level = 1, prefix = "", config = config(tabWidth = 0)),
        )
        val rejected = asRejected(state)

        assertEquals(TabStopRejectReason.TAB_WIDTH_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `tab width over limit is rejected`() {
        val state = TabStopConverter.resolve(
            request(level = 1, prefix = "", config = config(tabWidth = 17)),
        )
        val rejected = asRejected(state)

        assertEquals(TabStopRejectReason.TAB_WIDTH_OVER_LIMIT, rejected.reason)
    }

    @Test
    fun `column limit non positive is rejected`() {
        val state = TabStopConverter.resolve(
            request(level = 1, prefix = "", config = config(maxColumns = 0)),
        )
        val rejected = asRejected(state)

        assertEquals(TabStopRejectReason.COLUMN_LIMIT_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `negative max level config is rejected`() {
        val state = TabStopConverter.resolve(
            request(level = 0, prefix = "", config = config(maxLevel = -1)),
        )
        val rejected = asRejected(state)

        assertEquals(TabStopRejectReason.LEVEL_LIMIT_INVALID, rejected.reason)
    }

    @Test
    fun `negative level is rejected`() {
        val state = TabStopConverter.resolve(request(level = -1, prefix = ""))
        val rejected = asRejected(state)

        assertEquals(TabStopRejectReason.NEGATIVE_LEVEL, rejected.reason)
    }

    @Test
    fun `level over max level is rejected`() {
        val state = TabStopConverter.resolve(request(level = 33, prefix = ""))
        val rejected = asRejected(state)

        assertEquals(TabStopRejectReason.LEVEL_OVER_LIMIT, rejected.reason)
    }

    // ---------- 拒绝分支：前缀混用与多制表符 ----------

    @Test
    fun `mixed tab and space prefix is rejected`() {
        val state = TabStopConverter.resolve(request(level = 1, prefix = " \t"))
        val rejected = asRejected(state)

        assertEquals(TabStopRejectReason.MIXED_TAB_AND_SPACE, rejected.reason)
        assertEquals(1, rejected.offendingIndex)
    }

    @Test
    fun `leading tab then space also counts as mixed`() {
        val state = TabStopConverter.resolve(request(level = 1, prefix = "\t "))
        val rejected = asRejected(state)

        assertEquals(TabStopRejectReason.MIXED_TAB_AND_SPACE, rejected.reason)
        assertEquals(1, rejected.offendingIndex)
    }

    @Test
    fun `multiple tabs in prefix are rejected`() {
        val state = TabStopConverter.resolve(request(level = 1, prefix = "\t\t"))
        val rejected = asRejected(state)

        assertEquals(TabStopRejectReason.MULTIPLE_TABS_IN_PREFIX, rejected.reason)
        assertEquals(1, rejected.offendingIndex)
    }

    // ---------- 状态机事件迁移 ----------

    @Test
    fun `machine initial state is empty resolved`() {
        val initial = TabStopMachine.initial()
        val resolved = asResolved(initial)

        assertEquals(0, resolved.indentLevel)
        assertEquals(0, resolved.column)
        assertEquals(false, resolved.clamped)
        assertEquals(TabStopPrefixStyle.EMPTY, resolved.prefixStyle)
    }

    @Test
    fun `machine resolve event delegates to converter`() {
        val state = TabStopMachine.reduce(
            TabStopMachine.initial(),
            TabStopEvent.Resolve(request(level = 2, prefix = "        ")),
        )
        val resolved = asResolved(state)

        assertEquals(8, resolved.column)
        assertEquals(TabStopPrefixStyle.SOFT_SPACES, resolved.prefixStyle)
    }

    @Test
    fun `machine reset returns to initial empty state`() {
        val resolvedOnce = TabStopMachine.reduce(
            TabStopMachine.initial(),
            TabStopEvent.Resolve(request(level = 2, prefix = "        ")),
        )
        assertEquals(8, asResolved(resolvedOnce).column)

        val afterReset = TabStopMachine.reduce(resolvedOnce, TabStopEvent.Reset)
        assertEquals(TabStopMachine.initial(), afterReset)
    }

    // ---------- 默认常量锚点 ----------

    @Test
    fun `default config constants match anchored values`() {
        assertEquals(4, TabStopConfig.DEFAULT_TAB_WIDTH)
        assertEquals(80, TabStopConfig.DEFAULT_MAX_COLUMNS)
        assertEquals(32, TabStopConfig.DEFAULT_MAX_LEVEL)
        assertEquals(16, TabStopConfig.DEFAULT_MAX_TAB_WIDTH)

        val defaults = TabStopConfig.default
        assertEquals(4, defaults.tabWidth)
        assertEquals(80, defaults.maxColumns)
        assertEquals(32, defaults.maxLevel)
        assertEquals(16, defaults.maxTabWidth)
    }
}
