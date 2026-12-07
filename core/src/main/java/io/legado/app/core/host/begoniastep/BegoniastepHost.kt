package io.legado.app.core.host.begoniastep

/**
 * 枝层换算主机：纯整数运算，除前判零；nowMs 由调用方注入，主机不持有可变时钟。
 */
class BegoniastepHost {

    private companion object {
        const val DENSE_FLOWERS = 60
        const val MAX_SPACING = 20000
    }

    /**
     * 由花数、枝距与对照花径换算枝层。
     *
     * @param flowerCount 花数；0 记空态，负数记失败。
     * @param branchSpacing 枝距（毫米）；非正记空态，超上限记失败。
     * @param diameter 对照花径（毫米）；非正记空态。
     * @param nowMs 调用方时间戳，原样透传。
     */
    fun analyze(flowerCount: Int, branchSpacing: Int, diameter: Int, nowMs: Long): StepState {
        if (flowerCount == 0) {
            return StepState.Empty(
                reason = "flower_count_zero",
                suggestion = "花数为 0：请先定下花数，再排枝层。",
                nowMs = nowMs,
            )
        }
        if (flowerCount < 0) {
            return StepState.Failed(reason = "flower_count_negative", nowMs = nowMs)
        }
        if (branchSpacing <= 0) {
            return StepState.Empty(
                reason = "spacing_invalid",
                suggestion = "枝距非法：请填正整数毫米枝距。",
                nowMs = nowMs,
            )
        }
        if (branchSpacing > MAX_SPACING) {
            return StepState.Failed(reason = "spacing_overflow", nowMs = nowMs)
        }
        if (diameter <= 0) {
            return StepState.Empty(
                reason = "diameter_invalid",
                suggestion = "花径非法：请填正整数毫米对照花径。",
                nowMs = nowMs,
            )
        }
        val layerHeight = branchSpacing / flowerCount
        val remainder = branchSpacing % flowerCount
        val reduceNeeded = layerHeight < diameter
        val model = StepModel(
            flowerCount = flowerCount,
            branchSpacing = branchSpacing,
            diameter = diameter,
            layerHeight = layerHeight,
            remainder = remainder,
            reduceNeeded = reduceNeeded,
            nowMs = nowMs,
        )
        return if (flowerCount > DENSE_FLOWERS) {
            StepState.Degraded(model = model, reason = "flowers_too_dense")
        } else {
            StepState.Ready(model = model)
        }
    }
}
