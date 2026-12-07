package io.legado.app.core.host.begoniaweight

/**
 * 压重换算主机：纯整数运算，除前判零；nowMs 由调用方注入，主机不持有可变时钟。
 */
class BegoniaweightHost {

    private companion object {
        const val SAFETY_NUMERATOR = 3
        const val SAFETY_DENOMINATOR = 5
    }

    /**
     * 由压深与纸厚换算压重。
     *
     * @param pressDepth 压深（毫米）；负数记失败，大于纸厚记失败（到底压穿）。
     * @param paperThickness 纸厚（毫米）；0 记空态，负数记失败。
     * @param nowMs 调用方时间戳，原样透传。
     */
    fun analyze(pressDepth: Int, paperThickness: Int, nowMs: Long): WeightState {
        if (paperThickness == 0) {
            return WeightState.Empty(
                reason = "paper_thickness_zero",
                suggestion = "纸厚为 0：请先量出纸厚，再定压深。",
                nowMs = nowMs,
            )
        }
        if (paperThickness < 0) {
            return WeightState.Failed(reason = "paper_thickness_negative", nowMs = nowMs)
        }
        if (pressDepth < 0) {
            return WeightState.Failed(reason = "press_depth_negative", nowMs = nowMs)
        }
        if (pressDepth > paperThickness) {
            return WeightState.Failed(reason = "pierced_through", nowMs = nowMs)
        }
        val suggestedDepth = paperThickness * SAFETY_NUMERATOR / SAFETY_DENOMINATOR
        val punctured = pressDepth > suggestedDepth
        val reliefHeight = paperThickness - pressDepth
        val model = WeightModel(
            pressDepth = pressDepth,
            paperThickness = paperThickness,
            reliefHeight = reliefHeight,
            punctured = punctured,
            suggestedDepth = suggestedDepth,
            nowMs = nowMs,
        )
        return if (punctured) {
            WeightState.Degraded(model = model, reason = "depth_over_safety_line")
        } else {
            WeightState.Ready(model = model)
        }
    }
}
