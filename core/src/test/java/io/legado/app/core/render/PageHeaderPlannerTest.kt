package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PageHeaderPlanner] 页眉页脚排版截断规划单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：三段均容、书名超长截断加省略号、章节超长截断、页码从不被截断、最小段宽不足整段省略、
 * 可用宽度非正拒绝、页码非法拒绝、字段超上限拒绝、等宽分配、宽度正好等于内容不需省略、幂等、
 * 单段为空、极窄宽度仅留页码、截断位置回报、页码段放不下拒绝、事件序列收尾、省略态携带省略字符、
 * 阈值常量、大样本抽样不变量。单测只写不跑，留 B 段云端 CI 执行。
 */
class PageHeaderPlannerTest {

    /** 构造一行输入；格宽按 CJK 整格、数字半格口径。 */
    private fun content(
        left: String = "三国演义",
        middle: String = "官渡之战",
        page: String = "12",
        width: Float = 20f,
    ): PageHeaderContent = PageHeaderContent(left, middle, page, width)

    /** 取已排版分支；类型不符即失败，等价类型断言。 */
    private fun placed(state: PageHeaderState): PageHeaderState.Placed =
        state as PageHeaderState.Placed

    /** 取已省略分支；类型不符即失败。 */
    private fun elided(state: PageHeaderState): PageHeaderState.Elided =
        state as PageHeaderState.Elided

    /** 取拒绝分支；类型不符即失败。 */
    private fun rejected(state: PageHeaderState): PageHeaderState.Rejected =
        state as PageHeaderState.Rejected

    /** 按角色取已排版段结果。 */
    private fun layoutOf(placed: PageHeaderState.Placed, role: SegmentRole): PageHeaderSegmentLayout =
        placed.segments.first { it.role == role }

    @Test
    fun `三段均容整段保留不加省略号`() {
        val state = PageHeaderPlanner.plan(content(width = 20f))
        val placed = placed(state)
        assertEquals(3, placed.segments.size)
        placed.segments.forEach { layout ->
            assertEquals("未截断", null, layout.truncatedAt)
            assertFalse(layout.ellipsisAppended)
        }
        assertEquals("三国演义", layoutOf(placed, SegmentRole.LEFT).onScreenText)
        assertEquals("官渡之战", layoutOf(placed, SegmentRole.MIDDLE).onScreenText)
        assertEquals("12", layoutOf(placed, SegmentRole.RIGHT).onScreenText)
    }

    @Test
    fun `书名超长截断段尾加省略号并保留段`() {
        val state = PageHeaderPlanner.plan(
            content(
                left = "甄士隐梦幻识通灵贾雨村风尘怀闺秀",
                middle = "回目",
                page = "8",
                width = 6f,
            ),
        )
        val elided = elided(state)
        val left = elided.kept.first { it.role == SegmentRole.LEFT }
        assertTrue(left.ellipsisAppended)
        assertTrue(left.onScreenText.endsWith(PageHeaderThresholds.ELLIPSIS_CHAR.toString()))
        assertEquals(4, left.retainedChars)
        assertEquals(4, left.truncatedAt)
        assertEquals("甄士隐梦…", left.onScreenText)
    }

    @Test
    fun `章节超长截断段尾加省略号并保留段`() {
        val state = PageHeaderPlanner.plan(
            content(
                left = "短名",
                middle = "甄士隐梦幻识通灵贾雨村风尘怀闺秀",
                page = "8",
                width = 6f,
            ),
        )
        val elided = elided(state)
        val middle = elided.kept.first { it.role == SegmentRole.MIDDLE }
        assertTrue(middle.ellipsisAppended)
        assertEquals(4, middle.retainedChars)
        assertEquals(4, middle.truncatedAt)
        assertTrue(middle.onScreenText.endsWith("…"))
    }

    @Test
    fun `页码段在任何紧宽下都不被截断不加省略号`() {
        val state = PageHeaderPlanner.plan(
            content(left = "书名", middle = "章节", page = "12", width = 3f),
        )
        val kept = when (state) {
            is PageHeaderState.Placed -> state.segments
            is PageHeaderState.Elided -> state.kept
            is PageHeaderState.Rejected -> throw AssertionError("紧宽不应拒绝：$state")
        }
        val right = kept.first { it.role == SegmentRole.RIGHT }
        assertEquals("12", right.onScreenText)
        assertFalse(right.ellipsisAppended)
        assertEquals(null, right.truncatedAt)
        assertEquals(2, right.retainedChars)
    }

    @Test
    fun `不足最小段宽的整段被省略并回报角色`() {
        val state = PageHeaderPlanner.plan(
            content(left = "甄士隐梦幻识通灵贾雨村风尘怀闺秀", middle = "回目", page = "8", width = 6f),
        )
        val elided = elided(state)
        assertTrue(elided.elidedRoles.contains(SegmentRole.MIDDLE))
        assertFalse(elided.elidedRoles.contains(SegmentRole.RIGHT))
        assertTrue(elided.kept.any { it.role == SegmentRole.RIGHT })
        assertTrue(elided.reason.isNotBlank())
    }

    @Test
    fun `可用宽度为零或负数拒绝`() {
        listOf(0f, -2f, -0.5f).forEach { width ->
            val state = PageHeaderPlanner.plan(content(width = width))
            val rejected = rejected(state)
            assertEquals(PageHeaderRejectReason.WIDTH_NOT_POSITIVE, rejected.reasonCode)
            assertTrue(rejected.reason.isNotBlank())
        }
    }

    @Test
    fun `页码含字母空串负号均按非法拒绝`() {
        listOf("12a", "", "-3", "   ", "12 3").forEach { page ->
            val state = PageHeaderPlanner.plan(content(page = page, width = 20f))
            val rejected = rejected(state)
            assertEquals(PageHeaderRejectReason.PAGE_NUMBER_INVALID, rejected.reasonCode)
        }
    }

    @Test
    fun `单字段超字符上限拒绝`() {
        val longName = "梦".repeat(PageHeaderThresholds.MAX_FIELD_CHARS + 1)
        val state = PageHeaderPlanner.plan(content(left = longName, width = 30f))
        val rejected = rejected(state)
        assertEquals(PageHeaderRejectReason.FIELD_TOO_LONG, rejected.reasonCode)
        assertTrue(rejected.reason.contains(longName.length.toString()))
    }

    @Test
    fun `左右等长章节按比例等宽分配`() {
        val state = PageHeaderPlanner.plan(
            content(left = "甲乙丙丁", middle = "戊己庚辛", page = "1", width = 7f),
        )
        val placed = placed(state)
        val left = layoutOf(placed, SegmentRole.LEFT)
        val middle = layoutOf(placed, SegmentRole.MIDDLE)
        assertEquals(left.allocatedCells, middle.allocatedCells, 1e-6f)
    }

    @Test
    fun `宽度正好等于内容总量不需省略`() {
        // 左 4 格 + 中 4 格 + 页码「12」1 格 = 9 格。
        val state = PageHeaderPlanner.plan(content(page = "12", width = 9f))
        val placed = placed(state)
        placed.segments.forEach { layout ->
            assertEquals(null, layout.truncatedAt)
            assertFalse(layout.ellipsisAppended)
        }
        assertEquals(9f, placed.totalCells, 1e-6f)
    }

    @Test
    fun `同输入重复规划结果逐项相等幂等`() {
        val input = content(left = "红楼梦", middle = "黛玉葬花", page = "36", width = 12f)
        val first = PageHeaderPlanner.planWithEvents(input)
        val second = PageHeaderPlanner.planWithEvents(input)
        assertEquals(first.state, second.state)
        assertEquals(first.events.size, second.events.size)
        first.events.zip(second.events).forEach { (a, b) -> assertEquals(a, b) }
    }

    @Test
    fun `左段为空时中段与页码照常落位`() {
        val state = PageHeaderPlanner.plan(content(left = "", middle = "葬花吟", width = 12f))
        val placed = placed(state)
        val left = layoutOf(placed, SegmentRole.LEFT)
        assertEquals("", left.onScreenText)
        assertEquals(0, left.retainedChars)
        assertEquals("葬花吟", layoutOf(placed, SegmentRole.MIDDLE).onScreenText)
        assertEquals("12", layoutOf(placed, SegmentRole.RIGHT).onScreenText)
    }

    @Test
    fun `极窄宽度仅保留页码两段书名章节省略`() {
        // 页码「12」占 1 格；可用宽 1 格，预算为 0，左右两段均不足最小段宽。
        val state = PageHeaderPlanner.plan(
            content(left = "书名", middle = "章节", page = "12", width = 1f),
        )
        val elided = elided(state)
        assertEquals(listOf(SegmentRole.LEFT, SegmentRole.MIDDLE), elided.elidedRoles)
        assertEquals(1, elided.kept.size)
        assertEquals(SegmentRole.RIGHT, elided.kept.first().role)
        assertEquals("12", elided.kept.first().onScreenText)
    }

    @Test
    fun `截断位置回报与保留字数一致且小于原文长度`() {
        val original = "甄士隐梦幻识通灵贾雨村风尘怀闺秀"
        val state = PageHeaderPlanner.plan(
            content(left = original, middle = "回目", page = "8", width = 6f),
        )
        val left = elided(state).kept.first { it.role == SegmentRole.LEFT }
        requireNotNull(left.truncatedAt)
        assertEquals(left.truncatedAt, left.retainedChars)
        assertTrue(left.retainedChars < original.length)
        assertEquals(original.substring(0, left.retainedChars), left.onScreenText.dropLast(1))
    }

    @Test
    fun `页码段整段放不下按保护段溢出拒绝`() {
        // 页码「12345」占 2.5 格；可用宽 1 格，页码禁截断、不可省略。
        val state = PageHeaderPlanner.plan(content(page = "12345", width = 1f))
        val rejected = rejected(state)
        assertEquals(PageHeaderRejectReason.PAGE_NUMBER_OVERFLOW, rejected.reasonCode)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `事件序列以落定事件收尾且携带同一状态`() {
        val outcome = PageHeaderPlanner.planWithEvents(content(width = 12f))
        assertTrue(outcome.events.isNotEmpty())
        val last = outcome.events.last()
        assertTrue(last is PageHeaderEvent.DecisionRecorded)
        assertEquals(outcome.state, (last as PageHeaderEvent.DecisionRecorded).state)
    }

    @Test
    fun `省略态携带省略字符与被省略段清单`() {
        val state = PageHeaderPlanner.plan(
            content(left = "书名", middle = "章节", page = "12", width = 1f),
        )
        val elided = elided(state)
        assertEquals(PageHeaderThresholds.ELLIPSIS_CHAR, elided.ellipsisChar)
        assertEquals(2, elided.elidedRoles.size)
    }

    @Test
    fun `阈值常量集中在阈值件`() {
        assertEquals(2.0f, PageHeaderThresholds.MIN_SEGMENT_CELLS, 1e-6f)
        assertEquals(24, PageHeaderThresholds.MAX_FIELD_CHARS)
        assertEquals('…', PageHeaderThresholds.ELLIPSIS_CHAR)
        assertEquals(1.0f, PageHeaderThresholds.ELLIPSIS_CELLS, 1e-6f)
    }

    @Test
    fun `大样本抽样非拒绝结果满足页码保全与截断不变量`() {
        val texts = listOf("三国", "红楼梦第八回", "江流石不转", "短", "一二三四五六七八九十")
        val widths = (1..24).map { it.toFloat() }
        var checked = 0
        widths.forEach { width ->
            texts.forEach { left ->
                texts.forEach { middle ->
                    val input = PageHeaderContent(left, middle, "7", width)
                    val state = PageHeaderPlanner.plan(input)
                    if (state is PageHeaderState.Rejected) return@forEach
                    val kept = when (state) {
                        is PageHeaderState.Placed -> state.segments
                        is PageHeaderState.Elided -> state.kept
                        is PageHeaderState.Rejected -> return@forEach
                    }
                    val right = kept.first { it.role == SegmentRole.RIGHT }
                    assertEquals("7", right.onScreenText)
                    assertEquals(null, right.truncatedAt)
                    assertFalse(right.ellipsisAppended)
                    kept.forEach { layout ->
                        assertEquals(layout.ellipsisAppended, layout.truncatedAt != null)
                        assertTrue(layout.retainedChars <= layout.onScreenText.length)
                        assertTrue(layout.allocatedCells <= width + 1e-6f)
                    }
                    checked++
                }
            }
        }
        assertTrue(checked > 0)
    }
}
