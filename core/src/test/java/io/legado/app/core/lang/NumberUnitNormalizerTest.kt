package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [NumberUnitNormalizer] 单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/lang/NumberUnitNormalizer.kt`）：
 * 中文个 / 十 / 百 / 千 / 万 / 亿进位求和；全角数字转半角数值；罗马合法减位写法转阿拉伯整数；
 * 别名表最长命中归标准单位键，表外单位落未识别；空串 / 超上限 / 组合非法 / 数值超上限 /
 * 罗马非法 / 罗马超范围各落对应 sealed 拒绝态；非数字字符透传并计数；同输入幂等。
 * 断言同时绑状态名、成品文本与片段值 / 单位，禁 `assertTrue(true)`、禁只断状态不断文本。
 *
 * 每条用例标注「改哪一行生产代码会让它红」：生产件只读，本文件不改动它。
 */
class NumberUnitNormalizerTest {

    private val normalizer = NumberUnitNormalizer

    /** 取结论 sealed 分支名：状态断言走 assertEquals，不写 `assertTrue(...) is ...`。 */
    private fun stateName(result: NumberUnitState): String = when (result) {
        is NumberUnitState.Normalized -> "Normalized"
        is NumberUnitState.NoMatch -> "NoMatch"
        is NumberUnitState.Rejected -> "Rejected"
    }

    /** 从成品结论里取 Normalized 分支；红点：边界态走错分支时这里直接抛 ClassCastException。 */
    private fun asNormalized(result: NumberUnitState): NumberUnitState.Normalized =
        result as NumberUnitState.Normalized

    /** 从拒绝结论里取 Rejected 分支；红点：该落拒绝态却落了成品 / 无命中时抛 ClassCastException。 */
    private fun asRejected(result: NumberUnitState): NumberUnitState.Rejected =
        result as NumberUnitState.Rejected

    @Test
    fun `空串落拒绝态 EMPTY_INPUT`() {
        // 红点：空串被当成无命中或补默认成品，本用例红。
        val result = normalizer.normalize("")
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(NumberUnitRejectReason.EMPTY_INPUT, rejected.reason)
        assertTrue(rejected.detail.isNotEmpty())
    }

    @Test
    fun `超上限落拒绝态 OVERLONG`() {
        // 红点：超长串被截断继续归一或落无命中，本用例红。
        val result = normalizer.normalize("a".repeat(NumberUnitLimits.MAX_INPUT_LENGTH + 1))
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(NumberUnitRejectReason.OVERLONG, rejected.reason)
    }

    @Test
    fun `纯非数字文本无命中且透传计数等于长度`() {
        // 红点：非数字字符被误判为数字，或透传计数漏算，本用例红。
        val result = normalizer.normalize("青山绿水间")
        assertEquals("NoMatch", stateName(result))
        val noMatch = result as NumberUnitState.NoMatch
        assertEquals("青山绿水间", noMatch.text)
        assertEquals(5, noMatch.preservedCount)
    }

    @Test
    fun `中文个位五归一为五`() {
        // 红点：个位表漏收「五」或位值映射写反，本用例红。
        val result = normalizer.normalize("五")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("5", normalized.text)
        assertEquals(1, normalized.normalizedCount)
        assertEquals(5, normalized.fragments.first().value)
        assertEquals(NumberUnitKind.CHINESE_NUMERAL, normalized.fragments.first().kind)
    }

    @Test
    fun `中文十一归一为十一`() {
        // 红点：裸「十」未默认补 1，或「十一」段内求和写错，本用例红。
        val result = normalizer.normalize("十一")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("11", normalized.text)
        assertEquals(11, normalized.fragments.first().value)
    }

    @Test
    fun `中文一万归一为一万`() {
        // 红点：万位进位倍率写错或万段未并入，本用例红。
        val result = normalizer.normalize("一万")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("10000", normalized.text)
        assertEquals(10_000, normalized.fragments.first().value)
    }

    @Test
    fun `中文一亿归一为一亿`() {
        // 红点：亿位未收录或亿倍率写成万级，本用例红。
        val result = normalizer.normalize("一亿")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("100000000", normalized.text)
        assertEquals(100_000_000, normalized.fragments.first().value)
    }

    @Test
    fun `中文一万亿归一为一万亿`() {
        // 红点：万段并入亿位的累计口径写错，本用例红。
        val result = normalizer.normalize("一万亿")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("1000000000000", normalized.text)
        assertEquals(1_000_000_000_000, normalized.fragments.first().value)
    }

    @Test
    fun `中文倍率相邻一万亿亿落非法拒绝`() {
        // 红点：连续倍率字未判结构非法而被求和，本用例红。
        val result = normalizer.normalize("一万亿亿")
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(NumberUnitRejectReason.ILLEGAL_NUMERAL, rejected.reason)
    }

    @Test
    fun `全角数字０１２归一为十二`() {
        // 红点：全角偏移解码写错或全角片段被判无命中，本用例红。
        val result = normalizer.normalize("０１２")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("12", normalized.text)
        assertEquals(12, normalized.fragments.first().value)
        assertEquals(NumberUnitKind.ARABIC_FULLWIDTH, normalized.fragments.first().kind)
    }

    @Test
    fun `半角阿拉伯数字四十二原样归一`() {
        // 红点：半角片段被误判罗马 / 中文，或求值写错，本用例红。
        val result = normalizer.normalize("42")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("42", normalized.text)
        assertEquals(42, normalized.fragments.first().value)
        assertEquals(NumberUnitKind.ARABIC_HALFWIDTH, normalized.fragments.first().kind)
    }

    @Test
    fun `罗马四 IV 归一为四`() {
        // 红点：合法减位对 IV 未按 5−1 求值，本用例红。
        val result = normalizer.normalize("IV")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("4", normalized.text)
        assertEquals(4, normalized.fragments.first().value)
        assertEquals(NumberUnitKind.ROMAN_NUMERAL, normalized.fragments.first().kind)
    }

    @Test
    fun `罗马 MCMXCIV 归一为一千九百九十四`() {
        // 红点：多段减位累加顺序写错，本用例红。
        val result = normalizer.normalize("MCMXCIV")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("1994", normalized.text)
        assertEquals(1994, normalized.fragments.first().value)
    }

    @Test
    fun `罗马非法写法 VX 落 ROMAN_MALFORMED`() {
        // 红点：非合法减位对被放行求值，本用例红。
        val result = normalizer.normalize("VX")
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(NumberUnitRejectReason.ROMAN_MALFORMED, rejected.reason)
    }

    @Test
    fun `罗马 MMMM 超范围落 ROMAN_OUT_OF_RANGE`() {
        // 红点：超 3999 的罗马串被放行或误判非法写法，本用例红。
        val result = normalizer.normalize("MMMM")
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(NumberUnitRejectReason.ROMAN_OUT_OF_RANGE, rejected.reason)
    }

    @Test
    fun `单位别名千米归 KILOMETER 标准写法公里`() {
        // 红点：别名表漏收「千米」或标准写法映射写反，本用例红。
        val result = normalizer.normalize("五千米")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("5千米", normalized.text)
        val unit = normalized.fragments.first().unit
        assertTrue(unit is UnitResolution.Resolved)
        val resolved = unit as UnitResolution.Resolved
        assertEquals(UnitKey.KILOMETER, resolved.key)
        assertEquals("公里", resolved.canonical)
        assertEquals("千米", resolved.raw)
    }

    @Test
    fun `未识别单位斤落 Unrecognized 原样保留`() {
        // 红点：表外单位被猜成某标准键，或单位原字被剥离，本用例红。
        val result = normalizer.normalize("五斤")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("5斤", normalized.text)
        val unit = normalized.fragments.first().unit
        assertTrue(unit is UnitResolution.Unrecognized)
        assertEquals("斤", (unit as UnitResolution.Unrecognized).raw)
    }

    @Test
    fun `全角百分号归 PERCENT`() {
        // 红点：％ 未进别名表或归错单位键，本用例红。
        val result = normalizer.normalize("50％")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("50％", normalized.text)
        val resolved = normalized.fragments.first().unit as UnitResolution.Resolved
        assertEquals(UnitKey.PERCENT, resolved.key)
    }

    @Test
    fun `混合文本片段按扫描序排列且透传计数大于零`() {
        // 红点：片段顺序依赖哈希序，或非数字字符未计入透传计数，本用例红。
        val result = normalizer.normalize("买了五斤和三公里路")
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("买了5斤和3公里路", normalized.text)
        assertEquals(2, normalized.normalizedCount)
        assertTrue(normalized.preservedCount > 0)
        assertEquals(5, normalized.fragments[0].value)
        assertEquals(3, normalized.fragments[1].value)
    }

    @Test
    fun `同输入两次调用结论逐字段一致`() {
        // 红点：扫描引入哈希序 / 可变状态导致两次结果漂移，本用例红。
        val first = normalizer.normalize("三章 IV 与 ２０ 公里")
        val second = normalizer.normalize("三章 IV 与 ２０ 公里")
        assertEquals(stateName(first), stateName(second))
        val firstNorm = asNormalized(first)
        val secondNorm = asNormalized(second)
        assertEquals(firstNorm.text, secondNorm.text)
        assertEquals(firstNorm.normalizedCount, secondNorm.normalizedCount)
        assertEquals(firstNorm.preservedCount, secondNorm.preservedCount)
    }

    @Test
    fun `阿拉伯超长数值落 VALUE_EXCEEDED`() {
        // 红点：14 位数值未超上限拦截而静默截断，本用例红。
        val result = normalizer.normalize("9".repeat(14))
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(NumberUnitRejectReason.VALUE_EXCEEDED, rejected.reason)
    }
}
