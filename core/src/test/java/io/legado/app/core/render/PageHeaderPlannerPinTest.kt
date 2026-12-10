package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PageHeaderPlanner] 决策表回归 pin 测试（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕既有 [PageHeaderPlannerTest] 已覆盖主路径与四态拒绝；本件只对既有测试未显式钉住的
 * 边界值、空段布局、段序、事件首条与半角格宽口径补回归钉住。沿用既有实现，不新增口径；
 * 不引入新语义，只钉既有行为（W22）。每条断言注释回源到被 pin 的源码行号。
 *
 * 被 pin 源码：
 *  - core/src/main/java/io/legado/app/core/render/PageHeaderPlanner.kt
 *  - core/src/main/java/io/legado/app/core/render/PageHeaderState.kt
 *
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class RenderPinPageHeaderPlannerTest {

    /** 构造一行输入；格宽按 CJK 整格、数字半格口径（PageHeaderPlanner.kt:284-290）。 */
    private fun content(
        left: String = "三国演义",
        middle: String = "官渡之战",
        page: String = "12",
        width: Float = 20f,
    ): PageHeaderContent = PageHeaderContent(left, middle, page, width)

    /** 取已排版分支；类型不符即失败，等价类型断言。 */
    private fun placed(state: PageHeaderState): PageHeaderState.Placed =
        state as PageHeaderState.Placed

    /** 按角色取已排版段结果。 */
    private fun layoutOf(placed: PageHeaderState.Placed, role: SegmentRole): PageHeaderSegmentLayout =
        placed.segments.first { it.role == role }

    @Test
    fun `字段恰为字符上限24字整段保留不被拒绝`() {
        // 被 pin：字段上限闸 PageHeaderPlanner.kt:79-90（> MAX_FIELD_CHARS 才拒绝）；
        // 上限常量 PageHeaderState.kt:34 MAX_FIELD_CHARS = 24。沿用既有实现，不新增口径。
        val left = "梦".repeat(PageHeaderThresholds.MAX_FIELD_CHARS)
        val state = PageHeaderPlanner.plan(
            content(left = left, middle = "回", page = "7", width = 40f),
        )
        val placed = placed(state)
        val layout = layoutOf(placed, SegmentRole.LEFT)
        assertEquals(PageHeaderThresholds.MAX_FIELD_CHARS, layout.retainedChars)
        assertEquals(null, layout.truncatedAt)
        assertFalse(layout.ellipsisAppended)
    }

    @Test
    fun `中段为空落空段布局零宽零字数`() {
        // 被 pin：空段布局装配 PageHeaderPlanner.kt:166-177（左 / 中段原文为空时出零宽布局）。
        val state = PageHeaderPlanner.plan(content(left = "书名", middle = "", page = "12", width = 10f))
        val placed = placed(state)
        val middle = layoutOf(placed, SegmentRole.MIDDLE)
        assertEquals("", middle.onScreenText)
        assertEquals(0, middle.retainedChars)
        assertEquals(0f, middle.allocatedCells, 1e-6f)
        assertEquals(null, middle.truncatedAt)
    }

    @Test
    fun `已排版段序固定LEFT MIDDLE RIGHT不依赖哈希序`() {
        // 被 pin：段序装配 PageHeaderPlanner.kt:180-186；固定序常量 PageHeaderPlanner.kt:41。
        val state = PageHeaderPlanner.plan(content(width = 12f))
        val placed = placed(state)
        assertEquals(
            listOf(SegmentRole.LEFT, SegmentRole.MIDDLE, SegmentRole.RIGHT),
            placed.segments.map { it.role },
        )
    }

    @Test
    fun `事件首条为收到输入且页码检视事件记合法`() {
        // 被 pin：收到输入事件 PageHeaderPlanner.kt:66；页码检视事件 PageHeaderPlanner.kt:96。
        val outcome = PageHeaderPlanner.planWithEvents(content(width = 12f))
        assertTrue(outcome.events.first() is PageHeaderEvent.ContentReceived)
        val checked = outcome.events.filterIsInstance<PageHeaderEvent.PageNumberChecked>()
        assertEquals(1, checked.size)
        assertTrue(checked.first().valid)
        assertEquals("12", checked.first().raw)
    }

    @Test
    fun `页码段宽恰等于可用宽完整保留不溢出`() {
        // 被 pin：页码保护段预留闸 PageHeaderPlanner.kt:107-116（容差内不判溢出）；
        // 半角数字半格口径 PageHeaderState.kt:49 HALF_WIDTH_CELLS = 0.5。
        // 页码「1234」占 4 × 0.5 = 2.0 格，可用宽恰 2.0 格；左右两段为空。
        val state = PageHeaderPlanner.plan(
            content(left = "", middle = "", page = "1234", width = 2f),
        )
        val placed = placed(state)
        val right = layoutOf(placed, SegmentRole.RIGHT)
        assertEquals("1234", right.onScreenText)
        assertEquals(2.0f, right.allocatedCells, 1e-6f)
        assertFalse(right.ellipsisAppended)
        assertEquals(null, right.truncatedAt)
    }

    @Test
    fun `半角页码两位数字折算一格宽`() {
        // 被 pin：文本格宽 PageHeaderPlanner.kt:284-285；单字符格宽 PageHeaderPlanner.kt:288-290；
        // 半角常量 PageHeaderState.kt:49。沿用既有实现，不新增口径。
        val state = PageHeaderPlanner.plan(content(page = "12", width = 10f))
        val right = layoutOf(placed(state), SegmentRole.RIGHT)
        assertEquals(1.0f, right.allocatedCells, 1e-6f)
        assertEquals(2, right.retainedChars)
    }

    @Test
    fun `同输入重复规划状态与事件序列逐项相等幂等`() {
        // 被 pin：纯函数幂等口径 PageHeaderPlanner.kt:14-15；全量入口 PageHeaderPlanner.kt:61-63。
        val input = content(left = "红楼梦", middle = "黛玉葬花", page = "36", width = 12f)
        val first = PageHeaderPlanner.planWithEvents(input)
        val second = PageHeaderPlanner.planWithEvents(input)
        assertEquals(first.state, second.state)
        assertEquals(first.events.size, second.events.size)
        first.events.zip(second.events).forEach { (a, b) -> assertEquals(a, b) }
    }
}
