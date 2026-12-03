package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [NumeralNormalizer] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，
 * 不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [NumeralNormalizer] 既有公开入口的既有分支
 * 行为逐条钉死：每条断言注释标注被 pin 的源码文件与行号；阈值沿用源码当前取值，源码常量无
 * 规格条文处写「沿用既有实现，不新增口径」。既有 [NumeralNormalizerTest] 已覆盖个位 / 十百千万
 * 进位求和、两与二等价、大写壹…玖、零〇占位、尾随量词、混排保留、超万级拒绝、进位字相邻非法、
 * 空 / 超长拒绝、幂等与多片段序；本件只补既有测试未钉的片段字段自洽、无转换态事件留痕、
 * 数位档边界等值（99999 放行）、上限常量冻结与两次调用确定一致。
 *
 * 〔覆盖〕正常路径（进位求和 + 量词 + 数位档）、边界值（档内上限 99999 放行）、拒绝分支
 * （结构非法 / 超位拒绝，原文原样带回、末位拒绝事件）、上限触顶（超位拒绝 + 常量冻结）、
 * 确定序（同输入两次逐字段一致、片段按下标升序）。
 */
class LangPinNumeralContractTest {

    // ---- 正常路径 ----

    /** 千位进位求和：片段值、尾随量词、最高数位与成品逐字对位。 */
    @Test
    fun pin_convertedNormalPath() {
        // NumeralNormalizer.kt:114-129 Ok 片段：记 original / value / quantifier / place
        // NumeralNormalizer.kt:137-144 Converted 汇总 convertedCount 与 maxPlace
        val result = NumeralNormalizer.normalize("三千五百人")
        val converted = result as NumeralState.Converted
        assertEquals("3500人", converted.text)
        assertEquals(1, converted.convertedCount)
        val fragment = converted.fragments.first()
        assertEquals("三千五百", fragment.original)
        assertEquals(3500, fragment.value)
        assertEquals("人", fragment.quantifier)
        assertEquals(NumeralPlace.THOUSAND, fragment.place)
        assertEquals(NumeralPlace.THOUSAND, converted.maxPlace)
    }

    /** 无中文数字落无需转换态：成品原样带回，事件表无转换事件。 */
    @Test
    fun pin_noConversionEchoesRaw() {
        // NumeralNormalizer.kt:133-135 fragments 为空 → NoConversion
        val result = NumeralNormalizer.normalize("hello 123 world")
        val noConversion = result as NumeralState.NoConversion
        assertEquals("hello 123 world", noConversion.text)
        assertTrue(noConversion.events.none { it is NumeralEvent.Converted })
    }

    // ---- 拒绝分支 ----

    /** 进位字相邻结构非法：落 ILLEGAL_STRUCTURE，原文原样带回，末位为拒绝事件。 */
    @Test
    fun pin_illegalStructureRejected() {
        // NumeralNormalizer.kt:178-180 prevMultiplier 为真再遇进位字 → Illegal
        // NumeralNormalizer.kt:99-105 Illegal → Rejected(ILLEGAL_STRUCTURE)
        val result = NumeralNormalizer.normalize("十十")
        val rejected = result as NumeralState.Rejected
        assertEquals(NumeralRejectReason.ILLEGAL_STRUCTURE, rejected.reason)
        assertEquals("十十", rejected.text)
        assertTrue(rejected.events.last() is NumeralEvent.Rejected)
    }

    /** 位值达到支持位数上限：落 PLACE_EXCEEDED，不硬凑生造大数。 */
    @Test
    fun pin_placeExceededRejected() {
        // NumeralNormalizer.kt:199-201 value >= SUPPORTED_LIMIT → OutOfRange
        // NumeralNormalizer.kt:106-113 OutOfRange → Rejected(PLACE_EXCEEDED)
        val result = NumeralNormalizer.normalize("十万")
        val rejected = result as NumeralState.Rejected
        assertEquals(NumeralRejectReason.PLACE_EXCEEDED, rejected.reason)
        assertEquals("十万", rejected.text)
    }

    // ---- 边界值 / 上限触顶 ----

    /** 档内上限等值边界：99999（10^5 以下）放行转换，不被钳到拒绝态。 */
    @Test
    fun pin_justUnderDigitCeiling_converted() {
        // NumeralNormalizer.kt:199-201 仅 value >= 10^MAX_SUPPORTED_DIGITS 才出界
        // NumeralNormalizer.kt:31 MAX_SUPPORTED_DIGITS = 5（万级以内 0–99999，沿用既有实现）
        val result = NumeralNormalizer.normalize("九万九千九百九十九")
        val converted = result as NumeralState.Converted
        assertEquals("99999", converted.text)
        assertEquals(99999, converted.fragments.first().value)
        assertEquals(NumeralPlace.TEN_THOUSAND, converted.maxPlace)
    }

    /** 两项公开阈值沿用既有取值，钉当前值防漂移。 */
    @Test
    fun pin_frozenConstants() {
        // NumeralNormalizer.kt:28 MAX_INPUT_LENGTH = 2_000_000（沿用 TextNormalizer.kt:59，不新增口径）
        assertEquals(2_000_000, NumeralNormalizer.MAX_INPUT_LENGTH)
        // NumeralNormalizer.kt:31 MAX_SUPPORTED_DIGITS = 5（兜底口径，不新增口径）
        assertEquals(5, NumeralNormalizer.MAX_SUPPORTED_DIGITS)
    }

    // ---- 确定序 ----

    /** 多片段按扫描序排列；同输入两次调用逐字段一致，不依赖哈希序。 */
    @Test
    fun pin_deterministicFragmentOrder() {
        // NumeralNormalizer.kt:87-131 扫描序追加片段；L137-144 按片段表汇总结论
        val first = NumeralNormalizer.normalize("三千匹马二百辆车")
        val second = NumeralNormalizer.normalize("三千匹马二百辆车")
        assertEquals(first, second)
        val converted = first as NumeralState.Converted
        assertEquals(listOf("三千", "二百"), converted.fragments.map { it.original })
        val starts = converted.fragments.map { it.startIndex }
        assertEquals(starts, starts.sorted())
    }
}
