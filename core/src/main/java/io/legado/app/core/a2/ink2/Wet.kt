package io.legado.app.core.a2.ink2

/**
 * 干湿分析结果。
 *
 * @param moisture 钳后含水率 0..1
 * @param spreadRadius 扩散半径（归一化 0..[MAX_RADIUS]），含水越多洇得越开
 * @param feather 边缘羽化宽度；干笔强制归零，不洇毛边
 * @param clamped 含水率越界已钳制
 * @param dry 含水率低于 [DRY_MOISTURE]，走干笔支路
 */
data class WetResult(
    val moisture: Double,
    val spreadRadius: Double,
    val feather: Double,
    val clamped: Boolean,
    val dry: Boolean,
)

/**
 * 由含水率推扩散半径与羽化。
 *
 * 为什么干笔单独归零羽化：枯笔含水极少，笔锋干涩不走水，边缘应当干脆无洇染；
 * 若仍按含水率给羽化，干笔会出现一圈毛边，与笔法观感相悖。
 */
object Wet {

    /** 干笔阈值：低于此含水率即视为枯笔。 */
    const val DRY_MOISTURE = 0.15

    /** 扩散半径归一化上界，避免内核写出像素尺度假设。 */
    const val MAX_RADIUS = 1.0

    /** 羽化宽度归一化上界。 */
    const val MAX_FEATHER = 1.0

    /** 分析入口：越界含水率钳到 0..1 并留 clamped 标记；非有限值兜底为全干。 */
    fun analyze(moisture: Double): WetResult {
        val clamped = !moisture.isFinite() || moisture < 0.0 || moisture > 1.0
        val m = if (!moisture.isFinite()) 0.0 else moisture.coerceIn(0.0, 1.0)
        val dry = m < DRY_MOISTURE
        val radius = m * MAX_RADIUS
        val feather = if (dry) 0.0 else m * MAX_FEATHER
        return WetResult(
            moisture = m,
            spreadRadius = radius,
            feather = feather,
            clamped = clamped,
            dry = dry,
        )
    }
}
