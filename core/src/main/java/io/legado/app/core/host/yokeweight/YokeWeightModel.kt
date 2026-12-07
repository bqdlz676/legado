package io.legado.app.core.host.yokeweight

/**
 * 车队条目注记：编号、载重（吨）、里程（公里）。
 * 为什么编号用字符串：车队编号可能含前缀字母，纯数值反而消歧失败；排序时再回退字典序兜底。
 */
data class YokeWeightEntry(
    val id: String,
    val load: Double,
    val mileage: Double
)

/**
 * 两套权重方案：载重优先 / 里程优先。
 * 方案只调权重配比，归一化与打分流程完全一致，避免两套口径各算各的。
 */
enum class WeightScheme(
    val loadWeight: Double,
    val mileageWeight: Double,
    val label: String
) {
    LOAD_FIRST(0.7, 0.3, "载重优先"),
    MILEAGE_FIRST(0.3, 0.7, "里程优先")
}

/**
 * 单条排名注记：总分与两项贡献分解并列保留。
 * 分解保留是为了排障：总分相同时能看出是载重拉满还是里程拉满，不靠心算回推。
 */
data class RankedEntry(
    val id: String,
    val rank: Int,
    val total: Double,
    val loadContrib: Double,
    val mileageContrib: Double
) {

    /** 贡献合计复核：应等于总分；容差 1e-12 内视为一致。 */
    fun contributionsAddUp(): Boolean {
        val sum = loadContrib + mileageContrib
        return Math.abs(sum - total) <= 1e-12
    }

    /** 载重贡献占比：总分非零时按两项贡献拆分，全零回退半半，避免除零。 */
    fun loadShare(): Double {
        if (total <= 0.0) return 0.5
        return loadContrib / total
    }

    /** 里程贡献占比：与载重占比互补，二者之和为 1。 */
    fun mileageShare(): Double {
        return 1.0 - loadShare()
    }

    /** 是否由载重主导：载重占比过半即视为重载拉动名次。 */
    fun loadDominated(): Boolean {
        return loadShare() > 0.5
    }
}

/** 排序失败码：空表、非法 K、方案外入参统一走码值。 */
enum class WeightErrorCode {
    OK,
    E_EMPTY,
    E_INVALID_K,
    E_BAD_ENTRY
}

/** 条目可用性判断挂在数据类上：编号非空且两项数值有限非负才算可参与排序。 */
fun YokeWeightEntry.isUsable(): Boolean {
    if (id.isBlank()) return false
    if (!load.isFinite() || load < 0.0) return false
    if (!mileage.isFinite() || mileage < 0.0) return false
    return true
}
