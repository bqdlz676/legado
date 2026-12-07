package io.legado.app.core.host.incisecraftstep

/**
 * 刻纹分阶模型。
 * 口径：按记录刻深把一道活归入开坯/粗刻/细刻/阴刻填色/打磨五阶，只做工时分阶注记。
 */

/** 分阶错误码：非法深度返回码兜底，不抛异常。 */
enum class IncisecraftStepCode(val code: Int, val label: String) {
    OK(0, "落阶成功"),
    NEGATIVE_DEPTH(1, "刻深为负"),
    NOT_FINITE(2, "含非有限值"),
    OVER_LIMIT(3, "刻深超上限")
}

/**
 * 分阶阈值常量集中处。
 * Host 与 Stats 共用同一套上下限与容差，改口径只改这一处，避免两处阈值漂移。
 */
object IncisecraftLimits {
    /** 刻深上限（毫米）：超过视为录入错误，天然骨面刻不到这个深度。 */
    const val MAX_DEPTH: Double = 50.0
    /** 浮点比较容差：边界判定用，避免 0.2000000001 这类抖动错档。 */
    const val EPS: Double = 1e-9
}

/**
 * 五阶刻深档。
 * 边界归属写死为左开右闭：下界排除、上界包含，恰在边界值的活归低阶（较浅一档）。
 * 理由：边界刻深视为上一档的收尾余量，工时与耗材按较浅档计，避免台账高估工价；
 * 若复核实测更深，再人工升档。适用条件：刻深单位为毫米，按单次走刀深度记录。
 */
enum class IncisecraftStage(
    val index: Int,
    val label: String,
    val lower: Double,
    val upper: Double
) {
    ROUGH_BLANK(1, "开坯", 0.0, 0.20),
    COARSE_CARVE(2, "粗刻", 0.20, 0.60),
    FINE_CARVE(3, "细刻", 0.60, 1.20),
    INLAY_COLOR(4, "阴刻填色", 1.20, 2.00),
    POLISH(5, "打磨", 2.00, Double.POSITIVE_INFINITY);

    companion object {
        /** 四档边界值，供边界命中判定与测试回查。 */
        val BOUNDARIES: List<Double> = listOf(0.20, 0.60, 1.20, 2.00)

        /** 按阶号回查档位；越界回 null，由调用方判空，不抛异常。 */
        fun byIndex(index: Int): IncisecraftStage? {
            return values().firstOrNull { it.index == index }
        }
    }

    /** 判断刻深是否落在本档区间（左开右闭）；打磨档上界为无穷大，单独放行。 */
    fun contains(depth: Double): Boolean {
        return depth > lower - IncisecraftLimits.EPS && depth <= upper + IncisecraftLimits.EPS
    }
}

/** 分阶结果：落阶编号、档名、区间上下界与边界命中标记一并落库，便于复核。 */
data class IncisecraftStepResult(
    val status: IncisecraftStepCode,
    val stageIndex: Int,
    val stageLabel: String,
    val depth: Double,
    val bandLower: Double,
    val bandUpper: Double,
    val hitBoundary: Boolean,
    val message: String
) {
    val isValid: Boolean get() = status == IncisecraftStepCode.OK

    /**
     * 刻深在本档内的相对位置 0..1：靠近下界为 0，靠近上界为 1。
     * 用途：台账看同一档内活计偏浅还是偏深；档宽为零或非法件回零。
     */
    val bandRatio: Double
        get() {
            if (!isValid || bandUpper.isInfinite()) {
                return if (bandUpper.isInfinite() && isValid) 1.0 else 0.0
            }
            val width = bandUpper - bandLower
            if (width <= 0.0) {
                return 0.0
            }
            val ratio = (depth - bandLower) / width
            return when {
                ratio < 0.0 -> 0.0
                ratio > 1.0 -> 1.0
                else -> ratio
            }
        }
}

/** 分阶统计快照：各阶件数、平均刻深、边界命中件数与最深最浅记录。 */
data class IncisecraftStepSummary(
    val total: Int,
    val validCount: Int,
    val stageCounts: Map<Int, Int>,
    val avgDepth: Double,
    val boundaryHits: Int,
    val shallowestDepth: Double,
    val deepestDepth: Double
)
