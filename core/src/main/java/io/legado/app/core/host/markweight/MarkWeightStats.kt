// W1071 戥子制秤工艺注记 · 双权重排序统计
// 职责：汇总有效率、均分、榜首、两段贡献合计、档位与并列；空批回零，不产 NaN。
package io.legado.app.core.host.markweight

// 排序汇总结果：贡献合计反映本批偏向灵敏度还是余量。
data class MarkWeightSummary(
    val total: Int,                 // 入注总条数
    val valid: Int,                 // 有效条数
    val invalid: Int,               // 非法条数
    val avgScore: Double,           // 有效批平均分
    val topId: String,              // 榜首编号；空批记 "无"
    val sensShareTotal: Double,      // 灵敏度段贡献合计
    val marginShareTotal: Double,    // 余量段贡献合计
    val sensBandTally: Map<String, Int>, // 灵敏度分段 → 条数
    val marginBandTally: Map<String, Int>, // 余量分段 → 条数
    val tieCount: Int,               // 并列条数
    val schemeCode: String,         // 本批所用方案码
    val validRate: Double            // 有效率 0–1，空批记 0
)

class MarkWeightStats {

    // 汇总入口：只累计有效项的分数与占比；非法项计入无效数。
    // 为什么占比合计按有效项算：非法项占比为零，混进分母会拉低贡献结构。
    fun summarize(models: List<MarkWeightModel>, scheme: MarkWeightScheme): MarkWeightSummary {
        val total = models.size
        var valid = 0
        var scoreSum = 0.0
        var sensSum = 0.0
        var marginSum = 0.0
        var topId = "无"
        val sensBand = LinkedHashMap<String, Int>()
        val marginBand = LinkedHashMap<String, Int>()
        val host = MarkWeightHost()

        for (m in models) {
            if (m.errorCode == MarkWeightCode.OK) {
                valid += 1
                scoreSum += m.score
                sensSum += m.sensShare
                marginSum += m.marginShare
                // 榜首：名次为 1 的即榜首；排序后模型已带名次。
                if (m.rank == 1) {
                    topId = m.id
                }
                // 灵敏度分段归集。
                sensBand[m.sensBand] = (sensBand[m.sensBand] ?: 0) + 1
                // 余量分段归集。
                marginBand[m.marginBand] = (marginBand[m.marginBand] ?: 0) + 1
            }
        }

        // 均分：有效条数为零时置零，防止空批除零出 NaN。
        val avgScore = if (valid > 0) scoreSum / valid else 0.0
        // 有效率：总条数为零时记零。
        val validRate = if (total > 0) valid.toDouble() / total else 0.0

        return MarkWeightSummary(
            total = total,
            valid = valid,
            invalid = total - valid,
            avgScore = avgScore,
            topId = topId,
            sensShareTotal = sensSum,
            marginShareTotal = marginSum,
            sensBandTally = sensBand,
            marginBandTally = marginBand,
            tieCount = host.countTies(models),
            schemeCode = scheme.code,
            validRate = validRate
        )
    }

    // 贡献偏向：灵敏度合计减余量合计；正为偏灵敏，负为偏余量，零为持平。
    // 适用条件：只在有效批上有解释力，空批返回 0。
    fun lean(stats: MarkWeightSummary): Double {
        return stats.sensShareTotal - stats.marginShareTotal
    }

    // 方案对照均值：一批候选在两方案下的平均分差；
    // 为什么看均值：单条翻盘是个例，整批分差才说明方案取向是否稳定。
    fun averageSchemeDiff(inputs: List<MarkWeightInput>): Double {
        if (inputs.isEmpty()) {
            return 0.0
        }
        val host = MarkWeightHost()
        var sum = 0.0
        for (input in inputs) {
            sum += host.compareSchemes(input).diff
        }
        return sum / inputs.size
    }

    // 短板段：灵敏度合计与余量合计谁低，返回段名；持平记 "持平"。
    // 为什么看短板：选型补强项要先认哪一段拖分，不能只看总分。
    fun weakestSegment(stats: MarkWeightSummary): String {
        return when {
            stats.sensShareTotal < stats.marginShareTotal -> "灵敏度段"
            stats.marginShareTotal < stats.sensShareTotal -> "余量段"
            else -> "持平"
        }
    }

    // 方案对照说明：供台账标注本批权重取向。
    fun schemeNote(scheme: MarkWeightScheme): String {
        return when (scheme) {
            MarkWeightScheme.BALANCED -> "均衡方案：灵敏度与余量各占五成"
            MarkWeightScheme.SENS_FIRST -> "灵敏优先：灵敏度七成、余量三成"
        }
    }
}
