package io.legado.app.core.host.begoniaform

/**
 * 瓣式换算主机：纯整数运算，除前判零；nowMs 由调用方注入，主机不持有可变时钟。
 */
class BegoniaformHost {

    private companion object {
        const val FULL_CIRCLE_CENTI = 36000
        const val MIN_ANGLE_CENTI = 3000
        const val DENSE_PETALS = 40
        const val MAX_DIAMETER = 2000
    }

    /**
     * 由瓣数与花径换算瓣式。
     *
     * @param petalCount 瓣数；0 记空态，负数记失败。
     * @param diameter 花径（毫米）；非正记空态，超上限记失败。
     * @param nowMs 调用方时间戳，原样透传。
     */
    fun analyze(petalCount: Int, diameter: Int, nowMs: Long): FormState {
        if (petalCount == 0) {
            return FormState.Empty(
                reason = "petal_count_zero",
                suggestion = "瓣数为 0：请先定下瓣数，再排海棠纹。",
                nowMs = nowMs,
            )
        }
        if (petalCount < 0) {
            return FormState.Failed(reason = "petal_count_negative", nowMs = nowMs)
        }
        if (diameter <= 0) {
            return FormState.Empty(
                reason = "diameter_invalid",
                suggestion = "花径非法：请填正整数毫米花径。",
                nowMs = nowMs,
            )
        }
        if (diameter > MAX_DIAMETER) {
            return FormState.Failed(reason = "diameter_overflow", nowMs = nowMs)
        }
        val anglePerPetal = FULL_CIRCLE_CENTI / petalCount
        val tipRadius = diameter / 2
        val reduceNeeded = anglePerPetal < MIN_ANGLE_CENTI
        val model = FormModel(
            petalCount = petalCount,
            diameter = diameter,
            anglePerPetal = anglePerPetal,
            tipRadius = tipRadius,
            reduceNeeded = reduceNeeded,
            nowMs = nowMs,
        )
        return if (petalCount > DENSE_PETALS) {
            FormState.Degraded(model = model, reason = "petals_too_dense")
        } else {
            FormState.Ready(model = model)
        }
    }
}
