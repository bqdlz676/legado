package io.legado.app.core.host.boreholestep

/**
 * 开孔分阶的五个工序阶段，顺序即笛箫制作流程：
 * 选竹 → 校直 → 挖吹口 → 开音孔 → 修内膛。
 * 为什么写死成枚举：阶段顺序在工艺上不可调换，枚举比字符串更不容易写错。
 */
enum class BoreholeStepStage(val index: Int, val label: String, val toleranceMm: Double) {
    SELECT_BAMBOO(0, "选竹", 2.0),
    STRAIGHTEN(1, "校直", 1.2),
    EMBOUCHURE(2, "挖吹口", 0.5),
    TONE_HOLE(3, "开音孔", 0.3),
    BORE_FIX(4, "修内膛", 0.2);

    companion object {
        /** 按索引取阶段；越界返回 null，由宿主兜底成未知阶结果。 */
        fun byIndex(index: Int): BoreholeStepStage? = entries.firstOrNull { it.index == index }
    }
}

/**
 * 偏差方向：正值偏上、负值偏下、零为正中。
 * 方向单列是因为返工修孔时要知道往哪个方向补料，只看绝对值会丢方向。
 */
enum class BoreholeStepDirection(val label: String) {
    UP("偏上"),
    DOWN("偏下"),
    CENTER("正中");

    companion object {
        /** 按偏差符号取方向；NaN 归正中，避免把缺失数据记成方向偏差。 */
        fun of(deviationMm: Double): BoreholeStepDirection {
            if (!deviationMm.isFinite() || deviationMm == 0.0) return CENTER
            return if (deviationMm > 0.0) UP else DOWN
        }
    }
}

/**
 * 孔距偏差四档：按偏差绝对值落档。
 * 边界归属写死：0.30 归良档、0.60 归可修档、1.00 归需重钻档，
 * 即边界值一律归入偏差更小、更可接受的一档。
 * 理由：工艺判定先从宽，临界误差按低档收，留出复测再升级的余地；
 * 若边界归高档，临界件会被直接判废，与手工修孔的实际节奏不符。
 */
enum class BoreholeStepBand(val label: String, val upperBoundMm: Double, val passable: Boolean, val reworkable: Boolean) {
    GOOD("良", 0.30, true, false),
    REPAIRABLE("可修", 0.60, true, true),
    REDRILL("需重钻", 1.00, false, true),
    REJECT("作废", Double.POSITIVE_INFINITY, false, false);

    companion object {
        // 三条档界毫米值，判定与边界标志共用同一组常量，避免两处口径漂移。
        const val BOUND_ONE = 0.30
        const val BOUND_TWO = 0.60
        const val BOUND_THREE = 1.00
    }
}

/**
 * 单阶判定结果：落档、方向、是否可过本阶、是否恰在边界值上、是否允许返工。
 * onBoundary 供工序台账复核临界件，不必再反推绝对值。
 */
data class BoreholeStepResult(
    val stageIndex: Int,
    val stageName: String,
    val deviationMm: Double,
    val band: BoreholeStepBand,
    val direction: BoreholeStepDirection,
    val toleranceMm: Double,
    val passed: Boolean,
    val reworkAllowed: Boolean,
    val onBoundary: Boolean,
    val message: String
)
