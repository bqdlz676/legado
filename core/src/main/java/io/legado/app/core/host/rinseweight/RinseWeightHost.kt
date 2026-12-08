package io.legado.app.core.host.rinseweight

import kotlin.math.abs

/**
 * 双权重排序宿主。
 * 打分思路：容水比越高越好，耗釉量越低越好；两段各自 min-max 归一化后乘权重，
 * 得分 = 容水段加权 + 耗釉段加权（耗釉段取反向归一化）。
 * 贡献分解：逐条给出两段在得分中的占比，便于复核排序由哪一段主导。
 * 空表、等值表、非法记录、负 K 全部回退确定对象，禁止抛异常、禁止除零。
 */
object RinseWeightHost {

    /** 记录合法性：容水比落在 [0,1]，耗釉非负且浮点可信。 */
    private fun isValid(record: RinseRecord): Boolean =
        record.waterRatio.isFinite() &&
            record.glazeUse.isFinite() &&
            record.waterRatio in 0.0..1.0 &&
            record.glazeUse >= 0.0

    /**
     * min-max 归一化：等值序列分母为零，回退中性值 0.5，
     * 避免所有条目被压成零分，也避免除零出 NaN。
     */
    private fun normalize(values: List<Double>): List<Double> {
        val min = values.minOrNull() ?: return values
        val max = values.maxOrNull() ?: return values
        val span = max - min
        if (span <= 0.0) return values.map { 0.5 }
        return values.map { (it - min) / span }
    }

    /** 单条得分与贡献分解；两段之和非正时分占比取中性各半。 */
    private fun decompose(
        id: String,
        waterNorm: Double,
        glazeNorm: Double,
        waterRaw: Double,
        glazeRaw: Double,
        waterWeight: Double,
        glazeWeight: Double
    ): RinseRankedEntry {
        val waterSegment = waterWeight * waterNorm
        // 耗釉段取反向归一化：越省釉，本段得分越高。
        val glazeSegment = glazeWeight * (1.0 - glazeNorm)
        val score = waterSegment + glazeSegment
        val waterShare: Double
        val glazeShare: Double
        if (score > 0.0) {
            waterShare = waterSegment / score
            glazeShare = glazeSegment / score
        } else {
            waterShare = 0.5
            glazeShare = 0.5
        }
        return RinseRankedEntry(
            id = id,
            rank = 0,
            score = score,
            waterSegment = waterSegment,
            glazeSegment = glazeSegment,
            waterShare = waterShare,
            glazeShare = glazeShare,
            waterRaw = waterRaw,
            glazeRaw = glazeRaw
        )
    }

    /**
     * 排序主入口。
     * 为什么先过滤合法记录再归一化：非法值不进打分，避免 NaN / 负耗釉污染整批；
     * 平局按 id 升序打破，保证同输入两次排序结果一致。
     * @param records 待排洗次记录
     * @param scheme 权重方案
     * @param k 返回前 K 条；负值上报 INVALID_K，超大值钳到条目数
     */
    fun rank(records: List<RinseRecord>, scheme: WeightScheme, k: Int): RinseRankResult {
        if (records.isEmpty()) {
            return RinseRankResult(emptyList(), scheme, k, WeightErrorCode.EMPTY_INPUT,
                "记录列表为空，无洗次可排")
        }
        if (k < 0) {
            return RinseRankResult(emptyList(), scheme, k, WeightErrorCode.INVALID_K,
                "TopK 为负值，排序未执行")
        }

        val valid = records.filter { isValid(it) }
        if (valid.isEmpty()) {
            return RinseRankResult(emptyList(), scheme, k, WeightErrorCode.INVALID_RECORD,
                "过滤后无合法记录，NaN 与负耗釉均不参与排序")
        }

        val waterNorms = normalize(valid.map { it.waterRatio })
        val glazeNorms = normalize(valid.map { it.glazeUse })
        val (waterWeight, glazeWeight) = WeightCoefficients.of(scheme)

        val allEqual = valid.all { it.waterRatio == valid.first().waterRatio } &&
            valid.all { it.glazeUse == valid.first().glazeUse }

        val scored = valid.indices.map { i ->
            decompose(
                id = valid[i].id,
                waterNorm = waterNorms[i],
                glazeNorm = glazeNorms[i],
                waterRaw = valid[i].waterRatio,
                glazeRaw = valid[i].glazeUse,
                waterWeight = waterWeight,
                glazeWeight = glazeWeight
            )
        }

        // 平局打破：得分降序，同分按 id 升序，保证同输入两次排序结果一致（幂等）。
        val sorted = scored.sortedWith(
            compareByDescending<RinseRankedEntry> { it.score }.thenBy { it.id }
        )
        val take = k.coerceIn(0, sorted.size)
        val entries = sorted.take(take).mapIndexed { index, entry ->
            entry.copy(rank = index + 1)
        }

        val code = if (allEqual) WeightErrorCode.ALL_EQUAL else WeightErrorCode.OK
        val note = when (scheme) {
            WeightScheme.BALANCED -> "均衡方案：容水段与耗釉段等权比较"
            WeightScheme.GLAZE_SAVING -> "省釉优先方案：耗釉段权重更高，排序向省釉洗次倾斜"
        } + if (allEqual) "；各记录取值等值，归一化回退中性分值" else ""

        return RinseRankResult(entries, scheme, k, code, note)
    }

    /** 批次内得分均值；空结果返回 0，避免除零。 */
    fun averageScore(result: RinseRankResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.sumOf { it.score } / result.entries.size
    }

    /** 批次内容水段平均占比；空结果返回中性 0.5 占位。 */
    fun averageWaterShare(result: RinseRankResult): Double {
        if (result.entries.isEmpty()) return 0.5
        return result.entries.sumOf { it.waterShare } / result.entries.size
    }

    /** 过滤出合法记录；暴露给批次统计，便于复核原始入参被剔掉多少。 */
    fun validRecords(records: List<RinseRecord>): List<RinseRecord> =
        records.filter { isValid(it) }

    /** 按标识查名次条目；查不到返回 null 由调用方判空，不在这里包对象。 */
    fun findById(result: RinseRankResult, id: String): RinseRankedEntry? =
        result.entries.firstOrNull { it.id == id }

    /** 榜首标识列表（TopK 顺序）；空结果返回空表，保持类型确定。 */
    fun topIds(result: RinseRankResult): List<String> =
        result.entries.map { it.id }

    /** 得分并列条数：相邻两条得分差在容差内视为并列，供排序稳定性注记。 */
    fun tiedCount(result: RinseRankResult): Int {
        if (result.entries.size < 2) return 0
        var tied = 0
        for (i in 1 until result.entries.size) {
            if (abs(result.entries[i].score - result.entries[i - 1].score) <= 1e-12) {
                tied += 1
            }
        }
        return tied
    }

    /** 合法记录占比：空表回退 0，供批次复核原始入参被剔除的比例。 */
    fun validRatio(records: List<RinseRecord>): Double {
        if (records.isEmpty()) return 0.0
        return validRecords(records).size.toDouble() / records.size
    }
}
