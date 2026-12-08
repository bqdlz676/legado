package io.legado.app.core.skindeepen

import io.legado.app.core.skindeepen.audit.AuditEntry
import io.legado.app.core.skindeepen.audit.AuditOutcome
import io.legado.app.core.skindeepen.audit.AuditRole
import io.legado.app.core.skindeepen.audit.ContrastGuard
import io.legado.app.core.skindeepen.audit.AuditStatsRecorder
import io.legado.app.core.skindeepen.audit.LightnessDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 对比度守卫单测（纯 JVM，不依赖 Android / Compose 运行时）。
 * 锁定：黑白 21:1 达标、同色 1:1 不达、三级阈值分流、亮底压暗 / 暗底提亮、
 * 原色不改写、对比落在 [1,21]、worst 缺口最大、空条目数据不足、确定性、画像累计。
 */
class AuditTest {

    /** 亮纸底色：纯白，亮色档主路径。 */
    private val whiteBg = 0xFFFFFFFFL

    /** 夜读底色：近黑偏冷，暗色档主路径。 */
    private val darkBg = 0xFF141416L

    private fun entry(role: AuditRole, foreground: Long) = AuditEntry(role = role, foreground = foreground)

    private fun requirePassed(outcome: AuditOutcome) =
        outcome as AuditOutcome.Passed

    private fun requireReviewed(outcome: AuditOutcome) =
        outcome as AuditOutcome.Reviewed

    private fun requireInsufficient(outcome: AuditOutcome) =
        outcome as AuditOutcome.Insufficient

    @Test
    fun `black on white reaches twenty one to one`() {
        // 极值：纯黑对纯白是 WCAG 上限 21:1，正文档达标。
        val passed = requirePassed(
            ContrastGuard.audit(whiteBg, listOf(entry(AuditRole.BODY, 0xFF000000L))),
        )
        val verdict = passed.entries.first()
        assertEquals("黑白对比 21.0", ContrastGuard.MAX_CONTRAST_RATIO, verdict.contrast, ContrastGuard.EPS)
        assertTrue("对比落在 [1,21]", verdict.contrast in 1.0..21.0)
        assertTrue("正文标记达标", verdict.passed)
    }

    @Test
    fun `identical foreground background fails at one to one`() {
        // 边界·同色：前景底色完全相同，对比恒 1:1，显式不达并带原因。
        val reviewed = requireReviewed(
            ContrastGuard.audit(whiteBg, listOf(entry(AuditRole.BODY, 0xFFFFFFFFL))),
        )
        val verdict = reviewed.entries.first()
        assertEquals("同色对比 1.0", 1.0, verdict.contrast, ContrastGuard.EPS)
        assertTrue("不达原因含下限", verdict.reason.contains("下限"))
    }

    @Test
    fun `sub threshold body entry carries darken suggestion on light paper`() {
        // 不达给建议：#999 对白纸约 2.85:1 低于正文 4.5；亮底建议压暗，偏移为负。
        val reviewed = requireReviewed(
            ContrastGuard.audit(whiteBg, listOf(entry(AuditRole.BODY, 0xFF999999L))),
        )
        val suggestion = reviewed.entries.first().suggestion
        assertTrue("建议非空", suggestion != null)
        assertEquals("方向压暗", LightnessDirection.DARKEN, suggestion?.direction)
        assertTrue("偏移为负", (suggestion?.lightnessDelta ?: 0.0) < -ContrastGuard.EPS)
        assertTrue("偏移落在 [-1,1]", (suggestion?.lightnessDelta ?: 0.0) in -1.0..1.0)
        assertTrue("建议说明非空", suggestion?.note?.isNotEmpty() == true)
    }

    @Test
    fun `sub threshold entry carries lighten suggestion on dark ground`() {
        // 暗底：#333 对夜读底对比不足；暗底建议提亮，偏移为正。
        val reviewed = requireReviewed(
            ContrastGuard.audit(darkBg, listOf(entry(AuditRole.BODY, 0xFF333333L))),
        )
        val suggestion = reviewed.entries.first().suggestion
        assertEquals("方向提亮", LightnessDirection.LIGHTEN, suggestion?.direction)
        assertTrue("偏移为正", (suggestion?.lightnessDelta ?: 0.0) > ContrastGuard.EPS)
    }

    @Test
    fun `secondary role relaxes to three to one`() {
        // 次文档：#808080 约 3.95:1，过次文 3.0，按正文 4.5 不达。
        val secondary = requirePassed(
            ContrastGuard.audit(whiteBg, listOf(entry(AuditRole.SECONDARY, 0xFF808080L))),
        )
        assertTrue("次文达标", secondary.entries.first().passed)
        val bodyOutcome = ContrastGuard.audit(whiteBg, listOf(entry(AuditRole.BODY, 0xFF808080L)))
        assertTrue("同色按正文不达", bodyOutcome is AuditOutcome.Reviewed)
    }

    @Test
    fun `accent role keeps body floor`() {
        // 强调档：可读性按正文档 4.5；#808080 约 3.95:1，强调亦不达。
        val accentOutcome = ContrastGuard.audit(whiteBg, listOf(entry(AuditRole.ACCENT, 0xFF808080L)))
        assertTrue("强调不达 4.5", accentOutcome is AuditOutcome.Reviewed)
        val accent = requireReviewed(accentOutcome).entries.first()
        assertEquals("强调下限 4.5", 4.5, accent.threshold, ContrastGuard.EPS)
    }

    @Test
    fun `original foreground color preserved unchanged`() {
        // 守卫只读：不达条目回传的前景色与入参逐项相等，不改写原色。
        // 夹具取不达正文档的中灰 #888（对白底约 3.55:1 < 4.5），保证落 Reviewed 态。
        val original = 0xFF888888L
        val reviewed = requireReviewed(
            ContrastGuard.audit(whiteBg, listOf(entry(AuditRole.BODY, original))),
        )
        assertEquals("原色回传", original, reviewed.entries.first().foreground)
    }

    @Test
    fun `empty entries reported insufficient`() {
        // 边界·空表：无条目可审，落 Insufficient，不按空报告兜底。
        val insufficient = requireInsufficient(ContrastGuard.audit(whiteBg, emptyList()))
        assertTrue("数据不足原因非空", insufficient.reason.isNotEmpty())
    }

    @Test
    fun `worst entry is largest contrast gap`() {
        // worst 口径：两条不达，缺口最大者进 worst；#999 比 #888 缺口更大。
        val reviewed = requireReviewed(
            ContrastGuard.audit(
                whiteBg,
                listOf(entry(AuditRole.BODY, 0xFF888888L), entry(AuditRole.BODY, 0xFF999999L)),
            ),
        )
        assertEquals("worst 为缺口最大条", 0xFF999999L, reviewed.worst.foreground)
        assertTrue("worst 确为不达", !reviewed.worst.passed)
    }

    @Test
    fun `same input audits identical deterministically`() {
        // 确定性：同输入两次审计，角色 / 对比 / 阈值 / 达标标记逐项相等；不读时钟随机源。
        val entries = listOf(
            entry(AuditRole.BODY, 0xFF1A1A1AL),
            entry(AuditRole.SECONDARY, 0xFF595959L),
            entry(AuditRole.BODY, 0xFF999999L),
        )
        val first = ContrastGuard.audit(whiteBg, entries)
        val second = ContrastGuard.audit(whiteBg, entries)
        val a = (first as AuditOutcome.Reviewed).entries
        val b = (second as AuditOutcome.Reviewed).entries
        assertEquals("条目数一致", a.size, b.size)
        a.zip(b).forEach { (x, y) ->
            assertEquals("角色一致", x.role, y.role)
            assertEquals("对比一致", x.contrast, y.contrast, ContrastGuard.EPS)
            assertEquals("阈值一致", x.threshold, y.threshold, ContrastGuard.EPS)
            assertEquals("达标一致", x.passed, y.passed)
        }
    }

    @Test
    fun `recorder accumulates checked fail and suggestions`() {
        // 画像累计：一轮全达标 + 一轮不达，分量逐次累加；Insufficient 也计轮次。
        val recorder = AuditStatsRecorder()
        recorder.record(ContrastGuard.audit(whiteBg, listOf(entry(AuditRole.BODY, 0xFF1A1A1AL))))
        recorder.record(ContrastGuard.audit(whiteBg, listOf(entry(AuditRole.BODY, 0xFF999999L))))
        recorder.record(ContrastGuard.audit(whiteBg, emptyList()))
        val stats = recorder.snapshot()
        assertEquals("累计三轮", 3, stats.rounds)
        assertEquals("校验累计 2 条", 2, stats.checkedCount)
        assertEquals("不达累计 1 条", 1, stats.failCount)
        assertEquals("建议累计 1 条", 1, stats.suggestionCount)
    }

    @Test
    fun `passed entry carries no suggestion`() {
        // 达标条目不出建议：suggestion 为 null，不挂空方向 / 空偏移。
        val passed = requirePassed(
            ContrastGuard.audit(darkBg, listOf(entry(AuditRole.BODY, 0xFFE8E8E8L))),
        )
        assertNull("达标无建议", passed.entries.first().suggestion)
    }
}
