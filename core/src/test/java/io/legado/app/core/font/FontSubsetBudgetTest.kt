package io.legado.app.core.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FontSubsetBudget] 子集预算规划单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：ASCII 与全角标点强制优先、一级优先于二级与生僻、同级频次降序、
 * 平手按原序、恰好装满、差一字节溢出停止、空表 / 预算非法 / 单字字节非法 / 空白字符 /
 * 强制字超预算 / 重复去重 / 覆盖率六位精度 / 确定性等边界逐条锁住；每条用例标注
 * 「改坏哪条规则会让它红」。
 */
class FontSubsetBudgetTest {

    /** 构造单字条目的夹具：默认一级、4 字节，频次与字节按用例覆盖。 */
    private fun entry(
        ch: String,
        freq: Long,
        tier: CharTier = CharTier.LEVEL_1,
        bytes: Int = 4,
    ) = CharEntry(char = ch, frequency = freq, tier = tier, estimatedBytes = bytes)

    /** 按默认预算规划；需要窄预算的用例走 [budget] 参数。 */
    private fun planOf(vararg entries: CharEntry, budget: Int = FontSubsetBudget.BUDGET_BYTES) =
        FontSubsetBudget.plan(entries.toList(), budget)

    /** 取成功态选入字符列表；非成功态直接让断言红，避免假通过。 */
    private fun selectedChars(result: FontBudgetResult): List<String> {
        assertTrue(result is FontBudgetResult.Selected)
        return (result as FontBudgetResult.Selected).selected.map { it.char }
    }

    @Test
    fun `ASCII 字符频次再低也优先于高频汉字入选`() {
        // 红点：强制优先口径被改成「一律按频次」，"a" 会排到高频汉字之后，本断言红。
        val result = planOf(entry("a", 1), entry("字", 10_000), budget = 8)
        val selected = selectedChars(result)
        assertEquals(listOf("a", "字"), selected)
    }

    @Test
    fun `全角常用标点不受频次影响强制优先`() {
        // 红点：六个全角标点被当成普通字按频次排序，"，" 会落到高频汉字之后，本断言红。
        val result = planOf(entry("，", 1), entry("好", 9_999), budget = 8)
        assertEquals(listOf("，", "好"), selectedChars(result))
    }

    @Test
    fun `一级常用字优先于二级高频字`() {
        // 红点：字级权重被抹平成只看频次，二级高频「乙」会排到一级「甲」之前，本断言红。
        val result = planOf(
            entry("甲", 1, CharTier.LEVEL_1),
            entry("乙", 10_000, CharTier.LEVEL_2),
            budget = 8,
        )
        assertEquals(listOf("甲", "乙"), selectedChars(result))
    }

    @Test
    fun `同级按频次降序排列`() {
        // 红点：同级排序被改成升序或原序，丁(50) / 戊(30) / 丙(10) 顺序错乱，本断言红。
        val result = planOf(
            entry("丙", 10, CharTier.LEVEL_2),
            entry("丁", 50, CharTier.LEVEL_2),
            entry("戊", 30, CharTier.LEVEL_2),
            budget = 12,
        )
        assertEquals(listOf("丁", "戊", "丙"), selectedChars(result))
    }

    @Test
    fun `恰好装满预算全部选入`() {
        // 红点：等于上限被误判为超预算（口径应为 ≤ 预算即装入），第三条会被淘汰，本断言红。
        val result = planOf(entry("甲", 1), entry("乙", 2), entry("丙", 3), budget = 12)
        val selected = result as FontBudgetResult.Selected
        assertEquals(3, selected.selected.size)
        assertEquals(12, selected.usedBytes)
        assertTrue(selected.rejected.isEmpty())
    }

    @Test
    fun `差一字节溢出该字淘汰并停止后续装入`() {
        // 红点：溢出口径改成严格小于（等于也拒），或溢出后仍继续装入后续小字符，
        // 本用例的淘汰集与占用字节都会对不上。
        val result = planOf(
            entry("甲", 4, bytes = 4),
            entry("乙", 3, bytes = 5),
            entry("丙", 2, bytes = 4),
            budget = 8,
        )
        val selected = result as FontBudgetResult.Selected
        assertEquals(listOf("甲"), selected.selected.map { it.char })
        assertEquals(4, selected.usedBytes)
        assertEquals(listOf("乙", "丙"), selected.rejected.map { it.char })
    }

    @Test
    fun `空频次表落无字符态`() {
        // 红点：空表被兜底成空成功态，本断言取不到 NoCharacters 分支而红。
        val result = planOf()
        assertTrue(result is FontBudgetResult.NoCharacters)
    }

    @Test
    fun `预算非正落预算非法态并带回原始数值`() {
        // 红点：≤0 预算被兜底成默认预算继续规划，本断言取不到 InvalidBudget 而红。
        val zero = planOf(entry("a", 1), budget = 0)
        assertTrue(zero is FontBudgetResult.InvalidBudget)
        assertEquals(0, (zero as FontBudgetResult.InvalidBudget).budgetBytes)

        val negative = planOf(entry("a", 1), budget = -5)
        assertTrue(negative is FontBudgetResult.InvalidBudget)
        assertEquals(-5, (negative as FontBudgetResult.InvalidBudget).budgetBytes)
    }

    @Test
    fun `单字字节非正落入参非法态并带回成员明细`() {
        // 红点：≤0 字节被静默当成 4 字节继续贪心，本断言取不到 InvalidCharSize 而红；
        // 只断类型不断成员会漏掉明细丢失，故逐条断字符与数值。
        val result = planOf(entry("甲", 1, bytes = 0), entry("乙", 2, bytes = -3))
        assertTrue(result is FontBudgetResult.InvalidCharSize)
        val offenders = (result as FontBudgetResult.InvalidCharSize).offenders
        assertEquals(2, offenders.size)
        assertEquals("甲", offenders[0].char)
        assertEquals(0, offenders[0].estimatedBytes)
        assertEquals("乙", offenders[1].char)
        assertEquals(-3, offenders[1].estimatedBytes)
    }

    @Test
    fun `强制字合计超预算落强制字超预算态并列出累计明细`() {
        // 红点：强制字超预算被静默降级成「先装能装的强制字」，本断言取不到 ForcedOverflow；
        // 明细缺累计字节或超支标记，对应成员断言红。
        val result = planOf(entry("a", 1, bytes = 100), entry("b", 2, bytes = 100), budget = 150)
        assertTrue(result is FontBudgetResult.ForcedOverflow)
        val overflow = result as FontBudgetResult.ForcedOverflow
        assertEquals(150, overflow.budgetBytes)
        assertEquals(200, overflow.forcedTotalBytes)
        assertEquals(2, overflow.details.size)
        assertEquals("a", overflow.details[0].char)
        assertEquals(100, overflow.details[0].cumulativeBytes)
        assertTrue(!overflow.details[0].exceedsBudget)
        assertEquals("b", overflow.details[1].char)
        assertEquals(200, overflow.details[1].cumulativeBytes)
        assertTrue(overflow.details[1].exceedsBudget)
    }

    @Test
    fun `重复字符去重留痕选入只计一次`() {
        // 红点：重复字被算成两个条目重复装入，或去重痕迹丢失，selected 尺寸 / traces 对不上。
        val result = planOf(
            entry("好", 5),
            entry("的", 5),
            entry("好", 9),
            budget = 8,
        )
        val selected = result as FontBudgetResult.Selected
        assertEquals(2, selected.selected.size)
        assertEquals(1, selected.duplicates.size)
        val trace = selected.duplicates.first()
        assertEquals("好", trace.char)
        assertEquals(0, trace.firstIndex)
        assertEquals(listOf(2), trace.duplicateIndices)
        assertEquals(1.0, selected.coverage.toDouble(), 1e-9)
    }

    @Test
    fun `覆盖率四舍五入保留六位小数`() {
        // 红点：覆盖率未做六位收口（1/3 露出长尾），或分母把重复副本也算进去，本断言红。
        val result = planOf(
            entry("甲", 1, CharTier.LEVEL_2),
            entry("乙", 2, CharTier.LEVEL_2),
            entry("丙", 3, CharTier.LEVEL_2),
            budget = 4,
        )
        val selected = result as FontBudgetResult.Selected
        assertEquals(0.333333, selected.coverage.toDouble(), 1e-9)
        assertEquals(0.666667, selected.coverageGap.toDouble(), 1e-9)
        assertEquals(2, selected.rejected.size)
    }

    @Test
    fun `同输入两次规划结论完全一致确定性`() {
        // 红点：排序混入时钟 / 哈希序等不确定因子，两次结果顺序或覆盖率漂移，本断言红。
        val inputs = listOf(
            entry("丙", 10, CharTier.LEVEL_2),
            entry("丁", 50, CharTier.LEVEL_2),
            entry("甲", 1, CharTier.LEVEL_1),
            entry("a", 1),
        )
        val first = FontSubsetBudget.plan(inputs, 16) as FontBudgetResult.Selected
        val second = FontSubsetBudget.plan(inputs, 16) as FontBudgetResult.Selected
        assertEquals(first.selected.map { it.char }, second.selected.map { it.char })
        assertEquals(first.rejected.map { it.char }, second.rejected.map { it.char })
        assertEquals(first.coverage, second.coverage, 1e-9)
        assertEquals(first.usedBytes, second.usedBytes)
    }

    @Test
    fun `频次平手按输入原序排列`() {
        // 红点：平手时引入不稳定序（哈希 / 声明序之外的因子），甲乙顺序可能翻转，本断言红。
        val result = planOf(
            entry("甲", 10, CharTier.LEVEL_2),
            entry("乙", 10, CharTier.LEVEL_2),
            budget = 8,
        )
        assertEquals(listOf("甲", "乙"), selectedChars(result))
    }

    @Test
    fun `生僻字排在二级次常用字之后`() {
        // 红点：生僻字被排到二级之前，或字级权重缺失，高频生僻「荒」会先入选，本断言红。
        val result = planOf(
            entry("荒", 10_000, CharTier.RARE),
            entry("次", 1, CharTier.LEVEL_2),
            budget = 8,
        )
        assertEquals(listOf("次", "荒"), selectedChars(result))
    }

    @Test
    fun `淘汰集按输入原序排列`() {
        // 红点：淘汰集沿用装入优先级序或哈希序，原序断言对不上；本用例同时锁住不漏字。
        val result = planOf(
            entry("甲", 4, bytes = 4),
            entry("乙", 3, bytes = 5),
            entry("丙", 2, bytes = 4),
            entry("丁", 1, bytes = 4),
            budget = 8,
        )
        val selected = result as FontBudgetResult.Selected
        assertEquals(listOf("甲"), selected.selected.map { it.char })
        assertEquals(listOf("乙", "丙", "丁"), selected.rejected.map { it.char })
    }

    @Test
    fun `空白字符落入参非法态并带回定位`() {
        // 红点：空串被当成合法字符参与子集，本断言取不到 InvalidChar 而红。
        val result = planOf(entry("", 1, bytes = 4))
        assertTrue(result is FontBudgetResult.InvalidChar)
        val offenders = (result as FontBudgetResult.InvalidChar).offenders
        assertEquals(1, offenders.size)
        assertEquals(0, offenders.first().index)
    }

    @Test
    fun `选入集与淘汰集互不重叠且不漏字`() {
        // 红点：去重或分流逻辑把同一字同时放进两集，或漏掉某个非重复条目，本断言红。
        val inputs = listOf(
            entry("a", 1),
            entry("，", 1),
            entry("甲", 10, CharTier.LEVEL_1),
            entry("乙", 5, CharTier.LEVEL_2),
            entry("荒", 9, CharTier.RARE),
            entry("丙", 3, CharTier.LEVEL_2),
        )
        val result = FontSubsetBudget.plan(inputs, 12) as FontBudgetResult.Selected
        val selectedChars = result.selected.map { it.char }.toSet()
        val rejectedChars = result.rejected.map { it.char }.toSet()
        assertTrue(selectedChars.none { it in rejectedChars })
        assertEquals(inputs.size, selectedChars.size + rejectedChars.size)
    }
}
