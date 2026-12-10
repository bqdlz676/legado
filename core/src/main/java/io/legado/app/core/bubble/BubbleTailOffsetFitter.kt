package io.legado.app.core.bubble

import kotlin.math.abs

/**
 * 气泡尾尖（尖角）水平偏移与对齐夹取计算器（纯函数、确定性；零 Android / androidx / ui 依赖）。
 *
 * 〔职责〕给定锚点水平中心、气泡宽、尖角宽、左右最小边距与可视区宽，输出气泡夹取后的水平位置、
 * 尾尖本地偏移、对齐侧别与夹取量，或 [BubbleTailOffsetState.Rejected] 拒绝态。本件只算尾尖几何：
 * 不画气泡、不定上下摆放、不读平台窗口、不读时钟、不取随机值；气泡上 / 下 / 侧摆放翻向归
 * [BubbleAnchorPlacer]，气泡正文折行截断归 [BubbleTruncator]，图片占位归 [BubbleImageFitter]，
 * 气泡阴影与磨砂材质归视觉层，本件一概不碰。
 *
 * 〔判定顺序〕气泡宽闸 → 尖角宽非正闸 → 尖角宽超气泡宽闸 → 可视区宽闸 → 边距负闸 →
 * 锚点越区闸 → 左右避让后仍越界闸 → 理想居中 → 视口边距夹取 → 尖角内缩区间钉侧别 → 落结论。
 * 任一非法维度落封闭 sealed 分支，不抛裸异常、不补默认位置。
 *
 * 〔幂等口径〕纯函数：同一 [BubbleTailOffsetRequest] 重复计算，状态字段与事件序列逐项相等；
 * 不依赖调用次序、不保留跨气泡可变状态、不依赖集合 hash 序。
 *
 * 〔坐标口径〕全部为同一平面内纯数值（dp，浮点），视口本地坐标，x 向右；dp↔px 换算归上层端口
 * 注入，本件不碰 Android 类型。
 */
object BubbleTailOffsetFitter {

    /**
     * 便捷入口：只取最终状态；需要判定路径事件时走 [fitWithEvents]。
     *
     * @param request 尾尖偏移计算输入（锚点中心、气泡宽、尖角宽、边距、可视区宽）。
     * @return 两态互斥计算结果。
     */
    fun fit(request: BubbleTailOffsetRequest): BubbleTailOffsetState = fitWithEvents(request).state

    /**
     * 全量入口：返回状态与按序记录的事件序列；纯函数，重复调用结果逐项相等。
     *
     * @param request 尾尖偏移计算输入。
     */
    fun fitWithEvents(request: BubbleTailOffsetRequest): BubbleTailOffsetOutcome {
        val events = mutableListOf<BubbleTailOffsetEvent>()
        events += BubbleTailOffsetEvent.RequestReceived(request)

        // 气泡宽闸：非正没有可摆放尾尖的宽度基准，属规格非法而非可回退项。
        if (request.bubbleWidth <= 0) {
            return reject(
                events,
                BubbleTailOffsetRejectReason.BUBBLE_WIDTH_NON_POSITIVE,
                "气泡宽度为 ${request.bubbleWidth}（≤ 0）；须上层回传有效气泡宽度",
            )
        }

        // 尖角宽非正闸：非正没有尖角内缩半宽基准。
        if (request.arrowWidth <= 0) {
            return reject(
                events,
                BubbleTailOffsetRejectReason.ARROW_WIDTH_NON_POSITIVE,
                "尖角宽为 ${request.arrowWidth}（≤ 0）；须上层回传有效尖角宽度",
            )
        }

        // 尖角超气泡宽闸：尖角内边线区间为空，尾尖无处可落。
        if (request.arrowWidth > request.bubbleWidth + BubbleTailOffsetBudget.FIT_EPSILON) {
            return reject(
                events,
                BubbleTailOffsetRejectReason.ARROW_WIDTH_EXCEEDS_BUBBLE,
                "尖角宽 ${request.arrowWidth} 超气泡宽 ${request.bubbleWidth}；尖角区间为空",
            )
        }

        // 可视区宽闸：非正没有可夹取的水平区间。
        if (request.viewportWidth <= 0) {
            return reject(
                events,
                BubbleTailOffsetRejectReason.VIEWPORT_WIDTH_NON_POSITIVE,
                "可视区宽为 ${request.viewportWidth}（≤ 0）；须上层回传有效可视区宽度",
            )
        }

        // 边距负闸：边距下限不能落在负 dp 区间。
        if (request.minMargin < 0) {
            return reject(
                events,
                BubbleTailOffsetRejectReason.MIN_MARGIN_NEGATIVE,
                "最小边距为 ${request.minMargin}（< 0）；边距须 ≥ 0",
            )
        }

        // 锚点越区闸：锚点中心在可视区之外，尾尖无法对回屏内原字。
        if (request.anchorCenterX < -BubbleTailOffsetBudget.FIT_EPSILON ||
            request.anchorCenterX > request.viewportWidth + BubbleTailOffsetBudget.FIT_EPSILON
        ) {
            return reject(
                events,
                BubbleTailOffsetRejectReason.ANCHOR_OUTSIDE_VIEWPORT,
                "锚点中心 ${request.anchorCenterX} 越出可视区 [0, ${request.viewportWidth}]",
            )
        }

        // 避让后仍越界闸：气泡宽加两侧边距超过可视区宽，左右怎么翻都压边，不强行贴边硬放。
        if (request.bubbleWidth + 2f * request.minMargin >
            request.viewportWidth + BubbleTailOffsetBudget.FIT_EPSILON
        ) {
            return reject(
                events,
                BubbleTailOffsetRejectReason.UNFITTABLE_AFTER_MARGIN_FIT,
                "气泡宽 ${request.bubbleWidth} + 两侧边距 ${request.minMargin}×2 超可视区宽 " +
                    "${request.viewportWidth}；左右避让后仍越界",
            )
        }

        val lo = request.minMargin
        val hi = request.viewportWidth - request.minMargin - request.bubbleWidth

        // 第一步：气泡理想居中——左边界 = 锚点中心 − 气泡半宽。
        val idealLeft = request.anchorCenterX - request.bubbleWidth / 2f
        events += BubbleTailOffsetEvent.IdealCentered(idealLeft)

        // 第二步：视口边距夹取。夹取量为理想位置到夹回位置的带符号位移；0 即未夹取。
        val afterLeft = clamp(idealLeft, lo, hi)
        val clampDelta = afterLeft - idealLeft
        val clamped = abs(clampDelta) > BubbleTailOffsetBudget.FIT_EPSILON
        if (clamped) {
            events += BubbleTailOffsetEvent.BubbleClamped(idealLeft, afterLeft, clampDelta)
        }

        // 第三步：尾尖本地偏移落尖角内缩区间。半宽以内缩边线为准，不再误用气泡半宽。
        val inset = request.arrowWidth / 2f
        val minLocal = inset
        val maxLocal = request.bubbleWidth - inset
        val desiredLocal = request.anchorCenterX - afterLeft

        val side: BubbleTailSide
        val localX: Float
        when {
            desiredLocal < minLocal - BubbleTailOffsetBudget.FIT_EPSILON -> {
                side = BubbleTailSide.PINNED_LEFT
                localX = minLocal
                events += BubbleTailOffsetEvent.TailPinnedLeft(localX)
            }
            desiredLocal > maxLocal + BubbleTailOffsetBudget.FIT_EPSILON -> {
                side = BubbleTailSide.PINNED_RIGHT
                localX = maxLocal
                events += BubbleTailOffsetEvent.TailPinnedRight(localX)
            }
            else -> {
                side = BubbleTailSide.CENTER
                localX = desiredLocal
                events += BubbleTailOffsetEvent.TailCentered(localX)
            }
        }

        val state: BubbleTailOffsetState = BubbleTailOffsetState.Computed(
            bubbleLeft = afterLeft,
            bubbleRight = afterLeft + request.bubbleWidth,
            tailLocalX = localX,
            tailCenterX = afterLeft + localX,
            tailSide = side,
            mirrored = side != BubbleTailSide.CENTER,
            clamped = clamped,
            clampDelta = clampDelta,
            anchorCenterX = request.anchorCenterX,
            bubbleWidth = request.bubbleWidth,
            arrowWidth = request.arrowWidth,
            minMargin = request.minMargin,
            viewportWidth = request.viewportWidth,
        )
        events += BubbleTailOffsetEvent.OffsetRecorded(state)
        return BubbleTailOffsetOutcome(state, events)
    }

    /** 夹取到 [lo, hi] 闭区间；调用前已保证区间非空。 */
    private fun clamp(value: Float, lo: Float, hi: Float): Float =
        minOf(hi, maxOf(lo, value))

    /** 拒绝分支收口：原因回源到非法维度与实测取值，事件序列补一条落定记录。 */
    private fun reject(
        events: MutableList<BubbleTailOffsetEvent>,
        reasonCode: BubbleTailOffsetRejectReason,
        reason: String,
    ): BubbleTailOffsetOutcome {
        val state = BubbleTailOffsetState.Rejected(reason = reason, reasonCode = reasonCode)
        events += BubbleTailOffsetEvent.OffsetRecorded(state)
        return BubbleTailOffsetOutcome(state, events)
    }
}
