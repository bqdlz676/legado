package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * 预算上报映射（纯 JVM 只读投影，P3-19 任务卡 19）。
 *
 * 职责：把 [CrossingBudget.analyze] 的核算结论（或直接把一回合 [TurnSnapshot]）投影成
 * 控制器上报位 / 壳层标记位可消费的上报视图。只做只读映射：不复制快照列表、不改入参、
 * 不持有 Compose 状态；预算报告是派生读数，不进存档 / 对比链（见卡片硬约束）。
 *
 * 分工边界：阈值与计数口径归 [CrossingBudget]，本对象不重判红线、不截断快照、不降配、
 * 不替渲染层做取舍；超限只出标记 / 标签，降级动作由壳层后续单决定。
 *
 * 标签文案口径：三类标签沿用核算器既有键名 `corps` / `routes` / `events`，本对象不另造
 * 文案别名；[BudgetReportView.overLabels] 直接取自核算结论，保证两处上报口径一致。
 */
object CrossingBudgetReporter {

    /** 在板棋子类标签（同屏 corps 数红线）；标签键单一来源见 [CrossingBudget.LABEL_CORPS]。 */
    const val LABEL_CORPS: String = CrossingBudget.LABEL_CORPS

    /** 行军路线 / 箭头条目类标签（routes 红线）；标签键单一来源见 [CrossingBudget.LABEL_ROUTES]。 */
    const val LABEL_ROUTES: String = CrossingBudget.LABEL_ROUTES

    /** 事件日志条目类标签（events 红线）；标签键单一来源见 [CrossingBudget.LABEL_EVENTS]。 */
    const val LABEL_EVENTS: String = CrossingBudget.LABEL_EVENTS

    /** 单类上报条目：[label] 为稳定标签键，[counted] 实数、[limit] 阈值，[over] 如实判定。 */
    data class BudgetCategoryView(
        val label: String,
        val counted: Int,
        val limit: Int,
        val over: Boolean,
    )

    /**
     * 一回合预算上报视图：[overAny] 任一类超限；[overLabels] 只含超限类标签（无超限为空表）。
     * 视图只持有计数与标签原语，不引用快照里的军 / 事件列表。
     */
    data class BudgetReportView(
        val turn: Int,
        val overAny: Boolean,
        val categories: List<BudgetCategoryView>,
    ) {
        /** 超限类标签；空 / 退化快照恒为空表。文案与核算器 [CrossingBudget.CrossingBudgetReport.overLabels] 同源。 */
        val overLabels: List<String> = categories.filter { it.over }.map { it.label }
    }

    /** 由一回合快照派生上报视图：内部先交 [CrossingBudget.analyze] 核算，再做只读投影。 */
    fun report(snapshot: TurnSnapshot): BudgetReportView =
        report(CrossingBudget.analyze(snapshot))

    /** 由既有核算结论派生上报视图；入参 [analysis] 不被修改，视图只取计数 / 标签原语。 */
    fun report(analysis: CrossingBudget.CrossingBudgetReport): BudgetReportView {
        val categories = analysis.categories.map { category ->
            BudgetCategoryView(
                label = category.label,
                counted = category.counted,
                limit = category.limit,
                over = category.over,
            )
        }
        return BudgetReportView(
            turn = analysis.turn,
            overAny = analysis.overAny,
            categories = categories,
        )
    }
}
