package io.legado.app.core.anomaly

import io.legado.app.core.anomaly.AnomalyLexiconContract.Verdict.Ambiguous
import io.legado.app.core.anomaly.AnomalyLexiconContract.AnomalyType
import io.legado.app.core.anomaly.AnomalyLexiconContract.Confidence
import io.legado.app.core.anomaly.AnomalyLexiconContract.Verdict.Hit
import io.legado.app.core.anomaly.AnomalyLexiconContract.MatchedAnomaly
import io.legado.app.core.anomaly.AnomalyLexiconContract.ShowTier
import io.legado.app.core.anomaly.AnomalyLexiconContract.Verdict
import io.legado.app.core.anomaly.AnomalyLexiconContract.Contract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnomalyLexiconContract] 异象词表裁决单测（纯 JVM，只用 org.junit）。
 *
 * 断言落到：异象类型枚举、涉及天体 id 列表、最长匹配命中串、锚点四字段、置信档、
 * 演出档与确定性稳定序；每条用例标注「改坏哪条生产规则会让它红」。
 * 锚点原句逐字回库：春秋左传 :57 / :466 / :3046 / :3194，礼记 :3490，春秋繁露 :41。
 */
class AnomalyLexiconTest {

    /** 取唯一命中结论；非 Hit 直接失败，避免把未命中 / 歧义当基线。 */
    private fun hit(text: String, bookId: String? = null): MatchedAnomaly {
        val verdict = AnomalyLexiconContract.Contract.resolve(text, bookId)
        assertTrue("应落 Hit 分支，实得 $verdict", verdict is Hit)
        return (verdict as Hit).primary
    }

    /** 取歧义待选结论；非 Ambiguous 直接失败。 */
    private fun ambiguous(text: String): Ambiguous {
        val verdict = AnomalyLexiconContract.Contract.resolve(text)
        assertTrue("应落 Ambiguous 分支，实得 $verdict", verdict is Ambiguous)
        return verdict as Ambiguous
    }

    @Test
    fun `日食命中类型天体演出档锚点直证`() {
        // 红点：类型 / 天体 / 档位 / 锚点任一挂错，对应枚举与字段断言会红。
        val m = hit("三年春王二月，己巳，日有食之。")
        assertEquals(AnomalyType.SOLAR_ECLIPSE, m.type)
        assertEquals(listOf(Contract.BODY_SUN, Contract.BODY_MOON), m.bodies)
        assertEquals(ShowTier.MEDIUM, m.tier)
        assertEquals(Confidence.DIRECT_TEXT, m.confidence)
        assertEquals("春秋左传", m.anchor.bookName)
        assertEquals(57, m.anchor.lineNo)
    }

    @Test
    fun `月食命中类型天体与礼记锚点`() {
        // 红点：月食类型错挂日食，或天体序颠倒，断言会红。
        val m = hit("妇顺不修，阴事不得，适见于天，月为之食。")
        assertEquals(AnomalyType.LUNAR_ECLIPSE, m.type)
        assertEquals(listOf(Contract.BODY_MOON, Contract.BODY_SUN), m.bodies)
        assertEquals(ShowTier.MEDIUM, m.tier)
        assertEquals(Confidence.DIRECT_TEXT, m.confidence)
        assertEquals("礼记", m.anchor.bookName)
        assertEquals(3490, m.anchor.lineNo)
    }

    @Test
    fun `客星出命中婺女并取最长词形`() {
        // 红点：客星类型错挂，或最长匹配退化为短词，headword 断言会红。
        val m = hit("十年春，王正月，有星出于婺女。")
        assertEquals(AnomalyType.GUEST_STAR, m.type)
        assertEquals(listOf(Contract.BODY_GUEST_STAR), m.bodies)
        assertEquals(Confidence.DIRECT_TEXT, m.confidence)
        assertEquals("有星出于", m.matchedHeadword)
        assertEquals(4, m.matchLength)
        assertEquals(3046, m.anchor.lineNo)
    }

    @Test
    fun `星陨如雨最长匹配命中长词而非星陨`() {
        // 红点：最长匹配优先被破坏，退化为「星陨」二字词，headword / 长度断言会红。
        val m = hit("恒星不见，夜明也。星陨如雨，与雨偕也。")
        assertEquals(AnomalyType.STAR_FALL, m.type)
        assertEquals("星陨如雨", m.matchedHeadword)
        assertEquals(4, m.matchLength)
        assertEquals(466, m.anchor.lineNo)
    }

    @Test
    fun `景星命中轻档祥瑞并挂繁露锚点`() {
        // 红点：景星错挂客星，或档位抬成中 / 重，断言会红。
        val m = hit("王正，则元气和顺，风雨时，景星见，黄龙下。")
        assertEquals(AnomalyType.AUSPICIOUS_STAR, m.type)
        assertEquals(ShowTier.LIGHT, m.tier)
        assertEquals(Confidence.DIRECT_TEXT, m.confidence)
        assertEquals("春秋繁露", m.anchor.bookName)
        assertEquals(41, m.anchor.lineNo)
    }

    @Test
    fun `彗孛命中重档并挂左传孛彗锚点`() {
        // 红点：彗孛类型 / 档位错，或锚点漂移，断言会红。
        val m = hit("有星孛于大辰，西及汉，彗所以除旧布新也。")
        assertEquals(AnomalyType.COMET_BEIDOU, m.type)
        assertEquals(ShowTier.HEAVY, m.tier)
        assertEquals(listOf(Contract.BODY_COMET, Contract.BODY_BEIDOU), m.bodies)
        assertEquals(Confidence.DIRECT_TEXT, m.confidence)
        assertEquals(3194, m.anchor.lineNo)
    }

    @Test
    fun `荧惑守心兜底条目落近义推断并报缺失字段`() {
        // 红点：兜底条目被错判直证，或缺失字段未逐条上报，置信档 / missingFields 断言会红。
        val m = hit("荧惑守心，天下其谓何。")
        assertEquals(AnomalyType.MARS_RETROGRADE_COR, m.type)
        assertEquals(Confidence.UNJUDGEABLE, m.confidence)
        assertFalse(m.anchor.sourceResolved)
        assertTrue(m.anchor.fallbackReason.isNotEmpty())
        assertEquals(
            listOf(Contract.FIELD_BOOK, Contract.FIELD_SECTION, Contract.FIELD_LINE, Contract.FIELD_QUOTE),
            m.missingFields,
        )
    }

    @Test
    fun `五星连珠兜底条目轻档近义推断`() {
        val m = hit("五星连珠，王者之瑞也。")
        assertEquals(AnomalyType.FIVE_PLANETS_ALIGN, m.type)
        assertEquals(ShowTier.LIGHT, m.tier)
        assertEquals(Confidence.UNJUDGEABLE, m.confidence)
        assertTrue(m.anchor.fallbackReason.isNotEmpty())
    }

    @Test
    fun `太白昼见兜底条目重档近义推断`() {
        val m = hit("太白昼见，兵大起。")
        assertEquals(AnomalyType.VENUS_DAYLIGHT, m.type)
        assertEquals(ShowTier.HEAVY, m.tier)
        assertEquals(Confidence.UNJUDGEABLE, m.confidence)
        assertEquals(listOf(Contract.BODY_VENUS), m.bodies)
    }

    @Test
    fun `天狗兜底条目重档近义推断`() {
        val m = hit("天狗过乎大辰。")
        assertEquals(AnomalyType.SKY_DOG, m.type)
        assertEquals(ShowTier.HEAVY, m.tier)
        assertEquals(Confidence.UNJUDGEABLE, m.confidence)
    }

    @Test
    fun `单字彗一律不命中`() {
        // 红点：单字进词典即误高亮；本口径沿冲突 8，单字「彗」必须落 Miss。
        val verdict = AnomalyLexiconContract.Contract.resolve("彗")
        assertTrue("单字彗应未命中，实得 $verdict", verdict is Verdict.Miss)
    }

    @Test
    fun `单字孛一律不命中`() {
        val verdict = AnomalyLexiconContract.Contract.resolve("孛")
        assertTrue("单字孛应未命中，实得 $verdict", verdict is Verdict.Miss)
    }

    @Test
    fun `单字星一律不命中`() {
        val verdict = AnomalyLexiconContract.Contract.resolve("星")
        assertTrue("单字星应未命中，实得 $verdict", verdict is Verdict.Miss)
    }

    @Test
    fun `单字日一律不命中`() {
        val verdict = AnomalyLexiconContract.Contract.resolve("日")
        assertTrue("单字日应未命中，实得 $verdict", verdict is Verdict.Miss)
    }

    @Test
    fun `空串与 null 拒受理落空输入理由键`() {
        // 红点：空输入静默落未命中或抛异常，分支 / 理由键断言会红。
        val empty = AnomalyLexiconContract.Contract.resolve("")
        assertTrue(empty is Verdict.Rejected)
        assertEquals(Contract.REASON_EMPTY, (empty as Verdict.Rejected).reasonKey)
        val nil = AnomalyLexiconContract.Contract.resolve(null)
        assertTrue(nil is Verdict.Rejected)
        assertEquals(Contract.REASON_EMPTY, (nil as Verdict.Rejected).reasonKey)
    }

    @Test
    fun `纯标点拒受理落标点理由键`() {
        val verdict = AnomalyLexiconContract.Contract.resolve("——！？，。；「」")
        assertTrue(verdict is Verdict.Rejected)
        assertEquals(Contract.REASON_PUNCT_ONLY, (verdict as Verdict.Rejected).reasonKey)
    }

    @Test
    fun `超长句拒受理落超长理由键`() {
        // 红点：超长句被截断静默裁决，或上限口径被改，分支 / 理由键断言会红。
        val long = "日食".repeat(1001)
        val verdict = AnomalyLexiconContract.Contract.resolve(long)
        assertTrue(verdict is Verdict.Rejected)
        assertEquals(Contract.REASON_TOO_LONG, (verdict as Verdict.Rejected).reasonKey)
    }

    @Test
    fun `普通叙述句未命中`() {
        val verdict = AnomalyLexiconContract.Contract.resolve("君子博学而日参省乎己。")
        assertTrue(verdict is Verdict.Miss)
    }

    @Test
    fun `多异象重档优先天狗排在日食之前`() {
        // 红点：优先级反转为先轻后重，或推荐序走哈希序，order 首项断言会红。
        val v = ambiguous("天狗坠于野，日食于天。")
        val first = v.candidates[v.recommendedOrder.first()]
        assertEquals(AnomalyType.SKY_DOG, first.type)
        assertTrue(v.reasonKeys.contains(Contract.REASON_TIER_HEAVY_FIRST))
    }

    @Test
    fun `同档并列按词表登记序日食先于月食`() {
        // 红点：同档并列退化为随机 / 哈希序，order 第二项断言会红。
        val v = ambiguous("日食又月食，史不绝书。")
        assertEquals(AnomalyType.SOLAR_ECLIPSE, v.candidates[v.recommendedOrder[0]].type)
        assertEquals(AnomalyType.LUNAR_ECLIPSE, v.candidates[v.recommendedOrder[1]].type)
        assertTrue(v.reasonKeys.contains(Contract.REASON_LEXICON_ORDER_TIEBREAK))
    }

    @Test
    fun `同一词重复出现只命中一条`() {
        // 红点：重复词重复入列，matches 条数断言会红。
        val verdict = AnomalyLexiconContract.Contract.resolve("日食日食之日。")
        assertTrue(verdict is Hit)
        assertEquals(1, (verdict as Hit).matches.size)
    }

    @Test
    fun `万次连裁同一输入结论确定一致`() {
        // 红点：裁决持可变状态 / 取随机 / 读时钟，循环中类型序列断言会红。
        val text = "星陨如雨，与雨偕也。"
        val first = hit(text).type
        repeat(10000) {
            assertEquals(first, hit(text).type)
        }
    }

    @Test
    fun `缺当前书 id 上下文缺失仍可裁决`() {
        // 红点：书 id 缺失被当成降级分支，命中断言会红。
        val m = hit("日有食之。", bookId = null)
        assertEquals(AnomalyType.SOLAR_ECLIPSE, m.type)
    }

    @Test
    fun `日食锚点四字段逐字回源`() {
        val m = hit("日有食之。")
        assertEquals("春秋左传", m.anchor.bookName)
        assertEquals("春秋经（隐公三年）", m.anchor.sectionName)
        assertEquals(57, m.anchor.lineNo)
        assertEquals("【经】三年春王二月，己巳，日有食之。", m.anchor.quote)
    }

    @Test
    fun `兜底条目未知天体占位清单为空`() {
        val m = hit("荧惑守心。")
        assertTrue(m.unknownBodies.isEmpty())
    }

    @Test
    fun `月为之食词形命中月食并取最长词形`() {
        val m = hit("月为之食，阴事不得。")
        assertEquals(AnomalyType.LUNAR_ECLIPSE, m.type)
        assertEquals("月为之食", m.matchedHeadword)
        assertEquals(4, m.matchLength)
    }
}
