package io.legado.app.core.sourceauth.authstate

/**
 * 书源登录态状态机（纯计算对象，纯 JVM，可纯 JVM 单测）。
 *
 * 为什么归 core：当前态收到事件后能不能迁移、迁到哪一态，是给定边表后的纯规则判定；
 * 不接视图、不读时钟（裁决时刻由 nowMs 入参传入）、不打日志、不调随机数。
 *
 * 〔确定性口径〕
 * - 只认 [AuthEdge.ALLOWED] 内的边；表内无边即非法跳转，状态保持原样并出拒绝回执。
 * - 自环（事件后仍落回当前态）不在边表内，同样按非法跳转拒绝，避免「原地踏步」被记成一次有效迁移。
 * - 回执留痕包含前后态、事件与说明，便于回源核对是哪条流程撞上了拒绝边。
 */
object AuthStateMachine {

    /**
     * 主入口：当前态 + 事件 → 迁移结果（成功 / 非法跳转拒绝）。
     *
     * @param current 迁移前状态；入参不被修改
     * @param event 触发事件
     * @param nowMs 裁决时刻（毫秒），由接线层传入，本件不读系统钟
     */
    fun advance(current: AuthState, event: AuthEvent, nowMs: Long): AuthMachineResult {
        val target = AuthEdge.targetOf(current, event)
            ?: return AuthMachineResult.Rejected(
                reason = "状态 ${current} 不受理事件 ${event}：边表内无此迁移，拒绝跳转",
                from = current,
                event = event,
                trace = AuthTrace(
                    from = current,
                    event = event,
                    to = null,
                    note = "非法跳转已留痕，状态保持 ${current} 不变",
                    recordedAtMs = nowMs,
                ),
                recordedAtMs = nowMs,
            )

        return AuthMachineResult.Success(
            nextState = target,
            trace = AuthTrace(
                from = current,
                event = event,
                to = target,
                note = "合法迁移：${current} 经 ${event} 落到 ${target}",
                recordedAtMs = nowMs,
            ),
            recordedAtMs = nowMs,
        )
    }

    /**
     * 连续走一段事件序列；遇第一条非法跳转即停止，返回拒绝回执。
     *
     * 为什么遇到拒绝就停：登录态是串行上下文，前一步非法后后续事件都失去前提；
     * 继续模拟只会产出一连串无意义的假迁移，留痕口径会被污染。
     *
     * @param start 起始状态
     * @param events 事件序列，按入参顺序逐条裁决
     * @param nowMs 起始裁决时刻；同批各条依次顺延 1ms，保证留痕时刻可区分且仍由入参推导
     */
    fun replay(
        start: AuthState,
        events: List<AuthEvent>,
        nowMs: Long,
    ): AuthReplayResult {
        var current = start
        val traces = mutableListOf<AuthTrace>()
        events.forEachIndexed { index, event ->
            val result = advance(current, event, nowMs + index)
            when (result) {
                is AuthMachineResult.Success -> {
                    current = result.nextState
                    traces.add(result.trace)
                }
                is AuthMachineResult.Rejected -> {
                    return AuthReplayResult.Blocked(
                        state = current,
                        traces = traces.toList(),
                        rejected = result,
                        recordedAtMs = nowMs + index,
                    )
                }
            }
        }
        return AuthReplayResult.Complete(
            state = current,
            traces = traces.toList(),
            recordedAtMs = nowMs,
        )
    }
}
