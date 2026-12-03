package io.legado.app.core.bubble

/**
 * 气泡内图片占位尺寸计算器（纯函数、确定性；零 Android / androidx / ui 依赖）。
 *
 * 〔职责〕给定图片原始宽高、容器可用宽、最大 / 最小高度，输出 [BubbleImageFitState.Computed]
 * 占位宽高（整数像素）与夹取方向，或 [BubbleImageFitState.Rejected] 拒绝态。本件只算几何：
 * 不解码位图、不读皮肤字号、不做文本折行与截断——气泡正文折行 / 截断归 [BubbleTruncator]，
 * 列表层级缩进归 [BubbleNestPlanner]，本件不碰文本面。
 *
 * 〔判定顺序〕原宽闸 → 原高闸 → 容器宽闸 → 最大高度闸 → 最小高度负闸 → 最小大于最大闸 →
 * 尺寸上限闸 → 按容器宽等比换算（只缩不放）→ 超最大高度按最大高度反算宽 → 低于最小高度按
 * 最小高度反算宽 → 宽度二次压回容器宽 → 极端宽高比判方向 → 四舍五入落整数像素。任一非法维度
 * 落封闭 sealed 分支，不抛裸异常、不补默认尺寸。
 *
 * 〔幂等口径〕纯函数：同一 [BubbleImageFitRequest] 重复计算，状态字段与事件序列逐项相等；
 * 不依赖调用次序、不保留跨图可变状态、不依赖集合 hash 序。
 *
 * 〔取整规则〕浮点中间量全部用 Float 运算；落占位宽高时四舍五入（half-up，非负像素值，0.5
 * 向上进一，与 `Math.round(Float)` 同口径）到整数像素，不取整截断、不随机兜底。
 */
object BubbleImageFitter {

    /**
     * 便捷入口：只取最终状态；需要判定路径事件时走 [fitWithEvents]。
     *
     * @param request 占位计算输入（原始宽高、容器宽、最大 / 最小高度）。
     * @return 两态互斥计算结果。
     */
    fun fit(request: BubbleImageFitRequest): BubbleImageFitState = fitWithEvents(request).state

    /**
     * 全量入口：返回状态与按序记录的事件序列；纯函数，重复调用结果逐项相等。
     *
     * @param request 占位计算输入。
     */
    fun fitWithEvents(request: BubbleImageFitRequest): BubbleImageFitOutcome {
        val events = mutableListOf<BubbleImageFitEvent>()
        events += BubbleImageFitEvent.RequestReceived(request)

        // 原宽闸：非正没有可等比换算的宽度基准，属规格非法而非可回退项。
        if (request.originalWidth <= 0) {
            return reject(
                events,
                BubbleImageFitRejectReason.ORIGIN_WIDTH_NON_POSITIVE,
                "原始宽度为 ${request.originalWidth}（≤ 0）；须上层回传有效图片宽度",
            )
        }

        // 原高闸：非正没有可等比换算的高度基准。
        if (request.originalHeight <= 0) {
            return reject(
                events,
                BubbleImageFitRejectReason.ORIGIN_HEIGHT_NON_POSITIVE,
                "原始高度为 ${request.originalHeight}（≤ 0）；须上层回传有效图片高度",
            )
        }

        // 容器宽闸：非正无法把图片收进气泡宽度预算。
        if (request.containerWidth <= 0) {
            return reject(
                events,
                BubbleImageFitRejectReason.CONTAINER_WIDTH_NON_POSITIVE,
                "容器可用宽为 ${request.containerWidth}（≤ 0）；须上层回传有效排版宽度",
            )
        }

        // 最大高度闸：占位高度上限不存在，压限与托底都无从落位。
        if (request.maxHeight <= 0) {
            return reject(
                events,
                BubbleImageFitRejectReason.MAX_HEIGHT_NON_POSITIVE,
                "最大高度为 ${request.maxHeight}（≤ 0）；须上层回传有效占位高度上限",
            )
        }

        // 最小高度负闸：高度下限不能落在负像素区间。
        if (request.minHeight < 0) {
            return reject(
                events,
                BubbleImageFitRejectReason.MIN_HEIGHT_NON_POSITIVE,
                "最小高度为 ${request.minHeight}（< 0）；高度下限须 ≥ 0",
            )
        }

        // 区间空闸：最小高度大于最大高度，没有合法占位高度区间。
        if (request.minHeight > request.maxHeight) {
            return reject(
                events,
                BubbleImageFitRejectReason.MIN_HEIGHT_EXCEEDS_MAX,
                "最小高度 ${request.minHeight} 大于最大高度 ${request.maxHeight}；高度区间为空",
            )
        }

        // 尺寸上限闸：原始单边超 [BubbleImageFitBudget.MAX_SIDE_PX]，交上层降采样后再算。
        if (request.originalWidth > BubbleImageFitBudget.MAX_SIDE_PX ||
            request.originalHeight > BubbleImageFitBudget.MAX_SIDE_PX
        ) {
            return reject(
                events,
                BubbleImageFitRejectReason.SIZE_EXCEEDS_LIMIT,
                "原始尺寸 ${request.originalWidth}×${request.originalHeight}px 超单边上限 " +
                    "${BubbleImageFitBudget.MAX_SIDE_PX}px；不在内核压缩放行超大图",
            )
        }

        val ratioWidthOverHeight = request.originalWidth.toFloat() / request.originalHeight.toFloat()

        // 第一步：按容器宽等比换算，只缩不放——原图窄于容器宽时保留原宽，不放大占位。
        var fitWidth = minOf(request.originalWidth, request.containerWidth).toFloat()
        var fitHeight = fitWidth * (request.originalHeight.toFloat() / request.originalWidth.toFloat())
        events += BubbleImageFitEvent.ProportionalFit(fitWidth, fitHeight)

        var widthClamped = request.originalWidth > request.containerWidth
        var heightClamped = false

        // 第二步：高度超最大高度，按最大高度反算宽度（宽高比保持不变）。
        if (fitHeight > request.maxHeight + BubbleImageFitBudget.FIT_EPSILON) {
            val beforeHeight = fitHeight
            fitHeight = request.maxHeight.toFloat()
            fitWidth = fitHeight * ratioWidthOverHeight
            heightClamped = true
            events += BubbleImageFitEvent.HeightCappedToMax(beforeHeight, fitWidth, fitHeight)
        }

        // 第三步：高度低于最小高度，按最小高度反算宽度托底。
        if (fitHeight < request.minHeight - BubbleImageFitBudget.FIT_EPSILON) {
            val beforeHeight = fitHeight
            fitHeight = request.minHeight.toFloat()
            fitWidth = fitHeight * ratioWidthOverHeight
            heightClamped = true
            events += BubbleImageFitEvent.HeightRaisedToMin(beforeHeight, fitWidth, fitHeight)
        }

        // 第四步：高度调整后宽度再次超出容器宽，压回容器宽并按宽高比重算高度。
        if (fitWidth > request.containerWidth + BubbleImageFitBudget.FIT_EPSILON) {
            val beforeWidth = fitWidth
            fitWidth = request.containerWidth.toFloat()
            fitHeight = fitWidth / ratioWidthOverHeight
            widthClamped = true
            events += BubbleImageFitEvent.WidthCappedToContainer(beforeWidth, fitWidth, fitHeight)
        }

        // 落整数像素：四舍五入 half-up；中间量为非负像素，0.5 向上进一。
        val placeholderWidth = roundHalfUp(fitWidth)
        val placeholderHeight = roundHalfUp(fitHeight)

        // 极端宽高比判方向：严格大于阈值才记长条，恰为 16:1 不算极端。
        val direction = classify(placeholderWidth, placeholderHeight, widthClamped, heightClamped)
        val extreme = direction == BubbleImageClampDirection.EXTREME_WIDE ||
            direction == BubbleImageClampDirection.EXTREME_TALL
        if (extreme) {
            events += BubbleImageFitEvent.ExtremeRatioMarked(direction)
        }

        val state: BubbleImageFitState = BubbleImageFitState.Computed(
            placeholderWidth = placeholderWidth,
            placeholderHeight = placeholderHeight,
            clamped = widthClamped || heightClamped || extreme,
            direction = direction,
            originalWidth = request.originalWidth,
            originalHeight = request.originalHeight,
        )
        events += BubbleImageFitEvent.FitRecorded(state)
        return BubbleImageFitOutcome(state, events)
    }

    /**
     * 方向裁决：极端长条优先于边界夹取；无极端时高向夹取优先于宽向夹取；都未触界为 [NONE]。
     */
    private fun classify(
        width: Int,
        height: Int,
        widthClamped: Boolean,
        heightClamped: Boolean,
    ): BubbleImageClampDirection {
        if (height > 0 && width.toFloat() / height > BubbleImageFitBudget.EXTREME_RATIO) {
            return BubbleImageClampDirection.EXTREME_WIDE
        }
        if (width > 0 && height.toFloat() / width > BubbleImageFitBudget.EXTREME_RATIO) {
            return BubbleImageClampDirection.EXTREME_TALL
        }
        if (heightClamped) return BubbleImageClampDirection.BY_HEIGHT
        if (widthClamped) return BubbleImageClampDirection.BY_WIDTH
        return BubbleImageClampDirection.NONE
    }

    /** 拒绝分支收口：原因回源到非法维度与实测取值，事件序列补一条落定记录。 */
    private fun reject(
        events: MutableList<BubbleImageFitEvent>,
        reasonCode: BubbleImageFitRejectReason,
        reason: String,
    ): BubbleImageFitOutcome {
        val state = BubbleImageFitState.Rejected(reason = reason, reasonCode = reasonCode)
        events += BubbleImageFitEvent.FitRecorded(state)
        return BubbleImageFitOutcome(state, events)
    }

    /** 四舍五入到整数像素（half-up）：非负浮点值 0.5 向上进一，与 `Math.round(Float)` 同口径。 */
    private fun roundHalfUp(value: Float): Int = Math.round(value)
}
