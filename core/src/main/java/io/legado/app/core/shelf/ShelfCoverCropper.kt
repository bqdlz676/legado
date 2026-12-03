package io.legado.app.core.shelf

/**
 * 书架封面等比裁切与圆角收窄计算器（纯函数内核，零平台依赖）。
 *
 * 为什么存在：给定封面原始宽高与卡片槽尺寸，本件按槽宽高比在原图上居中裁出等比区域，
 * 给出源矩形、绘制矩形与生效圆角；圆角超过收窄比例或槽为极小卡时收窄并回报原值，输入畸形
 * 落封闭拒绝分支。几何是纯算术，与解码 / 绘制 / 皮肤解耦，可被纯 JVM 单测逐边核对。
 *
 * 〔判定顺序（写死以保证确定性）〕原图宽闸 → 原图高闸 → 槽宽闸 → 槽高闸 → 圆角负闸 →
 * 圆角超半值闸 → 居中裁切源矩形 → 绘制矩形等槽尺寸 → 圆角收窄裁决 → 出状态。任一非法维度
 * 提前落 [ShelfCoverState.Rejected]，不继续算几何。
 *
 * 〔纯性保证〕函数不读时钟 / 全局状态 / 集合遍历序，不产生副作用；同输入两次调用逐字段一致
 * （幂等、确定），结果不依赖 `hashCode` 序。core 零 `android.*` / `androidx.*` /
 * `io.legado.app.ui.*` import。
 *
 * 〔分域对照〕缩略图压缩与字节估算归 `core/thumb/CoverThumbPlanner.kt`；无封面书名占位归
 * `core/cover/CoverPlaceholderPlanner.kt`；行内图片对齐归 `core/render/InlineImagePlacer.kt`；
 * 引文版心裁切归 `core/quote/QuoteCardLayoutPlanner.kt`。本件只算书架卡片封面的裁切矩形与圆角。
 */
object ShelfCoverCropper {

    /**
     * 裁一路封面裁切结论。纯函数：同输入两次结果一致；不解码位图、不读平台状态。
     *
     * @param input 裁切输入（原图宽高 / 槽宽高 / 期望圆角）
     * @return [ShelfCoverState]：[ShelfCoverState.Cropped] / [ShelfCoverState.NarrowedRadius] /
     *   [ShelfCoverState.Rejected] 三态之一
     */
    fun crop(input: ShelfCoverInput): ShelfCoverState {
        if (input.sourceWidth <= 0) {
            return reject(
                ShelfCoverRejectReason.SOURCE_WIDTH_NOT_POSITIVE,
                "原图宽 ≤ 0：${input.sourceWidth}；不按零宽裁切",
            )
        }
        if (input.sourceHeight <= 0) {
            return reject(
                ShelfCoverRejectReason.SOURCE_HEIGHT_NOT_POSITIVE,
                "原图高 ≤ 0：${input.sourceHeight}；不按零高裁切",
            )
        }
        if (input.slotWidth <= 0) {
            return reject(
                ShelfCoverRejectReason.SLOT_WIDTH_NOT_POSITIVE,
                "卡片槽宽 ≤ 0：${input.slotWidth}；不静默取默认槽宽",
            )
        }
        if (input.slotHeight <= 0) {
            return reject(
                ShelfCoverRejectReason.SLOT_HEIGHT_NOT_POSITIVE,
                "卡片槽高 ≤ 0：${input.slotHeight}；不静默取默认槽高",
            )
        }
        if (input.expectedRadius < 0) {
            return reject(
                ShelfCoverRejectReason.RADIUS_NEGATIVE,
                "期望圆角为负：${input.expectedRadius}；圆角几何不可为负，不兜底成 0",
            )
        }

        val shortEdge = minOf(input.slotWidth, input.slotHeight)
        if (input.expectedRadius > shortEdge / 2) {
            return reject(
                ShelfCoverRejectReason.RADIUS_EXCEEDS_HALF,
                "期望圆角 ${input.expectedRadius} 超槽短边半值 ${shortEdge / 2}" +
                    "（短边 ${shortEdge}）；圆角半径不得超过短边一半",
            )
        }

        val sourceRect = centerCrop(
            sourceWidth = input.sourceWidth,
            sourceHeight = input.sourceHeight,
            slotWidth = input.slotWidth,
            slotHeight = input.slotHeight,
        )
        val drawRect = ShelfCoverRect(
            left = 0,
            top = 0,
            right = input.slotWidth,
            bottom = input.slotHeight,
        )

        val (effectiveRadius, narrowed) = resolveRadius(input.expectedRadius, shortEdge)
        val result = ShelfCoverCropResult(
            sourceRect = sourceRect,
            drawRect = drawRect,
            effectiveRadius = effectiveRadius,
        )

        return if (narrowed) {
            ShelfCoverState.NarrowedRadius(result = result, originalRadius = input.expectedRadius)
        } else {
            ShelfCoverState.Cropped(result = result)
        }
    }

    /**
     * 裁切便捷入口：直接传五个整数维度，内部拼装 [ShelfCoverInput]；需要输入快照留痕时走 [crop]。
     */
    fun crop(
        sourceWidth: Int,
        sourceHeight: Int,
        slotWidth: Int,
        slotHeight: Int,
        expectedRadius: Int,
    ): ShelfCoverState = crop(
        ShelfCoverInput(
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            slotWidth = slotWidth,
            slotHeight = slotHeight,
            expectedRadius = expectedRadius,
        ),
    )

    /**
     * 按事件推进：[ShelfCoverEvent.CoverRequested] 交 [crop] 裁决。本计算器无持久记忆，
     * 不维护跨请求状态；事件只携带本次请求输入。
     */
    fun reduce(event: ShelfCoverEvent): ShelfCoverState = when (event) {
        is ShelfCoverEvent.CoverRequested -> crop(event.input)
    }

    /**
     * 居中裁切源矩形：按槽宽高比在原图多出的方向上居中裁，另一方向保留全尺寸；两比相等整图不裁。
     *
     * 奇数像素余量按整数除法向下取整落左 / 上，多出的一个像素落右 / 下；口径写死保证同输入
     * 两次裁切矩形逐字段一致。
     */
    private fun centerCrop(
        sourceWidth: Int,
        sourceHeight: Int,
        slotWidth: Int,
        slotHeight: Int,
    ): ShelfCoverRect {
        val slotRatio = slotWidth.toDouble() / slotHeight.toDouble()
        val sourceRatio = sourceWidth.toDouble() / sourceHeight.toDouble()

        return when {
            // 源更宽：裁左右，纵向保留全高。
            sourceRatio > slotRatio -> {
                val cropWidth = Math.round(sourceHeight * slotRatio).toInt()
                    .coerceAtMost(sourceWidth)
                val margin = sourceWidth - cropWidth
                val left = margin / 2
                ShelfCoverRect(left = left, top = 0, right = left + cropWidth, bottom = sourceHeight)
            }

            // 源更高：裁上下，横向保留全宽。
            sourceRatio < slotRatio -> {
                val cropHeight = Math.round(sourceWidth / slotRatio).toInt()
                    .coerceAtMost(sourceHeight)
                val margin = sourceHeight - cropHeight
                val top = margin / 2
                ShelfCoverRect(left = 0, top = top, right = sourceWidth, bottom = top + cropHeight)
            }

            // 两比相等：整图即槽比，不裁。
            else -> ShelfCoverRect(left = 0, top = 0, right = sourceWidth, bottom = sourceHeight)
        }
    }

    /**
     * 圆角收窄裁决：常规卡按 [ShelfCoverLimits.RADIUS_NARROW_FRACTION] 取短边比例上限；
     * 极小卡（短边 < [ShelfCoverLimits.MIN_SLOT_SHORT_EDGE]）按
     * [ShelfCoverLimits.TINY_CARD_RADIUS_FRACTION] 取下限比例。生效圆角 = min(期望, 上限)；
     * 小于期望即被收窄，回报标志位供上层落 [ShelfCoverState.NarrowedRadius]。
     *
     * @return Pair(生效圆角, 是否被收窄)
     */
    private fun resolveRadius(expectedRadius: Int, shortEdge: Int): Pair<Int, Boolean> {
        val tiny = shortEdge < ShelfCoverLimits.MIN_SLOT_SHORT_EDGE
        val fraction = if (tiny) {
            ShelfCoverLimits.TINY_CARD_RADIUS_FRACTION
        } else {
            ShelfCoverLimits.RADIUS_NARROW_FRACTION
        }
        val cap = Math.round(shortEdge * fraction).toInt()
        val effective = minOf(expectedRadius, cap)
        return effective to (effective < expectedRadius)
    }

    /** 拼拒绝态；抽出避免各分支重复构造细节串。 */
    private fun reject(reason: ShelfCoverRejectReason, detail: String): ShelfCoverState =
        ShelfCoverState.Rejected(reason = reason, detail = detail)
}
