package io.legado.app.core.host.heddlestep

/**
 * 投梭节奏模型：以每分钟投梭次数（picks/min）描述当前织造节奏。
 *
 * 口径说明：节奏阶别只由每分钟次数决定，间隔毫秒数由 Host 反推，
 * 模型层不存冗余字段，避免两个口径互相打架。
 */
data class StepModel(
    val picksPerMin: Double
) {

    /** 节奏五阶：缓 / 匀 / 急 / 连 / 飞，由慢到快。 */
    enum class StepLevel(val label: String, val order: Int) {
        SLOW("缓", 0),
        EVEN("匀", 1),
        BRISK("急", 2),
        RAPID("连", 3),
        FLIGHT("飞", 4)
    }

    /** 录入校验码：非法节奏同样返回码，不抛异常。 */
    enum class StepCode {
        /** 数值合法，可参与落阶判定。 */
        OK,

        /** 节奏值为 NaN：无法比较阶界，先拦在数值层。 */
        NAN_RPM,

        /** 节奏为负：投梭次数不可能为负。 */
        NEGATIVE_RPM,

        /** 节奏为零：停车状态，不归属任何生产阶别。 */
        ZERO_RPM
    }

    companion object {
        /** 缓→匀 边界：120 次/分，等值归属匀（下界闭区间）。 */
        const val BOUND_SLOW_EVEN: Double = 120.0

        /** 匀→急 边界：200 次/分，等值归属急。 */
        const val BOUND_EVEN_BRISK: Double = 200.0

        /** 急→连 边界：300 次/分，等值归属连。 */
        const val BOUND_BRISK_RAPID: Double = 300.0

        /** 连→飞 边界：420 次/分，等值归属飞。 */
        const val BOUND_RAPID_FLIGHT: Double = 420.0

        /** 每秒投梭次数换算常数：60 秒/分。 */
        const val SECONDS_PER_MINUTE: Double = 60.0
    }

    /**
     * 校验节奏值。
     *
     * 为什么先判 NaN：NaN 的大小比较恒为 false，排在区间判定前才能拦住；
     * 零值单独成码，便于上游区分“停车”与“脏数据”。
     */
    fun validate(): StepCode {
        if (!picksPerMin.isFinite()) {
            return StepCode.NAN_RPM
        }
        if (picksPerMin < 0.0) {
            return StepCode.NEGATIVE_RPM
        }
        if (picksPerMin == 0.0) {
            return StepCode.ZERO_RPM
        }
        return StepCode.OK
    }

    /**
     * 全量诊断：返回所有命中的校验码，供批量体检逐项标注。
     *
     * 与 [validate] 区别：validate 取首错放行主流程，diagnostics 不截断。
     */
    fun diagnostics(): List<StepCode> {
        val hits = mutableListOf<StepCode>()
        if (!picksPerMin.isFinite()) {
            hits.add(StepCode.NAN_RPM)
        }
        if (!picksPerMin.isNaN() && picksPerMin < 0.0) {
            hits.add(StepCode.NEGATIVE_RPM)
        }
        if (!picksPerMin.isNaN() && picksPerMin == 0.0) {
            hits.add(StepCode.ZERO_RPM)
        }
        return hits
    }

    fun isValid(): Boolean = validate() == StepCode.OK

    /** 每秒投梭次数：rpm / 60，供设备节拍展示。 */
    fun picksPerSecond(): Double = picksPerMin / SECONDS_PER_MINUTE

    /** 是否停车：零转速单独成态，不归属任何生产阶别。 */
    fun isStopped(): Boolean = !picksPerMin.isNaN() && picksPerMin == 0.0

    /** 是否踩在阶界上：四个等值边界之一，用于边界归属自测。 */
    fun isBoundary(): Boolean = boundaryIndex() >= 0

    /** 阶界序号：0 缓匀、1 匀急、2 急连、3 连飞；非边界记 -1。 */
    fun boundaryIndex(): Int = when (picksPerMin) {
        BOUND_SLOW_EVEN -> 0
        BOUND_EVEN_BRISK -> 1
        BOUND_BRISK_RAPID -> 2
        BOUND_RAPID_FLIGHT -> 3
        else -> -1
    }

    /** 是否进入高速区间：转速达到连阶下界 300 次/分及以上。 */
    fun isHighSpeedRpm(): Boolean = picksPerMin >= BOUND_BRISK_RAPID

    /** 阶别顺序比较：a 比 b 快时返回正序差，用于节奏排序。 */
    fun levelOrder(level: StepLevel): Int = level.order
}
