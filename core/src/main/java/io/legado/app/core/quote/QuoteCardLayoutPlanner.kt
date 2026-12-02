package io.legado.app.core.quote

import io.legado.app.core.quote.CardLayoutRejectReason.BODY_LINES_NEGATIVE
import io.legado.app.core.quote.CardLayoutRejectReason.CANVAS_HEIGHT_NON_POSITIVE
import io.legado.app.core.quote.CardLayoutRejectReason.CANVAS_WIDTH_NON_POSITIVE
import io.legado.app.core.quote.CardLayoutRejectReason.LINE_HEIGHT_NON_POSITIVE
import io.legado.app.core.quote.CardLayoutRejectReason.PADDING_EXCEEDS_HALF
import io.legado.app.core.quote.CardLayoutRejectReason.SOURCE_LINES_NEGATIVE
import io.legado.app.core.quote.QuoteCardLayoutState.Cropped
import io.legado.app.core.quote.QuoteCardLayoutState.LaidOut
import io.legado.app.core.quote.QuoteCardLayoutState.Rejected
import io.legado.app.core.quote.QuoteCardLayoutState

/**
 * 引文分享卡片布局 / 裁切规划器：纯函数内核，按画布、内边距与成品行数推进
 * [QuoteCardLayoutState] 状态机。
 *
 * 为什么存在：状态族只固定「有哪些结论」，本件固定「结论怎么算」——先校画布几何与行数合法性，
 * 再扣内边距出版心、扣出处行与二维码占位出正文可用高，按行高折算每行最大字数与正文行容量；
 * 正文不超容量落 [LaidOut]，超出落 [Cropped] 并回报保留行数。出处行与二维码占位计入预留高，
 * 恒保留，裁切只动正文。
 *
 * 纯性保证：函数不读时钟 / 全局状态 / 集合遍历序，不产生副作用；同输入两次调用逐字段一致
 * （幂等、确定），结果不依赖 `hashCode` 序。core 零平台依赖 import。
 */
object QuoteCardLayoutPlanner {

    /**
     * 对一次规划请求出版局 / 裁切结论。
     *
     * 推演顺序：画布宽高 → 内边距是否超半 → 正文 / 出处行数非负 → 行高为正 → 版心宽高折算
     * → 预留高（出处行 + 二维码占位）→ 正文可用高与行容量 → 全容落版 / 按行裁切；任一边界
     * 走对应 [Rejected] 分支，不静默降级。
     */
    fun plan(request: QuoteCardLayoutRequest): QuoteCardLayoutState {
        val canvas = request.canvas
        val content = request.content

        if (canvas.width <= 0) {
            return Rejected(
                CANVAS_WIDTH_NON_POSITIVE,
                "画布宽须为正整数，实得 ${canvas.width}",
            )
        }
        if (canvas.height <= 0) {
            return Rejected(
                CANVAS_HEIGHT_NON_POSITIVE,
                "画布高须为正整数，实得 ${canvas.height}",
            )
        }
        if (canvas.padding < 0 ||
            canvas.padding * 2 >= canvas.width ||
            canvas.padding * 2 >= canvas.height
        ) {
            return Rejected(
                PADDING_EXCEEDS_HALF,
                "单边内边距 ${canvas.padding} 的双边之和超过画布一半（宽 ${canvas.width} × 高 ${canvas.height}），版心非正",
            )
        }
        if (content.bodyLines < 0) {
            return Rejected(
                BODY_LINES_NEGATIVE,
                "正文行数为负，实得 ${content.bodyLines}；行数须 ≥ 0",
            )
        }
        if (content.sourceLines < 0) {
            return Rejected(
                SOURCE_LINES_NEGATIVE,
                "出处行数为负，实得 ${content.sourceLines}；行数须 ≥ 0",
            )
        }
        if (request.lineHeight <= 0) {
            return Rejected(
                LINE_HEIGHT_NON_POSITIVE,
                "行高须为正整数，实得 ${request.lineHeight}",
            )
        }

        val availableWidth = canvas.width - 2 * canvas.padding
        val availableHeight = canvas.height - 2 * canvas.padding
        val reservedHeight = reservedHeight(content)
        val bodyAvailableHeight = availableHeight - reservedHeight
        val charsPerLine = charsPerLine(availableWidth, request.lineHeight)
        val bodyCapacity = bodyCapacity(bodyAvailableHeight, request.lineHeight)

        return if (content.bodyLines <= bodyCapacity) {
            LaidOut(bodyAvailableHeight = bodyAvailableHeight, charsPerLine = charsPerLine)
        } else {
            Cropped(
                originalBodyLines = content.bodyLines,
                retainedBodyLines = bodyCapacity,
                charsPerLine = charsPerLine,
            )
        }
    }

    /** 预留高：出处行 × 出处行高 + 二维码占位高；两块恒保留，不计入正文可裁行。 */
    private fun reservedHeight(content: QuoteCardContent): Int {
        val sourceHeight = content.sourceLines * QuoteCardLayoutThresholds.SOURCE_LINE_HEIGHT
        val qrHeight = if (content.hasQr) QuoteCardLayoutThresholds.QR_PLACEHOLDER_HEIGHT else 0
        return sourceHeight + qrHeight
    }

    /** 每行最大字数：可用宽 ÷ 行高（向下取整）；不足一个行高时按一行一字计，不出 0 字行。 */
    private fun charsPerLine(availableWidth: Int, lineHeight: Int): Int {
        val raw = availableWidth / lineHeight
        return if (raw < 1) 1 else raw
    }

    /** 正文行容量：正文可用高 ÷ 行高（向下取整）；可用高为负时容量记 0，正文整段裁掉但出处 / 二维码仍保留。 */
    private fun bodyCapacity(bodyAvailableHeight: Int, lineHeight: Int): Int {
        if (bodyAvailableHeight <= 0) return 0
        return bodyAvailableHeight / lineHeight
    }
}
