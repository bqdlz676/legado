package io.legado.app.core.host.evapstep

import kotlin.math.isFinite

/**
 * 落阶宿主：按浓度五档判定，边界归属写死为归高阶；
 * 非法浓度返回错误码对象，不抛异常。判定口径与模型层边界常量保持一致。
 */
class EvapStepHost {

    /**
     * 落阶判定。
     * 边界归属规则：恰等于 C1/C2/C3/C4 时归入高阶（下界含、上界不含）。
     * 理由：浓度达到边界即满足下一阶的析出/养晶条件，归高阶可提前按高阶安排
     * 护池与起盐劳力；若归低阶，边界池会被晚一拍调度。初卤作为最低阶用上界开区间。
     */
    fun classify(id: String, concentration: Double): StepClassifyResult {
        if (!concentration.isFinite()) {
            return StepClassifyResult(id, concentration, CrystallStage.INITIAL, false,
                STEP_NUMERIC, "浓度含 NaN 或无穷")
        }
        if (concentration < 0.0) {
            return StepClassifyResult(id, concentration, CrystallStage.INITIAL, false,
                STEP_NEGATIVE, "浓度为负，无物理意义")
        }
        // 由低到高逐级开上界：等于边界值时落到下一阶分支，即归高阶。
        val stage = when {
            concentration < BOUNDARY_C1 -> CrystallStage.INITIAL
            concentration < BOUNDARY_C2 -> CrystallStage.FLOAT
            concentration < BOUNDARY_C3 -> CrystallStage.HALF
            concentration < BOUNDARY_C4 -> CrystallStage.FULL
            else -> CrystallStage.SALTING
        }
        // 命中边界标记：四个边界值任一相等即为真，供排产提示“已踩线进阶”。
        val onBoundary = concentration == BOUNDARY_C1 ||
            concentration == BOUNDARY_C2 ||
            concentration == BOUNDARY_C3 ||
            concentration == BOUNDARY_C4
        return StepClassifyResult(id, concentration, stage, onBoundary, STEP_OK, stage.label)
    }

    /** 样本落阶：复用标量判定，id 取自样本本身。 */
    fun classifySample(sample: StepSample): StepClassifyResult {
        return classify(sample.id, sample.concentration)
    }

    /**
     * 下一阶建议：结晶单向推进，stage 序号加一；
     * 已在起盐阶则停留在起盐阶并提示收池，不返回空值。
     */
    fun nextStage(stage: CrystallStage): CrystallStage {
        val next = stage.code + 1
        return if (next > CrystallStage.SALTING.code) {
            CrystallStage.SALTING
        } else {
            CrystallStage.values().first { it.code == next }
        }
    }

    /** 边界差值：距下一档边界还差多少 g/L；已起盐返回 0。 */
    fun gapToNextBoundary(concentration: Double): Double {
        if (!concentration.isFinite() || concentration < 0.0) return 0.0
        return when {
            concentration < BOUNDARY_C1 -> BOUNDARY_C1 - concentration
            concentration < BOUNDARY_C2 -> BOUNDARY_C2 - concentration
            concentration < BOUNDARY_C3 -> BOUNDARY_C3 - concentration
            concentration < BOUNDARY_C4 -> BOUNDARY_C4 - concentration
            else -> 0.0
        }
    }

    /** 错误码转注记文案：判读以 code 为准。 */
    fun messageOf(code: Int): String = when (code) {
        STEP_OK -> "落阶完成"
        STEP_NEGATIVE -> "浓度为负"
        STEP_NUMERIC -> "浓度非有限值"
        else -> "未知错误"
    }

    /** 批量落阶：逐条走标量判定，保持顺序；非法样本也保留在结果列表里便于报账。 */
    fun classifySamples(samples: List<StepSample>): List<StepClassifyResult> {
        return samples.map { classifySample(it) }
    }

    /**
     * 相邻两次采样趋势：后次减前次，超容差记转浓/转淡，容差内持平；
     * 任一非法样本记 UNKNOWN，不拿 NaN 参与差值比较。
     */
    fun trend(prev: Double, next: Double): Trend {
        if (!prev.isFinite() || !next.isFinite() || prev < 0.0 || next < 0.0) {
            return Trend.UNKNOWN
        }
        val delta = next - prev
        return when {
            delta > TREND_TOLERANCE -> Trend.RISING
            delta < -TREND_TOLERANCE -> Trend.FALLING
            else -> Trend.STABLE
        }
    }

    /** 阶段行动建议：当下动作加下一阶标签；起盐阶下一阶记“收池晒底”。 */
    fun adviceFor(stage: CrystallStage): StageAdvice {
        val next = nextStage(stage)
        val nextLabel = if (stage == CrystallStage.SALTING) "收池晒底" else next.label
        return StageAdvice(stage, stage.action, nextLabel)
    }

    /** 距起盐还差几阶：当前阶序号到起盐阶序号的差；非法浓度按初卤占位算。 */
    fun stagesToSalting(result: StepClassifyResult): Int {
        if (result.errorCode != STEP_OK) return CrystallStage.SALTING.code
        return CrystallStage.SALTING.code - result.stage.code
    }

    /** 是否踩线：浓度等于四档边界之一；抽出来供 Stats 与界面重复使用。 */
    fun isBoundary(concentration: Double): Boolean {
        if (!concentration.isFinite()) return false
        return concentration == BOUNDARY_C1 ||
            concentration == BOUNDARY_C2 ||
            concentration == BOUNDARY_C3 ||
            concentration == BOUNDARY_C4
    }

    /** 浓淡注记：低浓偏淡、高浓偏咸，中间记正常；只做文字注记不参与落阶。 */
    fun densityLabel(concentration: Double): String {
        if (!concentration.isFinite() || concentration < 0.0) return "不可测"
        return when {
            concentration < BOUNDARY_C1 -> "偏淡"
            concentration < BOUNDARY_C3 -> "适中"
            else -> "偏咸"
        }
    }

    /** 边界常量清单：供 Stats 与测试核对档位，不重新造一份边界值。 */
    fun boundaries(): List<Double> = listOf(BOUNDARY_C1, BOUNDARY_C2, BOUNDARY_C3, BOUNDARY_C4)

    /** 按序号反查阶段：越界序号回退初卤，保证调用方拿到确定枚举。 */
    fun stageByCode(code: Int): CrystallStage {
        return CrystallStage.values().firstOrNull { it.code == code } ?: CrystallStage.INITIAL
    }

    /** 批次是否整体转浓：转浓条数不少于转淡条数即视为上行；持平不计入对攻。 */
    fun isBatchRising(trendTally: Map<Trend, Int>): Boolean {
        val rising = trendTally[Trend.RISING] ?: 0
        val falling = trendTally[Trend.FALLING] ?: 0
        return rising >= falling
    }
}
