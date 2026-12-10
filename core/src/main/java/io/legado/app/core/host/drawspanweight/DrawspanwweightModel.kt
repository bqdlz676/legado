package io.legado.app.core.host.drawspanweight

// 状态码口径：0 为可参与排序；非零为脏值或越界，Host 一律回模型而不抛异常。
// 为什么用状态码：排序条目要进榜单与台账，非法条目保留原始指标与判读说明，不能在排序中途崩掉。
const val WEIGHT_OK = 0
const val WEIGHT_ERR_NUMERIC = 1
const val WEIGHT_ERR_RANGE = 2

// 指标量程：张力效率与弦耗都取 0–1；越界条目不进排序，只登记错误码。
const val TENSION_MIN = 0.0
const val TENSION_MAX = 1.0
const val WEAR_MIN = 0.0
const val WEAR_MAX = 1.0

// 两套权重方案：均衡档张力与省弦各半；射远优先档抬高张力效率权重、压低弦耗权重。
// 为什么射远优先压弦耗：射远场景优先保射程，弦耗只作次级约束；均衡档则两者并重视久用。
const val SCHEME_BALANCED = "balanced"
const val SCHEME_RANGE_FIRST = "range_first"
const val BALANCED_TENSION = 0.5
const val BALANCED_WEAR = 0.5
const val RANGE_TENSION = 0.7
const val RANGE_WEAR = 0.3

// 张力效率合法性判定：先拦脏值，再判 0–1 量程。
fun tensionCode(v: Double): Int {
    if (!usableNumber(v)) return WEIGHT_ERR_NUMERIC
    if (v < TENSION_MIN || v > TENSION_MAX) return WEIGHT_ERR_RANGE
    return WEIGHT_OK
}

// 弦耗合法性判定：口径与张力一致，脏值优先于越界。
fun wearCode(v: Double): Int {
    if (!usableNumber(v)) return WEIGHT_ERR_NUMERIC
    if (v < WEAR_MIN || v > WEAR_MAX) return WEIGHT_ERR_RANGE
    return WEIGHT_OK
}

// 判定一个双精度值是否可参与运算：非 NaN 且非无穷。
// 为什么先筛数值：NaN 进加权求和会把整条得分污染成 NaN，榜单随之失真。
fun usableNumber(v: Double): Boolean {
    return !v.isNaN() && !v.isInfinite()
}

// 把状态码翻译成一句中文判读，供榜单旁注展示；未知码兜底为“未判读”。
fun weightMessageOf(code: Int): String {
    return when (code) {
        WEIGHT_OK -> "可参与排序"
        WEIGHT_ERR_NUMERIC -> "指标含 NaN 或无穷"
        WEIGHT_ERR_RANGE -> "指标越界"
        else -> "未判读"
    }
}

/**
 * 双权重排序条目模型：记录张力效率、弦耗、综合得分与逐条贡献分解。
 * 非法条目得分与占比落零，保留原始指标，便于统计剔除而不丢档。
 */
data class DrawspanweightModel(
    val id: String,
    val tension: Double,
    val wear: Double,
    val drawForce: Double,
    val span: Double,
    val score: Double,
    val tensionShare: Double,
    val wearShare: Double,
    val scheme: String,
    val rank: Int,
    val code: Int,
    val message: String
) {

    // 是否可参与排序：状态码为 0 才算有效条目。
    fun isValid(): Boolean {
        return code == WEIGHT_OK
    }

    // 省弦量：弦耗越低越好，故取 1 减弦耗作为弦耗段的正向贡献基数。
    fun wearSaving(): Double {
        return WEAR_MAX - wear
    }

    // 贡献分解合计：张力段占比加省弦段占比；合法条目合计应接近 1，非法条目落零。
    fun contributionSum(): Double {
        return tensionShare + wearShare
    }

    // 条目指纹：编号与指标拼串，供幂等比对与榜单去重。
    fun fingerprint(): String {
        return "$id|$tension|$wear"
    }

    // 一行摘要：合法条目回写编号、得分与两段占比，非法条目回写错误说明，供榜单列表展示。
    fun summary(): String {
        if (!isValid()) return message
        val scoreText = String.format("%.3f", score)
        return "$id · 得分 $scoreText · 张力 ${tensionShare} · 省弦 ${wearShare}"
    }
}
