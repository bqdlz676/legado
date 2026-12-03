package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [NumeralRangeParser] 单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/lang/NumeralRangeParser.kt`）：
 * 只接受「数字 + 单一连接符 + 数字」三段式；连接符封闭集 `-` / `~` / `～` / `到` / `至`；
 * 含中文端点走 [NumeralNormalizer] 单值口径；降序只打需反转标记不交换两端；连接符重复、
 * 端点相等显式拒绝；空 / 超长 / 无连接符 / 端点非数字 / 端点为负 / 端点超上限均落拒绝态；
 * 同输入幂等；事件按扫描序、不依赖哈希序。断言同时绑状态名、端点值与连接符种类，
 * 禁 `assertTrue(true)`、禁只断状态不断数值。
 *
 * 每条用例标注「改哪一行生产代码会让它红」：生产件只读，本文件不改动它。
 */
class NumeralRangeParserTest {

    private val parser = NumeralRangeParser

    /** 取结论 sealed 分支名：状态断言走 assertEquals，不写 `assertTrue(...) is ...`。 */
    private fun stateName(result: NumeralRangeState): String = when (result) {
        is NumeralRangeState.Parsed -> "Parsed"
        is NumeralRangeState.Rejected -> "Rejected"
    }

    /** 从成品结论里取 Parsed 分支；红点：边界态走错分支时这里直接抛 ClassCastException。 */
    private fun asParsed(result: NumeralRangeState): NumeralRangeState.Parsed =
        result as NumeralRangeState.Parsed

    /** 从拒绝结论里取 Rejected 分支；红点：该落拒绝态却落了已解析时抛 ClassCastException。 */
    private fun asRejected(result: NumeralRangeState): NumeralRangeState.Rejected =
        result as NumeralRangeState.Rejected

    @Test
    fun `连字符三段式三到五`() {
        // 红点：连接符表漏收 `-`，或端点取值映射写反，本用例红。
        val result = parser.parse("3-5")
        assertEquals("Parsed", stateName(result))
        val parsed = asParsed(result)
        assertEquals(NumeralRangeConnector.HYPHEN, parsed.connector)
        assertEquals(3, parsed.start.value)
        assertEquals(5, parsed.end.value)
        assertFalse(parsed.needsReversal)
        assertTrue(parsed.start.arabicOnly)
        assertTrue(parsed.end.arabicOnly)
    }

    @Test
    fun `半角波浪号三段式`() {
        // 红点：波浪号未归并到 TILDE，本用例红。
        val result = parser.parse("3~5")
        assertEquals("Parsed", stateName(result))
        val parsed = asParsed(result)
        assertEquals(NumeralRangeConnector.TILDE, parsed.connector)
        assertEquals(3, parsed.start.value)
        assertEquals(5, parsed.end.value)
    }

    @Test
    fun `全角波浪号同种归并`() {
        // 红点：全角 `～` 漏收，落无连接符拒绝，本用例红。
        val result = parser.parse("3～5")
        assertEquals("Parsed", stateName(result))
        assertEquals(NumeralRangeConnector.TILDE, asParsed(result).connector)
    }

    @Test
    fun `中文到连接符三到五`() {
        // 红点：`到` 未入封闭集，或中文端点未走单值归一，本用例红。
        val result = parser.parse("三到五")
        assertEquals("Parsed", stateName(result))
        val parsed = asParsed(result)
        assertEquals(NumeralRangeConnector.CHINESE_TO, parsed.connector)
        assertEquals(3, parsed.start.value)
        assertEquals(5, parsed.end.value)
        assertFalse(parsed.start.arabicOnly)
    }

    @Test
    fun `中文至连接符`() {
        // 红点：`至` 未入封闭集，本用例红。
        val result = parser.parse("3至5")
        assertEquals("Parsed", stateName(result))
        assertEquals(NumeralRangeConnector.CHINESE_ZHI, asParsed(result).connector)
    }

    @Test
    fun `降序端点标记需反转且不交换`() {
        // 红点：降序被擅自交换成 3..5，或未打需反转标记，本用例红。
        val result = parser.parse("5-3")
        assertEquals("Parsed", stateName(result))
        val parsed = asParsed(result)
        assertEquals(5, parsed.start.value)
        assertEquals(3, parsed.end.value)
        assertTrue(parsed.needsReversal)
    }

    @Test
    fun `中文降序五到三标记需反转`() {
        // 红点：中文端点降序未打标记，或两端被交换，本用例红。
        val result = parser.parse("五到三")
        assertEquals("Parsed", stateName(result))
        val parsed = asParsed(result)
        assertEquals(5, parsed.start.value)
        assertEquals(3, parsed.end.value)
        assertTrue(parsed.needsReversal)
    }

    @Test
    fun `端点相等显式拒绝`() {
        // 红点：相等被放行成单点区间，本用例红。
        val result = parser.parse("3-3")
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(NumeralRangeRejectReason.ENDPOINTS_EQUAL, rejected.reason)
    }

    @Test
    fun `无连接符显式拒绝`() {
        // 红点：无连接符被猜切成某段，本用例红。
        val result = parser.parse("三五")
        assertEquals("Rejected", stateName(result))
        assertEquals(NumeralRangeRejectReason.NO_CONNECTOR, asRejected(result).reason)
    }

    @Test
    fun `连接符重复显式拒绝`() {
        // 红点：两处连接符取首处放行，本用例红。
        val result = parser.parse("3-5-7")
        assertEquals("Rejected", stateName(result))
        assertEquals(NumeralRangeRejectReason.CONNECTOR_REPEATED, asRejected(result).reason)
    }

    @Test
    fun `端点非数字显式拒绝`() {
        // 红点：字母端点被静默当 0 或放行，本用例红。
        val result = parser.parse("a-5")
        assertEquals("Rejected", stateName(result))
        assertEquals(NumeralRangeRejectReason.ENDPOINT_NOT_NUMERAL, asRejected(result).reason)
    }

    @Test
    fun `端点为负显式拒绝`() {
        // 红点：负端点被取绝对值或放行，本用例红。
        val result = parser.parse("3~-5")
        assertEquals("Rejected", stateName(result))
        assertEquals(NumeralRangeRejectReason.ENDPOINT_NEGATIVE, asRejected(result).reason)
    }

    @Test
    fun `端点超上限显式拒绝`() {
        // 红点：超上限端点被夹取到 99999 放行，本用例红。
        val result = parser.parse("100000-5")
        assertEquals("Rejected", stateName(result))
        assertEquals(NumeralRangeRejectReason.ENDPOINT_EXCEEDED, asRejected(result).reason)
    }

    @Test
    fun `片段为空显式拒绝`() {
        // 红点：空串落默认区间结论，本用例红。
        val result = parser.parse("")
        assertEquals("Rejected", stateName(result))
        assertEquals(NumeralRangeRejectReason.EMPTY_FRAGMENT, asRejected(result).reason)
    }

    @Test
    fun `阿拉伯与中文混用端点按单值口径取值`() {
        // 红点：混用端点未走归一被当非数字拒绝，本用例红。
        val result = parser.parse("3五-五")
        assertEquals("Parsed", stateName(result))
        val parsed = asParsed(result)
        assertEquals(35, parsed.start.value)
        assertEquals(5, parsed.end.value)
        assertFalse(parsed.start.arabicOnly)
        assertTrue(parsed.needsReversal)
    }

    @Test
    fun `含进位中文端点取值`() {
        // 红点：十 / 百进位端点未按单值口径求和，本用例红。
        val result = parser.parse("十到十二")
        assertEquals("Parsed", stateName(result))
        val parsed = asParsed(result)
        assertEquals(10, parsed.start.value)
        assertEquals(12, parsed.end.value)
        assertFalse(parsed.needsReversal)
    }

    @Test
    fun `同输入两次解析逐字段一致幂等`() {
        // 红点：解析结果依赖遍历序或可变缓存，两次结论不一致，本用例红。
        val first = parser.parse("5~12")
        val second = parser.parse("5~12")
        assertEquals(stateName(first), stateName(second))
        assertEquals(first, second)
    }

    @Test
    fun `事件按扫描序排列不依赖哈希序`() {
        // 红点：事件乱序或端点记录先于连接符命中，本用例红。
        val result = parser.parse("3-5")
        val events = asParsed(result).events
        assertEquals(3, events.size)
        assertTrue(events[0] is NumeralRangeEvent.ConnectorMatched)
        assertEquals(NumeralRangeEndpointRole.START, (events[1] as NumeralRangeEvent.EndpointRecorded).role)
        assertEquals(NumeralRangeEndpointRole.END, (events[2] as NumeralRangeEvent.EndpointRecorded).role)
    }

    @Test
    fun `片段超长显式拒绝`() {
        // 红点：超长片段被截断后继续解析放行，本用例红。
        val overlong = "123456789012345678901234567890123-5"
        assertTrue(overlong.length > NumeralRangeParser.MAX_FRAGMENT_LENGTH)
        val result = parser.parse(overlong)
        assertEquals("Rejected", stateName(result))
        assertEquals(NumeralRangeRejectReason.FRAGMENT_OVERLONG, asRejected(result).reason)
    }

    @Test
    fun `拒绝结论携带原因与非空人话说明`() {
        // 红点：拒绝 detail 为空串或原因丢失，本用例红。
        val rejected = asRejected(parser.parse("a-5"))
        assertEquals(NumeralRangeRejectReason.ENDPOINT_NOT_NUMERAL, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
        assertTrue(rejected.events.last() is NumeralRangeEvent.Rejected)
    }
}
