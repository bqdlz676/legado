package io.legado.app.core.lock.gesture.state

/**
 * 应用锁状态机（W625 · 纯 JVM 纯函数转移表）。
 *
 * 〔职责边界·冻结〕本件只裁决「当前态 + 事件 → 下一态」：不读时钟、不记连败计数
 * （连败归 throttle 包）、不触发界面动作；冷却时长由接线层按 throttle 结论喂事件。
 *
 * 〔合法转移表·冻结〕
 * - LOCKED --BEGIN_VERIFY--> VERIFYING
 * - VERIFYING --VERIFY_OK--> UNLOCKED
 * - VERIFYING --VERIFY_FAIL--> COOLDOWN（连败达阈值；未达阈值的失败留在 VERIFYING
 *   由接线层按 throttle 结论处理，本表只收冷却转移）
 * - COOLDOWN --COOLDOWN_END--> VERIFYING（冷却结束必须回到核验中，不直接放行）
 * - UNLOCKED --RELOCK--> LOCKED
 * 其余组合一律非法：不改态、留原因。
 * 〔为何冷却结束回 VERIFYING 而非 UNLOCKED〕冷却只是解除尝试限制，身份仍未核验
 * 通过；直接放行等于绕过核验，故必须先回到核验中再走一次完整验证。
 */
object LockMachine {

    /** 合法转移表：键为「当前态 → 事件」，值为目标态。 */
    private val TRANSITIONS: Map<Pair<LockFace, LockEvent>, LockFace> = mapOf(
        (LockFace.LOCKED to LockEvent.BEGIN_VERIFY) to LockFace.VERIFYING,
        (LockFace.VERIFYING to LockEvent.VERIFY_OK) to LockFace.UNLOCKED,
        (LockFace.VERIFYING to LockEvent.VERIFY_FAIL) to LockFace.COOLDOWN,
        (LockFace.COOLDOWN to LockEvent.COOLDOWN_END) to LockFace.VERIFYING,
        (LockFace.UNLOCKED to LockEvent.RELOCK) to LockFace.LOCKED,
    )

    /**
     * 裁决一次迁移。
     *
     * @param current 当前锁态
     * @param event 迁移事件
     * @return 合法落 Transitioned；非法落 Rejected 且 current 保持不变
     */
    fun transit(current: LockFace, event: LockEvent): LockStateResult {
        val target = TRANSITIONS[current to event]
        return if (target != null) {
            LockStateResult.Transitioned(
                from = current,
                to = target,
                reason = "合法转移：${current.name} --${event.name}--> ${target.name}",
            )
        } else {
            LockStateResult.Rejected(
                current = current,
                reason = "非法转移：${current.name} 不接受事件 ${event.name}，状态保持不变",
            )
        }
    }

    /** 是否为合法转移（供接线层预检，不改态）。 */
    fun canTransit(current: LockFace, event: LockEvent): Boolean =
        (current to event) in TRANSITIONS
}
