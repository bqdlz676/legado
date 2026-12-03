package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB233 · WB185 卡片导出尺寸裁决器决策表回归 pin（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：单边上限 / 总量预算 / 倍率地板天花板 / 步长 /
 * 安全整数上界沿用既有实现，不新增口径。与既有 [CardExportSizerTest] 的分工：既有件推演
 * 不降档主路径、降档下探、单边超限、零 / 负输入拒绝、取整回算、幂等与宽高比；本件只钉
 * 常量现值、倍率贴边接受边界、非有限值拒绝三档、校验档优先级、高边安全整数溢出、单边
 * 越界一步、请求快照留存与归约幂等，逐条回源
 * app/src/main/java/io/legado/app/ui/card/CardExportSizer.kt 与 CardExportSizeState.kt 行号。
 *
 * 顶层名带 CardPin2 前缀，与早期 WB216 Card pin 及 WB185 既有件区分。
 */
class CardPin2ExportSizeContractTest {

    private fun decide(
        widthDp: Double,
        heightDp: Double,
        scale: Double,
        density: Double,
    ): CardExportSizeState = CardExportSizer.decide(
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

    // ---------- 常量现状（沿用既有实现，不新增口径） ----------

    @Test
    fun `budget constants pinned to existing edge area ladder and safe max`() {
        // 被 pin：CardExportSizeState.kt:26 MAX_EDGE_PX = 4096（兜底：4K 长边安全轨，规格未给单边红线）
        assertEquals(4096, CardExportBudget.MAX_EDGE_PX)
        // 被 pin：CardExportSizeState.kt:35 MAX_PIXEL_TOTAL = 4_000_000（兜底：≈16MB ARGB_8888 位图）
        assertEquals(4_000_000L, CardExportBudget.MAX_PIXEL_TOTAL)
        // 被 pin：CardExportSizeState.kt:42 MIN_SCALE = 1.0（地板倍率：对齐原生渲染不再超采样）
        assertEquals(1.0, CardExportBudget.MIN_SCALE, 1e-9)
        // 被 pin：CardExportSizeState.kt:50 MAX_SCALE = 3.0（天花板倍率：对齐常见 3x 屏密度）
        assertEquals(3.0, CardExportBudget.MAX_SCALE, 1e-9)
        // 被 pin：CardExportSizeState.kt:53 SCALE_STEP = 0.5（总量超限时逐档下探步长，确定可复核）
        assertEquals(0.5, CardExportBudget.SCALE_STEP, 1e-9)
        // 被 pin：CardExportSizeState.kt:59 SAFE_PX_MAX = Int.MAX_VALUE（输出宽高须落 Int 区间）
        assertEquals(Int.MAX_VALUE.toLong(), CardExportBudget.SAFE_PX_MAX)
    }

    // ---------- 倍率贴边接受边界 ----------

    @Test
    fun `scale at floor and ceiling bounds both resolve`() {
        // 被 pin：CardExportSizer.kt:59-62 倍率落在 [MIN_SCALE, MAX_SCALE] 含容差带内即接受，不拒绝
        // 地板 1.0：200×150dp × 密度 2 × 1.0 = 400×300px
        val floor = resolved(decide(200.0, 150.0, CardExportBudget.MIN_SCALE, 2.0))
        assertEquals(400, floor.pixelWidth)
        assertEquals(300, floor.pixelHeight)
        assertEquals(CardExportBudget.MIN_SCALE, floor.actualScale, 1e-9)
        // 天花板 3.0：200×150dp × 密度 2 × 3.0 = 1200×900px，总量 1,080,000 ≤ 4_000_000
        val ceiling = resolved(decide(200.0, 150.0, CardExportBudget.MAX_SCALE, 2.0))
        assertEquals(1200, ceiling.pixelWidth)
        assertEquals(900, ceiling.pixelHeight)
        assertEquals(CardExportBudget.MAX_SCALE, ceiling.actualScale, 1e-9)
    }

    // ---------- 非有限值拒绝三档 ----------

    @Test
    fun `non finite content rejects with content not positive`() {
        // 被 pin：CardExportSizer.kt:52 宽 / 高非有限（NaN / 无穷）随非正边一并落 CONTENT_NOT_POSITIVE
        val nanContent = rejected(decide(Double.NaN, 200.0, 1.0, 2.0))
        assertEquals(CardExportRejectReason.CONTENT_NOT_POSITIVE, nanContent.reason)
        assertTrue(nanContent.detail.isNotBlank())

        val infContent = rejected(decide(200.0, Double.POSITIVE_INFINITY, 1.0, 2.0))
        assertEquals(CardExportRejectReason.CONTENT_NOT_POSITIVE, infContent.reason)
    }

    @Test
    fun `non finite scale rejects with scale invalid`() {
        // 被 pin：CardExportSizer.kt:59 倍率 NaN / 无穷不参与定档，落 SCALE_INVALID
        val nanScale = rejected(decide(300.0, 200.0, Double.NaN, 2.0))
        assertEquals(CardExportRejectReason.SCALE_INVALID, nanScale.reason)

        val infScale = rejected(decide(300.0, 200.0, Double.POSITIVE_INFINITY, 2.0))
        assertEquals(CardExportRejectReason.SCALE_INVALID, infScale.reason)
    }

    @Test
    fun `non finite density rejects with density not positive`() {
        // 被 pin：CardExportSizer.kt:70 密度 NaN / 无穷非正，dp→px 换算口径非法，落 DENSITY_NOT_POSITIVE
        val nanDensity = rejected(decide(300.0, 200.0, 1.0, Double.NaN))
        assertEquals(CardExportRejectReason.DENSITY_NOT_POSITIVE, nanDensity.reason)

        val infDensity = rejected(decide(300.0, 200.0, 1.0, Double.POSITIVE_INFINITY))
        assertEquals(CardExportRejectReason.DENSITY_NOT_POSITIVE, infDensity.reason)
    }

    // ---------- 校验档优先级 ----------

    @Test
    fun `validation order content outranks scale outranks density`() {
        // 被 pin：CardExportSizer.kt:52 内容闸先于 :59 倍率闸先于 :70 密度闸；命中先档即返回
        // 内容负 + 倍率非法 + 密度非正：先落内容闸
        val contentFirst = rejected(decide(-1.0, 200.0, Double.NaN, 0.0))
        assertEquals(CardExportRejectReason.CONTENT_NOT_POSITIVE, contentFirst.reason)
        // 内容合法 + 倍率非法 + 密度非正：先落倍率闸，不再读密度闸
        val scaleFirst = rejected(decide(300.0, 200.0, Double.NaN, 0.0))
        assertEquals(CardExportRejectReason.SCALE_INVALID, scaleFirst.reason)
    }

    // ---------- 安全整数上界 ----------

    @Test
    fun `height side over safe int rejects size over safe int`() {
        // 被 pin：CardExportSizer.kt:88 高边原始像素超 SAFE_PX_MAX；:90-94 落 SIZE_OVER_SAFE_INT
        // 既有件只钉宽边溢出；本件补高边：200×1e9dp × 密度 3 × 1.0，高边 3e9 > 2,147,483,647
        val state = rejected(decide(200.0, 1_000_000_000.0, 1.0, 3.0))
        assertEquals(CardExportRejectReason.SIZE_OVER_SAFE_INT, state.reason)
        assertTrue(state.detail.isNotBlank())
    }

    // ---------- 单边硬围栏严格越界 ----------

    @Test
    fun `one pixel past edge limit rejects edge over limit`() {
        // 被 pin：CardExportSizer.kt:100-102 取整后任一边 > MAX_EDGE_PX 即拒绝；:103-107 落 EDGE_OVER_LIMIT
        // 1024.25dp × 密度 2 × 倍率 2 = 4097px，恰过 4096 硬围栏一步；高边 400px 未越界
        val state = rejected(decide(1024.25, 100.0, 2.0, 2.0))
        assertEquals(CardExportRejectReason.EDGE_OVER_LIMIT, state.reason)
        assertTrue(state.detail.isNotBlank())
    }

    // ---------- 已裁决快照留存 ----------

    @Test
    fun `resolved result keeps original request snapshot and non downgrade flag`() {
        // 被 pin：CardExportSizer.kt:117 Resolved.request 留存裁决所依据的原始请求快照
        // 被 pin：CardExportSizer.kt:116 未降档时 downgraded = false，actualScale 等于请求倍率
        val request = CardExportSizeRequest(300.0, 200.0, 1.0, 2.0)
        val ok = resolved(CardExportSizer.decide(request))
        assertEquals(request, ok.request)
        assertEquals(1.0, ok.actualScale, 1e-9)
        assertTrue(!ok.downgraded)
    }

    // ---------- 归约幂等 ----------

    @Test
    fun `reduce repeated twice agrees with direct decide`() {
        // 被 pin：CardExportSizer.kt:41-44 reduce 唯一事件 Decide 触发一次裁决；同输入同结论，重复归约幂等
        val request = CardExportSizeRequest(510.0, 500.0, 2.0, 2.0)
        val direct = CardExportSizer.decide(request)
        val viaOnce = CardExportSizer.reduce(
            CardExportSizeState.Rejected(CardExportRejectReason.CONTENT_NOT_POSITIVE, "前置快照"),
            CardExportSizeEvent.Decide(request),
        )
        val viaTwice = CardExportSizer.reduce(viaOnce, CardExportSizeEvent.Decide(request))
        assertEquals(direct, viaOnce)
        assertEquals(direct, viaTwice)
    }
}
