package io.legado.app.ui.card

import kotlin.math.roundToInt

/**
 * WB185 · 卡片导出尺寸纯裁决器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 校验：内容非正 → 倍率非法 → 密度非正依次显式拒绝，带原因码与定位说明；
 *  - 推算：原生像素 = dp × 密度倍率；导出像素 = 原生像素 × 倍率，宽高同倍率缩放，宽高比保持；
 *  - 总量闸：像素总量超上限时按 [CardExportBudget.SCALE_STEP] 整数档逐档下探，不直接拒绝；
 *    降到 [CardExportBudget.MIN_SCALE] 仍超才落总量拒绝；
 *  - 单边闸：取整后任一边超 [CardExportBudget.MAX_EDGE_PX] 即拒绝，硬围栏不因降档放宽；
 *  - 取整：half-up 四舍五入到 Int 后回算校验（单边 / 总量都按取整后整数复核），不按浮点裸值放行；
 *  - 确定性：同输入同结论，幂等，不依赖集合遍历序与 hashCode 序。
 *
 * 职责边界（W22）：本件只做导出尺寸算术裁决与倍率降档；水印四角避让归 [ShareWatermarkPlacer]，
 * 元信息行拼装归 [CardMetaPlanner]，正文折叠显隐归 [CardFoldMachine]，位图构造 / PNG 编码 /
 * 落盘归宿主接线层；封面缩略图长边闸归 [CoverFallbackResolver]，文件名清洗归
 * `core/host/card/CardExportName`。
 */
object CardExportSizer {

    /** 浮点比较容差：倍率贴边除累计误差留 1e-9，避免「恰好贴档」被误判已降档。 */
    private const val SCALE_EPS: Double = 1e-9

    /**
     * 纯函数裁决：[request] → [CardExportSizeState] 封闭结论；不碰平台 / 网络 / Compose，不抛业务异常。
     *
     * @param request 导出尺寸裁决输入。
     * @return 已裁决尺寸结论或拒绝态之一。
     */
    fun decide(request: CardExportSizeRequest): CardExportSizeState {
        validate(request)?.let { return it }
        return resolveInternally(request)
    }

    /**
     * 事件归约：[CardExportSizeEvent.Decide] 触发一次裁决；纯函数，同输入同结论，重复裁决幂等。
     */
    fun reduce(state: CardExportSizeState, event: CardExportSizeEvent): CardExportSizeState =
        when (event) {
            is CardExportSizeEvent.Decide -> decide(event.request)
        }

    // ---- 内部实现 ----

    /** 输入校验：内容非正 → 倍率非法 → 密度非正；通过返回 `null`。 */
    private fun validate(request: CardExportSizeRequest): CardExportSizeState.Rejected? {
        val w = request.contentWidthDp
        val h = request.contentHeightDp
        if (!w.isFinite() || !h.isFinite() || w <= 0.0 || h <= 0.0) {
            return CardExportSizeState.Rejected(
                reason = CardExportRejectReason.CONTENT_NOT_POSITIVE,
                detail = "内容尺寸 ${w}×${h}dp 含非正 / 非有限边；内容须为正有限值，不进入像素推算",
            )
        }
        val scale = request.requestedScale
        if (!scale.isFinite() || scale <= 0.0 ||
            scale < CardExportBudget.MIN_SCALE - SCALE_EPS ||
            scale > CardExportBudget.MAX_SCALE + SCALE_EPS
        ) {
            return CardExportSizeState.Rejected(
                reason = CardExportRejectReason.SCALE_INVALID,
                detail = "目标倍率 $scale 非法；须为有限值且落在 " +
                    "[${CardExportBudget.MIN_SCALE}, ${CardExportBudget.MAX_SCALE}] 区间",
            )
        }
        val density = request.densityRatio
        if (!density.isFinite() || density <= 0.0) {
            return CardExportSizeState.Rejected(
                reason = CardExportRejectReason.DENSITY_NOT_POSITIVE,
                detail = "屏幕密度倍率 $density 非正 / 非有限；dp→px 换算须基于正密度系数",
            )
        }
        return null
    }

    /** 校验通过后的定档：从请求倍率起逐档下探，取整后回算单边与总量两道闸。 */
    private fun resolveInternally(request: CardExportSizeRequest): CardExportSizeState {
        var currentScale = request.requestedScale
        while (true) {
            val rawWidth = request.contentWidthDp * request.densityRatio * currentScale
            val rawHeight = request.contentHeightDp * request.densityRatio * currentScale

            if (!rawWidth.isFinite() || !rawHeight.isFinite() ||
                rawWidth > CardExportBudget.SAFE_PX_MAX ||
                rawHeight > CardExportBudget.SAFE_PX_MAX
            ) {
                return CardExportSizeState.Rejected(
                    reason = CardExportRejectReason.SIZE_OVER_SAFE_INT,
                    detail = "推算单边原始像素 ${rawWidth}×${rawHeight} 超安全整数上界 " +
                        "${CardExportBudget.SAFE_PX_MAX}；Int 宽高字段装不下，须上层收敛内容尺寸",
                )
            }

            val pixelWidth = rawWidth.roundToInt()
            val pixelHeight = rawHeight.roundToInt()

            if (pixelWidth > CardExportBudget.MAX_EDGE_PX ||
                pixelHeight > CardExportBudget.MAX_EDGE_PX
            ) {
                return CardExportSizeState.Rejected(
                    reason = CardExportRejectReason.EDGE_OVER_LIMIT,
                    detail = "单边 ${pixelWidth}×${pixelHeight}px 超单边上限 ${CardExportBudget.MAX_EDGE_PX}；" +
                        "硬围栏不放宽，须上层收敛内容尺寸或密度",
                )
            }

            val pixelTotal = pixelWidth.toLong() * pixelHeight.toLong()
            if (pixelTotal <= CardExportBudget.MAX_PIXEL_TOTAL) {
                return CardExportSizeState.Resolved(
                    pixelWidth = pixelWidth,
                    pixelHeight = pixelHeight,
                    actualScale = currentScale,
                    downgraded = currentScale < request.requestedScale - SCALE_EPS,
                    request = request,
                )
            }

            // 总量超：已到最低倍率仍超 → 拒绝；否则按步长下探一档。
            if (currentScale <= CardExportBudget.MIN_SCALE + SCALE_EPS) {
                return CardExportSizeState.Rejected(
                    reason = CardExportRejectReason.AREA_OVER_BUDGET_AT_MIN,
                    detail = "最低倍率 ${CardExportBudget.MIN_SCALE} 下取整后 ${pixelWidth}×${pixelHeight}px " +
                        "总量 $pixelTotal 仍超上限 ${CardExportBudget.MAX_PIXEL_TOTAL}；须上层收敛内容尺寸",
                )
            }
            val nextScale = (currentScale - CardExportBudget.SCALE_STEP)
                .coerceAtLeast(CardExportBudget.MIN_SCALE)
            if (nextScale >= currentScale - SCALE_EPS) {
                // 步长下探无进展（档位贴地板）：按最低档总量拒绝，不死循环。
                return CardExportSizeState.Rejected(
                    reason = CardExportRejectReason.AREA_OVER_BUDGET_AT_MIN,
                    detail = "倍率下探无进展；${pixelWidth}×${pixelHeight}px 总量 $pixelTotal 超上限 " +
                        "${CardExportBudget.MAX_PIXEL_TOTAL}，须上层收敛内容尺寸",
                )
            }
            currentScale = nextScale
        }
    }
}
