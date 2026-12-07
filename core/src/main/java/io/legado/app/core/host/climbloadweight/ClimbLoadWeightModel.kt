package io.legado.app.core.host.climbloadweight

/**
 * 双权重排序模型（climbloadweight）。
 *
 * 口径：按允许荷载与耗竹量双权重给梯品打分排序，输出 TopK 与逐条贡献分解。
 * 两套权重方案可切：均衡（荷载/省竹各半）与省竹优先（省竹权重更高）。
 */

/** 权重方案：决定荷载段与耗竹段在总分里的占比。 */
enum class WeightScheme(val label: String) {

    /** 均衡：荷载与耗竹各占一半，兼顾承重与用料。 */
    Balanced("均衡"),

    /** 省竹优先：耗竹段权重更高，优先选料省的梯品。 */
    BambooSaving("省竹优先"),
}

/** 打分权重常量：两套方案的荷载段、耗竹段权重，和为 1。 */
object WeightCraft {

    /** 均衡方案荷载段权重。 */
    const val BALANCED_LOAD: Double = 0.5

    /** 均衡方案耗竹段权重。 */
    const val BALANCED_USAGE: Double = 0.5

    /** 省竹优先方案荷载段权重。 */
    const val SAVING_LOAD: Double = 0.35

    /** 省竹优先方案耗竹段权重。 */
    const val SAVING_USAGE: Double = 0.65

    /** 上品分数线：综合得分达到此值记上品。 */
    const val GRADE_HIGH: Double = 0.7

    /** 中品分数线：达到此值记中品，低于此值记下品。 */
    const val GRADE_MID: Double = 0.45

    /** 高档分数线：单项归一化得分达到此值记高档。 */
    const val TIER_HIGH: Double = 0.7

    /** 中档分数线：单项归一化得分达到此值记中档，余下低档。 */
    const val TIER_MID: Double = 0.4
}

/** 错误码字典：0 排序成功。 */
object WeightErrorCode {

    /** 排序成功。 */
    const val OK: Int = 0

    /** 候选负荷载为负或非数。 */
    const val LOAD_INVALID: Int = 1

    /** TopK 非法（小于 1）。 */
    const val TOPK_INVALID: Int = 2

    /** 耗竹量为负或非数。 */
    const val USAGE_INVALID: Int = 3
}

/**
 * 待评梯品候选。
 * loadKg/usageKg 必须非负；lengthMm/diameterMm 留作台账备注，不参与打分。
 */
data class LadderCandidate(

    /** 候选编号，排序打平时作稳定次序依据。 */
    val id: String,

    /** 允许荷载（千克），越高越好。 */
    val allowableLoadKg: Double,

    /** 耗竹量（千克），越低越好。 */
    val bambooUsageKg: Double,

    /** 梯长（毫米），备注字段。 */
    val lengthMm: Double,

    /** 梃径（毫米），备注字段。 */
    val diameterMm: Double,
)

/**
 * 单条评分结果。
 * loadShare/usageShare 为贡献分解：该段权重得分占总分的比例，二者和为 1（总分非零时）；
 * loadPart/usagePart 为两段加权实得分，留档核对总分构成。
 */
data class ScoreEntry(

    /** 候选编号。 */
    val id: String,

    /** 综合得分（0–1）。 */
    val score: Double,

    /** 荷载段加权实得分。 */
    val loadPart: Double,

    /** 耗竹段加权实得分。 */
    val usagePart: Double,

    /** 荷载段占比（贡献分解）。 */
    val loadShare: Double,

    /** 耗竹段占比（贡献分解）。 */
    val usageShare: Double,

    /** 名次（1 起）。 */
    val rank: Int,

    /** 归一化荷载得分（0–1），留档核对。 */
    val loadScore: Double,

    /** 归一化省竹得分（0–1），留档核对。 */
    val usageScore: Double,

    /** 品级分层：上品 / 中品 / 下品。 */
    val grade: String,

    /** 荷载分层：重载 / 中载 / 轻载。 */
    val loadTier: String,

    /** 用料分层：省料 / 中料 / 费料。 */
    val usageTier: String,

    /** 是否头名（名次 1）。 */
    val isTopRank: Boolean,
)

/** 宿主状态机：空候选 → 已排序 / 失败。 */
sealed class WeightState {

    /** 空态：候选列表为空，不产出评分。 */
    object Empty : WeightState()

    /** 已排序：entries 为 TopK 结果，scheme 记录本套权重方案，schemeNote 记方案口径。 */
    data class Ranked(
        val entries: List<ScoreEntry>,
        val scheme: WeightScheme,
        val topK: Int,
        val schemeNote: String,
    ) : WeightState()

    /** 失败：带错误码与可读说明，不抛异常。 */
    data class Failed(val code: Int, val message: String) : WeightState()
}
