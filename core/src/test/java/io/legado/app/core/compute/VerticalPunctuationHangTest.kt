package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [VerticalPunctuationHang] 竖排禁则与标点悬挂单测（纯 JVM，只用 org.junit，不引 Android / ui）。
 *
 * 断言回源生产件 KDoc 口径：行首避头 / 行尾避尾 / 悬挂不占格 / 合并半格 / 注音避让；
 * 列高 0、空池、禁则表缺失、悬挂上限为负、超长串走封闭 sealed 分支且原因非空。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class VerticalPunctuationHangTest {

    private val eps = VerticalPunctuationHang.SQUEEZE_EPSILON

    /** 构造默认请求；列高 / 上限 / 禁则表 / 预留槽可覆盖。 */
    private fun request(
        text: String,
        height: Int = 5,
        cap: Float = VerticalPunctuationHang.HANG_PROTRUSION_CELLS,
        kinsoku: PunctuationKinsoku? = PunctuationKinsoku.Default,
        ruby: List<Set<Int>> = emptyList(),
    ) = HangRequest(
        text = text,
        columnHeightCells = height,
        hangingCapCells = cap,
        kinsoku = kinsoku,
        rubyReservedSlots = ruby,
    )

    /** 取落位 / 挤压态全部条目；拒绝 / 数据不足态返回空列表。 */
    private fun entriesOf(result: VerticalHangResult): List<CellEntry> = when (result) {
        is VerticalHangResult.Laid -> result.columns.flatMap { it.entries }
        is VerticalHangResult.Squeezed -> result.columns.flatMap { it.entries }
        is VerticalHangResult.Rejected -> emptyList()
        is VerticalHangResult.InsufficientData -> emptyList()
    }

    /** 取拒绝 / 数据不足 / 挤压原因；落位态返回空串，辅助断言原因非空。 */
    private fun reasonOf(result: VerticalHangResult): String = when (result) {
        is VerticalHangResult.Rejected -> result.reason
        is VerticalHangResult.InsufficientData -> result.reason
        is VerticalHangResult.Squeezed -> result.reason
        is VerticalHangResult.Laid -> ""
    }

    private fun assertReasonNonBlank(result: VerticalHangResult) {
        // 红点：拒绝 / 数据不足 / 挤压分支把理由写成空串，本断言红；理由是上层回排与日志唯一依据。
        assertTrue(reasonOf(result).isNotBlank())
    }

    @Test
    fun `普通汉字逐格落位不压缩不悬挂`() {
        // 红点：普通字被默认合并 / 悬挂，或格位被预留槽挤占，断言会红。
        val result = VerticalPunctuationHang.plan(request("山高月小水落石出", height = 10))
        assertTrue(result is VerticalHangResult.Laid)
        val entries = entriesOf(result)
        assertEquals(8, entries.size)
        entries.forEachIndexed { slot, entry ->
            assertEquals(slot, entry.slot)
            assertTrue(entry.occupiesCell)
            assertFalse(entry.merged)
            assertFalse(entry.avoidedRuby)
            assertEquals(0f, entry.hangingOffsetCells, eps)
            assertEquals(VerticalPunctuationHang.NORMAL_GRID_CELLS, entry.gridCells, eps)
        }
    }

    @Test
    fun `行首禁则句读起新列时悬挂出版心外侧`() {
        // 红点：避头句读被折进新列首格占格，或悬挂标记丢失，断言会红。
        val result = VerticalPunctuationHang.plan(request("甲乙丙。", height = 3))
        assertTrue(result is VerticalHangResult.Squeezed)
        val entries = entriesOf(result)
        assertEquals(4, entries.size)
        val period = entries.last()
        assertEquals('。', period.char)
        assertFalse(period.occupiesCell)
        assertEquals(VerticalPunctuationHang.HANG_PROTRUSION_CELLS, period.hangingOffsetCells, eps)
    }

    @Test
    fun `行末禁则开括号不收列尾强制起新列`() {
        // 红点：开括号被留在列末格，或新列下标 / 格位错位，断言会红。
        val result = VerticalPunctuationHang.plan(request("甲乙（丙", height = 3))
        assertTrue(result is VerticalHangResult.Laid)
        val entries = entriesOf(result)
        val bracket = entries.first { it.char == '（' }
        assertEquals(1, bracket.columnOf(result))
        assertEquals(0, bracket.slot)
    }

    @Test
    fun `悬挂标点不占版心格位且行内记零格`() {
        // 红点：悬挂条目仍记整格把列高撑折，或行内占格不为 0，断言会红。
        val result = VerticalPunctuationHang.plan(request("甲乙丙。", height = 3))
        val hung = entriesOf(result).filter { !it.occupiesCell }
        assertEquals(1, hung.size)
        assertEquals(VerticalPunctuationHang.SUSPENDED_INLINE_CELLS, hung.first().gridCells, eps)
        assertEquals('。', hung.first().char)
    }

    @Test
    fun `连续标点第二个起合并半格`() {
        // 红点：叠用标点各占整格，或合并标记 / 半格预算被改丢，断言会红。
        val result = VerticalPunctuationHang.plan(request("好极了！！！", height = 10))
        assertTrue(result is VerticalHangResult.Squeezed)
        val entries = entriesOf(result)
        assertEquals(6, entries.size)
        val secondMark = entries[4]
        val thirdMark = entries[5]
        assertFalse(entries[3].merged)
        assertTrue(secondMark.merged)
        assertTrue(thirdMark.merged)
        assertEquals(VerticalPunctuationHang.MERGED_PUNCT_CELLS, secondMark.gridCells, eps)
        assertEquals(VerticalPunctuationHang.MERGED_PUNCT_CELLS, thirdMark.gridCells, eps)
        assertReasonNonBlank(result)
    }

    @Test
    fun `悬挂上限为 0 时避头句读不得悬挂并拒绝消解`() {
        // 红点：上限 0 仍被放行悬挂，或拒绝原因写成空串，断言会红。
        val result = VerticalPunctuationHang.plan(request("甲乙丙。", height = 3, cap = 0f))
        assertTrue(result is VerticalHangResult.Rejected)
        assertReasonNonBlank(result)
        assertTrue(reasonOf(result).contains("行首禁则"))
    }

    @Test
    fun `列高为 0 按几何非法拒绝`() {
        // 红点：0 高被当成可排空间产出空布局表，断言会红。
        val result = VerticalPunctuationHang.plan(request("甲乙丙", height = 0))
        assertTrue(result is VerticalHangResult.Rejected)
        assertReasonNonBlank(result)
        assertTrue(reasonOf(result).contains("列高"))
    }

    @Test
    fun `空字符池按数据不足处理不排空列`() {
        // 红点：空池被当成正常落位产出空布局表，断言会红。
        val result = VerticalPunctuationHang.plan(request("", height = 5))
        assertTrue(result is VerticalHangResult.InsufficientData)
        assertReasonNonBlank(result)
        assertTrue(reasonOf(result).contains("字符池为空"))
    }

    @Test
    fun `禁则表缺失按数据不足处理不自造默认集`() {
        // 红点：缺表时内核自猜一份禁则兜底，断言会红。
        val result = VerticalPunctuationHang.plan(
            HangRequest(
                text = "甲乙丙",
                columnHeightCells = 5,
                hangingCapCells = 0.5f,
                kinsoku = null,
            ),
        )
        assertTrue(result is VerticalHangResult.InsufficientData)
        assertReasonNonBlank(result)
        assertTrue(reasonOf(result).contains("禁则表缺失"))
    }

    @Test
    fun `注音带预留槽被避让正文不落入预留格`() {
        // 红点：正文挤进注音预留槽，或避让标记丢失，断言会红。
        val result = VerticalPunctuationHang.plan(
            request("甲乙丙丁", height = 4, ruby = listOf(setOf(1))),
        )
        assertTrue(result is VerticalHangResult.Laid)
        val entries = entriesOf(result)
        assertEquals(4, entries.size)
        val second = entries[1]
        assertEquals(2, second.slot)
        assertTrue(second.avoidedRuby)
        val fourth = entries[3]
        assertEquals(1, fourth.columnOf(result))
        assertEquals(0, fourth.slot)
    }

    @Test
    fun `单列单字边界落位一格`() {
        // 红点：单字被折列 / 悬挂，或格位不为 0，断言会红。
        val result = VerticalPunctuationHang.plan(request("甲", height = 1))
        assertTrue(result is VerticalHangResult.Laid)
        val entries = entriesOf(result)
        assertEquals(1, entries.size)
        assertEquals(0, entries.first().slot)
        assertTrue(entries.first().occupiesCell)
    }

    @Test
    fun `同一输入两次决策结果完全一致确定`() {
        // 红点：布局依赖遍历可变状态导致两次结果不等，断言会红。
        val req = request("山高！水落？石出。", height = 6)
        val first = VerticalPunctuationHang.plan(req)
        val second = VerticalPunctuationHang.plan(req)
        assertEquals(first, second)
    }

    @Test
    fun `全部条目悬挂偏移非负且不超上限`() {
        // 红点：偏移出现负值，或悬挂偏移突破上限，断言会红。
        val result = VerticalPunctuationHang.plan(request("甲乙丙。丁戊！", height = 3, cap = 0.5f))
        val cap = 0.5f
        entriesOf(result).forEach { entry ->
            assertTrue(entry.hangingOffsetCells >= -eps)
            assertTrue(entry.hangingOffsetCells <= cap + eps)
        }
    }

    @Test
    fun `悬挂上限为负按几何非法拒绝`() {
        // 红点：负上限被按 0 兜底放行，断言会红。
        val result = VerticalPunctuationHang.plan(request("甲乙丙", height = 5, cap = -0.2f))
        assertTrue(result is VerticalHangResult.Rejected)
        assertReasonNonBlank(result)
        assertTrue(reasonOf(result).contains("悬挂上限"))
    }

    @Test
    fun `超长连续标点串超过合并上限拒绝`() {
        // 红点：多出的标点被静默裁尾 / 吞掉，断言会红。
        val result = VerticalPunctuationHang.plan(request("！！！！！", height = 10))
        assertTrue(result is VerticalHangResult.Rejected)
        assertReasonNonBlank(result)
        assertTrue(reasonOf(result).contains("超长标点串"))
    }

    @Test
    fun `非悬挂集行首禁则上一列列满时无法消解拒绝`() {
        // 红点：不可悬挂的避头标点被硬塞进新列首格占格，断言会红。
        val kinsoku = PunctuationKinsoku(
            headForbidden = setOf('」'),
            tailForbidden = emptySet(),
            hangable = emptySet(),
            maxConsecutivePunct = 4,
        )
        val result = VerticalPunctuationHang.plan(
            request("甲乙丙」", height = 3, kinsoku = kinsoku),
        )
        assertTrue(result is VerticalHangResult.Rejected)
        assertReasonNonBlank(result)
        assertTrue(reasonOf(result).contains("行首禁则"))
    }

    /** 取条目所属列下标：按条目序号在布局表中回查；辅助断言列位。 */
    private fun CellEntry.columnOf(result: VerticalHangResult): Int {
        val columns = when (result) {
            is VerticalHangResult.Laid -> result.columns
            is VerticalHangResult.Squeezed -> result.columns
            is VerticalHangResult.Rejected -> emptyList()
            is VerticalHangResult.InsufficientData -> emptyList()
        }
        return columns.firstOrNull { col -> col.entries.any { it.index == index } }?.columnIndex ?: -1
    }
}
