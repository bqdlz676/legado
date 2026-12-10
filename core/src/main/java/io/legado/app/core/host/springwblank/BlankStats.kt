package io.legado.app.core.host.springwblank

import kotlin.math.abs

/**
 * 退化报告的稳健性统计：缺测比例、有限比例、相对极差、缺测分档、
 * 波动分档与处置建议。
 *
 * 为什么单列：Host 负责判定类型，Stats 负责把同一报告拆成可监控的比例量，
 * 上层可以只看比例做告警，不必重复解析报告字段。
 */
data class BlankStats(
    val finiteRatio: Double,
    val nanRatio: Double,
    val spreadRatio: Double,
    val isDegraded: Boolean,
    val level: DiagnosticLevel,
    val nanBucket: String,
    val spreadLabel: String,
    val recommendations: List<String>,
    val diagnostics: List<String>
) {
    companion object {
        /** 空报告零值：比例全 0，诊断表为空，不返回 null */
        val EMPTY = BlankStats(
            finiteRatio = 0.0,
            nanRatio = 0.0,
            spreadRatio = 0.0,
            isDegraded = false,
            level = DiagnosticLevel.NORMAL,
            nanBucket = "无样本",
            spreadLabel = "无样本",
            recommendations = emptyList(),
            diagnostics = emptyList()
        )
    }
}

/**
 * 兜底统计计算器。
 *
 * 口径：
 * - finiteRatio / nanRatio 分母为样本总数；总数为 0 时比例记 0。
 * - spreadRatio = 极差 / max(|min|, |max|, 容差)，衡量波动相对水位量级的大小；
 *   分母加容差避免恒水位或零水位时除零。
 * - nanBucket 按缺测比例分档：0 无缺测，≤0.2 少量，其余严重。
 * - spreadLabel 按极差分档：恒定 / 低波动 / 中波动 / 高波动。
 * - recommendations 与报告类型一一对应，给出下一步处置建议。
 */
object BlankStatsCalculator {

    private const val EPS = 1e-9

    fun from(report: BlankReport): BlankStats {
        if (report.sampleCount == 0) {
            return BlankStats.EMPTY
        }

        val total = report.sampleCount.toDouble()
        val finiteRatio = report.finiteCount / total
        val nanRatio = report.nanCount / total
        val magnitude = maxOf(abs(report.minLevel), abs(report.maxLevel), EPS)
        val spreadRatio = report.rangeM / magnitude

        val nanBucket = when {
            report.nanCount == 0 -> "无缺测"
            nanRatio <= 0.2 -> "少量缺测"
            else -> "严重缺测"
        }
        val spreadLabel = when {
            report.rangeM <= EPS -> "恒定"
            report.rangeM <= 1.0 -> "低波动"
            report.rangeM <= 3.0 -> "中波动"
            else -> "高波动"
        }

        val recommendations = recommendationsFor(report.kind)

        val diagnostics = ArrayList<String>()
        diagnostics.add("缺测比例 $nanRatio")
        diagnostics.add("有限比例 $finiteRatio")
        diagnostics.add("相对极差 $spreadRatio")
        diagnostics.add("归一水位 ${report.normalized}")
        diagnostics.add(if (report.safeMode) "退化态保守展示" else "正常态")

        return BlankStats(
            finiteRatio = finiteRatio,
            nanRatio = nanRatio,
            spreadRatio = spreadRatio,
            isDegraded = report.safeMode,
            level = report.level,
            nanBucket = nanBucket,
            spreadLabel = spreadLabel,
            recommendations = recommendations,
            diagnostics = diagnostics
        )
    }

    /** 按退化类型给出处置建议；正常序列建议进入常规分析流程 */
    private fun recommendationsFor(kind: BlankKind): List<String> {
        return when (kind) {
            BlankKind.EMPTY -> listOf("补采水位样本后再分析", "检查数据源是否返回空序列")
            BlankKind.SINGLETON -> listOf("延长观测序列以估计周期", "单样本只展示当前水位")
            BlankKind.CONSTANT -> listOf("核对水位仪器是否卡住", "恒水位不参与周期振幅计算")
            BlankKind.ALL_NAN -> listOf("检查数据源缺测原因", "恢复有效观测前不渲染形态曲线")
            BlankKind.EXTREME_DROUGHT -> listOf("按枯水口径保守展示", "提示当前处于极旱区间")
            BlankKind.EXTREME_FLOOD -> listOf("按汛情口径保守展示", "提示当前处于极汛区间")
            BlankKind.NORMAL -> listOf("进入常规形态分析流程")
        }
    }
}
