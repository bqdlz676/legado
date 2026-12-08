// W1071 戥子制秤工艺注记 · 戥杆形制统计
// 职责：汇总一批形制模型的有效率、臂比与间距均值、错误码分布、戥型与建议分布；空批回零不产 NaN。
package io.legado.app.core.host.dengsteelyform

import kotlin.math.min

// 形制汇总结果：均值在空批时置零，避免上层除零读到 NaN。
data class DengSteelyStatsSummary(
    val total: Int,                  // 入注总条数
    val valid: Int,                  // 错误码为 OK 的条数
    val invalid: Int,                // 越界条数
    val validRate: Double,           // 有效率 0–1，空批记 0
    val avgArmRatio: Double,         // 有效批平均力臂比
    val avgSpacing: Double,          // 有效批平均星档间距
    val minRod: Double,              // 有效批最短杆长；空批记 0
    val starTotal: Int,              // 有效批星档总颗数
    val gradeTally: Map<String, Int>, // 戥型 → 条数
    val errorTally: Map<Int, Int>    // 错误码 → 条数
)

class DengSteelyStats {

    // 汇总入口：只对有效模型求均值，越界条计入错误分布；
    // 为什么分开算：越界模型派生量为零，混入均值会把臂比间距拉低失真。
    fun summarize(models: List<DengSteelyModel>): DengSteelyStatsSummary {
        val total = models.size
        // 错误码逐条归集，便于台账定位哪类越界最多。
        val tally = LinkedHashMap<Int, Int>()
        val gradeTally = LinkedHashMap<String, Int>()
        var valid = 0
        var ratioSum = 0.0
        var spacingSum = 0.0
        var minRod = 0.0
        var starTotal = 0
        val host = DengSteelyHost()

        for (m in models) {
            if (m.errorCode == DengSteelyCode.OK) {
                valid += 1
                ratioSum += m.armRatio
                spacingSum += m.spacing
                starTotal += m.divisionCount
                // 最短杆长：首条直接记，之后逐条比较更新。
                minRod = if (valid == 1) m.rodLength else min(minRod, m.rodLength)
                // 戥型归集：按分度值落型，同一型累加。
                val grade = host.gradeOf(m)
                gradeTally[grade] = (gradeTally[grade] ?: 0) + 1
            } else {
                // 错误码计数：已存在则加一，否则落 1。
                tally[m.errorCode] = (tally[m.errorCode] ?: 0) + 1
            }
        }

        // 有效率：总条数为零时记零，不做除零。
        val validRate = if (total > 0) valid.toDouble() / total else 0.0
        // 均值：有效条数为零时置零，防止空批除零出 NaN。
        val avgRatio = if (valid > 0) ratioSum / valid else 0.0
        val avgSpacing = if (valid > 0) spacingSum / valid else 0.0

        return DengSteelyStatsSummary(
            total = total,
            valid = valid,
            invalid = total - valid,
            validRate = validRate,
            avgArmRatio = avgRatio,
            avgSpacing = avgSpacing,
            minRod = minRod,
            starTotal = starTotal,
            gradeTally = gradeTally,
            errorTally = tally
        )
    }

    // 建议级别归集：把一批模型的工艺建议按 提示/留意/改进 计数；
    // 为什么单列：形制均值看不出返工压力，建议级别分布才反映批质量。
    fun adviceTally(models: List<DengSteelyModel>): Map<String, Int> {
        val tally = LinkedHashMap<String, Int>()
        val host = DengSteelyHost()
        for (m in models) {
            for (advice in host.advise(m)) {
                tally[advice.level] = (tally[advice.level] ?: 0) + 1
            }
        }
        return tally
    }

    // 单条错误码归类查询：供台账按码过滤；未知码归入兜底桶。
    // 为什么码到文案集中一处：台账与 Host 分流共用同一套释义，避免两处各写一套叫法。
    fun bucketName(code: Int): String {
        return when (code) {
            DengSteelyCode.OK -> "有效"
            DengSteelyCode.ROD_INVALID -> "杆长非法"
            DengSteelyCode.TARE_NEGATIVE -> "皮重非法"
            DengSteelyCode.LOAD_INVALID -> "称量非法"
            DengSteelyCode.ROD_OVER -> "杆长超限"
            DengSteelyCode.TARE_OVER_LOAD -> "皮重压秤"
            DengSteelyCode.LOAD_OVER -> "称量超限"
            else -> "未归类"
        }
    }

    // 批质量评语：改进级建议为零且有效率达标才判稳；
    // 适用条件：只作台账注记，不回写任何模型字段。
    fun verdict(stats: DengSteelyStatsSummary, advice: Map<String, Int>): String {
        val improvements = advice["改进"] ?: 0
        return when {
            stats.valid == 0 -> "全批越界，需重修入参"
            improvements > 0 -> "存在改进项，先返工刻星与支点"
            stats.validRate >= 0.9 -> "形制基本稳定，留意项复核即可"
            else -> "有效率偏低，分批排查量程越界"
        }
    }
}
