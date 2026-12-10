package io.legado.app.core.a2.daynight2

/**
 * 昼夜时段。
 *
 * @param label 传统时段名
 * @param kelvin 该段基准色温（开尔文）；黎明暖橙、白昼日光、黄昏暖金、夜月色
 */
enum class Phase(val label: String, val kelvin: Int) {
    DAWN("黎明", 3500),
    DAY("白昼", 6500),
    DUSK("黄昏", 2800),
    NIGHT("夜", 4200);

    /**
     * 昼夜分段与色温映射。
     *
     * 为什么交界时刻取后段而不是前段：翻页/着色在边界上需要确定性落点，两段任选其一都
     * 可以，但边界标 boundary 后取后段，能让相邻两次查询在整点附近平滑过渡而不回弹到
     * 前段。时段分界是经验口径，随日出日落标定回调常量表即可，判定链路不动。
     */
    companion object {

        /** 合法色温区间下限（开尔文）。 */
        const val KELVIN_MIN: Int = 2000

        /** 合法色温区间上限（开尔文）。 */
        const val KELVIN_MAX: Int = 10000

        /**
         * 按一天中的钟点（0..24）落时段。
         *
         * @param hour 钟点小时；非有限值判 invalid；负或 ≥24 先按日取模归一
         */
        fun phaseAt(hour: Double): PhaseResult {
            if (!hour.isFinite()) {
                return PhaseResult(Phase.NIGHT, Phase.NIGHT.kelvin, boundary = false, invalid = true)
            }
            val invalid = hour < 0.0 || hour >= 24.0
            val normalized = ((hour % 24.0) + 24.0) % 24.0
            val boundary = normalized == 5.0 || normalized == 7.0 ||
                normalized == 17.0 || normalized == 19.0
            val phase = when {
                normalized < 5.0 -> Phase.NIGHT
                normalized < 7.0 -> Phase.DAWN
                normalized < 17.0 -> Phase.DAY
                normalized < 19.0 -> Phase.DUSK
                else -> Phase.NIGHT
            }
            return PhaseResult(phase = phase, kelvin = phase.kelvin, boundary = boundary, invalid = invalid)
        }

        /** 色温钳制：越出 [KELVIN_MIN]..[KELVIN_MAX] 判 invalid 并钳回端点。 */
        fun normalizeKelvin(raw: Int): KelvinResult {
            if (raw < KELVIN_MIN) {
                return KelvinResult(KELVIN_MIN, clamped = true, invalid = true)
            }
            if (raw > KELVIN_MAX) {
                return KelvinResult(KELVIN_MAX, clamped = true, invalid = true)
            }
            return KelvinResult(raw, clamped = false, invalid = false)
        }
    }
}

/**
 * 时段判定结果。
 *
 * @param phase 落位时段；非法输入兜底 [Phase.NIGHT]
 * @param kelvin 该段基准色温；与 [Phase] 同位
 * @param boundary 落在两段交界时刻；按口径取后段
 * @param invalid 时刻非有限值；归一后仍按相邻段给色
 */
data class PhaseResult(
    val phase: Phase,
    val kelvin: Int,
    val boundary: Boolean,
    val invalid: Boolean,
)

/**
 * 色温钳制结果。
 *
 * @param kelvin 钳制后的开尔文值
 * @param clamped 原始色温越出 2000K..10000K 被钳回端点
 * @param invalid 色温越界（与 clamped 同时置位）；区间内为 false
 */
data class KelvinResult(
    val kelvin: Int,
    val clamped: Boolean,
    val invalid: Boolean,
)
