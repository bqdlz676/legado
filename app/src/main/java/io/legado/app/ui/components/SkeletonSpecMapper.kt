package io.legado.app.ui.components

import kotlin.math.roundToInt

/**
 * WB290 · 列表骨架占位尺寸映射器（纯函数状态机，零平台依赖、不持有可变状态、同输入幂等）。
 *
 * 为什么存在：把 [SkeletonSpecState] 各终态之间的编排规则从接线层抽成可单测纯逻辑：入口按固定
 * 序拒绝视口非法 / 列数非法 / 条目为空 / 边距非法 / 间距非法 / 内容高非法；合法输入先扣边距得
 * 可用宽，再扣列间间距均分出单列卡宽，按条目数与列数切行，总高均摊单行高并算行高比，最后定末行
 * 项数与对齐相位。
 *
 * 确定性口径：同一输入两次调用逐字段一致；入参不被修改，输出快照不可变；不读时钟、不抛业务
 * 运行时异常；不 import `android.*` / `androidx.*`。视口宽、间距、边距、内容高均由入参传入，
 * 密度也由调用方经 [toPx] 显式注入，本件不读 DisplayMetrics。
 */
object SkeletonSpecMapper {

    /**
     * 判定入口：输入快照 → 几何终态。
     *
     * @param request 占位几何输入快照。
     * @return [SkeletonSpecState.Resolved] / [SkeletonSpecState.Rejected] 之一。
     */
    fun map(request: SkeletonSpecRequest): SkeletonSpecState {
        validate(request)?.let { return it }

        val availWidth = request.viewportWidthPx - request.sideMarginPx * 2
        val reservedGaps = request.spacingPx * (request.columnCount - 1)
        val cardWidthPx = (availWidth - reservedGaps) / request.columnCount

        // 间距大到放不下列：卡宽非正，显式拒绝，不压缩间距、不静默减列。
        if (cardWidthPx <= 0) {
            return SkeletonSpecState.Rejected(
                SkeletonSpecRejectReason.SPACING_EXCEEDS_VIEWPORT,
                "列间间距 $reservedGaps px 已占满可用宽 $availWidth px；" +
                    "反算卡宽 $cardWidthPx px ≤ 0，须减小间距或减少列数",
                request,
            )
        }

        val rowCount = rowCountOf(request.itemCount, request.columnCount)
        val rowHeightPx = request.contentHeightPx / rowCount
        // 总高均摊后单行高非正：几何不可成立，不把行高夹到 1px。
        if (rowHeightPx <= 0) {
            return SkeletonSpecState.Rejected(
                SkeletonSpecRejectReason.CONTENT_HEIGHT_INVALID,
                "内容高 ${request.contentHeightPx} px 均摊到 $rowCount 行后单行高 " +
                    "$rowHeightPx px ≤ 0；须加大内容高或减少行数",
                request,
            )
        }

        val lastRowCount = request.itemCount - (rowCount - 1) * request.columnCount
        val align = if (lastRowCount == request.columnCount) {
            SkeletonRowAlign.FULL
        } else {
            SkeletonRowAlign.START
        }
        val lastRowWidthPx = lastRowCount * cardWidthPx +
            (lastRowCount - 1) * request.spacingPx
        val rowHeightRatio = rowHeightPx.toFloat() / cardWidthPx.toFloat()

        return SkeletonSpecState.Resolved(
            viewportWidthPx = request.viewportWidthPx,
            sideMarginPx = request.sideMarginPx,
            spacingPx = request.spacingPx,
            columnCount = request.columnCount,
            itemCount = request.itemCount,
            rowCount = rowCount,
            lastRowCount = lastRowCount,
            cardWidthPx = cardWidthPx,
            rowHeightPx = rowHeightPx,
            rowHeightRatio = rowHeightRatio,
            align = align,
            lastRowWidthPx = lastRowWidthPx,
            contentHeightPx = request.contentHeightPx,
        )
    }

    /**
     * 事件归约：本状态机无内存态，忽略上一态，按事件输入重算；非法输入落拒绝态。
     *
     * @param state 上一态（本件不读取，仅为对齐状态机归约口径保留形参）。
     * @param event 判定事件。
     */
    fun reduce(
        state: SkeletonSpecState,
        event: SkeletonSpecEvent.Specify,
    ): SkeletonSpecState = map(event.request)

    /**
     * dp → px 换算：密度由调用方显式传入，本件不读 DisplayMetrics。四舍五入到整数 px；
     * 调用方须保证 [density] > 0，本件不就地兜底默认密度。
     */
    fun toPx(dp: Int, density: Float): Int = (dp * density).roundToInt()

    /**
     * 入口校验：按「视口宽 → 列数 → 条目数 → 边距 → 间距 → 内容高 → 边距吃满视口」固定
     * 顺序闸；顺序写死以保证拒绝原因确定可复现，不随调用面漂移。合法返回 null。
     */
    private fun validate(request: SkeletonSpecRequest): SkeletonSpecState.Rejected? = when {
        request.viewportWidthPx <= 0 -> reject(
            SkeletonSpecRejectReason.VIEWPORT_INVALID,
            "视口宽非法：${request.viewportWidthPx}；须为正值，不就近夹取到 1px",
            request,
        )

        request.columnCount <= 0 -> reject(
            SkeletonSpecRejectReason.COLUMN_COUNT_INVALID,
            "列数非法：${request.columnCount}；须为正整数，不夹到单列兜底",
            request,
        )

        request.itemCount <= 0 -> reject(
            SkeletonSpecRejectReason.ITEM_COUNT_INVALID,
            "占位条目数非法：${request.itemCount}；须为正整数，不出空网格",
            request,
        )

        request.sideMarginPx < 0 -> reject(
            SkeletonSpecRejectReason.INSET_INVALID,
            "边距为负：${request.sideMarginPx}；边距须非负",
            request,
        )

        request.spacingPx < 0 -> reject(
            SkeletonSpecRejectReason.SPACING_INVALID,
            "间距为负：${request.spacingPx}；卡片间距须非负",
            request,
        )

        request.contentHeightPx <= 0 -> reject(
            SkeletonSpecRejectReason.CONTENT_HEIGHT_INVALID,
            "内容高非法：${request.contentHeightPx}；须为正值，不按 1px 兜底",
            request,
        )

        request.sideMarginPx * 2 >= request.viewportWidthPx -> reject(
            SkeletonSpecRejectReason.INSET_INVALID,
            "左右边距合计 ${request.sideMarginPx * 2} px 已 ≥ 视口宽 " +
                "${request.viewportWidthPx} px；可用宽 ≤ 0，不夹到 0 边距",
            request,
        )

        else -> null
    }

    /** 总行数：条目数按列数向上取整切行；入参已过非正闸，分母非零。 */
    private fun rowCountOf(itemCount: Int, columnCount: Int): Int =
        (itemCount + columnCount - 1) / columnCount

    /** 组装拒绝结论；明细与输入原样保留，便于改输入后直接重试。 */
    private fun reject(
        reason: SkeletonSpecRejectReason,
        message: String,
        request: SkeletonSpecRequest,
    ): SkeletonSpecState.Rejected = SkeletonSpecState.Rejected(reason, message, request)
}
