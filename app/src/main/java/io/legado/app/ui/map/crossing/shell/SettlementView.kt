package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.AarNarrative
import io.legado.app.ui.map.crossing.engine.AarReport
import io.legado.app.ui.map.crossing.engine.AarScorer
import io.legado.app.ui.map.crossing.engine.MarkKind
import io.legado.app.ui.map.crossing.engine.TimelineMark
import io.legado.app.ui.map.crossing.engine.TimelineMarks
import io.legado.app.ui.map.crossing.engine.VictoryProgress
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import io.legado.app.ui.map.crossing.model.VictoryType

/**
 * P1-7 战后结算卡展示态映射（纯 JVM，不引 Compose / Android 类型）。
 *
 * 职责：把引擎层已有只读产物收成一份结算卡视图——评分器 [AarScorer] 的成绩单、叙述器
 * [AarNarrative] 的复盘短句、胜利进度投影 [VictoryProgress.ProgressProjection]、时间轴打点
 * [TimelineMarks]。本层只做排列与中文短标映射，不复算分数、不改引擎口径、不读时钟、不取随机；
 * 同一组输入两次映射逐字段相等。
 *
 * 边界兜底：
 * - 空快照链 / 单回合链 / 终局处于进行中：评分器已给 degraded 报告，本层原样透传并给出降级文案，
 *   不补假战绩、不编关键回合。
 * - 胜利进度投影缺失（null）：条件列空表、总进度 0、[SettlementView.projectionMissing] = true，
 *   由壳层出占位提示，不以「已完成」冒充。
 * - 条件百分比 / 总进度一律钳制在 0..100，越界事实不产生负值或超百。
 */
internal data class SettlementDimView(
    val label: String,
    val score: Int,
)

/** 胜利条件一行：复合条件的子条挂在 [children]（非复合条件为空表）。 */
internal data class SettlementConditionView(
    val label: String,
    val met: Boolean,
    val percent: Int,
    val detail: String,
    val children: List<SettlementConditionView>,
)

/** 时间轴一条打点：[isResult] 标记终局条目（false = 玩家手动覆盖台账条目）。 */
internal data class SettlementMarkView(
    val turn: Int,
    val label: String,
    val isResult: Boolean,
)

/**
 * 战后结算卡展示态。
 *
 * [report] 保留评分器原始成绩单（壳层摘要卡 [io.legado.app.ui.map.crossing.AarDigestCard] 直接消费，
 * 避免二次评分产生两份口径）；[total] / [stars] 是 [report] 的只读别名，不另存一份数。
 */
internal data class SettlementView(
    val report: AarReport,
    val headline: String,
    val statusLine: String,
    val starText: String,
    val dimensions: List<SettlementDimView>,
    val narrativeLines: List<String>,
    val conditions: List<SettlementConditionView>,
    val overallPercent: Int,
    val projectionMissing: Boolean,
    val marks: List<SettlementMarkView>,
    val degraded: Boolean,
) {
    val total: Int get() = report.total
    val stars: Int get() = report.stars
}

/**
 * 结算卡总装配：快照链 + 己方阵营 + 胜利进度投影 → [SettlementView]。
 *
 * 只读约定：不改快照链与投影对象；不写控制器；不读壳层状态。
 */
internal fun buildSettlementView(
    snapshots: List<TurnSnapshot>,
    ownSideId: String,
    projection: VictoryProgress.ProgressProjection?,
): SettlementView {
    val report = AarScorer.score(snapshots)
    val narrative = AarNarrative.narrate(snapshots, ownSideId)
    val dimensions = AarScorer.Dimension.values().map { dim ->
        SettlementDimView(label = dim.label, score = dimensionScore(dim, report))
    }
    val conditions = projection?.conditions?.map { it.toView() } ?: emptyList()
    val marks = TimelineMarks.fromSnapshots(snapshots).map { mark ->
        SettlementMarkView(
            turn = mark.turn,
            label = settlementMarkLabel(mark),
            isResult = mark.kind == MarkKind.RESULT,
        )
    }
    return SettlementView(
        report = report,
        headline = settlementHeadline(report.finalStatus),
        statusLine = settlementStatusLine(report),
        starText = settlementStarsText(report.stars),
        dimensions = dimensions,
        narrativeLines = narrative.lines,
        conditions = conditions,
        overallPercent = projection?.overallPercent?.coerceIn(0, 100) ?: 0,
        projectionMissing = projection == null,
        marks = marks,
        degraded = report.degraded,
    )
}

/** 四维分项分取值：按维度枚举穷举，评分离增加新维度时这里编译期就会拦下。 */
private fun dimensionScore(dim: AarScorer.Dimension, report: AarReport): Int = when (dim) {
    AarScorer.Dimension.GOAL -> report.goal
    AarScorer.Dimension.PRESERVATION -> report.preservation
    AarScorer.Dimension.TEMPO -> report.tempo
    AarScorer.Dimension.INTEL -> report.intel
}

/** 终局档位中文短标：与壳层既有 [BattleStatus] 文案口径一致（胜 / 败 / 平）。 */
internal fun settlementHeadline(status: BattleStatus?): String = when (status) {
    BattleStatus.VICTORY -> "胜"
    BattleStatus.DEFEAT -> "败"
    BattleStatus.DRAW -> "平"
    BattleStatus.ONGOING -> "未终局"
    null -> "未收束"
}

/**
 * 成绩单抬头一行：终局档位 / 胜方 / 快照回合数一律取自 [AarReport] 原值，不改写不四舍五入。
 * 无终局记录（空链）时只报事实，不替玩家补胜负。
 */
internal fun settlementStatusLine(report: AarReport): String {
    val status = report.finalStatus ?: return "无终局记录：快照链为空，复盘降级。"
    val winner = report.winnerSide?.takeIf { it.isNotBlank() } ?: "未定"
    return "终局 ${status.name}｜胜方 $winner｜快照 ${report.turnCount} 回合，末回合 ${report.finalTurn}"
}

/** 星级条：满分 5 星，实星 + 空星补齐；越界值钳制到 0..5，不抛不截字。 */
internal fun settlementStarsText(stars: Int): String {
    val n = stars.coerceIn(0, 5)
    return "★".repeat(n) + "☆".repeat(5 - n)
}

/**
 * 时间轴打点 → 结算卡行文案：终局条目把引擎枚举原名折成中文短标（「终局：胜」），
 * 台账条目沿用引擎已生成的掩码文案（未观测敌军的名称 / 意图不出现在文案里）。
 */
internal fun settlementMarkLabel(mark: TimelineMark): String = when (mark.kind) {
    MarkKind.RESULT -> "终局：${settlementHeadline(statusOf(mark.label))}"
    MarkKind.PIVOT -> mark.label
}

/** 胜利条件类型中文短标（结算卡条件列用；不改引擎 detail 原文）。 */
internal fun victoryTypeLabel(type: VictoryType): String = when (type) {
    VictoryType.ANNIHILATE -> "歼灭"
    VictoryType.CAPTURE -> "占领"
    VictoryType.DEFEND -> "坚守"
    VictoryType.ESCAPE -> "突围"
    VictoryType.REACH_POINT -> "抵达"
    VictoryType.ROUT -> "击溃"
    VictoryType.COMPOUND -> "复合"
}

private fun statusOf(name: String): BattleStatus? =
    BattleStatus.values().firstOrNull { it.name == name }

private fun VictoryProgress.ConditionProgress.toView(): SettlementConditionView = SettlementConditionView(
    label = victoryTypeLabel(type),
    met = met,
    percent = percent.coerceIn(0, 100),
    detail = detail,
    children = children?.map { it.toView() } ?: emptyList(),
)