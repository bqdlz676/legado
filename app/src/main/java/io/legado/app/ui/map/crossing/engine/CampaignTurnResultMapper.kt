package io.legado.app.ui.map.crossing.engine

import io.legado.app.help.sim.CombatResolver
import io.legado.app.help.sim.FiredEvent
import io.legado.app.help.sim.MoveRecord
import io.legado.app.help.sim.TurnResult
import io.legado.app.help.sim.VictoryResult
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.EventEntry
import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * 活栈 → help/sim 桥接投影（GOTY-02-TURN-RESULT-MAPPER，纯 JVM 只读）。
 *
 * 职责：把活栈 [TurnSnapshot] 投影成 [TurnResult] 七字段结构，供 BGM 控制器
 * `BgmController.checkPhase` 的阶段判据消费；只做只读投影，不反向改活栈模型，
 * 不引 Android / Compose 类型。
 *
 * 取舍口径（基线快照无 moves / encounters 记录字段，见 CampaignModels.kt 快照定义）：
 * - 本回合行军 / 接触交战事实由调用方（单 9 接线层）按控制器内部 marchCells 与遭遇结算
 *   派生为 [CorpsView] 列表传入；快照本身不存这两份清单，桥接层不从事件文案反推。
 * - [moves] / [encounters] 内的占位记录只承担「列表非空」判据：位移双写当前坐标、
 *   伤亡置 0，不回填上一格位置与真实损耗（对齐回放页 dummyMove / dummyCombat 占位口径）。
 * - [highlights] / [notes] 快照无事实来源，置空表；[events] 由快照事件日志投影。
 */
object CampaignTurnResultMapper {

    /**
     * 投影一回合快照为 [TurnResult]。
     *
     * [snapshot] 为 null（开局未推进 / 空战役）时兜底：turn=0、各列表为空表、
     * victory=null，不抛异常；[movedCorps] / [clashedCorps] 缺省为空表，调用方未派生
     * 本回合事实时不得传 null 冒充空表。
     */
    fun toTurnResult(
        snapshot: TurnSnapshot?,
        movedCorps: List<CorpsView> = emptyList(),
        clashedCorps: List<CorpsView> = emptyList(),
    ): TurnResult {
        // 空快照兜底：判据按部署回合处理；列表不得为 null，BGM 侧直接调 isNotEmpty。
        val turn = snapshot?.turn ?: 0
        val events = snapshot?.events.orEmpty().map { it.toFiredEvent() }
        // 先落一个非空本地引用：胜方存在即证明快照非空，下方去掉多余安全调用，避免「非空接收者再 ?.」警告。
        val snapshotNonNull = snapshot
        val victory = if (snapshotNonNull != null && snapshotNonNull.winnerSide != null) {
            VictoryResult(
                winner = snapshotNonNull.winnerSide,
                // type 透传快照终局状态名；SimEngine 侧 type 仅作展示，胜败分流只认 winner。
                type = snapshotNonNull.status?.name ?: "ONGOING",
                description = "战役结束：胜方 ${snapshotNonNull.winnerSide}",
            )
        } else {
            null
        }
        return TurnResult(
            turn = turn,
            moves = movedCorps.map { it.toMoveRecord() },
            encounters = clashedCorps.map { it.toCombatResult() },
            highlights = emptyList(),
            events = events,
            notes = emptyList(),
            victory = victory,
        )
    }

    /** 行军占位记录：from/to 双写当前坐标；上一格位置属活栈控制器事实，桥接层不伪造。 */
    private fun CorpsView.toMoveRecord(): MoveRecord = MoveRecord(
        armyId = id,
        name = name,
        side = sideId,
        // 意图串对齐 SimEngine 小写意图域（advance / hold …）；占位记录不参与裁决。
        intent = intent?.name?.lowercase() ?: "hold",
        from = doubleArrayOf(lng, lat),
        to = doubleArrayOf(lng, lat),
        reason = "活栈行军占位",
        animation = "solid",
    )

    /** 交战占位记录：伤亡 0、loser / defender 留空；真实配对与损耗不在桥接层裁决。 */
    private fun CorpsView.toCombatResult(): CombatResolver.CombatResult = CombatResolver.CombatResult(
        winnerId = id,
        loserId = "",
        attackerId = id,
        defenderId = "",
        attackerLoss = 0,
        defenderLoss = 0,
        pos = doubleArrayOf(lng, lat),
    )

    /** 事件日志投影：归属名作 action，目标方快照未透出置 null，可读文案入 reason。 */
    private fun EventEntry.toFiredEvent(): FiredEvent = FiredEvent(
        action = attribution.name,
        target = null,
        reason = text,
    )
}
