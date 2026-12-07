package io.legado.app.core.host.soundboardweight

/**
 * 单条琴器的排名与贡献分解。
 * 口径：normVolume / normHours 按本批最大值归一到 [0,1]，避免容积与工时量纲互相压垮；
 * resonancePart 与 hoursPart 为加权后的两条支路，二者之和即 score；
 * volumeShare / hoursShare 为该条目占本批总容积、总工时的份额；
 * 两支路在 score 内的占比分别记 resonanceShareOfScore / hoursShareOfScore。
 */
data class SoundboardWeightEntry(
    val name: String,
    val volume: Double,
    val hours: Double,
    val normVolume: Double,
    val normHours: Double,
    val resonancePart: Double,
    val hoursPart: Double,
    val score: Double,
    val rank: Int,
    val volumeShare: Double,
    val hoursShare: Double,
    val resonanceShareOfScore: Double,
    val hoursShareOfScore: Double
) {

    /** 条目快照：键名稳定，供观测打点逐条回读。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "name" to name,
        "volume" to volume,
        "hours" to hours,
        "normVolume" to normVolume,
        "normHours" to normHours,
        "resonancePart" to resonancePart,
        "hoursPart" to hoursPart,
        "score" to score,
        "rank" to rank,
        "volumeShare" to volumeShare,
        "hoursShare" to hoursShare,
        "resonanceShareOfScore" to resonanceShareOfScore,
        "hoursShareOfScore" to hoursShareOfScore
    )
}

/**
 * 排序统计只读快照。
 * 口径：entries 按 score 降序，平局保留送入顺序；topK 取前 kActual 条；
 * errorCode 为 0 表示本趟排序收口正常。
 */
data class SoundboardWeightStats(
    val mode: String = "",
    val kRequested: Int = 0,
    val kActual: Int = 0,
    val resonanceWeight: Double = 0.0,
    val hoursWeight: Double = 0.0,
    val entryCount: Int = 0,
    val totalVolume: Double = 0.0,
    val totalHours: Double = 0.0,
    val maxVolume: Double = 0.0,
    val minVolume: Double = 0.0,
    val averageVolume: Double = 0.0,
    val entries: List<SoundboardWeightEntry> = emptyList(),
    val topK: List<SoundboardWeightEntry> = emptyList(),
    val topNames: List<String> = emptyList(),
    val volumeSpread: Double = 0.0,
    val scoreMax: Double = 0.0,
    val scoreMin: Double = 0.0,
    val resonanceDominant: Boolean = false,
    val resonancePartTotal: Double = 0.0,
    val hoursPartTotal: Double = 0.0,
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
        "resonanceWeight" to resonanceWeight,
        "hoursWeight" to hoursWeight,
        "entryCount" to entryCount,
        "totalVolume" to totalVolume,
        "totalHours" to totalHours,
        "maxVolume" to maxVolume,
        "minVolume" to minVolume,
        "averageVolume" to averageVolume,
        "entries" to entries.map { it.snapshot() },
        "topK" to topK.map { it.snapshot() },
        "topNames" to topNames,
        "volumeSpread" to volumeSpread,
        "scoreMax" to scoreMax,
        "scoreMin" to scoreMin,
        "resonanceDominant" to resonanceDominant,
        "resonancePartTotal" to resonancePartTotal,
        "hoursPartTotal" to hoursPartTotal,
        "dominantItem" to dominantItem,
        "leastItem" to leastItem,
        "kFullyCovered" to kFullyCovered,
        "scoreGap" to scoreGap,
        "errorCode" to errorCode
    )

    /** 一行可读摘要：观测打点与日志层只读此串，不回拆 stats 字段。 */
    fun describe(): String =
        "mode=$mode count=$entryCount volume=$totalVolume hours=$totalHours top=${topK.size}"

    companion object {

        /** 空统计：全零空表，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SoundboardWeightStats = SoundboardWeightStats()

        /** 错误码：条目序列为空。 */
        const val CODE_EMPTY: Int = 1

        /** 错误码：取回条数 K 非正，TopK 无从截断。 */
        const val CODE_INVALID_K: Int = 2

        /** 错误码：容积 / 工时出现负值。 */
        const val CODE_NEGATIVE: Int = 3

        /** 错误码：字段含非有限值（NaN / 正负无穷）。 */
        const val CODE_NONFINITE: Int = 4

        /** 均衡模式下共鸣容积支路权重。 */
        const val ALPHA_BALANCED: Double = 0.5

        /** 均衡模式下工时支路权重。 */
        const val BETA_BALANCED: Double = 0.5

        /** 共鸣优先模式下共鸣容积支路权重。 */
        const val ALPHA_RESONANCE_FIRST: Double = 0.7

        /** 共鸣优先模式下工时支路权重。 */
        const val BETA_RESONANCE_FIRST: Double = 0.3
    }
}
