package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.SolarTermPhenologyContract.Contract
import io.legado.app.core.chronicle.SolarTermPhenologyContract.PhenologyOutcome
import io.legado.app.core.chronicle.SolarTermPhenologyContract.Region
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SolarTermPhenologyContract] 二十四节气七十二候物候与农事单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：二十四节气各三候共七十二候、候次落 1..3、物候与农事随条目回源、
 * 候名反查唯一命中、同根词跨节气并列歧义、北方偏晚 +1 候 / 南方偏早 -1 候、偏移越界显式拒绝、
 * 未知节气 / 越界候次 / 空描述一律落 [PhenologyOutcome.InsufficientData]；
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class SolarTermPhenologyTest {

    /** 取常态结论；非 Resolved 直接失败，避免把空结论当基线用。 */
    private fun resolvedOf(outcome: PhenologyOutcome): PhenologyOutcome.Resolved = when (outcome) {
        is PhenologyOutcome.Resolved -> outcome
        else -> error("期望 Resolved，实得 ${outcome::class.simpleName}")
    }

    @Test
    fun `春分三候名按初候二候三候位次排布`() {
        // 红点：候名串位、候次错挂或三候不齐，候名与候次断言会红。
        val first = resolvedOf(Contract.resolve("春分", 1))
        val second = resolvedOf(Contract.resolve("春分", 2))
        val third = resolvedOf(Contract.resolve("春分", 3))
        assertEquals("玄鸟至", houNameOf("春分", 1))
        assertEquals("雷乃发声", houNameOf("春分", 2))
        assertEquals("始电", houNameOf("春分", 3))
        assertEquals(1, first.hou)
        assertEquals(2, second.hou)
        assertEquals(3, third.hou)
    }

    @Test
    fun `候次一到三均可求解且候次回传一致`() {
        // 红点：合法候次被拒、或回传候次与注入不符，类型与数值断言会红。
        for (hou in 1..Contract.HOU_PER_TERM) {
            val outcome = Contract.resolve("谷雨", hou)
            val resolved = resolvedOf(outcome)
            assertEquals(hou, resolved.hou)
        }
    }

    @Test
    fun `命中条目带回代表性物候描述且非空`() {
        // 红点：物候描述被清空或错挂到别候，非空与关键词断言会红。
        val resolved = resolvedOf(Contract.resolve("清明", 3))
        assertTrue(resolved.phenology.isNotBlank())
        assertTrue(resolved.phenology.contains("虹"))
    }

    @Test
    fun `同节气三候共用一条主要农事且农事非空`() {
        // 红点：农事被清空、或三候农事各写一套导致不一致，非空与相等断言会红。
        val hou1 = resolvedOf(Contract.resolve("芒种", 1))
        val hou2 = resolvedOf(Contract.resolve("芒种", 2))
        val hou3 = resolvedOf(Contract.resolve("芒种", 3))
        assertTrue(hou1.farming.isNotBlank())
        assertEquals(hou1.farming, hou2.farming)
        assertEquals(hou2.farming, hou3.farming)
        assertTrue(hou1.farming.contains("抢收"))
    }

    @Test
    fun `候名反查唯一命中春分初候玄鸟至`() {
        // 红点：反查匹配不到、或把「玄鸟至」归到别节气别候，节气与候名断言会红。
        val outcome = Contract.reverseLookup("玄鸟至")
        val resolved = resolvedOf(outcome)
        assertEquals("春分", resolved.term)
        assertEquals(1, resolved.hou)
        assertEquals("玄鸟至", houNameOf("春分", 1))
    }

    @Test
    fun `正文片段包含整候名时反查命中`() {
        // 红点：只认全等不认正文包含，整句摘词会落无登记，类型断言会红。
        val resolved = resolvedOf(Contract.reverseLookup("梁间玄鸟至，衔泥作新巢"))
        assertEquals("春分", resolved.term)
        assertEquals(1, resolved.hou)
    }

    @Test
    fun `同根词跨节气复用时反查并列歧义不静默择一`() {
        // 红点：歧义被压成唯一命中、或候选漏列，候选条数与节气断言会红。
        val outcome = Contract.reverseLookup("玄鸟")
        val ambiguous = when (outcome) {
            is PhenologyOutcome.Ambiguous -> outcome
            else -> error("期望 Ambiguous，实得 ${outcome::class.simpleName}")
        }
        assertEquals(2, ambiguous.candidates.size)
        val terms = ambiguous.candidates.map { it.term }
        assertTrue(terms.contains("春分"))
        assertTrue(terms.contains("白露"))
        val names = ambiguous.candidates.map { it.houName }
        assertTrue(names.contains("玄鸟至"))
        assertTrue(names.contains("玄鸟归"))
    }

    @Test
    fun `北方偏晚候次顺延一候并给出建议候位`() {
        // 红点：北方偏移符号写反（变提前）、或建议候位未 +1，偏移量与建议候位断言会红。
        val outcome = Contract.resolve("立春", 1, Region.NORTH)
        val shifted = when (outcome) {
            is PhenologyOutcome.Shifted -> outcome
            else -> error("期望 Shifted，实得 ${outcome::class.simpleName}")
        }
        assertEquals(1, shifted.hou)
        assertEquals(Contract.NORTH_OFFSET, shifted.offset)
        assertEquals(2, shifted.suggestedHou)
        assertTrue(shifted.reason.contains("偏晚"))
    }

    @Test
    fun `南方偏早候次提前一候并给出建议候位`() {
        // 红点：南方偏移符号写反（变顺延）、或建议候位未 -1，偏移量与建议候位断言会红。
        val outcome = Contract.resolve("立春", 2, Region.SOUTH)
        val shifted = when (outcome) {
            is PhenologyOutcome.Shifted -> outcome
            else -> error("期望 Shifted，实得 ${outcome::class.simpleName}")
        }
        assertEquals(2, shifted.hou)
        assertEquals(Contract.SOUTH_OFFSET, shifted.offset)
        assertEquals(1, shifted.suggestedHou)
        assertTrue(shifted.reason.contains("偏早"))
    }

    @Test
    fun `基准位中原口径不偏移直接落常态`() {
        // 红点：基准位也套偏移、或默认地域被当成南北端，分支类型断言会红。
        val resolved = resolvedOf(Contract.resolve("冬至", 3, Region.CENTRAL))
        assertEquals("冬至", resolved.term)
        assertEquals(3, resolved.hou)
    }

    @Test
    fun `北方三候顺延越界显式拒绝不夹取到末候`() {
        // 红点：越界被夹成 3 候或静默落常态，分支类型断言会红。
        val outcome = Contract.resolve("惊蛰", 3, Region.NORTH)
        assertTrue(outcome is PhenologyOutcome.InsufficientData)
        assertTrue((outcome as PhenologyOutcome.InsufficientData).reason.contains("偏移越界"))
    }

    @Test
    fun `南方初候提前越界显式拒绝不夹取到初候`() {
        // 红点：越界被夹成 1 候或静默落常态，分支类型断言会红。
        val outcome = Contract.resolve("谷雨", 1, Region.SOUTH)
        assertTrue(outcome is PhenologyOutcome.InsufficientData)
        assertTrue((outcome as PhenologyOutcome.InsufficientData).reason.contains("偏移越界"))
    }

    @Test
    fun `未登记节气显式拒绝不臆断近义节气`() {
        // 红点：未知节气被就近猜成相邻节气，分支类型断言会红。
        val outcome = Contract.resolve("立春后", 1)
        assertTrue(outcome is PhenologyOutcome.InsufficientData)
        assertTrue((outcome as PhenologyOutcome.InsufficientData).reason.contains("节气未知"))
    }

    @Test
    fun `候次零负四越界显式拒绝不夹取`() {
        // 红点：候次 0 / -1 / 4 被夹到 1 或 3，分支类型断言会红。
        for (badHou in listOf(0, -1, 4)) {
            val outcome = Contract.resolve("夏至", badHou)
            assertTrue("候次 $badHou 应拒绝", outcome is PhenologyOutcome.InsufficientData)
            assertTrue(
                (outcome as PhenologyOutcome.InsufficientData).reason.contains("候次越界"),
            )
        }
    }

    @Test
    fun `物候描述为空白时反查拒绝不出候选`() {
        // 红点：空描述被放过、返回空候选或默认条目，分支类型断言会红。
        for (blank in listOf("", "   ", "　")) {
            val outcome = Contract.reverseLookup(blank)
            assertTrue("空白「$blank」应拒绝", outcome is PhenologyOutcome.InsufficientData)
        }
    }

    @Test
    fun `七十二候总数齐全且二十四节气各三候`() {
        // 红点：候数缺漏、某节气不足三候或节气数不对，总数与分组断言会红。
        assertEquals(72, Contract.PHENOLOGY.size)
        assertEquals(24, Contract.TERM_ORDER.size)
        for (term in Contract.TERM_ORDER) {
            val hout = Contract.PHENOLOGY.filter { it.term == term }
            assertEquals("节气「$term」应三候", 3, hout.size)
            assertEquals(listOf(1, 2, 3), hout.map { it.houIndex })
        }
    }

    @Test
    fun `反查候选排序确定同输入两次结果一致`() {
        // 红点：候选顺序随遍历次序漂移、两次同输入结果不一致，相等断言会红。
        val first = Contract.reverseLookup("雁")
        val second = Contract.reverseLookup("雁")
        assertEquals(first::class, second::class)
        if (first is PhenologyOutcome.Ambiguous && second is PhenologyOutcome.Ambiguous) {
            assertEquals(second.candidates, first.candidates)
        }
    }

    @Test
    fun `未登记物候词反查拒绝不臆断归属`() {
        // 红点：无登记词被强行挂到某候，分支类型断言会红。
        val outcome = Contract.reverseLookup("麒麟踏雪")
        assertTrue(outcome is PhenologyOutcome.InsufficientData)
        assertTrue((outcome as PhenologyOutcome.InsufficientData).reason.contains("未在七十二候中登记"))
    }

    /** 取表内指定候名；表内条目缺失时直接失败，避免测试悬空。 */
    private fun houNameOf(term: String, hou: Int): String =
        Contract.PHENOLOGY.firstOrNull { it.term == term && it.houIndex == hou }?.houName
            ?: error("表内缺 $term 第 $hou 候")
}
