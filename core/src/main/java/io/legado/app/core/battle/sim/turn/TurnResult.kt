package io.legado.app.core.battle.sim.turn

/**
 * 回合排程结果 sealed 分支：正常排程 [Scheduled] / 触上限 [LimitReached] / 输入非法 [Blocked]。
 * 为什么 sealed：出口三类互斥，上层 when 穷尽即可；非法输入走 [Blocked] 留理由，不抛运行时异常。
 */
sealed class TurnPlan {

    /**
     * 参战行动方：不可变纯数据。
     *
     * @param actorId 行动方标识；空白不进排程
     * @param actorName 可读名；同速时按本名字典序打破平局
     * @param factionId 所属阵营标识；仅用于回源归属，不参与排序
     * @param speed 行动速度；必须 ≥ [TurnRules.MIN_SPEED]
     */
    data class ActTicket(
        val actorId: String,
        val actorName: String,
        val factionId: String,
        val speed: Int,
    )

    /**
     * 排定后的行动位：position 从 0 起；tieBroken 标记本位置是否靠典序从同速组里定出。
     */
    data class OrderedAct(
        val position: Int,
        val actorId: String,
        val actorName: String,
        val factionId: String,
        val speed: Int,
        val tieBroken: Boolean,
    )

    /** 正常排程：acts 为定序行动位，notes 为规则留痕，nowMs 由调用方入参携带。 */
    data class Scheduled(
        val round: Int,
        val acts: List<OrderedAct>,
        val notes: List<TurnNote>,
        val nowMs: Long,
    ) : TurnPlan()

    /** 触上限：本回合不再排行动序；reason 写明上限口径。 */
    data class LimitReached(
        val round: Int,
        val maxRounds: Int,
        val notes: List<TurnNote>,
        val nowMs: Long,
    ) : TurnPlan()

    /** 阻断：字段越界 / 空白 / 重复；reason 为中文短句，不猜默认排程。 */
    data class Blocked(
        val reason: String,
        val notes: List<TurnNote>,
        val nowMs: Long,
    ) : TurnPlan()
}
