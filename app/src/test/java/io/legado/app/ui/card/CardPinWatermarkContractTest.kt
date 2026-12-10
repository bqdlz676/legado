package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB216 · 分享图水印四角避让决策表回归 pin（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：边距 / 不透明度 / 矩形上限常量沿用既有实现，
 * 不新增口径。与既有 [ShareWatermarkPlacerTest] 的分工：既有件推演四角顺延、内嵌居中、
 * 贴边不冲突与遮挡换序确定性；本件只钉矩形数恰好达上限的接受边界、负画布宽拒绝、水印高
 * 超画布拒绝、宽等于画布宽的严格不等号边界、右下角锚点公式、常量现值、固定优先序与
 * [ContentRect.isValid] 直接判定，逐条回源
 * app/src/main/java/io/legado/app/ui/card/ShareWatermarkPlacer.kt 与 ShareWatermarkState.kt 行号。
 */
class CardPinWatermarkContractTest {

    private fun request(
        canvasW: Float = 300f,
        canvasH: Float = 200f,
        watermarkW: Float = 40f,
        watermarkH: Float = 20f,
        occlusions: List<ContentRect> = emptyList(),
    ) = ShareWatermarkRequest(
        canvas = ShareCanvas(width = canvasW, height = canvasH),
        watermarkWidth = watermarkW,
        watermarkHeight = watermarkH,
        occlusions = occlusions,
    )

    private fun rect(x: Float, y: Float, w: Float, h: Float) = ContentRect(x, y, w, h)

    private fun place(req: ShareWatermarkRequest): ShareWatermarkState =
        ShareWatermarkPlacer.place(req)

    // ---------- 常量现状（沿用既有实现，不新增口径） ----------

    @Test
    fun `budget constants pinned to existing margin opacity and limit`() {
        // 被 pin：ShareWatermarkState.kt:24 CORNER_MARGIN_DP = 12f（规格 :30 满宽左右各 12dp 边距）
        assertEquals(12f, ShareWatermarkBudget.CORNER_MARGIN_DP, 0f)
        // 被 pin：ShareWatermarkState.kt:33 EMBEDDED_OPACITY = 0.35f（兜底：规格未给内嵌水印透明度，沿用既有实现，不新增口径）
        assertEquals(0.35f, ShareWatermarkBudget.EMBEDDED_OPACITY, 0f)
        // 被 pin：ShareWatermarkState.kt:36 MAX_OCCLUSION_RECTS = 16
        assertEquals(16, ShareWatermarkBudget.MAX_OCCLUSION_RECTS)
    }

    @Test
    fun `corner priority order fixed top left top right bottom left bottom right`() {
        // 被 pin：ShareWatermarkState.kt:60 PRIORITY 固定优先序；顺延只按本表前移，不依赖集合遍历序
        assertEquals(
            listOf(
                ShareCorner.TOP_LEFT,
                ShareCorner.TOP_RIGHT,
                ShareCorner.BOTTOM_LEFT,
                ShareCorner.BOTTOM_RIGHT,
            ),
            ShareCorner.PRIORITY,
        )
    }

    // ---------- 数量上限边界 ----------

    @Test
    fun `occlusion count exactly at limit sixteen is accepted`() {
        // 被 pin：ShareWatermarkPlacer.kt:82 数量闸为 `size > MAX_OCCLUSION_RECTS` 严格大于；恰好 16 个不拒绝
        val occl = (0 until ShareWatermarkBudget.MAX_OCCLUSION_RECTS).map {
            rect(it * 10f, 0f, 10f, 10f)
        }
        val state = place(request(occlusions = occl))
        assertFalse(state is ShareWatermarkState.Rejected)
        assertTrue(
            state is ShareWatermarkState.Located || state is ShareWatermarkState.Embedded,
        )
    }

    // ---------- 拒绝分支补钉 ----------

    @Test
    fun `negative canvas width rejected as non positive`() {
        // 被 pin：ShareWatermarkPlacer.kt:64 画布宽闸 `canvas.width <= 0f`；负值与 0 同档拒绝
        val rejected = place(request(canvasW = -1f)) as ShareWatermarkState.Rejected
        assertEquals(ShareWatermarkRejectReason.CANVAS_WIDTH_NON_POSITIVE, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `watermark height exceeding canvas rejects`() {
        // 被 pin：ShareWatermarkPlacer.kt:96 水印超画布闸同时判宽与高；高 > 画布高同样拒绝
        val rejected = place(request(watermarkH = 300f)) as ShareWatermarkState.Rejected
        assertEquals(ShareWatermarkRejectReason.WATERMARK_EXCEEDS_CANVAS, rejected.reason)
    }

    // ---------- 严格不等号边界 ----------

    @Test
    fun `watermark width equal to canvas width does not exceed canvas`() {
        // 被 pin：ShareWatermarkPlacer.kt:96 超画布判据为 `watermarkWidth > canvas.width`；宽等于画布宽不拒绝
        val state = place(request(watermarkW = 300f))
        assertTrue(state is ShareWatermarkState.Located)
        assertEquals(ShareCorner.TOP_LEFT, (state as ShareWatermarkState.Located).corner)
    }

    // ---------- 右下角锚点公式 ----------

    @Test
    fun `bottom right corner lands last with mirrored anchor`() {
        // 被 pin：ShareWatermarkPlacer.kt:115 右列 x = canvas.width - margin - watermarkWidth
        // 被 pin：ShareWatermarkPlacer.kt:119 下行 y = canvas.height - margin - watermarkHeight
        val occl = listOf(
            rect(0f, 0f, 80f, 60f),
            rect(220f, 0f, 80f, 60f),
            rect(0f, 140f, 80f, 60f),
        )
        val located = place(request(occlusions = occl)) as ShareWatermarkState.Located
        assertEquals(ShareCorner.BOTTOM_RIGHT, located.corner)
        assertEquals(300f - ShareWatermarkBudget.CORNER_MARGIN_DP - 40f, located.anchor.x, 0f)
        assertEquals(200f - ShareWatermarkBudget.CORNER_MARGIN_DP - 20f, located.anchor.y, 0f)
    }

    // ---------- 遮挡矩形边界判定与事件入口 ----------

    @Test
    fun `content rect validity direct API pins origin non negative and size positive`() {
        // 被 pin：ShareWatermarkState.kt:91 isValid = x>=0 && y>=0 && width>0 && height>0
        assertTrue(rect(0f, 0f, 10f, 10f).isValid())
        assertFalse(rect(-1f, 0f, 10f, 10f).isValid())
        assertFalse(rect(0f, -1f, 10f, 10f).isValid())
        assertFalse(rect(0f, 0f, 10f, 0f).isValid())
    }

    @Test
    fun `resolve event rejected reason matches direct place entry`() {
        // 被 pin：ShareWatermarkPlacer.kt:23-25 reduce 仅转 place；拒绝原因与便捷入口一致
        val req = request(canvasW = 0f)
        val viaEvent = ShareWatermarkPlacer.reduce(ShareWatermarkEvent.Resolve(req))
        assertEquals(place(req), viaEvent)
        assertEquals(
            ShareWatermarkRejectReason.CANVAS_WIDTH_NON_POSITIVE,
            (viaEvent as ShareWatermarkState.Rejected).reason,
        )
    }
}
