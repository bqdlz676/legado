package io.legado.app.core.host.patternrepeatweight

/**
 * 花纹双权重排序注记（patternrepeatweight）。
 *
 * 按花纹重复率与工时两套权重给锦品排序，输出 TopK 与逐条贡献分解
 * （花纹段占比、工时段占比）。两套方案可切：均衡 / 花纹优先。
 * 本模块只做排序注记，不触碰 patterncard / cardchain / lacinghook / jacquardbar 提花四包。
 */

/** 排序错误码：入参问题以码返回，不抛异常 */
object WeightCode {
    /** 排序通过 */
    const val OK = 0

    /** 条目列表整体为脏值（如全 NaN），返回空榜 */
    const val ERR_EMPTY = 1
}

/** 花纹重复率合法区间下限 */
const val REPEAT_MIN = 0.0

/** 花纹重复率合法区间上限 */
const val REPEAT_MAX = 1.0

/**
 * 权重方案。
 * @param wRepeat 花纹重复率权重
 * @param wWork 工时权重
 * 两套方案权重和均为 1，保证得分落在 0–1 可比较区间。
 */
enum class WeightScheme(
    val code: String,
    val label: String,
    val wRepeat: Double,
    val wWork: Double
) {
    /** 均衡：花纹与工时各占一半 */
    BALANCED("balanced", "均衡", 0.5, 0.5),

    /** 花纹优先：花纹重复率占七成，工时占三成 */
    PATTERN_FIRST("pattern_first", "花纹优先", 0.7, 0.3);

    /** 权重和校验：恒为 1，供上层断言口径未被改坏 */
    fun weightSum(): Double = wRepeat + wWork

    /** 方案适用说明：均衡用于综合估价，花纹优先用于选花样稿 */
    fun usageNote(): String = when (this) {
        WeightScheme.BALANCED -> "花纹与工时各半，适合综合排序"
        WeightScheme.PATTERN_FIRST -> "花纹占七成，适合优先挑重复纹样"
    }
}

/** 得分钳制区间：两套方案权重和为 1，归一化值在 [0,1]，得分理论上不越界 */
const val SCORE_MIN = 0.0
const val SCORE_MAX = 1.0

/** 把得分钳回 [0,1]，防止浮点误差或脏输入把榜值推出可比较区间 */
fun clampScore(score: Double): Double = when {
    score.isNaN() -> SCORE_MIN
    score < SCORE_MIN -> SCORE_MIN
    score > SCORE_MAX -> SCORE_MAX
    else -> score
}

/** 重复率口径说明：取 0–1 之间的比例值，不是百分数 */
const val REPEAT_RANGE_NOTE = "花纹重复率取 0–1 之间的比例值"

/** 工时单位说明：小时，按批次最大工时归一 */
const val WORK_HOURS_UNIT = "小时"

/** 可切权重方案数：均衡与花纹优先两套 */
const val SCHEME_COUNT = 2

/**
 * 一条待排锦品。
 *
 * @param id 锦品标识，并列时按 id 升序兜底，保证同输入排序结果稳定可复现
 * @param repeatRate 花纹重复率，合法区间 [0,1]
 * @param workHours 工时（小时），非负
 */
data class WeightItem(
    val id: String,
    val repeatRate: Double,
    val workHours: Double
)

/**
 * 排序条目（含贡献分解）。
 *
 * @param rank 名次，1 起
 * @param repeatContrib 花纹段得分 = 花纹权重 × 归一化重复率
 * @param workContrib 工时段得分 = 工时权重 × 归一化工时
 * @param score 总分 = 花纹段 + 工时段
 */
data class RankEntry(
    val id: String,
    val rank: Int,
    val repeatContrib: Double,
    val workContrib: Double,
    val score: Double
) {
    /** 花纹段占总分比例；总分为 0 时记 0 */
    fun repeatShare(): Double = if (score > 0.0) repeatContrib / score else 0.0

    /** 工时段占总分比例；总分为 0 时记 0 */
    fun workShare(): Double = if (score > 0.0) workContrib / score else 0.0
}

/** 空榜外壳：失败或空输入时的安全返回 */
val WEIGHT_EMPTY_RANK = emptyList<RankEntry>()
