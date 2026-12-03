package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB185 · 卡片导出尺寸裁决状态机单测（纯 JVM，不拉起 Compose / Android 运行时）。
 *
 * 覆盖：常规不降档；总量触上限降一档；连降多档；降到最低仍超拒绝；单边超上限拒绝；
 * 宽 / 高非正拒绝；倍率为零 / 为负 / 超上限 / 低于最低档拒绝；密度非正拒绝；安全整数拒绝；
 * 取整后回算不越上限；幂等；降档单调；边界恰好等于总量 / 单边上限不降档；宽高比保持；
 * 大样本抽样；事件归约与直裁一致；拒绝态带非空原因说明。
 * 夹具数值由同口径 Python 参考实现预演锁定（W23 参考实现预验），未据此声称编译 / 单测通过。
 */
class CardExportSizerTest {

    private val sizer = CardExportSizer

    private fun decide(
        widthDp: Double,
        heightDp: Double,
        scale: Double,
        density: Double,
    ): CardExportSizeState = sizer.decide(
        CardExportSizeRequest(
            contentWidthDp = widthDp,
            contentHeightDp = heightDp,
            requestedScale = scale,
            densityRatio = density,
        ),
    )

    private fun resolved(state: CardExportSizeState): CardExportSizeState.Resolved =
        state as CardExportSizeState.Resolved

    private fun rejected(state: CardExportSizeState): CardExportSizeState.Rejected =
        state as CardExportSizeState.Rejected

    // ─────────────────────────── 主路径：常规不降档 ───────────────────────────

    @Test
    fun `plain request keeps requested scale and does not downgrade`() {
        val state = decide(300.0, 200.0, 1.0, 2.0)

        val ok = resolved(state)
        assertEquals(600, ok.pixelWidth)
        assertEquals(400, ok.pixelHeight)
        assertEquals(1.0, ok.actualScale, 1e-9)
        assertTrue(!ok.downgraded)
    }

    // ─────────────────────────── 总量预算：降档下探 ───────────────────────────

    @Test
    fun `area over budget drops one tier and resolves`() {
        // 2.0 档 2040×2000=4,080,000 超总量；1.5 档 1530×1500=2,295,000 命中。
        val state = decide(510.0, 500.0, 2.0, 2.0)

        val ok = resolved(state)
        assertEquals(1530, ok.pixelWidth)
        assertEquals(1500, ok.pixelHeight)
        assertEquals(1.5, ok.actualScale, 1e-9)
        assertTrue(ok.downgraded)
    }

    @Test
    fun `area far over budget drops multiple tiers`() {
        // 3.0→2.5→2.0 均超总量，1.5 档 1800×1500=2,700,000 命中。
        val state = decide(1200.0, 1000.0, 3.0, 1.0)

        val ok = resolved(state)
        assertEquals(1800, ok.pixelWidth)
        assertEquals(1500, ok.pixelHeight)
        assertEquals(1.5, ok.actualScale, 1e-9)
        assertTrue(ok.downgraded)
    }

    @Test
    fun `area over budget even at minimum scale rejects`() {
        // 最低 1.0 档 2048×2048=4,194,304 仍超总量 4,000,000。
        val state = decide(1024.0, 1024.0, 1.0, 2.0)

        val bad = rejected(state)
        assertEquals(CardExportRejectReason.AREA_OVER_BUDGET_AT_MIN, bad.reason)
        assertTrue(bad.detail.isNotBlank())
    }

    // ─────────────────────────── 单边硬围栏 ───────────────────────────

    @Test
    fun `single edge over limit rejects`() {
        // 3.0 档宽 800×2×3=4800px，超单边 4096 硬围栏。
        val state = decide(800.0, 300.0, 3.0, 2.0)

        val bad = rejected(state)
        assertEquals(CardExportRejectReason.EDGE_OVER_LIMIT, bad.reason)
        assertTrue(bad.detail.isNotBlank())
    }

    // ─────────────────────────── 输入非法拒绝 ───────────────────────────

    @Test
    fun `zero content width rejects`() {
        val state = decide(0.0, 200.0, 1.0, 2.0)

        val bad = rejected(state)
        assertEquals(CardExportRejectReason.CONTENT_NOT_POSITIVE, bad.reason)
    }

    @Test
    fun `negative content height rejects`() {
        val state = decide(300.0, -10.0, 1.0, 2.0)

        val bad = rejected(state)
        assertEquals(CardExportRejectReason.CONTENT_NOT_POSITIVE, bad.reason)
    }

    @Test
    fun `zero scale rejects`() {
        val state = decide(300.0, 200.0, 0.0, 2.0)

        val bad = rejected(state)
        assertEquals(CardExportRejectReason.SCALE_INVALID, bad.reason)
    }

    @Test
    fun `negative scale rejects`() {
        val state = decide(300.0, 200.0, -1.0, 2.0)

        val bad = rejected(state)
        assertEquals(CardExportRejectReason.SCALE_INVALID, bad.reason)
    }

    @Test
    fun `scale above max rejects`() {
        val state = decide(300.0, 200.0, 3.5, 2.0)

        val bad = rejected(state)
        assertEquals(CardExportRejectReason.SCALE_INVALID, bad.reason)
    }

    @Test
    fun `scale below minimum rejects`() {
        val state = decide(300.0, 200.0, 0.75, 2.0)

        val bad = rejected(state)
        assertEquals(CardExportRejectReason.SCALE_INVALID, bad.reason)
    }

    @Test
    fun `non positive density rejects`() {
        val state = decide(300.0, 200.0, 1.0, 0.0)

        val bad = rejected(state)
        assertEquals(CardExportRejectReason.DENSITY_NOT_POSITIVE, bad.reason)
    }

    @Test
    fun `size over safe integer rejects`() {
        // 宽 1e9dp × 密度 3 × 倍率 1 = 3e9px，超 Int 上界 2,147,483,647。
        val state = decide(1_000_000_000.0, 200.0, 1.0, 3.0)

        val bad = rejected(state)
        assertEquals(CardExportRejectReason.SIZE_OVER_SAFE_INT, bad.reason)
    }

    // ─────────────────────────── 取整回算与边界 ───────────────────────────

    @Test
    fun `rounded result stays within edge and total budget`() {
        val state = decide(510.0, 500.0, 2.0, 2.0)

        val ok = resolved(state)
        assertTrue(ok.pixelWidth <= CardExportBudget.MAX_EDGE_PX)
        assertTrue(ok.pixelHeight <= CardExportBudget.MAX_EDGE_PX)
        assertTrue(ok.pixelWidth.toLong() * ok.pixelHeight <= CardExportBudget.MAX_PIXEL_TOTAL)
    }

    @Test
    fun `area exactly at budget does not downgrade`() {
        // 2.0 档 2000×2000=4,000,000，恰好贴总量上限，不降档。
        val state = decide(500.0, 500.0, 2.0, 2.0)

        val ok = resolved(state)
        assertEquals(2000, ok.pixelWidth)
        assertEquals(2000, ok.pixelHeight)
        assertEquals(4_000_000L, ok.pixelWidth.toLong() * ok.pixelHeight)
        assertTrue(!ok.downgraded)
    }

    @Test
    fun `edge exactly at limit does not reject`() {
        // 2.0 档宽 1024×2×2=4096，恰好贴单边上限。
        val state = decide(1024.0, 120.0, 2.0, 2.0)

        val ok = resolved(state)
        assertEquals(4096, ok.pixelWidth)
        assertEquals(480, ok.pixelHeight)
    }

    // ─────────────────────────── 不变量：幂等 / 单调 / 宽高比 ───────────────────────────

    @Test
    fun `decide is idempotent`() {
        val first = decide(510.0, 500.0, 2.0, 2.0)
        val second = decide(510.0, 500.0, 2.0, 2.0)

        assertEquals(first, second)
    }

    @Test
    fun `downgrade stays monotone within ladder bounds`() {
        val state = decide(1200.0, 1000.0, 3.0, 1.0)

        val ok = resolved(state)
        assertTrue(ok.actualScale <= 3.0 + 1e-9)
        assertTrue(ok.actualScale >= CardExportBudget.MIN_SCALE - 1e-9)
        assertTrue(ok.actualScale <= 3.0 - 1e-9)
        assertTrue(ok.downgraded)
    }

    @Test
    fun `aspect ratio preserved after downgrade`() {
        val state = decide(510.0, 500.0, 2.0, 2.0)

        val ok = resolved(state)
        val inputRatio = 510.0 / 500.0
        val outputRatio = ok.pixelWidth.toDouble() / ok.pixelHeight
        assertEquals(inputRatio, outputRatio, 1e-3)
    }

    // ─────────────────────────── 大样本抽样 ───────────────────────────

    @Test
    fun `sample batch keeps size invariants`() {
        val samples = listOf(
            Quad(400.0, 300.0, 1.5, 2.0),
            Quad(600.0, 400.0, 1.0, 2.0),
            Quad(300.0, 300.0, 2.0, 3.0),
            Quad(500.0, 500.0, 1.0, 1.0),
        )
        for (sample in samples) {
            val state = decide(sample.w, sample.h, sample.scale, sample.density)
            assertTrue(sample.toString(), state is CardExportSizeState.Resolved)
            val ok = resolved(state)
            assertTrue(ok.pixelWidth in 1..CardExportBudget.MAX_EDGE_PX)
            assertTrue(ok.pixelHeight in 1..CardExportBudget.MAX_EDGE_PX)
            assertTrue(ok.pixelWidth.toLong() * ok.pixelHeight <= CardExportBudget.MAX_PIXEL_TOTAL)
            val ratio = sample.w / sample.h
            val outputRatio = ok.pixelWidth.toDouble() / ok.pixelHeight
            assertEquals(ratio, outputRatio, 1e-3)
            assertEquals(state, sizer.decide(ok.request))
        }
    }

    // ─────────────────────────── 事件归约 ───────────────────────────

    @Test
    fun `reduce event agrees with direct decide`() {
        val request = CardExportSizeRequest(510.0, 500.0, 2.0, 2.0)
        val direct = sizer.decide(request)
        val viaEvent = sizer.reduce(
            CardExportSizeState.Rejected(CardExportRejectReason.CONTENT_NOT_POSITIVE, "占位"),
            CardExportSizeEvent.Decide(request),
        )

        assertEquals(direct, viaEvent)
    }

    @Test
    fun `rejected state carries non blank detail`() {
        val state = decide(0.0, 0.0, 1.0, 2.0)

        val bad = rejected(state)
        assertTrue(bad.detail.isNotBlank())
    }

    /** 抽样夹具四元组：宽 dp / 高 dp / 倍率 / 密度。 */
    private data class Quad(
        val w: Double,
        val h: Double,
        val scale: Double,
        val density: Double,
    )
}
