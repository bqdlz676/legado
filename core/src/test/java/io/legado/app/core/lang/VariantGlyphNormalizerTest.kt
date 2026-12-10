package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [VariantGlyphNormalizer] 单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/lang/VariantGlyphNormalizer.kt`）：
 * 命中字按表替换并计替换数；未命中字原样保留并计保留数；同键多值歧义拒绝不猜；键 / 值非
 * 单字符拒绝；空表 / 空输入 / 输入超上限 / 表超上限拒绝；记录与事件按扫描序、不依赖哈希序；
 * 单遍替换幂等。断言同时绑状态名、成品文本与计数 / 记录字段，禁 `assertTrue(true)`、
 * 禁只断状态不断文本。
 *
 * 每条用例标注「改哪一行生产代码会让它红」：生产件只读，本文件不改动它。
 */
class VariantGlyphNormalizerTest {

    private val normalizer = VariantGlyphNormalizer

    /** 样例映射表：繁体 / 异体 → 简体正体；键值均为单字符。 */
    private val table: List<Pair<String, String>> = listOf(
        "臺" to "台",
        "灣" to "湾",
        "裡" to "里",
        "衆" to "众",
    )

    /** 取结论 sealed 分支名：状态断言走 assertEquals，不写 `assertTrue(...) is ...`。 */
    private fun stateName(result: VariantGlyphState): String = when (result) {
        is VariantGlyphState.Normalized -> "Normalized"
        is VariantGlyphState.Unchanged -> "Unchanged"
        is VariantGlyphState.Rejected -> "Rejected"
    }

    /** 从成品结论里取 Normalized 分支；红点：边界态走错分支时这里直接抛 ClassCastException。 */
    private fun asNormalized(result: VariantGlyphState): VariantGlyphState.Normalized =
        result as VariantGlyphState.Normalized

    /** 从无变化结论里取 Unchanged 分支；红点：该落无变化态却落成品 / 拒绝时抛 ClassCastException。 */
    private fun asUnchanged(result: VariantGlyphState): VariantGlyphState.Unchanged =
        result as VariantGlyphState.Unchanged

    /** 从拒绝结论里取 Rejected 分支；红点：该落拒绝态却落成品 / 无变化时抛 ClassCastException。 */
    private fun asRejected(result: VariantGlyphState): VariantGlyphState.Rejected =
        result as VariantGlyphState.Rejected

    @Test
    fun `单字命中替换为归一字`() {
        // 红点：查表漏命中或归一字写反，本用例红。
        val result = normalizer.normalize("臺", table)
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("台", normalized.text)
        assertEquals(1, normalized.mappedCount)
        assertEquals(0, normalized.retainedCount)
    }

    @Test
    fun `全命中整串逐字替换`() {
        // 红点：扫描序错位或漏替某字，成品串对不上，本用例红。
        val result = normalizer.normalize("臺灣", table)
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("台湾", normalized.text)
        assertEquals(2, normalized.mappedCount)
        assertEquals(0, normalized.retainedCount)
        assertEquals(2, normalized.records.size)
    }

    @Test
    fun `部分命中未命中字原样保留并计入保留数`() {
        // 红点：未命中字被吞掉 / 被替换，或保留计数漏计，本用例红。
        val result = normalizer.normalize("臺A灣", table)
        assertEquals("Normalized", stateName(result))
        val normalized = asNormalized(result)
        assertEquals("台A湾", normalized.text)
        assertEquals(2, normalized.mappedCount)
        assertEquals(1, normalized.retainedCount)
    }

    @Test
    fun `全未命中落无变化态成品原样带回`() {
        // 红点：无命中却落 Normalized，或成品被改动，本用例红。
        val result = normalizer.normalize("你好", table)
        assertEquals("Unchanged", stateName(result))
        val unchanged = asUnchanged(result)
        assertEquals("你好", unchanged.text)
        assertEquals(2, unchanged.records.size)
        assertTrue(unchanged.records.all { !it.mapped })
    }

    @Test
    fun `单字未命中落无变化态`() {
        // 红点：单字未命中被误判成品或拒绝，本用例红。
        val result = normalizer.normalize("好", table)
        assertEquals("Unchanged", stateName(result))
        assertEquals("好", asUnchanged(result).text)
    }

    @Test
    fun `未命中记录归一字等于原字且下标对齐`() {
        // 红点：保留记录的 normalized 被写成别的字，或下标错位，本用例红。
        val result = normalizer.normalize("X裡Y", table)
        val normalized = asNormalized(result)
        val retained = normalized.records.filter { !it.mapped }
        assertEquals(2, retained.size)
        assertEquals("X", retained[0].original)
        assertEquals("X", retained[0].normalized)
        assertEquals(0, retained[0].startIndex)
        assertEquals("Y", retained[1].original)
        assertEquals("Y", retained[1].normalized)
        assertEquals(2, retained[1].startIndex)
    }

    @Test
    fun `同键映射多值歧义显式拒绝不猜选`() {
        // 红点：歧义被静默取首个值或落成品，本用例红。
        val ambiguous = listOf("臺" to "台", "臺" to "臺")
        val result = normalizer.normalize("臺", ambiguous)
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(GlyphRejectReason.AMBIGUOUS_KEY, rejected.reason)
        assertTrue(rejected.detail.contains("同键"))
    }

    @Test
    fun `映射键多字符拒绝`() {
        // 红点：多字符键被截成首字收录，本用例红。
        val badKey = listOf("臺灣" to "台")
        val result = normalizer.normalize("臺", badKey)
        assertEquals("Rejected", stateName(result))
        assertEquals(GlyphRejectReason.KEY_NOT_SINGLE_CHAR, asRejected(result).reason)
    }

    @Test
    fun `映射值多字符拒绝`() {
        // 红点：多字符值被拼成多字替换，本用例红。
        val badValue = listOf("臺" to "台湾")
        val result = normalizer.normalize("臺", badValue)
        assertEquals("Rejected", stateName(result))
        assertEquals(GlyphRejectReason.VALUE_NOT_SINGLE_CHAR, asRejected(result).reason)
    }

    @Test
    fun `映射表为空显式拒绝不按全保留放行`() {
        // 红点：空表被当成「全未命中」落 Unchanged，本用例红。
        val result = normalizer.normalize("臺", emptyList())
        assertEquals("Rejected", stateName(result))
        assertEquals(GlyphRejectReason.EMPTY_TABLE, asRejected(result).reason)
    }

    @Test
    fun `输入为空拒绝`() {
        // 红点：空串落无变化态或抛异常，本用例红。
        val result = normalizer.normalize("", table)
        assertEquals("Rejected", stateName(result))
        assertEquals(GlyphRejectReason.EMPTY_INPUT, asRejected(result).reason)
    }

    @Test
    fun `输入超上限显式拒绝不截断`() {
        // 红点：超长输入被截断继续归一，本用例红。
        val raw = "字".repeat(VariantGlyphLimits.MAX_INPUT_LENGTH + 1)
        val result = normalizer.normalize(raw, table)
        assertEquals("Rejected", stateName(result))
        val rejected = asRejected(result)
        assertEquals(GlyphRejectReason.OVERLONG_INPUT, rejected.reason)
        assertEquals(raw, rejected.text)
    }

    @Test
    fun `映射表条目超上限拒绝不静默裁条`() {
        // 红点：大表被裁条收录或落成品，本用例红。
        val oversized = List(VariantGlyphLimits.MAX_TABLE_ENTRIES + 1) { "k$it" to "x" }
        val result = normalizer.normalize("臺", oversized)
        assertEquals("Rejected", stateName(result))
        assertEquals(GlyphRejectReason.TABLE_TOO_LARGE, asRejected(result).reason)
    }

    @Test
    fun `归一成品再归一保持不变幂等`() {
        // 红点：成品中的归一字被二次回扫替换，本用例红。
        val first = asNormalized(normalizer.normalize("臺灣", table))
        val second = normalizer.normalize(first.text, table)
        val secondText = when (second) {
            is VariantGlyphState.Normalized -> second.text
            is VariantGlyphState.Unchanged -> second.text
            is VariantGlyphState.Rejected -> second.text
        }
        assertEquals(first.text, secondText)
    }

    @Test
    fun `混合 ASCII 数字标点汉字按扫描序保留`() {
        // 红点：非汉字字符被误改或顺序打乱，本用例红。
        val result = normalizer.normalize("A1-裡，B", table)
        val normalized = asNormalized(result)
        assertEquals("A1-里，B", normalized.text)
        assertEquals(1, normalized.mappedCount)
        assertEquals(5, normalized.retainedCount)
    }

    @Test
    fun `大样本批量抽样计数与成品长度一致`() {
        // 红点：批量扫描时计数与长度漂移，本用例红。
        val raw = List(1_000) { "臺X" }.joinToString("")
        val result = normalizer.normalize(raw, table)
        val normalized = asNormalized(result)
        assertEquals(raw.length, normalized.text.length)
        assertEquals(1_000, normalized.mappedCount)
        assertEquals(1_000, normalized.retainedCount)
    }

    @Test
    fun `记录与事件按原文扫描序确定排列不依赖哈希序`() {
        // 红点：记录 / 事件顺序乱序或两次调用结果不一致，本用例红。
        val raw = "X臺Y灣"
        val first = normalizer.normalize(raw, table)
        val second = normalizer.normalize(raw, table)
        assertEquals(first, second)
        val normalized = asNormalized(first)
        assertEquals(listOf(0, 1, 2, 3), normalized.records.map { it.startIndex })
        assertEquals(
            listOf("Retained", "Mapped", "Retained", "Mapped"),
            normalized.events.map { event ->
                when (event) {
                    is GlyphEvent.Mapped -> "Mapped"
                    is GlyphEvent.Retained -> "Retained"
                    is GlyphEvent.Rejected -> "Rejected"
                }
            },
        )
    }

    @Test
    fun `重复同键同值去重收录仍可归一`() {
        // 红点：重复条目被当歧义拒绝，本用例红。
        val duplicated = listOf("臺" to "台", "臺" to "台")
        val result = normalizer.normalize("臺", duplicated)
        assertEquals("Normalized", stateName(result))
        assertEquals("台", asNormalized(result).text)
    }

    @Test
    fun `拒绝态原样带回原始输入不裁剪清洗`() {
        // 红点：拒绝分支改动 / 裁剪了原文，本用例红。
        val raw = "  臺灣  "
        val result = normalizer.normalize(raw, listOf("bad-key" to "台"))
        val rejected = asRejected(result)
        assertEquals(GlyphRejectReason.KEY_NOT_SINGLE_CHAR, rejected.reason)
        assertEquals(raw, rejected.text)
    }
}
