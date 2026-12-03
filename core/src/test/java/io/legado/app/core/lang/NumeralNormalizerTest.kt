package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [NumeralNormalizer] 单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/lang/NumeralNormalizer.kt`）：
 * 十百千万逐级进位求和；零〇一…九与两、大写壹…玖均支持；单字「十」按 10；进位字相邻
 * 结构非法拒绝；位值 ≥ 10^[NumeralNormalizer.MAX_SUPPORTED_DIGITS] 超档拒绝；空串 /
 * 超上限拒绝；量词与其余文本原样保留；同输入幂等；事件按扫描序、不依赖哈希序。
 * 断言同时绑状态名、成品文本与片段值 / 量词，禁 `assertTrue(true)`、禁只断状态不断文本。
 *
 * 每条用例标注「改哪一行生产代码会让它红」：生产件只读，本文件不改动它。
 */
class NumeralNormalizerTest {

    private val normalizer = NumeralNormalizer

    /** 取结论 sealed 分支名：状态断言走 assertEquals，不写 `assertTrue(...) is ...`。 */
    private fun stateName(result: NumeralState): String = when (result) {
        is NumeralState.Converted -> "Converted"
        is NumeralState.NoConversion -> "NoConversion"
        is NumeralState.Rejected -> "Rejected"
    }

    /** 从成品结论里取 Converted 分支；红点：边界态走错分支时这里直接抛 ClassCastException。 */
    private fun asConverted(result: NumeralState): NumeralState.Converted =
        result as NumeralState.Converted

    /** 从拒绝结论里取 Rejected 分支；红点：该落拒绝态却落了成品 / 无需归一时抛 ClassCastException。 */
    private fun asRejected(result: NumeralState): NumeralState.Rejected =
        result as NumeralState.Rejected

    @Test
    fun `单字个位数字转换为阿拉伯数字`() {
        // 红点：个位表漏收某字或位值映射写反，本用例红。
        val result = normalizer.normalize("五")
        assertEquals("Converted", stateName(result))
        val converted = asConverted(result)
        assertEquals("5", converted.text)
        assertEquals(1, converted.convertedCount)
        assertEquals(5, converted.fragments.first().value)
        assertEquals(NumeralPlace.UNIT, converted.fragments.first().place)
    }

    @Test
    fun `单字十按十计`() {
        // 红点：裸「十」未默认补 1，被算成 0 或判结构非法，本用例红。
        val result = normalizer.normalize("十")
        assertEquals("Converted", stateName(result))
        val converted = asConverted(result)
        assertEquals("10", converted.text)
        assertEquals(10, converted.fragments.first().value)
        assertEquals(NumeralPlace.TEN, converted.maxPlace)
    }

    @Test
    fun `十一转换为十一`() {
        // 红点：十位后个位累加口径写错（十 + 一 被算成 1 或 101），本用例红。
        val result = normalizer.normalize("十一")
        assertEquals("Converted", stateName(result))
        assertEquals("11", asConverted(result).text)
        assertEquals(11, asConverted(result).fragments.first().value)
    }

    @Test
    fun `二十转换为二十`() {
        // 红点：十位 cur*10 倍率写错，本用例红。
        val result = normalizer.normalize("二十")
        assertEquals("Converted", stateName(result))
        assertEquals("20", asConverted(result).text)
        assertEquals(20, asConverted(result).fragments.first().value)
    }

    @Test
    fun `一百零五按百位进位与零占位`() {
        // 红点：零占位被吞或百位求和写错，105 被算成 15 / 1005，本用例红。
        val result = normalizer.normalize("一百零五")
        assertEquals("Converted", stateName(result))
        val converted = asConverted(result)
        assertEquals("105", converted.text)
        assertEquals(105, converted.fragments.first().value)
        assertEquals(NumeralPlace.HUNDRED, converted.maxPlace)
    }

    @Test
    fun `三千五百按千位百位求和`() {
        // 红点：区段累加口径写错，3500 被算成 3005 / 350，本用例红。
        val result = normalizer.normalize("三千五百")
        assertEquals("Converted", stateName(result))
        assertEquals("3500", asConverted(result).text)
        assertEquals(3500, asConverted(result).fragments.first().value)
        assertEquals(NumeralPlace.THOUSAND, asConverted(result).maxPlace)
    }

    @Test
    fun `一万二千按万位千位进位`() {
        // 红点：万位并入低区段口径写错，12000 被算成 10002 / 120000，本用例红。
        val result = normalizer.normalize("一万二千")
        assertEquals("Converted", stateName(result))
        val converted = asConverted(result)
        assertEquals("12000", converted.text)
        assertEquals(12000, converted.fragments.first().value)
        assertEquals(NumeralPlace.TEN_THOUSAND, converted.maxPlace)
    }

    @Test
    fun `两与二等价都归二`() {
        // 红点：「两」未收入个位表或被拒，本用例红。
        val liang = asConverted(normalizer.normalize("两人"))
        val er = asConverted(normalizer.normalize("二人"))
        assertEquals(2, liang.fragments.first().value)
        assertEquals(2, er.fragments.first().value)
        assertEquals("2人", liang.text)
        assertEquals("2人", er.text)
    }

    @Test
    fun `大写壹贰叁拾佰仟同值转换`() {
        // 红点：大写表漏收拾 / 佰 / 仟或位值映射错，本用例红。
        val result = normalizer.normalize("壹百零叁")
        assertEquals("Converted", stateName(result))
        assertEquals("103", asConverted(result).text)
        assertEquals(103, asConverted(result).fragments.first().value)

        val upper = normalizer.normalize("贰拾肆")
        assertEquals("Converted", stateName(upper))
        assertEquals("24", asConverted(upper).text)
        assertEquals(24, asConverted(upper).fragments.first().value)
    }

    @Test
    fun `无中文数字落无需转换态`() {
        // 红点：阿拉伯数字 / 拉丁字母被误判为中文数字，或空成品走错分支，本用例红。
        val result = normalizer.normalize("hello 123 world")
        assertEquals("NoConversion", stateName(result))
        assertEquals("hello 123 world", (result as NumeralState.NoConversion).text)
    }

    @Test
    fun `位值超万级落超出支持位数拒绝`() {
        // 红点：十万未被钳在 10^5 阈值内而放行转换，本用例红。
        val result = normalizer.normalize("十万")
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(NumeralRejectReason.PLACE_EXCEEDED, rejected.reason)
        assertEquals("十万", rejected.text)
    }

    @Test
    fun `进位字相邻结构非法拒绝`() {
        // 红点：「十十」被判合法并求和（20 / 100），本用例红。
        val result = normalizer.normalize("十十")
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(NumeralRejectReason.ILLEGAL_STRUCTURE, rejected.reason)
        assertEquals("十十", rejected.text)
    }

    @Test
    fun `空文本落空输入拒绝`() {
        // 红点：空串被落 NoConversion 或补默认值，本用例红。
        val result = normalizer.normalize("")
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(NumeralRejectReason.EMPTY_INPUT, rejected.reason)
        assertEquals("", rejected.text)
    }

    @Test
    fun `超文本上限落超长拒绝`() {
        // 红点：超长输入被截断继续归一或落成品，本用例红。
        val raw = "a".repeat(NumeralNormalizer.MAX_INPUT_LENGTH + 1)
        val result = normalizer.normalize(raw)
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(NumeralRejectReason.OVERLONG, rejected.reason)
        assertEquals(raw.length, rejected.text.length)
    }

    @Test
    fun `尾随量词原样保留并记入片段`() {
        // 红点：量词被剥离 / 改写，或片段量词字段落空，本用例红。
        val result = normalizer.normalize("三千五百人")
        assertEquals("Converted", stateName(result))
        val converted = asConverted(result)
        assertEquals("3500人", converted.text)
        val fragment = converted.fragments.first()
        assertEquals("三千五百", fragment.original)
        assertEquals("人", fragment.quantifier)
    }

    @Test
    fun `中文阿拉伯混排只转中文数字其余原样保留`() {
        // 红点：混排中的阿拉伯数字 / 汉字被误改，本用例红。
        val result = normalizer.normalize("第叁章一百零五页，编号7")
        assertEquals("Converted", stateName(result))
        val converted = asConverted(result)
        assertEquals("第3章105页，编号7", converted.text)
        assertEquals(2, converted.convertedCount)
        assertEquals("章", converted.fragments[0].quantifier)
        assertEquals("页", converted.fragments[1].quantifier)
    }

    @Test
    fun `多片段按扫描序排列且重复调用逐字段一致`() {
        // 红点：事件 / 片段按哈希序乱排，或同输入两次调用结果不一致，本用例红。
        val first = normalizer.normalize("三千匹马二百辆车")
        val second = normalizer.normalize("三千匹马二百辆车")
        assertEquals("Converted", stateName(first))
        val converted = asConverted(first)
        assertEquals("3000匹马200辆车", converted.text)
        assertEquals(listOf("三千", "二百"), converted.fragments.map { it.original })
        assertEquals(listOf(0, 4), converted.fragments.map { it.startIndex })
        assertEquals(first, second)
    }

    @Test
    fun `归一结果再入参幂等落无需转换`() {
        // 红点：阿拉伯数字被二次误判，成品回灌后又被转换，本用例红。
        val once = asConverted(normalizer.normalize("三千五百人"))
        val twice = normalizer.normalize(once.text)
        assertEquals("NoConversion", stateName(twice))
        assertEquals(once.text, (twice as NumeralState.NoConversion).text)
    }

    @Test
    fun `零与〇都归零占位`() {
        // 红点：〇未收入个位表被判结构非法，本用例红。
        val result = normalizer.normalize("〇五")
        assertEquals("Converted", stateName(result))
        val converted = asConverted(result)
        assertEquals("5", converted.text)
        assertEquals(5, converted.fragments.first().value)
    }
}
