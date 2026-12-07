package io.legado.app.core.battleformation.order

/**
 * 行动序列队列：受理指令、冲突时先令为准、非法指令拒绝留痕（纯 JVM 状态机）。
 *
 * 〔口径与兜底〕
 * - 非法闸门：序号 ≤0、目标标识空白、时间戳为负 → 一律拒绝，记 [RejectKind.ILLEGAL]，
 *   不写入已生效序列；非法指令不参与冲突判定。
 * - 冲突口径：同一目标标识下，在先已生效指令的动作与新指令动作互斥
 *   （[OrderAction.conflictsWith]）→ 后令拒绝，记 [RejectKind.CONFLICT]，先令保留不动。
 *   为什么先令为准：战场指挥链中先下达的决心已经展开，后到的反向命令不得覆盖在先部署；
 *   后令若要改决心，应由上层重新走发令流程，不在本队列内就地反转。
 * - 留痕：每条指令（接受 / 拒绝）都进 [traces]，顺序即提交顺序；计数只增不减。
 * - 时间：指令时刻取 [OrderCommand.issuedAtMs]，本队列不读系统钟、不产随机数。
 */
class OrderQueue {

    private val accepted = mutableListOf<OrderCommand>()
    private val traces = mutableListOf<OrderTrace>()

    /** 已生效指令条数。 */
    var acceptedCount: Int = 0
        private set

    /** 非法输入被拒条数。 */
    var rejectedIllegalCount: Int = 0
        private set

    /** 先令冲突被拒条数。 */
    var rejectedConflictCount: Int = 0
        private set

    /**
     * 提交一条指令。
     *
     * @return 受理留痕；接受分支可取回动作，拒绝分支带类别与中文理由。
     */
    fun submit(command: OrderCommand): OrderTrace {
        val illegalReason = illegalReason(command)
        if (illegalReason != null) {
            val trace = OrderTrace.Rejected(
                seq = command.seq,
                targetId = command.targetId,
                atMs = command.issuedAtMs,
                kind = RejectKind.ILLEGAL,
                reason = illegalReason,
            )
            traces.add(trace)
            rejectedIllegalCount += 1
            return trace
        }
        val clash = accepted.firstOrNull {
            it.targetId == command.targetId && it.action.conflictsWith(command.action)
        }
        if (clash != null) {
            val trace = OrderTrace.Rejected(
                seq = command.seq,
                targetId = command.targetId,
                atMs = command.issuedAtMs,
                kind = RejectKind.CONFLICT,
                reason = "先令为准：与在先指令 seq=${clash.seq} 的动作互斥",
            )
            traces.add(trace)
            rejectedConflictCount += 1
            return trace
        }
        accepted.add(command)
        acceptedCount += 1
        val trace = OrderTrace.Accepted(
            seq = command.seq,
            targetId = command.targetId,
            atMs = command.issuedAtMs,
            action = command.action,
        )
        traces.add(trace)
        return trace
    }

    /** 非法输入闸门；合规返回 null。先判序号，再判目标，再判时间，逐项给理由。 */
    private fun illegalReason(command: OrderCommand): String? {
        if (command.seq <= 0) return "指令序号须为正整数"
        if (command.targetId.isBlank()) return "受令目标标识为空"
        if (command.issuedAtMs < 0) return "发令时间戳为负"
        return null
    }

    /** 某目标在先已生效指令；按提交顺序返回副本，不暴露内部可变表。 */
    fun acceptedFor(targetId: String): List<OrderCommand> =
        accepted.filter { it.targetId == targetId }

    /** 全部留痕（接受 + 拒绝），按提交顺序。 */
    fun traces(): List<OrderTrace> = traces.toList()

    /** 留痕总条数；与 accepted + 两类拒绝计数之和一致。 */
    fun traceCount(): Int = traces.size
}
