package io.legado.app.core.host.bookdetail.action

/**
 * 动作选择留痕单条记录（不可变）。
 *
 * 为什么留痕：详情页动作被挡回或误点时，可按时间序回放当时的可用性与原因码，
 * 排查不依赖界面日志。时间戳由入参注入，本件不读系统钟。
 *
 * @property kind 动作档位。
 * @property atMs 记录时刻（epoch ms，入参注入）。
 * @property enabled 当时是否可用。
 * @property reason 当时不可用原因码；可用时为 null。
 */
data class ActionTrace(
    val kind: ActionKind,
    val atMs: Long,
    val enabled: Boolean,
    val reason: ReasonCode?,
)

/**
 * 动作留痕记录器：内部可变累积，对外只发不可变快照。
 *
 * 适用条件：纯 JVM；不碰 IO / 文件 / 日志 / 随机；时刻一律由调用方传入。
 */
class ActionRecorder {

    private val traces = mutableListOf<ActionTrace>()

    /**
     * 记一条动作留痕。
     *
     * @param action 当时的动作可用性快照。
     * @param atMs 记录时刻（epoch ms）。
     * @return 已落账的不可变记录。
     */
    fun record(action: DetailAction, atMs: Long): ActionTrace {
        val trace = ActionTrace(
            kind = action.kind,
            atMs = atMs,
            enabled = action.enabled,
            reason = action.reason,
        )
        traces.add(trace)
        return trace
    }

    /** 当前留痕序列的不可变副本；后续记录器变化不影响本快照。 */
    fun snapshot(): List<ActionTrace> = traces.toList()

    /** 清空留痕；统计口径与记录器生命周期由宿主决定。 */
    fun clear() {
        traces.clear()
    }
}
