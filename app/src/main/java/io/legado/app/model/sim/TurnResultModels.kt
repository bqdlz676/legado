package io.legado.app.model.sim

/**
 * 回放 / BGM 阶段判定消费的回合结果只读投影模型。
 *
 * 由旧 `help/sim` 推演引擎中抽出的纯数据契约（无引擎逻辑）；旧引擎与重复实现已删除，
 * 现役推演统一走 `ui/map/crossing/engine`。字段保持七字段 TurnResult 口径，避免回放/BGM 行为漂移。
 */

data class FiredEvent(val action: String, val target: String?, val reason: String)

data class MoveRecord(
    val armyId: String,
    val name: String,
    val side: String,
    val intent: String,
    val from: DoubleArray,
    val to: DoubleArray,
    val reason: String,
    val animation: String,
)

data class Highlight(val type: String, val pos: DoubleArray, val label: String)

data class VictoryResult(val winner: String, val type: String, val description: String)

data class CombatResult(
    val winnerId: String,
    val loserId: String,
    val attackerId: String,
    val defenderId: String,
    val attackerLoss: Int,
    val defenderLoss: Int,
    val pos: DoubleArray,
)

data class TurnResult(
    val turn: Int,
    val moves: List<MoveRecord>,
    val encounters: List<CombatResult>,
    val highlights: List<Highlight>,
    val events: List<FiredEvent>,
    val notes: List<String>,
    val victory: VictoryResult?,
)
