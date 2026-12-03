package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [VariantGlyphNormalizer] 回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，
 * 不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [VariantGlyphNormalizer] 既有公开入口的既有
 * 分支行为逐条钉死：每条断言注释标注被 pin 的源码文件与行号；阈值沿用源码当前取值，源码
 * 常量无规格条文处写「沿用既有实现，不新增口径」。既有 [VariantGlyphNormalizerTest] 已覆盖
 * 单字 / 整串命中、部分命中保留、歧义拒绝、键值非单字符、空表 / 空输入 / 超上限 / 表超上限、
 * 重复同键同值去重、幂等与扫描序；本件只补既有测试未钉的计数一致性、无变化态留痕、校验先后
 * 顺序、拒绝原样带回、上限常量冻结与两次调用确定一致。
 *
 * 〔覆盖〕正常路径（混合命中计数自洽）、边界值（零命中落无变化态且记录全保留）、拒绝分支
 * （空输入优先于空表、拒绝原样带回且末位拒绝事件）、上限触顶（超上限拒绝 + 常量冻结）、
 * 确定序（同输入两次逐字段一致、记录下标升序）。
 */
class LangPinVariantGlyphContractTest {

    /** 样例映射表：繁体 / 异体 → 简体正体；键值均为单字符。 */
    private val table: List<Pair<String, String>> = listOf(
        "臺" to "台",
        "灣" to "湾",
        "裡" to "里",
    )

    // ---- 正常路径 ----

    /** 混合命中：替换数 + 保留数恒等于记录条数，成品逐字对位。 */
    @Test
    fun pin_normalMixedHit_countsConsistent() {
        // VariantGlyphNormalizer.kt:88-104 逐字符扫描：命中记 Mapped，未命中记 Retained
        // VariantGlyphNormalizer.kt:113-119 Normalized 带 mappedCount / retainedCount
        val result = VariantGlyphNormalizer.normalize("臺A灣", table)
        val normalized = result as VariantGlyphState.Normalized
        assertEquals("台A湾", normalized.text)
        assertEquals(2, normalized.mappedCount)
        assertEquals(1, normalized.retainedCount)
        assertEquals(normalized.records.size, normalized.mappedCount + normalized.retainedCount)
        assertEquals(listOf(true, false, true), normalized.records.map { it.mapped })
    }

    // ---- 边界值 ----

    /** 零命中落无变化态：成品原样带回，逐条记录均为未命中保留，不补默认值。 */
    @Test
    fun pin_zeroHit_unchangedEchoesRaw() {
        // VariantGlyphNormalizer.kt:106-112 mappedCount == 0 → Unchanged
        // VariantGlyphState.kt:137-141 Unchanged：成品原样带回、记录全未命中
        val result = VariantGlyphNormalizer.normalize("你好", table)
        val unchanged = result as VariantGlyphState.Unchanged
        assertEquals("你好", unchanged.text)
        assertEquals(2, unchanged.records.size)
        assertTrue(unchanged.records.all { !it.mapped })
        assertTrue(unchanged.events.all { it is GlyphEvent.Retained })
    }

    // ---- 拒绝分支 ----

    /** 校验先后顺序：空输入先于空表判定，空串 + 空表落 EMPTY_INPUT，不继续洗表。 */
    @Test
    fun pin_validationOrder_emptyInputOutranksEmptyTable() {
        // VariantGlyphNormalizer.kt:43-46 ① 输入空 → EMPTY_INPUT（先于 L51-54 ③ 表空）
        val result = VariantGlyphNormalizer.normalize("", emptyList())
        val rejected = result as VariantGlyphState.Rejected
        assertEquals(GlyphRejectReason.EMPTY_INPUT, rejected.reason)
    }

    /** 拒绝原样带回：原始输入（含前后空白）不裁剪清洗，事件末位为拒绝事件。 */
    @Test
    fun pin_rejectEchoesRawUntrimmed() {
        // VariantGlyphNormalizer.kt:123-131 reject() 末位追加 Rejected 事件、原样带回 raw
        // VariantGlyphState.kt:148-153 Rejected：text 为原始输入串
        val raw = "  臺灣  "
        val result = VariantGlyphNormalizer.normalize(raw, listOf("bad-key" to "台"))
        val rejected = result as VariantGlyphState.Rejected
        assertEquals(GlyphRejectReason.KEY_NOT_SINGLE_CHAR, rejected.reason)
        assertEquals(raw, rejected.text)
        assertTrue(rejected.events.last() is GlyphEvent.Rejected)
    }

    // ---- 上限触顶 ----

    /** 输入超上限拒绝：超过 MAX_INPUT_LENGTH 不截断继续归一，原文原样带回。 */
    @Test
    fun pin_overlongRejectedAboveCeiling() {
        // VariantGlyphNormalizer.kt:47-50 raw.length > MAX_INPUT_LENGTH → OVERLONG_INPUT
        // VariantGlyphState.kt:31 MAX_INPUT_LENGTH = 2_000_000（沿用既有实现，不新增口径）
        val raw = "字".repeat(VariantGlyphLimits.MAX_INPUT_LENGTH + 1)
        val result = VariantGlyphNormalizer.normalize(raw, table)
        val rejected = result as VariantGlyphState.Rejected
        assertEquals(GlyphRejectReason.OVERLONG_INPUT, rejected.reason)
        assertEquals(raw, rejected.text)
    }

    /** 两项公开上限沿用既有取值，钉当前值防漂移。 */
    @Test
    fun pin_frozenLimitsConstants() {
        // VariantGlyphState.kt:31 MAX_INPUT_LENGTH = 2_000_000（沿用 TextNormalizer.kt:59，不新增口径）
        assertEquals(2_000_000, VariantGlyphLimits.MAX_INPUT_LENGTH)
        // VariantGlyphState.kt:42 MAX_TABLE_ENTRIES = 100_000（源码兜底口径，不新增口径）
        assertEquals(100_000, VariantGlyphLimits.MAX_TABLE_ENTRIES)
    }

    // ---- 确定序 ----

    /** 同输入两次调用逐字段一致；记录按下标升序，不依赖哈希序。 */
    @Test
    fun pin_deterministicScanOrder_twoCallsEqual() {
        // VariantGlyphNormalizer.kt:88-104 按原文扫描序追加记录 / 事件
        val raw = "X臺Y灣"
        val first = VariantGlyphNormalizer.normalize(raw, table)
        val second = VariantGlyphNormalizer.normalize(raw, table)
        assertEquals(first, second)
        val normalized = first as VariantGlyphState.Normalized
        val starts = normalized.records.map { it.startIndex }
        assertEquals(listOf(0, 1, 2, 3), starts)
        assertEquals(starts, starts.sorted())
    }
}
