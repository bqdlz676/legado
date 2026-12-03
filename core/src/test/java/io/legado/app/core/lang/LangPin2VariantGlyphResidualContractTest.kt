package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [VariantGlyphNormalizer] 残留分支回归 pin 测试（LangPin2 第二批；纯 JVM，只用 org.junit，
 * 不引 Android / androidx / io.legado.app.ui.* 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [VariantGlyphNormalizer] 既有公开入口的既有
 * 分支行为逐条钉死（W22：只钉既有行为）。既有 [VariantGlyphNormalizerTest] 与 WB207
 * [LangPinVariantGlyphContractTest] 已覆盖单字 / 整串命中、部分命中保留、计数自洽、零命中
 * 无变化态、歧义拒绝、键 / 值非单字符、空表 / 空输入 / 输入超上限 / 表超上限、重复同键同值
 * 去重、幂等、扫描序与两次调用一致；本件只补既有测试未显式钉的残留分支：校验先后顺序中
 * 超长先于空表、空表先于坏键、坏键先于坏值，歧义明细回显两个归一字与原文带回，表超上限
 * 原样带回，命中 / 未命中记录字段对位，重复条目去重后命中计数为一。阈值沿用源码当前取值，源码
 * 无规格条文处写「沿用既有实现，不新增口径」。本件不触碰 NumeralRangeParser（WB184）与
 * Numeral* pin 层。
 *
 * 被 pin 源码：
 *  - core/src/main/java/io/legado/app/core/lang/VariantGlyphNormalizer.kt
 *  - core/src/main/java/io/legado/app/core/lang/VariantGlyphState.kt
 *
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class LangPin2VariantGlyphResidualContractTest {

    /** 样例映射表：繁体 → 简体正体；键值均为单字符。 */
    private val table: List<Pair<String, String>> = listOf(
        "臺" to "台",
    )

    /** 从拒绝结论里取 Rejected 分支；该落成品 / 无变化态却落拒绝时抛 ClassCastException。 */
    private fun asRejected(result: VariantGlyphState): VariantGlyphState.Rejected =
        result as VariantGlyphState.Rejected

    // ---- 校验先后顺序 ----

    /** 校验顺序：输入超上限先于空表判定；超长串 + 空表落 OVERLONG_INPUT，不继续洗表。 */
    @Test
    fun pin_validationOrder_overlongOutranksEmptyTable() {
        // VariantGlyphNormalizer.kt:47-50 ② 输入超上限先于 L51-54 ③ 表空
        val raw = "字".repeat(VariantGlyphLimits.MAX_INPUT_LENGTH + 1)
        val result = asRejected(VariantGlyphNormalizer.normalize(raw, emptyList()))
        assertEquals(GlyphRejectReason.OVERLONG_INPUT, result.reason)
    }

    /** 校验顺序：空表先于坏键判定；空表落 EMPTY_TABLE，非空坏键表才落 KEY_NOT_SINGLE_CHAR。 */
    @Test
    fun pin_validationOrder_emptyTableOutranksBadKey() {
        // VariantGlyphNormalizer.kt:51-54 ③ 表空先于 L60-65 ⑤ 键非单字符
        val emptyTable = asRejected(VariantGlyphNormalizer.normalize("臺", emptyList()))
        assertEquals(GlyphRejectReason.EMPTY_TABLE, emptyTable.reason)
        val badKey = asRejected(
            VariantGlyphNormalizer.normalize("臺", listOf("bad-key" to "台")),
        )
        assertEquals(GlyphRejectReason.KEY_NOT_SINGLE_CHAR, badKey.reason)
    }

    /** 校验顺序：坏键先于坏值判定；多字符键在值校验之前返回，不落到 VALUE_NOT_SINGLE_CHAR。 */
    @Test
    fun pin_validationOrder_badKeyOutranksBadValue() {
        // VariantGlyphNormalizer.kt:60-65 ⑤ 键非单字符返回先于 L66-71 ⑥ 值非单字符
        val result = asRejected(
            VariantGlyphNormalizer.normalize("臺", listOf("bad-key" to "bad-value")),
        )
        assertEquals(GlyphRejectReason.KEY_NOT_SINGLE_CHAR, result.reason)
    }

    // ---- 拒绝分支 ----

    /** 同键多值歧义：明细回显两个归一字，原始输入原样带回，事件末位为拒绝事件。 */
    @Test
    fun pin_ambiguousKeyRejectsBothValuesAndEchoesRaw() {
        // VariantGlyphNormalizer.kt:75-80 同键不同值落 AMBIGUOUS_KEY，detail 带前值与新值
        // VariantGlyphState.kt:148-153 Rejected.text 原样带回，末位为拒绝事件
        val raw = "臺"
        val ambiguous = listOf("臺" to "台", "臺" to "灣")
        val result = asRejected(VariantGlyphNormalizer.normalize(raw, ambiguous))
        assertEquals(GlyphRejectReason.AMBIGUOUS_KEY, result.reason)
        assertTrue(result.detail.contains("台"))
        assertTrue(result.detail.contains("灣"))
        assertEquals(raw, result.text)
        assertTrue(result.events.last() is GlyphEvent.Rejected)
    }

    /** 映射表超上限拒绝：不静默裁条，原始输入原样带回，事件末位为拒绝事件。 */
    @Test
    fun pin_tableTooLargeRejectEchoesRaw() {
        // VariantGlyphNormalizer.kt:55-58 entries.size > MAX_TABLE_ENTRIES → TABLE_TOO_LARGE
        // VariantGlyphState.kt:42 MAX_TABLE_ENTRIES = 100_000（源码兜底口径，不新增口径）
        val oversized = List(VariantGlyphLimits.MAX_TABLE_ENTRIES + 1) { "a" to "b" }
        val raw = "臺"
        val result = asRejected(VariantGlyphNormalizer.normalize(raw, oversized))
        assertEquals(GlyphRejectReason.TABLE_TOO_LARGE, result.reason)
        assertEquals(raw, result.text)
        assertTrue(result.events.last() is GlyphEvent.Rejected)
    }

    // ---- 记录字段对位 ----

    /** 命中记录：下标、原字、归一字与命中标记逐字段对位；未命中记录归一字等于原字。 */
    @Test
    fun pin_mappedAndRetainedRecordFieldsAligned() {
        // VariantGlyphNormalizer.kt:92 命中记录 Mapped(target)；L98 未命中记录 normalized=原字
        // VariantGlyphState.kt:85-90 GlyphRecord 下标 / 原字 / 归一字 / 命中标记
        val result = VariantGlyphNormalizer.normalize("X臺Y", table)
        val normalized = result as VariantGlyphState.Normalized
        val mapped = normalized.records.first { it.mapped }
        assertEquals(1, mapped.startIndex)
        assertEquals("臺", mapped.original)
        assertEquals("台", mapped.normalized)
        val retained = normalized.records.filter { !it.mapped }
        assertEquals(listOf("X", "Y"), retained.map { it.original })
        assertEquals(listOf("X", "Y"), retained.map { it.normalized })
        assertEquals(listOf(0, 2), retained.map { it.startIndex })
    }

    // ---- 去重口径 ----

    /** 重复同键同值条目去重收录：成品正常归一，命中计数只计一处，不当歧义拒绝。 */
    @Test
    fun pin_duplicateSameKeyValueDedupNormalizes() {
        // VariantGlyphNormalizer.kt:75-80 putIfAbsent：同键同值去重，不触发 L76-79 歧义分支
        val duplicated = listOf("臺" to "台", "臺" to "台")
        val result = VariantGlyphNormalizer.normalize("臺", duplicated)
        val normalized = result as VariantGlyphState.Normalized
        assertEquals("台", normalized.text)
        assertEquals(1, normalized.mappedCount)
        assertEquals(0, normalized.retainedCount)
    }
}
