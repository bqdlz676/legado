package io.legado.app.ui.code

import kotlin.math.abs

/**
 * 代码块横向滚动吸附字符列位解析器：纯函数、零平台依赖，把基准列宽、缩放百分比、当前横向偏移
 * 与内容总宽换算成最近整列的吸附落点，并把六类边界落成 sealed 拒绝分支或确定序夹取。
 *
 * 为什么存在：编辑器壳需要一个不依赖 `View` / `Canvas` / 绘制度量的纯口径内核，先按缩放因子
 * 重算有效列宽，再把偏移吸附到整列边界；换算规则固定为确定性函数，同输入恒得同输出，列位顺序
 * 不依赖任何 hash 遍历序。
 *
 * 校验顺序固定（任一维度非法即落封闭 sealed 分支，不抛裸异常、不补默认列宽、不静默裁剪）：
 * 容差闸 → 列宽闸 → 缩放因子闸 → 偏移负向闸 → 内容宽闸 → 派生有效列宽闸 → 偏移夹取 →
 * 列位吸附 → 末列夹取。
 *
 * 吸附口径固定：
 * - 有效列宽 = `基准列宽 × 缩放百分比 ÷ 100`（整数向下取整）；缩放档位变化时列宽由此式重算，
 *   本件不缓存上一轮列宽；
 * - 落位列序号 = 偏移到有效列宽的最近整列（中点向上进一档，half-up，确定序）；
 * - 偏移超内容宽先夹取到内容宽边缘并打 [CodeScrollSnapState.Resolved.offsetClamped]；
 * - 吸附列位越过末列时夹取到末列边界并打
 *   [CodeScrollSnapState.Resolved.beyondLastColumn]，原始偏移与原始列位保留供对账。
 *
 * 与同包 `TabStopConverter` 分工（W22）：后者从缩进层级正算行首制表位列位；本件从滚动偏移
 * 反查最近字符列，输入体裁与方向均不同，二者互不引用。
 */
object CodeScrollSnapResolver {

    /**
     * 解析入口：按固定校验顺序过闸，合法则产出已解析吸附结果，非法落 [CodeScrollSnapState.Rejected]。
     *
     * @param request 横向吸附请求。
     * @return 已解析 / 拒绝两态之一。
     */
    fun resolve(request: CodeScrollSnapRequest): CodeScrollSnapState {
        val config = request.config

        if (config.tolerancePercent < 0 || config.tolerancePercent > 100) {
            return CodeScrollSnapState.Rejected(
                reason = CodeScrollSnapRejectReason.INVALID_TOLERANCE_PERCENT,
                detail = "吸附容差百分比 ${config.tolerancePercent} 越界；容差必须在 0..100 之间",
                offendingValue = config.tolerancePercent,
            )
        }

        if (request.baseColumnWidth <= 0) {
            return CodeScrollSnapState.Rejected(
                reason = CodeScrollSnapRejectReason.INVALID_COLUMN_WIDTH,
                detail = "基准列宽 ${request.baseColumnWidth} 非正；列宽必须 > 0",
                offendingValue = request.baseColumnWidth,
            )
        }

        if (request.zoomPercent <= 0) {
            return CodeScrollSnapState.Rejected(
                reason = CodeScrollSnapRejectReason.INVALID_ZOOM_PERCENT,
                detail = "缩放百分比 ${request.zoomPercent} 非正；缩放因子必须 > 0（100 = 不缩放）",
                offendingValue = request.zoomPercent,
            )
        }

        if (request.scrollOffset < 0) {
            return CodeScrollSnapState.Rejected(
                reason = CodeScrollSnapRejectReason.NEGATIVE_OFFSET,
                detail = "横向偏移 ${request.scrollOffset} 为负；偏移方向无定义，必须 ≥ 0",
                offendingValue = request.scrollOffset,
            )
        }

        if (request.contentWidth <= 0) {
            return CodeScrollSnapState.Rejected(
                reason = CodeScrollSnapRejectReason.EMPTY_CONTENT_WIDTH,
                detail = "内容总宽 ${request.contentWidth} 非正；无列可吸附，必须 > 0",
                offendingValue = request.contentWidth,
            )
        }

        val effColumnWidth = request.baseColumnWidth * request.zoomPercent / 100
        if (effColumnWidth <= 0) {
            return CodeScrollSnapState.Rejected(
                reason = CodeScrollSnapRejectReason.EFFECTIVE_WIDTH_NON_POSITIVE,
                detail = "缩放后有效列宽为 $effColumnWidth；基准列宽 ${request.baseColumnWidth} " +
                    "× 缩放 ${request.zoomPercent}% 折算后必须 > 0",
                offendingValue = effColumnWidth,
            )
        }

        val offsetClamped = request.scrollOffset > request.contentWidth
        val effectiveOffset = if (offsetClamped) request.contentWidth else request.scrollOffset

        val lastColumn = request.contentWidth / effColumnWidth
        val rawIndex = nearestColumnIndex(effectiveOffset, effColumnWidth)
        val beyondLastColumn = rawIndex > lastColumn
        val columnIndex = if (beyondLastColumn) lastColumn else rawIndex
        val snappedOffset = columnIndex * effColumnWidth
        val distanceToBoundary = abs(effectiveOffset - snappedOffset)
        val toleranceUnits = effColumnWidth * config.tolerancePercent / 100
        val withinTolerance = distanceToBoundary <= toleranceUnits

        return CodeScrollSnapState.Resolved(
            baseColumnWidth = request.baseColumnWidth,
            zoomPercent = request.zoomPercent,
            effColumnWidth = effColumnWidth,
            rawOffset = request.scrollOffset,
            offsetClamped = offsetClamped,
            contentWidth = request.contentWidth,
            lastColumn = lastColumn,
            rawIndex = rawIndex,
            columnIndex = columnIndex,
            beyondLastColumn = beyondLastColumn,
            snappedOffset = snappedOffset,
            distanceToBoundary = distanceToBoundary,
            withinTolerance = withinTolerance,
            tolerancePercent = config.tolerancePercent,
        )
    }

    /**
     * 最近整列序号：偏移按 half-up 取整到最近的有效列宽倍数档；输入偏移非负、列宽为正（入口闸
     * 已校验）。中点（恰半列）向上进一档，规则确定、不依赖遍历序。
     *
     * @param offset 参与吸附的偏移（已完成内容宽夹取）。
     * @param effColumnWidth 缩放后有效列宽（> 0）。
     * @return 最近列序号（0 起，未做末列夹取）。
     */
    private fun nearestColumnIndex(offset: Int, effColumnWidth: Int): Int =
        (offset + effColumnWidth / 2) / effColumnWidth
}
