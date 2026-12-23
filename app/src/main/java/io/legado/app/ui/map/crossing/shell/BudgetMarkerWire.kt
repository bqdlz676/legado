package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.CrossingBudgetReporter
import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * P3-19 交叉点壳层预算标记位：预算上报视图 → 只读标记短句（纯 JVM，不引 Compose / Android 类型）。
 *
 * 为什么单独一层：阈值与计数口径归 [io.legado.app.ui.map.crossing.engine.CrossingBudget]，
 * 上报投影归 [CrossingBudgetReporter]，本层只把超限结论装配成壳层 HUD 可逐行渲染的短句；
 * 不回写控制器、不进存档 / 分支对比链，也不替渲染层决定是否降级。
 *
 * 显隐口径：未超限（含空 / 退化快照）返回 null——壳层静默、不占位、不显示「正常」一类安抚句；
 * 超限时才出一行克制短句，只列 [CrossingBudgetReporter.BudgetReportView.categories] 里
 * over == true 的类，标签沿用核算器既有键名 `corps` / `routes` / `events`，不另造文案别名；
 * 实数与阈值原样写出（`counted/limit`），不四舍五入、不换成形容刻度。本层不截断快照、不降配、
 * 不写判语。
 */
internal data class BudgetMarker(
    /** 给壳层逐行渲染的超限短句；仅在有超限类时非空。 */
    val line: String,
    /** 超限类标签，与上报视图 [CrossingBudgetReporter.BudgetReportView.overLabels] 同源一致。 */
    val overLabels: List<String>,
)

internal object BudgetMarkerWire {

    /** 短句前缀：克制提示，不展开成因、不给降级建议。 */
    private const val PREFIX: String = "预算超限："

    /** 条目分隔符：一行内并列各类计数，避免多类超限时句子粘连。 */
    private const val SEPARATOR: String = " · "

    /**
     * 由上报视图装配标记；[report] 只读，不被修改。
     *
     * @return 未超限（含空 / 退化快照）返回 null；超限时返回短句与超限标签表。
     */
    fun marker(report: CrossingBudgetReporter.BudgetReportView): BudgetMarker? {
        if (!report.overAny) return null
        // 顺序沿用上报视图 categories 的既有次序（corps → routes → events），不重排。
        val overCategories = report.categories.filter { it.over }
        val segments = overCategories.map { category ->
            // 实数与阈值原样拼接，不做取整或刻度化；标签原样用键名。
            "${category.label} ${category.counted}/${category.limit}"
        }
        return BudgetMarker(
            line = PREFIX + segments.joinToString(SEPARATOR),
            overLabels = report.overLabels,
        )
    }

    /** 由一回合快照派生标记：内部先交 [CrossingBudgetReporter.report] 投影，快照不被修改。 */
    fun marker(snapshot: TurnSnapshot): BudgetMarker? =
        marker(CrossingBudgetReporter.report(snapshot))
}
