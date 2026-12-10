package io.legado.app.core.host.boltstep

/**
 * 防护强度五阶模型：簧片数、匙齿数、抗扭力矩合成强度分，落木闩/铜簧/铁簧/暗簧/多重五阶。
 *
 * 为什么用合成分：器物形制材料不同，单看片数或力矩都会偏科；合成分把三类可数参数
 * 折到同一刻度上，再按边界切阶，便于跨锁比较防护量级。
 */

/** 防护阶（弱→强）：WOOD_BAR 木闩；BRASS_SPRING 铜簧；IRON_SPRING 铁簧；HIDDEN_SPRING 暗簧；MULTI_LAYER 多重。 */
enum class StepTier(val level: Int) {
    WOOD_BAR(1),
    BRASS_SPRING(2),
    IRON_SPRING(3),
    HIDDEN_SPRING(4),
    MULTI_LAYER(5),
}

/** 落阶归因：五阶之一；INVALID 入参非法。 */
enum class StepReason {
    WOOD_BAR,
    BRASS_SPRING,
    IRON_SPRING,
    HIDDEN_SPRING,
    MULTI_LAYER,
    INVALID,
}

/**
 * 落阶结论（禁 null 兜底）。
 *
 * @property reason 落阶归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否入参齐备可落阶。
 * @property springCount 簧片数（入参原值）。
 * @property toothCount 匙齿数（入参原值）。
 * @property torque 抗扭力矩（入参原值，相对单位）。
 * @property score 合成强度分 = 簧片 ×10 + 匙齿 ×5 + 力矩。
 * @property springPart 簧片段贡献 = 簧片 ×10，便于看分从哪来。
 * @property toothPart 匙齿段贡献 = 匙齿 ×5。
 * @property torquePart 力矩段贡献 = 入参力矩原值。
 * @property tier 落定的防护阶。
 * @property tierLevel 阶序（1 弱 → 5 强）。
 * @property lowerGap 超出本阶下界多少分；木闩阶无上邻下界，记 0。
 * @property upperGap 距上一阶还差多少分；多重阶无更高阶，记 0。
 * @property boundaryNote 边界归属注记，写死恰在边界值的归属。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val springCount: Int,
    val toothCount: Int,
    val torque: Int,
    val score: Int,
    val springPart: Int,
    val toothPart: Int,
    val torquePart: Int,
    val tier: StepTier,
    val tierLevel: Int,
    val lowerGap: Int,
    val upperGap: Int,
    val boundaryNote: String,
)

/** 事件封闭集合：壳层发动作，落阶规则收口在 [BoltstepHost]。 */
sealed interface StepEvent {

    /** 按簧片数、匙齿数、抗扭力矩落阶；负值落 Failed。 */
    data class Inspect(
        val springCount: Int,
        val toothCount: Int,
        val torque: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空落阶结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：五阶之一；INVALID 非法。 */
enum class StepMark {
    WOOD_BAR,
    BRASS_SPRING,
    IRON_SPRING,
    HIDDEN_SPRING,
    MULTI_LAYER,
    INVALID,
}

/** 宿主显式两态：Ready 落阶；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Failed : StepStage
}
