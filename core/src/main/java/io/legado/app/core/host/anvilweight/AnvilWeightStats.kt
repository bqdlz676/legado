package io.legado.app.core.host.anvilweight

/**
 * 单条目的排名与贡献分解。
 *
 * 口径：energy = massKg × capacityKJ × riseK；normMass / normCapacity 按本批
 * 最大值归一到 [0,1]，避免质量与热容量纲互相压垮；capacityPart 与 massPart
 * 为加权后的两条支路，二者之和即 score；energyShare 为该条目耗能占总耗能的份额。
 */
data class AnvilWeightEntry(
    val name: String,
    val energy: Double,
    val normMass: Double,
    val normCapacity: Double,
    val capacityPart: Double,
    val massPart: Double,
    val score: Double,
    val rank: Int,
    val energyShare: Double
) {

    /** 条目快照：键名稳定，供观测打点逐条回读。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "name" to name,
        "energy" to energy,
        "normMass" to normMass,
        "normCapacity" to normCapacity,
        "capacityPart" to capacityPart,
        "massPart" to massPart,
        "score" to score,
        "rank" to rank,
        "energyShare" to energyShare
    )
}

/**
 * 耗能排序统计只读快照。
 *
 * 口径：entries 按 score 降序，平局保留送入顺序；topK 取前 kActual 条；
 * totalEnergy 为条目耗能之和；errorCode 为 0 表示本趟排序收口正常。
 */
data class AnvilWeightStats(
    val mode: String = "",
    val kRequested: Int = 0,
    val kActual: Int = 0,
    val capacityWeight: Double = 0.0,
    val massWeight: Double = 0.0,
    val entryCount: Int = 0,
    val totalEnergy: Double = 0.0,
    val maxEnergy: Double = 0.0,
    val minEnergy: Double = 0.0,
    val averageEnergy: Double = 0.0,
    val entries: List<AnvilWeightEntry> = emptyList(),
    val topK: List<AnvilWeightEntry> = emptyList(),
    val topNames: List<String> = emptyList(),
    val energySpread: Double = 0.0,
    val scoreMax: Double = 0.0,
    val scoreMin: Double = 0.0,
    val capacityDominant: Boolean = false,
    val totalNormMass: Double = 0.0,
    val totalNormCapacity: Double = 0.0,
    val capacityPartTotal: Double = 0.0,
    val massPartTotal: Double = 0.0,
    val dominantItem: String = "",
    val leastItem: String = "",
    val kFullyCovered: Boolean = false,
    val scoreGap: Double = 0.0,
    val errorCode: Int = 0
) {

    /** 整批快照：条目清单转快照表，键名稳定供打点回读。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "mode" to mode,
        "kRequested" to kRequested,
        "kActual" to kActual,
        "capacityWeight" to capacityWeight,
        "massWeight" to massWeight,
        "entryCount" to entryCount,
        "totalEnergy" to totalEnergy,
        "maxEnergy" to maxEnergy,
        "minEnergy" to minEnergy,
        "averageEnergy" to averageEnergy,
        "entries" to entries.map { it.snapshot() },
        "topK" to topK.map { it.snapshot() },
        "topNames" to topNames,
        "energySpread" to energySpread,
        "scoreMax" to scoreMax,
        "scoreMin" to scoreMin,
        "capacityDominant" to capacityDominant,
        "totalNormMass" to totalNormMass,
        "totalNormCapacity" to totalNormCapacity,
        "capacityPartTotal" to capacityPartTotal,
        "massPartTotal" to massPartTotal,
        "dominantItem" to dominantItem,
        "leastItem" to leastItem,
        "kFullyCovered" to kFullyCovered,
        "scoreGap" to scoreGap,
        "errorCode" to errorCode
    )

    /** 一行可读摘要：观测打点与日志层只读此串，不回拆 stats 字段。 */
    fun describe(): String =
        "mode=$mode count=$entryCount total=$totalEnergy top=${topK.size}"

    companion object {

        /** 空统计：全零空表，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: AnvilWeightStats = AnvilWeightStats()

        /** 错误码：条目序列为空。 */
        const val CODE_EMPTY: Int = 1

        /** 错误码：取回条数 K 非正，TopK 无从截断。 */
        const val CODE_INVALID_K: Int = 2

        /** 错误码：质量 / 热容 / 温升出现负值。 */
        const val CODE_NEGATIVE: Int = 3

        /** 错误码：字段含非有限值（NaN / 正负无穷）。 */
        const val CODE_NONFINITE: Int = 4

        /** 热容优先模式下热容支路权重。 */
        const val ALPHA_CAPACITY_FIRST: Double = 0.7

        /** 热容优先模式下投料量支路权重。 */
        const val BETA_CAPACITY_FIRST: Double = 0.3

        /** 投料优先模式下热容支路权重。 */
        const val ALPHA_MASS_FIRST: Double = 0.3

        /** 投料优先模式下投料量支路权重。 */
        const val BETA_MASS_FIRST: Double = 0.7
    }
}
