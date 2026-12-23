package io.legado.app.core.battle.sim.turn

/**
 * 回合调度器（纯函数：不读时钟、不随机、不碰平台类型）。
 *
 * 口径：行动序速度降序，同速按名称典序升序；回合号达上限走 [TurnPlan.LimitReached]；
 * 回合号 / 上限 / 空白标识 / 负速度 / 重复标识等非法输入走 [TurnPlan.Blocked]，附中文理由，不抛异常。
 */
object TurnScheduler {

    /**
     * 排定一回合行动序。
     *
     * @param round 当前回合号；≥0
     * @param maxRounds 回合上限；≥1
     * @param acts 参战行动方；空表走阻断（空回合汇总口径归 round 包）
     * @param nowMs 时间戳入参：本件不读系统时钟，留痕时刻由上层携带
     */
    fun plan(
        round: Int,
        maxRounds: Int,
        acts: List<TurnPlan.ActTicket>,
        nowMs: Long,
    ): TurnPlan {
        val notes = mutableListOf<TurnNote>()

        // 闸门一：回合号与上限先校验；任一非法直接阻断，不继续拆解行动方。
        if (!TurnRules.isValidRound(round)) {
            notes += TurnNote.InvalidRound
            return TurnPlan.Blocked("回合号为负（$round），快照数据异常", notes, nowMs)
        }
        if (!TurnRules.isValidMaxRounds(maxRounds)) {
            notes += TurnNote.InvalidMaxRounds
            return TurnPlan.Blocked("回合上限非法（$maxRounds），快照数据异常", notes, nowMs)
        }
        if (acts.isEmpty()) {
            notes += TurnNote.EmptyActors
            return TurnPlan.Blocked("参战行动方列表为空，无法排定行动序", notes, nowMs)
        }

        // 闸门二：逐行动方字段校验；空白 / 负速度 / 重复标识各留对应痕，命中即阻断。
        val seen = mutableSetOf<String>()
        for (act in acts) {
            if (act.actorId.isBlank()) {
                notes += TurnNote.BlankActorId
                return TurnPlan.Blocked("行动方标识为空白，记录无法归属", notes, nowMs)
            }
            if (act.actorName.isBlank()) {
                notes += TurnNote.BlankActorName
                return TurnPlan.Blocked("行动方「${act.actorId}」名称为空白，无法典序定序", notes, nowMs)
            }
            if (act.speed < TurnRules.MIN_SPEED) {
                notes += TurnNote.NegativeSpeed
                return TurnPlan.Blocked(
                    "行动方「${act.actorName}」速度为负（${act.speed}），数据异常",
                    notes,
                    nowMs,
                )
            }
            if (!seen.add(act.actorId)) {
                notes += TurnNote.DuplicateActorId
                return TurnPlan.Blocked("行动方标识「${act.actorId}」重复登记，数据异常", notes, nowMs)
            }
        }

        // 闸门三：触上限先于排序记账——末回合不再排新行动序。
        if (TurnRules.reachedLimit(round, maxRounds)) {
            notes += TurnNote.RoundLimitReached
            return TurnPlan.LimitReached(round, maxRounds, notes, nowMs)
        }

        // 排序：速度降序，同速典序升序；存在同速组才记 TieBrokenByName，避免无平局也留痕。
        val ordered = TurnRules.order(acts)
        notes += TurnNote.OrderedBySpeed
        val tieGroupSizes = ordered.groupBy { it.speed }.values.map { it.size }
        val hasTie = tieGroupSizes.any { it > 1 }
        if (hasTie) notes += TurnNote.TieBrokenByName

        val out = ordered.mapIndexed { index, act ->
            TurnPlan.OrderedAct(
                position = index,
                actorId = act.actorId,
                actorName = act.actorName,
                factionId = act.factionId,
                speed = act.speed,
                // 同速组内的行动方都标 tieBroken：其先后来自典序而非速度差。
                tieBroken = hasTie && ordered.count { it.speed == act.speed } > 1,
            )
        }
        return TurnPlan.Scheduled(round, out, notes, nowMs)
    }
}
