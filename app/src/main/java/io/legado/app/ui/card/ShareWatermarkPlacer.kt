package io.legado.app.ui.card

/**
 * WB124 · 分享图水印四角避让纯函数裁决器（普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 校验：画布宽 / 高非正、水印尺寸非正、遮挡矩形超限、遮挡矩形边界非法、水印超画布，
 *    各落对应 [ShareWatermarkState.Rejected]，不抛裸异常、不补默认坐标；
 *  - 避让：按 [ShareCorner.PRIORITY] 固定优先序逐角检测，候选水印矩形与任一遮挡矩形严格相交
 *    即顺延下一角；仅边贴边（零面积相交）不算冲突；
 *  - 内嵌：四角全挡时降到画布中心半透明内嵌，回报 [ShareWatermarkBudget.EMBEDDED_OPACITY]；
 *  - 幂等 / 确定：同输入两次裁决逐字段一致；结果不依赖遮挡矩形遍历序与 hashCode 序；
 *  - 不串图：每次裁决只吃本次请求，不保留跨请求可变状态。
 */
object ShareWatermarkPlacer {

    /**
     * 事件归约：[ShareWatermarkEvent.Resolve] 转便捷入口 [place]；拒绝态不沉淀跨事件快照。
     *
     * @param event 避让事件。
     * @return 定位 / 内嵌 / 拒绝结论。
     */
    fun reduce(event: ShareWatermarkEvent): ShareWatermarkState = when (event) {
        is ShareWatermarkEvent.Resolve -> place(event.request)
    }

    /**
     * 对一次避让请求出落位结论。
     *
     * 推演顺序：画布宽闸 → 画布高闸 → 水印尺寸闸 → 遮挡矩形数量闸 → 遮挡矩形边界闸 →
     * 水印超画布闸 → 四角优先序逐角避让 → 全挡内嵌；任一非法走对应拒绝分支，不静默降级。
     *
     * @param request 画布、水印尺寸与遮挡矩形集。
     * @return 避让结论。
     */
    fun place(request: ShareWatermarkRequest): ShareWatermarkState {
        validate(request)?.let { return it }
        val canvas = request.canvas
        val w = request.watermarkWidth
        val h = request.watermarkHeight

        for (corner in ShareCorner.PRIORITY) {
            val anchor = anchorFor(corner, canvas, w, h)
            if (request.occlusions.none { overlaps(anchor.x, anchor.y, w, h, it) }) {
                return ShareWatermarkState.Located(corner = corner, anchor = anchor)
            }
        }

        val embeddedAnchor = WatermarkAnchor(
            x = (canvas.width - w) / 2f,
            y = (canvas.height - h) / 2f,
        )
        return ShareWatermarkState.Embedded(
            opacity = ShareWatermarkBudget.EMBEDDED_OPACITY,
            anchor = embeddedAnchor,
        )
    }

    // ---- 内部校验与几何实现 ----

    /** 输入校验：依次过六道闸；通过返回 null，失败返回对应拒绝结论。 */
    private fun validate(request: ShareWatermarkRequest): ShareWatermarkState.Rejected? {
        val canvas = request.canvas
        if (canvas.width <= 0f) {
            return reject(
                ShareWatermarkRejectReason.CANVAS_WIDTH_NON_POSITIVE,
                "画布宽 ${canvas.width}dp（≤ 0）几何非法；须上层回传正宽画布后再避让",
            )
        }
        if (canvas.height <= 0f) {
            return reject(
                ShareWatermarkRejectReason.CANVAS_HEIGHT_NON_POSITIVE,
                "画布高 ${canvas.height}dp（≤ 0）几何非法；须上层回传正高画布后再避让",
            )
        }
        if (request.watermarkWidth <= 0f || request.watermarkHeight <= 0f) {
            return reject(
                ShareWatermarkRejectReason.WATERMARK_SIZE_NON_POSITIVE,
                "水印尺寸 ${request.watermarkWidth}×${request.watermarkHeight}dp（宽或高 ≤ 0）；水印须为正尺寸",
            )
        }
        if (request.occlusions.size > ShareWatermarkBudget.MAX_OCCLUSION_RECTS) {
            return reject(
                ShareWatermarkRejectReason.OCCLUSION_RECT_OVER_LIMIT,
                "遮挡矩形 ${request.occlusions.size} 个，超过上限 ${ShareWatermarkBudget.MAX_OCCLUSION_RECTS} 个；须上层合并相邻内容区",
            )
        }
        val illegal = request.occlusions.firstOrNull { !it.isValid() }
        if (illegal != null) {
            return reject(
                ShareWatermarkRejectReason.INVALID_OCCLUSION_RECT,
                "遮挡矩形 (x=${illegal.x}, y=${illegal.y}, w=${illegal.width}, h=${illegal.height}) 边界非法；" +
                    "原点须非负、宽高须为正",
            )
        }
        if (request.watermarkWidth > canvas.width || request.watermarkHeight > canvas.height) {
            return reject(
                ShareWatermarkRejectReason.WATERMARK_EXCEEDS_CANVAS,
                "水印 ${request.watermarkWidth}×${request.watermarkHeight}dp 超过画布 ${canvas.width}×${canvas.height}dp；四角均无容纳空间",
            )
        }
        return null
    }

    /** 按角计算水印左上角锚点；边距统一取 [ShareWatermarkBudget.CORNER_MARGIN_DP]。 */
    private fun anchorFor(
        corner: ShareCorner,
        canvas: ShareCanvas,
        watermarkWidth: Float,
        watermarkHeight: Float,
    ): WatermarkAnchor {
        val margin = ShareWatermarkBudget.CORNER_MARGIN_DP
        val x = when (corner) {
            ShareCorner.TOP_LEFT, ShareCorner.BOTTOM_LEFT -> margin
            ShareCorner.TOP_RIGHT, ShareCorner.BOTTOM_RIGHT -> canvas.width - margin - watermarkWidth
        }
        val y = when (corner) {
            ShareCorner.TOP_LEFT, ShareCorner.TOP_RIGHT -> margin
            ShareCorner.BOTTOM_LEFT, ShareCorner.BOTTOM_RIGHT -> canvas.height - margin - watermarkHeight
        }
        return WatermarkAnchor(x = x, y = y)
    }

    /**
     * 严格相交判定：水印矩形与遮挡矩形有正面积重叠才算冲突；仅边贴边（一边重合）不算遮挡。
     *
     * @param wx 水印左上角 x。
     * @param wy 水印左上角 y。
     * @param ww 水印宽。
     * @param wh 水印高。
     * @param rect 遮挡矩形。
     */
    private fun overlaps(
        wx: Float,
        wy: Float,
        ww: Float,
        wh: Float,
        rect: ContentRect,
    ): Boolean = wx < rect.x + rect.width &&
        wx + ww > rect.x &&
        wy < rect.y + rect.height &&
        wy + wh > rect.y

    /** 统一构造拒绝结论，detail 非空，留痕实际非法值。 */
    private fun reject(
        reason: ShareWatermarkRejectReason,
        detail: String,
    ): ShareWatermarkState.Rejected = ShareWatermarkState.Rejected(reason = reason, detail = detail)
}
