package io.legado.app.core.reading.state.machine

/**
 * 转移结果：放行落新态 / 拒绝留原态。纯数据，不抛异常。
 */
sealed class TransitionResult {

    /** 合法转移且前置条件通过：落 [phase]，附本次留痕。 */
    data class Accepted(
        val phase: ReadPhase,
        val entry: TraceEntry,
    ) : TransitionResult()

    /** 非法转移或前置拒绝：状态不动，[reason] 为稳定拒绝原因。 */
    data class Rejected(
        val phase: ReadPhase,
        val reason: String,
    ) : TransitionResult()
}

/**
 * 阅读态状态机：只按转移表动，非法转移留拒绝原因、不改状态、不抛错。
 *
 * 〔转移表〕
 * - Loading → Scrolling / Exiting
 * - Scrolling → Selection / Menu / Exiting
 * - Selection → Menu / Scrolling / Translating / Exiting
 * - Menu → Selection / Scrolling / Exiting
 * - Translating → Selection / Scrolling / Exiting
 * - Exiting：终态，无向外转移
 *
 * 〔口径〕前置条件由 [PhaseGuard] 校验；每次放行写入 [PhaseTrace]；
 * 时刻 nowMs 与触发源 source 均由入参注入。
 */
class PhaseMachine(
    initial: ReadPhase = ReadPhase.Loading,
    traceCapacity: Int = DEFAULT_TRACE_CAPACITY,
) {
    private var phase: ReadPhase = initial
    private val trace = PhaseTrace(traceCapacity)

    /** 最近一次拒绝原因；放行后清空。 */
    var lastRejection: String? = null
        private set

    /** 当前态。 */
    fun current(): ReadPhase = phase

    /**
     * 申请转移到 [target]。
     * @return [TransitionResult.Accepted] 落新态；[TransitionResult.Rejected] 状态不动并附原因。
     */
    fun transition(
        target: ReadPhase,
        nowMs: Long,
        source: String,
        ctx: GuardContext = GuardContext.None,
    ): TransitionResult {
        if (!LEGAL[phase].orEmpty().contains(target)) {
            val reason = "illegal-transition:${phase.name}->${target.name}"
            lastRejection = reason
            return TransitionResult.Rejected(phase, reason)
        }

        val guardReason = PhaseGuard.canEnter(target, ctx)
        if (guardReason != null) {
            lastRejection = guardReason
            return TransitionResult.Rejected(phase, guardReason)
        }

        val from = phase
        phase = target
        trace.record(from, target, nowMs, source)
        lastRejection = null
        val entry = trace.last()!!
        return TransitionResult.Accepted(target, entry)
    }

    /** 转移留痕（最旧 → 最新）。 */
    fun history(): List<TraceEntry> = trace.entries()

    companion object {
        private const val DEFAULT_TRACE_CAPACITY = 16

        private val LEGAL: Map<ReadPhase, Set<ReadPhase>> = mapOf(
            ReadPhase.Loading to setOf(ReadPhase.Scrolling, ReadPhase.Exiting),
            ReadPhase.Scrolling to setOf(ReadPhase.Selection, ReadPhase.Menu, ReadPhase.Exiting),
            ReadPhase.Selection to setOf(
                ReadPhase.Menu,
                ReadPhase.Scrolling,
                ReadPhase.Translating,
                ReadPhase.Exiting,
            ),
            ReadPhase.Menu to setOf(ReadPhase.Selection, ReadPhase.Scrolling, ReadPhase.Exiting),
            ReadPhase.Translating to setOf(
                ReadPhase.Selection,
                ReadPhase.Scrolling,
                ReadPhase.Exiting,
            ),
            ReadPhase.Exiting to emptySet(),
        )
    }
}
