package io.legado.app.core.render

/**
 * 行内图片占位与对齐裁决器（纯函数、确定性；零 Android / ui 依赖）。
 *
 * 〔职责〕给定一张图片的原始宽高、目标宽度、行盒行高与对齐档，输出 [InlineImageState]
 * 三态之一：已定位（行高 + 图片顶偏移）、已按行高缩放（原尺寸 + 被压后尺寸 + 顶偏移）、
 * 拒绝（带原因码）。本件不解码位图、不读皮肤字号、不读字形下行度量；真实 descent 与
 * 像素绘制由接线层度量端口回填。
 *
 * 〔判定顺序〕原宽闸 → 原高闸 → 目标宽闸 → 行高闸 → 目标宽等比换算高度 → 上限倍率判定
 * （超限等比压缩，回报原 / 新尺寸）→ 对齐档出顶偏移。任一非法维度落封闭 sealed 分支，
 * 不抛裸异常、不补默认尺寸、不补默认对齐。
 *
 * 〔幂等口径〕纯函数：同一 [InlineImageModel]、同一行高与对齐档重复裁决，状态字段与
 * 事件序列逐项相等；不依赖调用次序、不保留跨图可变状态、不依赖哈希序。
 */
object InlineImagePlacer {

    /**
     * 落位结果：最终状态 + 按序记录的事件序列；事件供接线层追溯判定路径，不参与几何计算。
     */
    data class PlaceOutcome(
        val state: InlineImageState,
        val events: List<InlineImageEvent>,
    )

    /**
     * 单图落位便捷入口：只取最终状态；需要判定路径事件时走 [placeWithEvents]。
     *
     * @param model 图片输入（原始宽高、目标宽度）。
     * @param lineHeight 行盒行高（与图片尺寸同单位）；必须 > 0。
     * @param align 竖向对齐档。
     * @return 三态互斥落位结果。
     */
    fun place(
        model: InlineImageModel,
        lineHeight: Float,
        align: InlineAlign,
    ): InlineImageState = placeWithEvents(model, lineHeight, align).state

    /**
     * 单图落位全量入口：返回状态与事件序列；纯函数，重复调用结果逐项相等。
     *
     * @param model 图片输入。
     * @param lineHeight 行盒行高；必须 > 0。
     * @param align 竖向对齐档。
     */
    fun placeWithEvents(
        model: InlineImageModel,
        lineHeight: Float,
        align: InlineAlign,
    ): PlaceOutcome {
        val events = mutableListOf<InlineImageEvent>()
        events += InlineImageEvent.ImageReceived(model, lineHeight, align)

        // 原宽闸：非正没有可等比换算的宽度基准，属规格非法而非可回退项。
        if (model.originalWidth <= 0f) {
            return reject(
                events,
                RejectReason.ORIGIN_WIDTH_NON_POSITIVE,
                "原始宽度为 ${model.originalWidth}（≤ 0）；须上层回传有效图片宽度",
            )
        }

        // 原高闸：非正没有可等比换算的高度基准。
        if (model.originalHeight <= 0f) {
            return reject(
                events,
                RejectReason.ORIGIN_HEIGHT_NON_POSITIVE,
                "原始高度为 ${model.originalHeight}（≤ 0）；须上层回传有效图片高度",
            )
        }

        // 目标宽闸：非正无法把图片收进行盒宽度预算。
        if (model.targetWidth <= 0f) {
            return reject(
                events,
                RejectReason.TARGET_WIDTH_NON_POSITIVE,
                "目标宽度为 ${model.targetWidth}（≤ 0）；须上层回传有效排版宽度",
            )
        }

        // 行高闸：行盒高度不存在，对齐落点与压缩上限都无从落位。
        if (lineHeight <= 0f) {
            return reject(
                events,
                RejectReason.LINE_HEIGHT_INVALID,
                "行高为 $lineHeight（≤ 0）；须上层回传有效行盒高度",
            )
        }

        // 目标宽等比换算：宽取目标宽，高按原始宽高比折算；宽高比在压缩前后保持不变。
        val ratio = model.originalHeight / model.originalWidth
        val computedWidth = model.targetWidth
        val computedHeight = model.targetWidth * ratio
        events += InlineImageEvent.ProportionalHeightComputed(computedWidth, computedHeight)

        // 上限倍率判定：超出 行高 × 倍率（容差内视为恰好顶格）即等比压到上限内；
        // 压缩回报原高与被压后宽高，不静默缩图。
        val capHeight = lineHeight * InlineImageThresholds.MAX_HEIGHT_MULTIPLIER
        val topOffset: Float
        val state: InlineImageState
        if (computedHeight > capHeight + InlineImageThresholds.SQUEEZE_EPSILON) {
            val compressedHeight = capHeight
            val compressedWidth = compressedHeight * (model.originalWidth / model.originalHeight)
            events += InlineImageEvent.HeightCapped(
                originalHeight = computedHeight,
                compressedWidth = compressedWidth,
                compressedHeight = compressedHeight,
            )
            topOffset = topOffset(align, lineHeight, compressedHeight)
            state = InlineImageState.ScaledDown(
                originalWidth = model.originalWidth,
                originalHeight = model.originalHeight,
                compressedWidth = compressedWidth,
                compressedHeight = compressedHeight,
                lineHeight = lineHeight,
                topOffset = topOffset,
                align = align,
            )
        } else {
            topOffset = topOffset(align, lineHeight, computedHeight)
            state = InlineImageState.Located(
                lineHeight = lineHeight,
                imageWidth = computedWidth,
                imageHeight = computedHeight,
                topOffset = topOffset,
                align = align,
            )
        }

        events += InlineImageEvent.PlacementRecorded(state)
        return PlaceOutcome(state, events)
    }

    /**
     * 对齐档顶偏移：顶对齐贴行盒顶（0）；居中按行盒与图片高差平分；基线档图片底边贴基线落点
     * （本件按行盒底兜底）。图片高于行盒时偏移可为负，表示向上 / 向下溢出，不夹取。
     */
    private fun topOffset(align: InlineAlign, lineHeight: Float, imageHeight: Float): Float =
        when (align) {
            InlineAlign.TOP -> 0f
            InlineAlign.CENTER -> (lineHeight - imageHeight) / 2f
            InlineAlign.BASELINE -> lineHeight - imageHeight
        }

    /** 拒绝分支收口：原因回源到非法维度与实测取值，事件序列补一条落定记录。 */
    private fun reject(
        events: MutableList<InlineImageEvent>,
        reasonCode: RejectReason,
        reason: String,
    ): PlaceOutcome {
        val state = InlineImageState.Rejected(reason = reason, reasonCode = reasonCode)
        events += InlineImageEvent.PlacementRecorded(state)
        return PlaceOutcome(state, events)
    }
}
