package io.legado.app.core.theme

import io.legado.app.core.theme.ContrastAuditContract.AuditEntry
import io.legado.app.core.theme.ContrastAuditContract.AuditMode
import io.legado.app.core.theme.ContrastAuditContract.AuditRole
import io.legado.app.core.theme.ContrastAuditContract.AuditedPair
import io.legado.app.core.theme.ContrastAuditContract.ContrastAuditOutcome
import io.legado.app.core.theme.ContrastAuditContract.Contract
import io.legado.app.core.theme.ContrastAuditContract.LightnessDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 对比度审计契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 * 锁定：黑白 21:1、同色 1:1；正文 4.5 / 大字 3.0 / 夜间另一套阈值；半透明先叠合；
 * 建议只动明度；压暗 / 提亮偏移符号量级正确；空表 / 未知模式 / 非法色值 / 端点不足各有边界态；同输入逐项相等。
 */
class ContrastAuditTest {

    /** 亮纸底色：纯白，亮色档主路径。 */
    private val whiteBg = "#FFFFFF"

    /** 夜读底色：近黑偏冷，暗色档主路径。 */
    private val darkBg = "#141416"

    private fun audit(background: String, mode: AuditMode?, entries: List<AuditEntry>,
        bodyMin: Double? = null, largeMin: Double? = null) =
        Contract.audit(background, mode, entries, bodyMin, largeMin)

    private fun entry(role: AuditRole, foreground: String, large: Boolean = false) =
        AuditEntry(role = role, foreground = foreground, large = large)

    private fun requirePassed(o: ContrastAuditOutcome): ContrastAuditOutcome.Passed {
        assertEquals("应通过，实得 $o", true, o is ContrastAuditOutcome.Passed); return o as ContrastAuditOutcome.Passed
    }

    private fun requireAdjusted(o: ContrastAuditOutcome): ContrastAuditOutcome.Adjusted {
        assertEquals("应可返修，实得 $o", true, o is ContrastAuditOutcome.Adjusted); return o as ContrastAuditOutcome.Adjusted
    }

    private fun requireFailed(o: ContrastAuditOutcome): ContrastAuditOutcome.Failed {
        assertEquals("应不可返修，实得 $o", true, o is ContrastAuditOutcome.Failed); return o as ContrastAuditOutcome.Failed
    }

    private fun requireInsufficient(o: ContrastAuditOutcome): ContrastAuditOutcome.InsufficientData {
        assertEquals("应数据不足，实得 $o", true, o is ContrastAuditOutcome.InsufficientData)
        return o as ContrastAuditOutcome.InsufficientData
    }

    private fun firstPair(o: ContrastAuditOutcome): AuditedPair {
        val report = when (o) {
            is ContrastAuditOutcome.Passed -> o.report
            is ContrastAuditOutcome.Adjusted -> o.report
            is ContrastAuditOutcome.Failed -> o.report
            is ContrastAuditOutcome.InsufficientData -> error("InsufficientData 无报告：${o.reason}")
        }
        return report.entries.first()
    }

    @Test
    fun `black on white reaches twenty one to one`() {
        // 极值：纯黑对纯白是 WCAG 上限 21:1，比值不得越出 [1,21]。
        val pair = requirePassed(audit(whiteBg, AuditMode.LIGHT,
            listOf(entry(AuditRole.BODY, "#000000")))).report.entries.first()
        assertEquals("黑白对比 21.0", Contract.MAX_CONTRAST_RATIO, pair.contrast, Contract.EPS)
        assertTrue("对比落在 [1,21]", pair.contrast in 1.0..21.0)
    }

    @Test
    fun `identical foreground background contrast one to one`() {
        // 边界·同色：前景底色完全相同，对比恒 1:1，显式 Failed。
        val failed = requireFailed(audit(whiteBg, AuditMode.LIGHT, listOf(entry(AuditRole.BODY, "#FFFFFF"))))
        assertEquals("同色对比 1.0", Contract.MIN_CONTRAST_RATIO, failed.worst.contrast, Contract.EPS)
        assertTrue("理由须说明完全相同", failed.reason.contains("完全相同"))
    }

    @Test
    fun `dark body on light paper passes body threshold`() {
        // 主路径·正文：#1A1A1A 对白纸约 17.4:1，达正文档 4.5:1。
        val body = requirePassed(audit(whiteBg, AuditMode.LIGHT,
            listOf(entry(AuditRole.BODY, "#1A1A1A")))).report.entries.first()
        assertTrue("正文对比 ${body.contrast} ≥ ${Contract.LIGHT_BODY_MIN}",
            body.contrast >= Contract.LIGHT_BODY_MIN - Contract.EPS)
        assertEquals("正文标记达标", true, body.passed)
    }

    @Test
    fun `large text passes at three to one below body floor`() {
        // 大字档：#808080 约 3.95:1，低于正文 4.5、高于大字 3.0；抬大字通过，按正文不通过。
        val large = requirePassed(audit(whiteBg, AuditMode.LIGHT,
            listOf(entry(AuditRole.LINK, "#808080", large = true)))).report.entries.first()
        assertTrue("大字对比 ${large.contrast} ≥ ${Contract.LIGHT_LARGE_MIN}",
            large.contrast >= Contract.LIGHT_LARGE_MIN - Contract.EPS)
        val bodyOutcome = audit(whiteBg, AuditMode.LIGHT, listOf(entry(AuditRole.LINK, "#808080")))
        assertTrue("同色按正文不应通过，实得 $bodyOutcome", bodyOutcome !is ContrastAuditOutcome.Passed)
    }

    @Test
    fun `night mode applies relaxed body threshold`() {
        // 夜间阈值：#767676 对夜读底约 4.05:1；暗色档 4.0 放行，亮色档正文 4.5 不放行。
        val dark = requirePassed(audit(darkBg, AuditMode.DARK,
            listOf(entry(AuditRole.BODY, "#767676")))).report.entries.first()
        assertTrue("夜间对比 ${dark.contrast} ≥ ${Contract.DARK_BODY_MIN}",
            dark.contrast >= Contract.DARK_BODY_MIN - Contract.EPS)
        val lightOutcome = audit(darkBg, AuditMode.LIGHT, listOf(entry(AuditRole.BODY, "#767676")))
        assertTrue("同色亮色正文不应通过，实得 $lightOutcome", lightOutcome !is ContrastAuditOutcome.Passed)
    }

    @Test
    fun `semi transparent foreground blends over background`() {
        // 透明度：#80808080（α 0x80）叠白底，等效 RGB (191,191,191)，对比按等效色算。
        val pair = firstPair(audit(whiteBg, AuditMode.LIGHT, listOf(entry(AuditRole.SECONDARY, "#80808080"))))
        assertEquals("叠合后 R", 191, pair.effectiveForeground.first)
        assertEquals("叠合后 G", 191, pair.effectiveForeground.second)
        assertEquals("叠合后 B", 191, pair.effectiveForeground.third)
        val expected = Contract.contrastRatio(Triple(191, 191, 191), Triple(255, 255, 255))
        assertEquals("按等效色算对比", expected, pair.contrast, Contract.EPS)
    }

    @Test
    fun `subthreshold entry yields foreground suggestion`() {
        // 不达标给建议：#999999 对白纸约 2.85:1 低于 4.5，落 Adjusted 且建议非空。
        val adjusted = requireAdjusted(audit(whiteBg, AuditMode.LIGHT,
            listOf(entry(AuditRole.BODY, "#999999"))))
        assertEquals("建议条目数", 1, adjusted.suggestions.size)
        val suggestion = adjusted.suggestions.first()
        assertEquals("被建议角色为正文", AuditRole.BODY, suggestion.role)
        assertTrue("预估对比回到下限以上",
            suggestion.estimatedContrast >= Contract.LIGHT_BODY_MIN - Contract.EPS)
        assertTrue("建议说明非空", suggestion.note.isNotEmpty())
    }

    @Test
    fun `suggestion preserves hue and saturation moves only lightness`() {
        // 建议只动明度：色相 / 饱和度逐项相等，仅明度变化；底色不动。
        val adjusted = requireAdjusted(audit(whiteBg, AuditMode.LIGHT,
            listOf(entry(AuditRole.BODY, "#999999"))))
        val suggestion = adjusted.suggestions.first()
        assertEquals("色相不变", suggestion.originalHsl.hue, suggestion.targetHsl.hue, Contract.EPS)
        assertEquals("饱和度不变", suggestion.originalHsl.saturation,
            suggestion.targetHsl.saturation, Contract.EPS)
        assertTrue("明度必须变化",
            Math.abs(suggestion.targetHsl.lightness - suggestion.originalHsl.lightness) > Contract.EPS)
    }

    @Test
    fun `lightness delta darkens on light paper`() {
        // 亮色纸本：底色更亮，前景压暗，偏移为负，方向 DARKEN，量级不越 [-1,1]。
        val suggestion = requireAdjusted(audit(whiteBg, AuditMode.LIGHT,
            listOf(entry(AuditRole.BODY, "#999999")))).suggestions.first()
        assertEquals("方向压暗", LightnessDirection.DARKEN, suggestion.direction)
        assertTrue("偏移为负", suggestion.lightnessDelta < -Contract.EPS)
        assertTrue("偏移落在 [-1,1]", suggestion.lightnessDelta in -1.0..1.0)
    }

    @Test
    fun `lightness delta lightens on dark ground`() {
        // 暗色夜读：底色更暗，前景提亮，偏移为正，方向 LIGHTEN。
        val suggestion = requireAdjusted(audit(darkBg, AuditMode.DARK,
            listOf(entry(AuditRole.BODY, "#333333")))).suggestions.first()
        assertEquals("方向提亮", LightnessDirection.LIGHTEN, suggestion.direction)
        assertTrue("偏移为正", suggestion.lightnessDelta > Contract.EPS)
        assertTrue("偏移落在 [-1,1]", suggestion.lightnessDelta in -1.0..1.0)
    }

    @Test
    fun `empty palette rejected as insufficient data`() {
        // 边界·空表：无条目可审，落 InsufficientData，不按空报告兜底。
        requireInsufficient(audit(whiteBg, AuditMode.LIGHT, emptyList()))
    }

    @Test
    fun `illegal hex format rejected`() {
        // 边界·格式非法：非十六进制 / 长度不符 / 空串，一律 InsufficientData，不截断。
        requireInsufficient(audit(whiteBg, AuditMode.LIGHT, listOf(entry(AuditRole.BODY, "#GGGGGG"))))
        requireInsufficient(audit(whiteBg, AuditMode.LIGHT, listOf(entry(AuditRole.BODY, "#12"))))
        requireInsufficient(audit(whiteBg, AuditMode.LIGHT, listOf(entry(AuditRole.BODY, "#12345"))))
        requireInsufficient(audit(whiteBg, AuditMode.LIGHT, listOf(entry(AuditRole.BODY, ""))))
    }

    @Test
    fun `unknown mode rejected as insufficient data`() {
        // 边界·模式未知：null 不猜亮色 / 暗色，交上层显式传枚举。
        requireInsufficient(audit(whiteBg, null, listOf(entry(AuditRole.BODY, "#1A1A1A"))))
    }

    @Test
    fun `endpoint still insufficient fails with out of range reason`() {
        // 边界·端点不足：#F5F5F5 上纯黑约 19.26:1，抬下限 21:1 后明度到端点仍不足，显式 Failed。
        val failed = requireFailed(audit("#F5F5F5", AuditMode.LIGHT,
            listOf(entry(AuditRole.BODY, "#333333")), bodyMin = 21.0))
        assertTrue("最差条目对比低于极值", failed.worst.contrast < Contract.MAX_CONTRAST_RATIO)
        assertTrue("理由说明端点 / 越界", failed.reason.contains("端点") || failed.reason.contains("越出"))
    }

    @Test
    fun `divider role uses graphic threshold`() {
        // 图形档：分隔线恒走 3.0；#808080 约 3.95:1 作分隔线通过，同色作正文不达 4.5。
        val divider = requirePassed(audit(whiteBg, AuditMode.LIGHT,
            listOf(entry(AuditRole.DIVIDER, "#808080")))).report.entries.first()
        assertEquals("分隔线按图形档达标", true, divider.passed)
        val bodyOutcome = audit(whiteBg, AuditMode.LIGHT, listOf(entry(AuditRole.BODY, "#808080")))
        assertTrue("同色按正文不应通过，实得 $bodyOutcome", bodyOutcome !is ContrastAuditOutcome.Passed)
    }

    @Test
    fun `deterministic same input produces identical report`() {
        // 确定性：同输入两次审计，角色 / 等效色 / 对比 / 阈值逐项相等；不读时钟随机源。
        val entries = listOf(
            entry(AuditRole.BODY, "#1A1A1A"),
            entry(AuditRole.SECONDARY, "#595959"),
            entry(AuditRole.LINK, "#808080", large = true),
        )
        val first = requirePassed(audit(whiteBg, AuditMode.LIGHT, entries))
        val second = requirePassed(audit(whiteBg, AuditMode.LIGHT, entries))
        first.report.entries.zip(second.report.entries).forEach { (a, b) ->
            assertEquals("角色一致", a.role, b.role)
            assertEquals("等效色一致", a.effectiveForeground, b.effectiveForeground)
            assertEquals("对比一致", a.contrast, b.contrast, Contract.EPS)
            assertEquals("阈值一致", a.threshold, b.threshold, Contract.EPS)
        }
    }

    @Test
    fun `non finite threshold yields insufficient data`() {
        // 边界·非有限：NaN / ±Infinity 下限无法参与对比链，落 InsufficientData，不取默认。
        requireInsufficient(audit(whiteBg, AuditMode.LIGHT, listOf(entry(AuditRole.BODY, "#1A1A1A")),
            bodyMin = Double.NaN))
        requireInsufficient(audit(whiteBg, AuditMode.LIGHT, listOf(entry(AuditRole.BODY, "#1A1A1A")),
            largeMin = Double.POSITIVE_INFINITY))
    }
}
