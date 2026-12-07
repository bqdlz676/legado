package io.legado.app.core.host.latchweight

/**
 * 锁位排序权重模型：按簧片数与破坏力矩双权重给一批锁位打分，输出 TopK 与逐条贡献分解。
 *
 * 为什么做归一化再加权：片数与力矩量纲不同，直接相加会被大数项压过；先除以批内最大值
 * 折到 0..1，再按方案权重合成，两套方案只换权重不换口径。
 */

/** 权重方案：BALANCED 均衡（片/力矩各半）；TORQUE_FIRST 力矩优先（片 0.3、力矩 0.7）。 */
enum class WeightScheme(val springWeight: Double, val torqueWeight: Double) {
    BALANCED(0.5, 0.5),
    TORQUE_FIRST(0.3, 0.7),
}

/** 方案中文标签：供壳层直接展示，不另做文案映射。 */
fun WeightScheme.label(): String = when (this) {
    WeightScheme.BALANCED -> "均衡"
    WeightScheme.TORQUE_FIRST -> "力矩优先"
}

/** 待排锁位入参：id 为锁位标识，springCount 簧片数，torque 破坏力矩。 */
data class WeightEntry(
    val id: String,
    val springCount: Int,
    val torque: Int,
)

/**
 * 排序结果条目：score = springPart + torquePart，rank 从 1 起。
 *
 * @property springPart 簧片段贡献 = 方案簧片权重 × 批内片数归一值。
 * @property torquePart 力矩段贡献 = 方案力矩权重 × 批内力矩归一值。
 * @property springShare 簧片段占总分比例；总分为 0 时两段占比均记 0，不做除零。
 * @property torqueShare 力矩段占总分比例。
 */
data class WeightedEntry(
    val id: String,
    val score: Double,
    val springPart: Double,
    val torquePart: Double,
    val springShare: Double,
    val torqueShare: Double,
    val rank: Int,
    val scheme: WeightScheme,
)

/**
 * 排序结论（禁 null；空批时 ranked 与 allScored 均为空表）。
 *
 * @property ranked TopK 条目，名次从 1 起。
 * @property allScored 全量条目名次表（不截断），供壳层展开完整对比。
 * @property topScore 批次内最高分；空批记 0。
 * @property floorScore 批次内最低分；空批记 0。
 * @property averageScore 批次平均分；空批记 0。
 */
data class WeightResolution(
    val resolved: Boolean,
    val messageKey: String,
    val adviceKey: String,
    val scheme: WeightScheme,
    val topK: Int,
    val totalEntries: Int,
    val maxSpring: Int,
    val maxTorque: Int,
    val ranked: List<WeightedEntry>,
    val allScored: List<WeightedEntry>,
    val topScore: Double,
    val floorScore: Double,
    val averageScore: Double,
    val schemeLabel: String,
    val springWeightUsed: Double,
    val torqueWeightUsed: Double,
)

/** 事件封闭集合：壳层发动作，排序规则收口在 [LatchweightHost]。 */
sealed interface WeightEvent {

    /** 按一批锁位打分取 TopK；空批落 Empty，负片/负力矩或 topK<1 落 Failed。 */
    data class ScoreBatch(
        val entries: List<WeightEntry>,
        val topK: Int,
        val scheme: WeightScheme,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空排序结论（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记：READY 排序完成；EMPTY_BATCH 空批；INVALID 非法。 */
enum class WeightMark {
    READY,
    EMPTY_BATCH,
    INVALID,
}

/** 宿主显式三态：Ready 排序完成；Empty 空批；Failed 入参非法。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
