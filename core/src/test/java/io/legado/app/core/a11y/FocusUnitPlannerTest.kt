package io.legado.app.core.a11y

import io.legado.app.core.a11y.focus.FocusUnitPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 生产件全部嵌套在 `object FocusUnitPlanner` 内；嵌套类 / 枚举在测试件里一律按
 * `FocusUnitPlanner.<嵌套名>` 全限定引用（与 SpeakAssembler.SpeakOutcome.Ready 同款写法）。
 * 类型别名只指向嵌套类本身、不能再透过别名取嵌套子类（CI 实证：run 48082206394
 * core 单测编译报 Unresolved reference 'Ready' / 'EmptyInput' 等 43 条）。
 */

/**
 * [FocusUnitPlanner] 页内聚焦单元规划单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：标题 → 正文段 → 夹批 → 页码排序；段 / 句 / 行三档粒度；单元起止下标
 * 与合成页文本逐字对齐；空白块跳过。每条用例标注「改坏哪条规则会让它红」。
 */
class FocusUnitPlannerTest {

    private fun ready(
        result: FocusUnitPlanner.FocusUnitResult,
    ): FocusUnitPlanner.FocusUnitResult.Ready = result as FocusUnitPlanner.FocusUnitResult.Ready

    private fun block(
        kind: FocusUnitPlanner.UnitKind,
        text: String,
        notes: List<String> = emptyList(),
    ) = FocusUnitPlanner.FocusBlock(kind = kind, text = text, notes = notes)

    @Test
    fun `空页块序列返回空输入态`() {
        // 红点：空表落 Ready，或抛异常，本用例红。
        assertTrue(FocusUnitPlanner.plan(emptyList()) is FocusUnitPlanner.FocusUnitResult.EmptyInput)
    }

    @Test
    fun `按段粒度整块成单元下标对齐`() {
        // 红点：段级被切碎，或起止下标越界 / 不闭合，本用例红。
        val result = ready(
            FocusUnitPlanner.plan(listOf(block(FocusUnitPlanner.UnitKind.PARAGRAPH, "花开见佛。"))),
        )
        assertEquals(1, result.units.size)
        val unit = result.units.single()
        assertEquals(0, unit.globalStart)
        assertEquals("花开见佛。".length, unit.globalEndExclusive)
        assertEquals("第 1 段", unit.label)
        assertEquals("花开见佛。", result.pageText)
    }

    @Test
    fun `按句粒度按句末标点切分且下标相接`() {
        // 红点：句级未在句末标点收口，或相邻单元下标不衔接，本用例红。
        val result = ready(
            FocusUnitPlanner.plan(
                listOf(block(FocusUnitPlanner.UnitKind.PARAGRAPH, "第一句。第二句！第三句？")),
                FocusUnitPlanner.UnitGranularity.SENTENCE,
            ),
        )
        assertEquals(3, result.units.size)
        assertEquals("第一句。", result.units[0].text)
        assertEquals("第二句！", result.units[1].text)
        assertEquals("第三句？", result.units[2].text)
        result.units.forEachIndexed { i, u ->
            val prevEnd = if (i == 0) 0 else result.units[i - 1].globalEndExclusive
            assertEquals(prevEnd, u.globalStart)
        }
    }

    @Test
    fun `按行粒度有换行切行无换行整块一行`() {
        // 红点：行级未按换行切分，或无换行文本被硬切，本用例红。
        val withBreak = ready(
            FocusUnitPlanner.plan(
                listOf(block(FocusUnitPlanner.UnitKind.PARAGRAPH, "甲行\n乙行")),
                FocusUnitPlanner.UnitGranularity.LINE,
            ),
        )
        assertEquals(2, withBreak.units.size)

        val noBreak = ready(
            FocusUnitPlanner.plan(
                listOf(block(FocusUnitPlanner.UnitKind.PARAGRAPH, "整段没有换行符")),
                FocusUnitPlanner.UnitGranularity.LINE,
            ),
        )
        assertEquals(1, noBreak.units.size)
    }

    @Test
    fun `标题正文夹批页码按角色档位排序`() {
        // 红点：角色档位错序（页码插到正文前等），本用例红。
        val result = ready(
            FocusUnitPlanner.plan(
                listOf(
                    block(FocusUnitPlanner.UnitKind.PAGE_NUMBER, "12"),
                    block(FocusUnitPlanner.UnitKind.PARAGRAPH, "正文一段"),
                    block(FocusUnitPlanner.UnitKind.HEADING, "章节标题"),
                    block(FocusUnitPlanner.UnitKind.NOTE, "旧注一条"),
                ),
            ),
        )
        assertEquals(
            listOf(FocusUnitPlanner.UnitKind.HEADING, FocusUnitPlanner.UnitKind.PARAGRAPH, FocusUnitPlanner.UnitKind.NOTE, FocusUnitPlanner.UnitKind.PAGE_NUMBER),
            result.units.map { it.kind },
        )
    }

    @Test
    fun `段内夹批跟在锚点段之后成独立单元`() {
        // 红点：夹批脱离锚点段另排，或丢失注前缀，本用例红。
        val result = ready(
            FocusUnitPlanner.plan(
                listOf(
                    block(FocusUnitPlanner.UnitKind.PARAGRAPH, "正文一段", notes = listOf("眉批")),
                ),
            ),
        )
        assertEquals(2, result.units.size)
        assertEquals(FocusUnitPlanner.UnitKind.PARAGRAPH, result.units[0].kind)
        assertEquals(FocusUnitPlanner.UnitKind.NOTE, result.units[1].kind)
        assertEquals("夹批", result.units[1].label)
        assertTrue(result.units[1].text.startsWith("注："))
    }

    @Test
    fun `空白块跳过不产空单元`() {
        // 红点：纯空白块仍进单元清单，本用例红。
        val result = ready(
            FocusUnitPlanner.plan(
                listOf(
                    block(FocusUnitPlanner.UnitKind.PARAGRAPH, "正文"),
                    block(FocusUnitPlanner.UnitKind.PARAGRAPH, "  "),
                ),
            ),
        )
        assertEquals(1, result.units.size)
    }
}
