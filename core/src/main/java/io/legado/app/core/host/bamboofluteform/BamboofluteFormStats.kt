package io.legado.app.core.host.bamboofluteform

import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.ERR_BORE
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.ERR_LENGTH
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.ERR_NOT_FINITE
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.ERR_OK
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.ERR_WALL
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.ERR_TEMP
import io.legado.app.core.host.bamboofluteform.BamboofluteFormResult.Companion.THIN_WALL_RATIO

/**
 * 一批笛管形制的汇总结果：失败件不参与均值，避免零值把容积 / 基频拉偏。
 * 为什么单独建汇总类：批量注记要同时给合格率、壁厚结构与质量分布，单条结果表达不了。
 */
data class BamboofluteFormSummary(
    val total: Int,
    val okCount: Int,
    val failCount: Int,
    val passRate: Double,
    val avgVolumeMm3: Double,
    val avgFrequencyHz: Double,
    val minFrequencyHz: Double,
    val maxFrequencyHz: Double,
    val avgOuterDiameterMm: Double,
    val avgWallRatio: Double,
    val thinWallCount: Int,
    val avgMassG: Double,
    val byErrorCode: Map<Int, Int>
)

/**
 * 形制汇总宿主：对同一批竹料结果做聚合计数。
 * 空列表返回全零汇总，保证上游空态也能画出空白注记表。
 */
class BamboofluteFormStats {

    /** 汇总入口：逐条累加成功件派生量，同时按错误码清点失败件。 */
    fun summarize(results: List<BamboofluteFormResult>): BamboofluteFormSummary {
        val total = results.size
        var okCount = 0
        var volumeSum = 0.0
        var freqSum = 0.0
        var outerSum = 0.0
        var ratioSum = 0.0
        var massSum = 0.0
        var thinWallCount = 0
        var minFreq = Double.POSITIVE_INFINITY
        var maxFreq = Double.NEGATIVE_INFINITY
        // 错误码台账：预置各类失败码，缺项也报 0，前端取键不必判空。
        val byErrorCode = linkedMapOf(ERR_OK to 0, ERR_LENGTH to 0, ERR_BORE to 0, ERR_WALL to 0, ERR_NOT_FINITE to 0, ERR_TEMP to 0)

        for (item in results) {
            byErrorCode[item.errorCode] = (byErrorCode[item.errorCode] ?: 0) + 1
            if (item.ok) {
                okCount += 1
                volumeSum += item.cavityVolumeMm3
                freqSum += item.fundamentalFrequencyHz
                outerSum += item.outerDiameterMm
                ratioSum += item.wallRatio
                massSum += item.tubeMassG
                if (item.wallRatio < THIN_WALL_RATIO) thinWallCount += 1
                // 极值只在成功件里更新；空批保留哨兵值再统一归零。
                if (item.fundamentalFrequencyHz < minFreq) minFreq = item.fundamentalFrequencyHz
                if (item.fundamentalFrequencyHz > maxFreq) maxFreq = item.fundamentalFrequencyHz
            }
        }

        val failCount = total - okCount
        val passRate = if (total == 0) 0.0 else okCount.toDouble() / total
        val avgVolume = if (okCount == 0) 0.0 else volumeSum / okCount
        val avgFreq = if (okCount == 0) 0.0 else freqSum / okCount
        val avgOuter = if (okCount == 0) 0.0 else outerSum / okCount
        val avgRatio = if (okCount == 0) 0.0 else ratioSum / okCount
        val avgMass = if (okCount == 0) 0.0 else massSum / okCount
        // 空批或全失败时极值归零，避免把 Infinity 写进注记表。
        val safeMinFreq = if (okCount == 0) 0.0 else minFreq
        val safeMaxFreq = if (okCount == 0) 0.0 else maxFreq

        return BamboofluteFormSummary(
            total = total,
            okCount = okCount,
            failCount = failCount,
            passRate = passRate,
            avgVolumeMm3 = avgVolume,
            avgFrequencyHz = avgFreq,
            minFrequencyHz = safeMinFreq,
            maxFrequencyHz = safeMaxFreq,
            avgOuterDiameterMm = avgOuter,
            avgWallRatio = avgRatio,
            thinWallCount = thinWallCount,
            avgMassG = avgMass,
            byErrorCode = byErrorCode
        )
    }

    /** 合格率的便捷口径：与 summarize 同一批数据，只返回 0–1 之间的比值。 */
    fun passRate(results: List<BamboofluteFormResult>): Double {
        return summarize(results).passRate
    }

    /** 失败件占比：供工艺台账区分是料件问题还是参数录入问题。 */
    fun failBreakdown(results: List<BamboofluteFormResult>): Map<Int, Int> {
        return summarize(results).byErrorCode
    }

    /** 薄壁件占比：薄壁料钻大孔易裂，单独摊开供选料备注。 */
    fun thinWallRate(results: List<BamboofluteFormResult>): Double {
        val summary = summarize(results)
        if (summary.okCount == 0) return 0.0
        return summary.thinWallCount.toDouble() / summary.okCount
    }

    /** 频段分布：按低 / 中 / 高音区清点成功件，供整批箫笛归类排样。 */
    fun frequencyBands(results: List<BamboofluteFormResult>): Map<String, Int> {
        val bands = linkedMapOf("低音区" to 0, "中音区" to 0, "高音区" to 0, "未知" to 0)
        val host = BamboofluteFormHost()
        for (item in results) {
            if (!item.ok) continue
            val band = host.frequencyBand(item.fundamentalFrequencyHz)
            bands[band] = (bands[band] ?: 0) + 1
        }
        return bands
    }

    /** 平均壁厚径比口径：与 summarize 同源，供壁厚结构单项回看。 */
    fun averageWallRatio(results: List<BamboofluteFormResult>): Double {
        return summarize(results).avgWallRatio
    }
}
