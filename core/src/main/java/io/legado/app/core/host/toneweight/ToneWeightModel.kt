package io.legado.app.core.host.toneweight

/**
 * 木鱼双权重排序（toneweight）数据模型。
 *
 * 排序口径：音色清亮度与耗木双权重合成总分，输出 TopK 与逐条贡献分解。
 * 本包只做候选排序注记，不引用其余乐器工艺包。
 */

/**
 * 权重方案。
 *
 * @param schemeCode 方案标识
 * @param label 方案名
 * @param brightnessWeight 音色清亮度权重
 * @param woodWeight 耗木权重（耗木越低越好，得分中取反向）
 */
enum class WeightScheme(
    val schemeCode: String,
    val label: String,
    val brightnessWeight: Double,
    val woodWeight: Double,
    val description: String
) {
    /** 均衡方案：音色与省木各半，适用于常规选型。 */
    BALANCED("balanced", "均衡", 0.5, 0.5, "音色与省木各半，常规选型默认方案"),

    /** 省木优先方案：耗木权重抬到 0.7，音色降到 0.3，适用于料紧时优先省料。 */
    WOOD_SAVING("wood_saving", "省木优先", 0.3, 0.7, "耗木权重优先，料紧时以省料为先");

    companion object {
        /** 按标识取方案；识别不到时回退均衡，保证调用方拿到确定方案。 */
        fun fromCode(code: String): WeightScheme {
            return values().firstOrNull { it.schemeCode == code } ?: BALANCED
        }
    }
}

/** 候选鱼次的入参记录。 */
data class ToneCandidate(
    val id: String,
    /** 音色清亮度，0..100，越高越亮。 */
    val brightness: Double,
    /** 耗木量指数，0..100，越高越费料。 */
    val woodCost: Double
)

/** 被剔除候选的原因记录；留存原因便于回溯为何没进排序，而不是只看到榜单少人。 */
data class RejectedCandidate(
    val id: String,
    val reason: String
)

/**
 * 排序后的逐条结果，含贡献分解。
 *
 * @param id 候选标识
 * @param score 合成总分，0..1
 * @param brightnessShare 音色段占总分比例 0..1
 * @param woodShare 耗木段占总分比例 0..1
 * @param rank 名次，从 1 起
 * @param scheme 使用的权重方案
 */
data class RankedEntry(
    val id: String,
    val score: Double,
    val brightnessShare: Double,
    val woodShare: Double,
    val rank: Int,
    val scheme: WeightScheme
) {
    /** 音色段原始得分；分解占比之外保留原值，便于复核权重换算。 */
    var brightnessRaw: Double = 0.0

    /** 耗木段原始得分（已反向：省木多得）。 */
    var woodRaw: Double = 0.0
}

/** 排序总结果：入选榜单与剔除名单分开承载，避免榜单混入未通过校验的非法候选。 */
data class ToneWeightResult(
    val entries: List<RankedEntry>,
    val rejected: List<RejectedCandidate>,
    val scheme: WeightScheme
)
