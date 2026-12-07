package io.legado.app.core.host.wheelsetform

/**
 * 派生几何量注记。
 * 三个派生量分别回答：拐得多急（转弯半径）、轮下承压多大（轮压）、会不会侧翻（稳定性系数）。
 * 非法输入时三个量回退 0.0，并由 isValid 标注，禁止把 NaN 透传到渲染层。
 */
data class WheelsetFormStats(
    val turningRadius: Double,
    val wheelPressure: Double,
    val stability: Double,
    val isValid: Boolean
) {

    /** 取转弯半径的可读描述：米，保留两位小数；非法时返回空注记。 */
    fun turningRadiusLabel(): String {
        if (!isValid) return "未成型"
        return String.format("%.2f 米", turningRadius)
    }

    /** 取轮压可读描述：吨每投影平方米；非法时返回空注记。 */
    fun pressureLabel(): String {
        if (!isValid) return "未成型"
        return String.format("%.3f", wheelPressure)
    }

    /** 稳定性档位：系数大于 1 为宽稳，0.6 到 1 为均衡，低于 0.6 为窄险。 */
    fun stabilityBand(): String {
        if (!isValid) return "未成型"
        return when {
            stability > 1.0 -> "宽稳"
            stability >= 0.6 -> "均衡"
            else -> "窄险"
        }
    }

    /** 派生量是否全部为有限值：兜底二次校验，防止上游绕过 Host 直接构造 Stats。 */
    fun allFinite(): Boolean {
        return turningRadius.isFinite()
            && wheelPressure.isFinite()
            && stability.isFinite()
    }

    /** 转弯半径档位：小于 1 米为灵便，1 到 3 米为常规，大于 3 米为迟滞。 */
    fun radiusBand(): String {
        if (!isValid) return "未成型"
        return when {
            turningRadius < 1.0 -> "灵便"
            turningRadius <= 3.0 -> "常规"
            else -> "迟滞"
        }
    }

    /** 轮压档位：小于 2 为轻压，2 到 6 为常压，大于 6 为重压。 */
    fun pressureBand(): String {
        if (!isValid) return "未成型"
        return when {
            wheelPressure < 2.0 -> "轻压"
            wheelPressure <= 6.0 -> "常压"
            else -> "重压"
        }
    }

    /** 侧翻余量：稳定性系数减窄险阈值 0.6；负值表示已入窄险区。 */
    fun stabilityMargin(): Double {
        if (!isValid) return 0.0
        return stability - 0.6
    }

    /** 派生量是否落在合理档内：半径、轮压、稳定性三项都不越档才算成型可用。 */
    fun isUsable(): Boolean {
        return isValid && allFinite() && stabilityMargin() >= 0.0
    }

    /** 可读摘要：三项派生量并列，供注记行直接展示；非法时返回未成型注记。 */
    fun summaryText(): String {
        if (!isValid) return "未成型"
        return "半径 ${turningRadiusLabel()}｜轮压 ${pressureLabel()}｜稳定 ${stabilityBand()}"
    }

    /** 快照：派生量与有效标志成 Map 透出，供序列化与注记层取用，不暴露内部类型。 */
    fun snapshot(): Map<String, Any> {
        return mapOf(
            "turningRadius" to turningRadius,
            "wheelPressure" to wheelPressure,
            "stability" to stability,
            "isValid" to isValid
        )
    }

    companion object {
        /** 空态兜底注记：未成型、三量归零，供上层缺数据时直接取用而非造空对象。 */
        val Empty = WheelsetFormStats(0.0, 0.0, 0.0, isValid = false)
    }
}
