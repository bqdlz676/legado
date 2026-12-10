package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB213 回归 pin · 字体子集体积预算裁决表现状锁定（只钉既有行为，不新增口径）。
 *
 * 被钉对象：[FontSubsetBudgeter] / [FontSubsetBudget] / [FontSubsetVerdict]。
 * 既有行为由 [FontSubsetBudgeterTest] 覆盖 200KB 边界 / 需裁剪 / 入参非法主路径，
 * 本件只补钉：预算与安全余量常量取值、压缩率上界含本值、非有限压缩率拒绝、
 * 拒绝态原值带回、骨架下限触顶拒绝、需裁剪线性折算字段与超额字节。
 * 断言逐条注释注明源码行号；纯 JVM 驱动，不引用 Android 类型。
 */
class FontPinSubsetBudgetContractTest {

    private companion object {
        const val RATIO = 0.5
    }

    private fun candidate(
        charsetSize: Int = 2000,
        glyphCount: Int = 2000,
        compressedBytes: Long = 100L * 1024,
        hasCff: Boolean = false,
        complexity: GlyphComplexity = GlyphComplexity.MODERATE,
    ) = FontSubsetCandidate(
        charsetSize = charsetSize,
        glyphCount = glyphCount,
        compressedBytes = compressedBytes,
        hasCff = hasCff,
        complexity = complexity,
    )

    // ---------- 预算常量取值（钉现状，不新增口径） ----------

    @Test
    fun `pin budget bytes is 200kb`() {
        // 钉现状：FontSubsetBudget.kt:15 BUDGET_BYTES A8 红线 200KB（切片-14 子集 ≤200KB）
        assertEquals(200L * 1024, FontSubsetBudget.BUDGET_BYTES)
    }

    @Test
    fun `pin safety margin is 16kb`() {
        // 钉现状：FontSubsetBudget.kt:22 SAFETY_MARGIN_BYTES 贴线判定余量 16KB（工程兜底，非规格红线）
        assertEquals(16L * 1024, FontSubsetBudget.SAFETY_MARGIN_BYTES)
    }

    @Test
    fun `pin minimal glyph floor is 101`() {
        // 钉现状：FontSubsetBudget.kt:29 MINIMAL_GLYPH_FLOOR 强制骨架字形下限 101
        assertEquals(101, FontSubsetBudget.MINIMAL_GLYPH_FLOOR)
    }

    // ---------- 压缩率边界 ----------

    @Test
    fun `pin ratio upper bound one is accepted`() {
        // 钉现状：FontSubsetBudget.kt:35 COMPRESSION_RATIO_UPPER 上界含本值 1.0
        // 钉现状：FontSubsetBudgeter.kt:50-52 压缩率 > 上界才拒绝，等于 1.0 合法
        val verdict = FontSubsetBudgeter.adjudicate(candidate(compressedBytes = 100L * 1024), 1.0)

        assertTrue(verdict is FontSubsetVerdict.Accepts)
        assertEquals(100L * 1024, (verdict as FontSubsetVerdict.Accepts).compressedBytes)
    }

    @Test
    fun `pin nan ratio rejected invalid`() {
        // 钉现状：FontSubsetBudgeter.kt:50 压缩率非有限值（NaN）落 INVALID_COMPRESSION_RATIO
        val verdict = FontSubsetBudgeter.adjudicate(candidate(), Double.NaN)

        assertTrue(verdict is FontSubsetVerdict.Rejected)
        assertEquals(
            BudgetReason.INVALID_COMPRESSION_RATIO,
            (verdict as FontSubsetVerdict.Rejected).reason,
        )
    }

    @Test
    fun `pin infinite ratio rejected invalid`() {
        // 钉现状：FontSubsetBudgeter.kt:50 压缩率非有限值（±Infinity）落 INVALID_COMPRESSION_RATIO
        val verdict = FontSubsetBudgeter.adjudicate(candidate(), Double.POSITIVE_INFINITY)

        assertTrue(verdict is FontSubsetVerdict.Rejected)
        assertEquals(
            BudgetReason.INVALID_COMPRESSION_RATIO,
            (verdict as FontSubsetVerdict.Rejected).reason,
        )
    }

    // ---------- 拒绝态原值带回 ----------

    @Test
    fun `pin rejected verdict keeps original inputs`() {
        // 钉现状：FontSubsetBudgeter.kt:117-123 拒绝分支原值原样带回
        // 钉现状：FontSubsetBudget.kt:149-155 Rejected 保留 charsetSize / glyphCount / compressedBytes
        val verdict = FontSubsetBudgeter.adjudicate(
            candidate(charsetSize = 0, glyphCount = 12, compressedBytes = 300L),
            RATIO,
        )

        assertTrue(verdict is FontSubsetVerdict.Rejected)
        val rejected = verdict as FontSubsetVerdict.Rejected
        assertEquals(BudgetReason.ZERO_CHARSET, rejected.reason)
        assertEquals(0, rejected.charsetSize)
        assertEquals(12, rejected.glyphCount)
        assertEquals(300L, rejected.compressedBytes)
    }

    // ---------- 上限触顶：裁字无空间 ----------

    @Test
    fun `pin glyph count at floor rejected no headroom`() {
        // 钉现状：FontSubsetBudgeter.kt:78 glyphCount <= MINIMAL_GLYPH_FLOOR 判骨架下限触顶
        // 钉现状：FontSubsetBudget.kt:29 下限取值 101；触顶超限落 NO_TRIM_HEADROOM
        val verdict = FontSubsetBudgeter.adjudicate(
            candidate(charsetSize = 2000, glyphCount = 101, compressedBytes = 250L * 1024),
            RATIO,
        )

        assertTrue(verdict is FontSubsetVerdict.Rejected)
        assertEquals(BudgetReason.NO_TRIM_HEADROOM, (verdict as FontSubsetVerdict.Rejected).reason)
    }

    // ---------- 需裁剪：线性折算字段 ----------

    @Test
    fun `pin needs subset linear fields and excess bytes`() {
        // 钉现状：FontSubsetBudgeter.kt:74 每字均摊字节；:76 超额字节 = 当前字节 − 预算
        // 钉现状：FontSubsetBudgeter.kt:95 建议字符上限 coerceIn(1, charsetSize − 1)；:100-101 字段回传
        val verdict = FontSubsetBudgeter.adjudicate(
            candidate(charsetSize = 4000, glyphCount = 4000, compressedBytes = 400L * 1024),
            RATIO,
        )

        assertTrue(verdict is FontSubsetVerdict.NeedsSubset)
        val needs = verdict as FontSubsetVerdict.NeedsSubset
        assertEquals(4000, needs.charsetSize)
        assertEquals(2000, needs.suggestedCharLimit)
        assertEquals(200L * 1024, needs.excessBytes)
        assertEquals(400L * 1024 / 4000.0, needs.bytesPerChar, 1e-9)
        assertTrue(needs.suggestedCharLimit < needs.charsetSize)
    }
}
