package io.legado.app.core.host.heddlestep

/**
 * 落阶结果：阶别、阶界、单次投梭间隔、相对节奏倍率与阶内位置。
 *
 * 口径说明：
 * - [intervalMs] 单次投梭间隔（毫秒）= 60000 / 每分钟次数，节奏越快间隔越短。
 * - [lowerBound] / [upperBound] 当前阶别的上下界（次/分）。
 * - [upperClosed] 上界是否闭区间：除飞阶上界为无穷大开区间外，
 *   其余各阶均为左闭右开，等值归属写死在 Host 的判定链里。
 * - [speedRatio] 相对缓阶下界（120 次/分）的倍率，便于横向比较节奏强度。
 * - [picksPerSecond] 每秒投梭次数，由 rpm 换算。
 * - [bandPosition] 在所属阶内的相对位置 0–1；飞阶无上界记 1。
 * - [pressureLabel] 节奏强度文字，供界面直接取用。
 */
data class StepStats(
    val level: StepModel.StepLevel,
    val levelIndex: Int,
    val rpm: Double,
    val intervalMs: Double,
    val lowerBound: Double,
    val upperBound: Double,
    val upperClosed: Boolean,
    val speedRatio: Double,
    val picksPerSecond: Double,
    val bandPosition: Double,
    val pressureLabel: String
) {

    companion object {
        /** 非法入参兜底：阶别置缓、数值置零，对象非空。 */
        fun invalid(): StepStats = StepStats(
            level = StepModel.StepLevel.SLOW,
            levelIndex = -1,
            rpm = 0.0,
            intervalMs = 0.0,
            lowerBound = 0.0,
            upperBound = 0.0,
            upperClosed = false,
            speedRatio = 0.0,
            picksPerSecond = 0.0,
            bandPosition = 0.0,
            pressureLabel = ""
        )

        /**
         * 取某一阶别的边界三元组（下界, 上界, 上界是否闭）。
         *
         * 为什么边界集中在此：落阶判定与结果展示都要同一份边界，
         * 写死一处可避免判定链与说明文字口径漂移。
         */
        fun boundsOf(level: StepModel.StepLevel): Triple<Double, Double, Boolean> = when (level) {
            StepModel.StepLevel.SLOW -> Triple(0.0, StepModel.BOUND_SLOW_EVEN, false)
            StepModel.StepLevel.EVEN ->
                Triple(StepModel.BOUND_SLOW_EVEN, StepModel.BOUND_EVEN_BRISK, false)
            StepModel.StepLevel.BRISK ->
                Triple(StepModel.BOUND_EVEN_BRISK, StepModel.BOUND_BRISK_RAPID, false)
            StepModel.StepLevel.RAPID ->
                Triple(StepModel.BOUND_BRISK_RAPID, StepModel.BOUND_RAPID_FLIGHT, false)
            StepModel.StepLevel.FLIGHT ->
                Triple(StepModel.BOUND_RAPID_FLIGHT, Double.POSITIVE_INFINITY, true)
        }

        /** 阶别对应的强度文字；与阶别顺序一一对应，不另造分级。 */
        fun pressureOf(level: StepModel.StepLevel): String = when (level) {
            StepModel.StepLevel.SLOW -> "松弛"
            StepModel.StepLevel.EVEN -> "平稳"
            StepModel.StepLevel.BRISK -> "提速"
            StepModel.StepLevel.RAPID -> "高速"
            StepModel.StepLevel.FLIGHT -> "极限"
        }
    }

    /** 落阶自检：rpm 必须落在所报阶别区间内（飞阶无上界）。 */
    fun withinBounds(): Boolean {
        if (rpm < lowerBound) return false
        return upperClosed || rpm < upperBound
    }

    /** 是否处于高速档及以上：连阶、飞阶算高速区间。 */
    fun isHighSpeed(): Boolean =
        level == StepModel.StepLevel.RAPID || level == StepModel.StepLevel.FLIGHT

    /** 阶宽：上界减下界；飞阶无上界记无穷大。 */
    fun bandSpan(): Double =
        if (upperClosed) Double.POSITIVE_INFINITY else upperBound - lowerBound

    /** 节奏标题：阶别名加强度词，供界面标题直接取用。 */
    fun rhythmTitle(): String = "${level.label}·$pressureLabel"

    /** 阶内位置自检：非飞阶时位置应在 0–1 之间。 */
    fun positionInRange(): Boolean =
        upperClosed || (bandPosition >= 0.0 && bandPosition <= 1.0)
}
