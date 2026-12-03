package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分享图水印四角避让裁决器单测（纯 JVM，不拉起 Compose / 平台运行时）。
 *
 * 覆盖：左上无遮挡、左上被挡顺延右上、四角全挡内嵌、内嵌回报不透明度与居中坐标、
 * 画布宽 0 / 高 0 拒绝、遮挡矩形非法拒绝、遮挡矩形超上限拒绝、水印超画布拒绝、水印尺寸非正拒绝、
 * 单角可用、边距生效、两遮挡矩形、贴边不遮挡、幂等、确定序（遮挡换序结果一致）、大样本抽样、
 * 事件归约与便捷入口一致。样例全部为合成矩形，无系统时钟、无网络、无真实位图。
 */
class ShareWatermarkPlacerTest {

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

    private fun place(req: ShareWatermarkRequest): ShareWatermarkState =
        ShareWatermarkPlacer.place(req)

    private fun rect(x: Float, y: Float, w: Float, h: Float) = ContentRect(x, y, w, h)

    // ─────────────────────────── 主路径：四角避让 ───────────────────────────

    @Test
    fun `top left free lands top left with margin anchor`() {
        val state = place(request())
        val located = state as ShareWatermarkState.Located
        assertEquals(ShareCorner.TOP_LEFT, located.corner)
        assertEquals(ShareWatermarkBudget.CORNER_MARGIN_DP, located.anchor.x, 0f)
        assertEquals(ShareWatermarkBudget.CORNER_MARGIN_DP, located.anchor.y, 0f)
    }

    @Test
    fun `top left blocked falls through to top right`() {
        val occl = listOf(rect(0f, 0f, 80f, 60f))
        val state = place(request(occlusions = occl))
        val located = state as ShareWatermarkState.Located
        assertEquals(ShareCorner.TOP_RIGHT, located.corner)
        assertEquals(300f - ShareWatermarkBudget.CORNER_MARGIN_DP - 40f, located.anchor.x, 0f)
        assertEquals(ShareWatermarkBudget.CORNER_MARGIN_DP, located.anchor.y, 0f)
    }

    @Test
    fun `single free corner after three blocked lands bottom left`() {
        val occl = listOf(
            rect(0f, 0f, 80f, 60f),
            rect(220f, 0f, 80f, 60f),
            rect(220f, 140f, 80f, 60f),
        )
        val state = place(request(occlusions = occl))
        val located = state as ShareWatermarkState.Located
        assertEquals(ShareCorner.BOTTOM_LEFT, located.corner)
        assertEquals(ShareWatermarkBudget.CORNER_MARGIN_DP, located.anchor.x, 0f)
        assertEquals(200f - ShareWatermarkBudget.CORNER_MARGIN_DP - 20f, located.anchor.y, 0f)
    }

    @Test
    fun `two occlusion rects block top corners fall to bottom left`() {
        val occl = listOf(
            rect(0f, 0f, 80f, 60f),
            rect(220f, 0f, 80f, 60f),
        )
        val state = place(request(occlusions = occl))
        val located = state as ShareWatermarkState.Located
        assertEquals(ShareCorner.BOTTOM_LEFT, located.corner)
    }

    @Test
    fun `edge touching rectangle does not block corner`() {
        // 遮挡矩形左边恰好贴水印右边（x=52），零面积相交，不算冲突。
        val occl = listOf(rect(52f, 0f, 40f, 60f))
        val state = place(request(occlusions = occl))
        val located = state as ShareWatermarkState.Located
        assertEquals(ShareCorner.TOP_LEFT, located.corner)
    }

    @Test
    fun `all four corners blocked embeds watermark`() {
        val occl = listOf(
            rect(0f, 0f, 80f, 60f),
            rect(220f, 0f, 80f, 60f),
            rect(0f, 140f, 80f, 60f),
            rect(220f, 140f, 80f, 60f),
        )
        val state = place(request(occlusions = occl))
        assertTrue(state is ShareWatermarkState.Embedded)
    }

    @Test
    fun `embedded reports configured opacity`() {
        val occl = listOf(
            rect(0f, 0f, 80f, 60f),
            rect(220f, 0f, 80f, 60f),
            rect(0f, 140f, 80f, 60f),
            rect(220f, 140f, 80f, 60f),
        )
        val embedded = place(request(occlusions = occl)) as ShareWatermarkState.Embedded
        assertEquals(ShareWatermarkBudget.EMBEDDED_OPACITY, embedded.opacity, 0f)
    }

    @Test
    fun `embedded anchor centers watermark on canvas`() {
        val occl = listOf(
            rect(0f, 0f, 80f, 60f),
            rect(220f, 0f, 80f, 60f),
            rect(0f, 140f, 80f, 60f),
            rect(220f, 140f, 80f, 60f),
        )
        val embedded = place(request(occlusions = occl)) as ShareWatermarkState.Embedded
        assertEquals((300f - 40f) / 2f, embedded.anchor.x, 0f)
        assertEquals((200f - 20f) / 2f, embedded.anchor.y, 0f)
    }

    // ─────────────────────────── 边界：拒绝分支 ───────────────────────────

    @Test
    fun `canvas width zero rejects`() {
        val rejected = place(request(canvasW = 0f)) as ShareWatermarkState.Rejected
        assertEquals(ShareWatermarkRejectReason.CANVAS_WIDTH_NON_POSITIVE, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `canvas height zero rejects`() {
        val rejected = place(request(canvasH = 0f)) as ShareWatermarkState.Rejected
        assertEquals(ShareWatermarkRejectReason.CANVAS_HEIGHT_NON_POSITIVE, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `negative origin occlusion rejects`() {
        val occl = listOf(rect(-1f, 0f, 40f, 40f))
        val rejected = place(request(occlusions = occl)) as ShareWatermarkState.Rejected
        assertEquals(ShareWatermarkRejectReason.INVALID_OCCLUSION_RECT, rejected.reason)
    }

    @Test
    fun `non positive occlusion size rejects`() {
        val occl = listOf(rect(0f, 0f, 0f, 40f))
        val rejected = place(request(occlusions = occl)) as ShareWatermarkState.Rejected
        assertEquals(ShareWatermarkRejectReason.INVALID_OCCLUSION_RECT, rejected.reason)
    }

    @Test
    fun `watermark exceeding canvas rejects`() {
        val rejected = place(request(watermarkW = 400f)) as ShareWatermarkState.Rejected
        assertEquals(ShareWatermarkRejectReason.WATERMARK_EXCEEDS_CANVAS, rejected.reason)
    }

    @Test
    fun `watermark non positive size rejects`() {
        val rejected = place(request(watermarkW = 0f)) as ShareWatermarkState.Rejected
        assertEquals(ShareWatermarkRejectReason.WATERMARK_SIZE_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `occlusion over limit rejects`() {
        val occl = (0..ShareWatermarkBudget.MAX_OCCLUSION_RECTS).map {
            rect(it.toFloat(), 0f, 10f, 10f)
        }
        val rejected = place(request(occlusions = occl)) as ShareWatermarkState.Rejected
        assertEquals(ShareWatermarkRejectReason.OCCLUSION_RECT_OVER_LIMIT, rejected.reason)
    }

    // ─────────────────────────── 幂等 / 确定序 / 抽样 ───────────────────────────

    @Test
    fun `same input places identically twice`() {
        val occl = listOf(rect(0f, 0f, 80f, 60f), rect(220f, 140f, 80f, 60f))
        val first = place(request(occlusions = occl))
        val second = place(request(occlusions = occl))
        assertEquals(first, second)
    }

    @Test
    fun `result does not depend on occlusion list order`() {
        val a = listOf(rect(0f, 0f, 80f, 60f), rect(220f, 140f, 80f, 60f))
        val b = listOf(rect(220f, 140f, 80f, 60f), rect(0f, 0f, 80f, 60f))
        assertEquals(place(request(occlusions = a)), place(request(occlusions = b)))
    }

    @Test
    fun `resolve event matches direct place`() {
        val req = request(occlusions = listOf(rect(0f, 0f, 80f, 60f)))
        assertEquals(ShareWatermarkPlacer.reduce(ShareWatermarkEvent.Resolve(req)), place(req))
    }

    @Test
    fun `large sample sampling stays in bounds and repeats stably`() {
        for (i in 0 until 60) {
            val canvasW = 200f + i * 5f
            val canvasH = 160f + i * 3f
            val occl = when (i % 4) {
                0 -> listOf(rect(0f, 0f, 80f, 60f))
                1 -> listOf(rect(canvasW - 80f, 0f, 80f, 60f))
                2 -> listOf(rect(0f, canvasH - 60f, 80f, 60f))
                else -> listOf(
                    rect(0f, 0f, 80f, 60f),
                    rect(canvasW - 80f, 0f, 80f, 60f),
                    rect(0f, canvasH - 60f, 80f, 60f),
                    rect(canvasW - 80f, canvasH - 60f, 80f, 60f),
                )
            }
            val req = request(canvasW = canvasW, canvasH = canvasH, occlusions = occl)
            val first = place(req)
            val second = place(req)
            assertEquals(first, second)
            when (first) {
                is ShareWatermarkState.Located -> {
                    assertTrue(first.anchor.x >= 0f)
                    assertTrue(first.anchor.y >= 0f)
                    assertTrue(first.anchor.x <= canvasW - 40f)
                    assertTrue(first.anchor.y <= canvasH - 20f)
                }
                is ShareWatermarkState.Embedded -> assertNotNull(first.anchor)
                is ShareWatermarkState.Rejected -> assertTrue(false)
            }
        }
    }
}
