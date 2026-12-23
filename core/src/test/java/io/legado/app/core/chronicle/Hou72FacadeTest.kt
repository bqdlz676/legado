package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.Hou72Facade.Outcome
import io.legado.app.core.chronicle.Hou72Facade.TermHou
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Hou72Facade] 七十二候对外门面单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：二十四节气全可查、每节气三候共七十二候、候名非空且与
 * PHENOLOGY 常量表逐字一致、按名 / 按序位取回同一条目、乱序序位与空输入不崩并落封闭兜底、
 * 兜底结论带回中文理由且不猜填候名；每条用例标注「改坏哪条生产规则会让它红」。
 */
class Hou72FacadeTest {

    /** 取常态结论；非 Resolved 直接失败，避免把空结论当基线用。 */
    private fun resolvedOf(outcome: Outcome): TermHou = when (outcome) {
        is Outcome.Resolved -> outcome.termHou
        is Outcome.InsufficientData -> error("期望 Resolved，实得 InsufficientData：${outcome.reason}")
    }

    @Test
    fun `全表二十四节气均可查且序位零到二十三连续`() {
        // 红点：节气表缺项、序位错位、按名 / 按序位取回不一致，条目与序位断言会红。
        val all = Hou72Facade.allTerms()
        assertEquals(24, all.size)
        val order = SolarTermPhenologyContract.Contract.TERM_ORDER
        all.forEachIndexed { index, termHou ->
            assertEquals(index, termHou.termIndex)
            assertEquals(order[index], termHou.term)
            val byIndex = resolvedOf(Hou72Facade.byIndex(index))
            assertEquals(termHou, byIndex)
            val byName = resolvedOf(Hou72Facade.byName(termHou.term))
            assertEquals(termHou, byName)
        }
    }

    @Test
    fun `每节气三候共七十二候候名非空且与常量表逐字一致`() {
        // 红点：候名串位、候次错挂、三候不齐，或门面另抄一份与 PHENOLOGY 脱节，条数 / 非空 / 逐字断言会红。
        val all = Hou72Facade.allTerms()
        val names = all.flatMap { it.houNames }
        assertEquals(72, names.size)
        all.forEach { termHou ->
            assertEquals(3, termHou.houNames.size)
            termHou.houNames.forEach { assertTrue(it.isNotBlank()) }
        }
        val expected = SolarTermPhenologyContract.Contract.TERM_ORDER.flatMap { term ->
            SolarTermPhenologyContract.Contract.PHENOLOGY
                .filter { it.term == term }
                .sortedBy { it.houIndex }
                .map { it.houName }
        }
        assertEquals(expected, names)
    }

    @Test
    fun `按名按序位取回同一节气三候位次一致`() {
        // 红点：候名串位、候次错挂，候名与序位断言会红。
        val term = resolvedOf(Hou72Facade.byName("春分"))
        assertEquals(3, term.termIndex)
        assertEquals("春分", term.term)
        assertEquals(listOf("玄鸟至", "雷乃发声", "始电"), term.houNames)
        val byIndex = resolvedOf(Hou72Facade.byIndex(3))
        assertEquals(term, byIndex)
    }

    @Test
    fun `乱序序位与空输入不崩且落封闭兜底`() {
        // 红点：越界序位被夹取到首末节气、空串被猜成默认节气，兜底类型断言会红。
        val badIndices = listOf(-1, 24, Int.MAX_VALUE, Int.MIN_VALUE)
        badIndices.forEach { index ->
            val outcome = Hou72Facade.byIndex(index)
            assertTrue("序位 $index 应落兜底", outcome is Outcome.InsufficientData)
        }
        val badNames = listOf("", "   ", "不存在的节气", "立春 ")
        // 「立春 」带首尾空白：名称全等匹配，不做 trim 模糊归并，落兜底。
        badNames.forEach { name ->
            val outcome = Hou72Facade.byName(name)
            assertTrue("「$name」应落兜底", outcome is Outcome.InsufficientData)
        }
    }

    @Test
    fun `兜底结论带回中文理由且候名不被猜填`() {
        // 红点：兜底理由清空、或兜底分支回填默认候名，非空与类型断言会红。
        val nameOutcome = Hou72Facade.byName("冬至一阳生")
        assertTrue(nameOutcome is Outcome.InsufficientData)
        val nameReason = (nameOutcome as Outcome.InsufficientData).reason
        assertTrue(nameReason.isNotBlank())
        val indexOutcome = Hou72Facade.byIndex(99)
        assertTrue(indexOutcome is Outcome.InsufficientData)
        assertTrue((indexOutcome as Outcome.InsufficientData).reason.contains("越界"))
    }
}
