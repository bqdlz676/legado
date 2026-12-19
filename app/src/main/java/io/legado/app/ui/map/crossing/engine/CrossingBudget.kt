package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * 活栈回合对象预算核算（纯 JVM，GOTY 单 14 / MAP-EXIST-01 性能上限口径）。
 *
 * 为什么需要模型层核算：沙盘域 [sandbox.SandboxScene] 在模型层就把势力 / 光柱 / 粒子 / 河流 /
 * draw call 配额算清，渲染层只取结论、不在绘制时临时砍对象；活栈此前只有回合耗时 bench，
 * 缺一份「本回合在板对象 / 条目数」的可断言预算。本对象对齐同一口径：输入一回合不可变
 * [TurnSnapshot]，只如实计数与对照阈值，不改数据、不截断、不降配；超限由调用方（壳层 / 测试）
 * 决定如何降级，核算器不替渲染层做取舍。
 *
 * 边界：快照为空 / 退化（无军、无事件、空路线）时各计数为 0，不抛异常；本对象不读控制器内部、
 * 不持有 Compose 状态，入参出参均为不可变数据，便于表驱动单测逐例核对。
 */
object CrossingBudget {

    // ─────────────────────────── 预算阈值（与沙盘 MAP-EXIST-01 同精神）───────────────────────────

    /**
     * 同屏在板棋子（corps）上限：12。
     *
     * 依据：MAP-EXIST-01 势力多边形 ≤12（SandboxConfig.MAX_POWER_SECTORS）；一支军在画布上
     * 占一个营寨 + 暖金光晕渲染槽位，与一片势力色块属同一类「并发在板图元」，故沿用 12 的槽位上限。
     * 超过该数不代表渲染必崩，而是提示并发图元已顶到沙盘配额的同精神红线，需壳层按序降级。
     */
    const val MAX_CORPS: Int = 12

    /**
     * 行军路线 / 箭头条目上限：12。
     *
     * 依据：一条本回合规划路线对应一支有行动的军，箭头条目与棋子共享同一在板槽位（每条路线一条
     * 折线 / 箭头图元），故与 [MAX_CORPS] 同限；未行动（空路线）的军不占条目，不计入本项。
     */
    const val MAX_ROUTE_ENTRIES: Int = 12

    /**
     * 事件日志条目上限：96。
     *
     * 依据：MAP-EXIST-01 光柱粒子 ≤96（SandboxConfig.MAX_PILLAR_PARTICLES）同为「可滚动条目」
     * 而非并发画布图元；事件是日志面板的行，不直接占用渲染 pass，故取 96 作为对抗坏数据的宽松上限。
     * 控制器日志本就按 LOG_TAIL 截断尾部，本阈值只兜住快照里反常的条目规模，不在此处再截断。
     */
    const val MAX_EVENT_ENTRIES: Int = 96

    /** 类别稳定标签键：在板棋子类；核算与上报投影共用本处单一来源，不另写字面量。 */
    const val LABEL_CORPS: String = "corps"

    /** 类别稳定标签键：行军路线 / 箭头条目类。 */
    const val LABEL_ROUTES: String = "routes"

    /** 类别稳定标签键：事件日志条目类。 */
    const val LABEL_EVENTS: String = "events"

    /** 单类预算核算结论：[counted] 为实数，[limit] 为阈值；[over] 仅如实判定，不回写数据。 */
    data class BudgetCategory(
        val label: String,
        val counted: Int,
        val limit: Int,
    ) {
        val over: Boolean get() = counted > limit
    }

    /**
     * 一回合预算报告：三类计数 + 是否任一超限；[routePointCount] 为全部路线折点总数（几何信息量，
     * 仅供参考，不单独设红线）。报告不复制快照内容，只持有计数与阈值。
     */
    data class CrossingBudgetReport(
        val turn: Int,
        val corpsCount: Int,
        val eventCount: Int,
        val routeEntryCount: Int,
        val routePointCount: Int,
        val categories: List<BudgetCategory>,
    ) {
        private val corps: BudgetCategory get() = categories.first { it.label == LABEL_CORPS }
        private val routes: BudgetCategory get() = categories.first { it.label == LABEL_ROUTES }
        private val events: BudgetCategory get() = categories.first { it.label == LABEL_EVENTS }

        val overCorps: Boolean get() = corps.over
        val overRoutes: Boolean get() = routes.over
        val overEvents: Boolean get() = events.over

        /** 任一类超预算；空 / 退化快照恒为 false。 */
        val overAny: Boolean get() = overCorps || overRoutes || overEvents

        /** 超限类标签（供壳层降级提示 / 测试断言）；无超限为空表。 */
        val overLabels: List<String> = categories.filter { it.over }.map { it.label }
    }

    /**
     * 核算一回合快照的对象 / 条目预算。
     *
     * 纯计数：不修改 [snapshot] 及其列表；空列表安全计数为 0。阈值对照见 [MAX_CORPS] /
     * [MAX_ROUTE_ENTRIES] / [MAX_EVENT_ENTRIES] 的依据注释。
     */
    fun analyze(snapshot: TurnSnapshot): CrossingBudgetReport {
        val corps = snapshot.corps
        val events = snapshot.events
        val routed = corps.filter { it.route.isNotEmpty() }
        val routeEntryCount = routed.size
        val routePointCount = routed.sumOf { it.route.size }

        val categories = listOf(
            BudgetCategory(label = LABEL_CORPS, counted = corps.size, limit = MAX_CORPS),
            BudgetCategory(label = LABEL_ROUTES, counted = routeEntryCount, limit = MAX_ROUTE_ENTRIES),
            BudgetCategory(label = LABEL_EVENTS, counted = events.size, limit = MAX_EVENT_ENTRIES),
        )
        return CrossingBudgetReport(
            turn = snapshot.turn,
            corpsCount = corps.size,
            eventCount = events.size,
            routeEntryCount = routeEntryCount,
            routePointCount = routePointCount,
            categories = categories,
        )
    }
}
