package io.legado.app.core.host.readingpinacotheca2

/**
 * 画廊 Host：用途为接收 [ReadingpinacothecaEvent]，收口规格校验、挂画数钳制、阈值判定与四态迁移；
 * 适用条件：纯 JVM，无 android / androidx / 协程 / IO / 日志 / 时间 / 随机依赖。
 * 挂画数钳制只在 [dispatch] 一处做，when 分支覆盖 sealed 全部成员（判据⑥穷尽）。
 */
class ReadingpinacothecaHost(initial: PinacothecaSpec) {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: PinacothecaState = PinacothecaState(
        spec = initial,
        hung = 0,
        glow = initial.lightLevel,
        stage = ReadingpinacothecaStage.Bare,
    )
        private set

    /** 累计只读统计，不参与状态判定。 */
    var stats: ReadingpinacothecaStats = ReadingpinacothecaStats()
        private set

    /** 复位默认规格：展墙 4、照度 0。 */
    private fun resetSpec(): PinacothecaSpec = PinacothecaSpec(4, 0f)

    /** 按挂画数定态：0 为 Bare，挂满 wallCount 为 Full，其余 Hanging。 */
    private fun stageOf(spec: PinacothecaSpec, hung: Int): ReadingpinacothecaStage = when {
        hung <= 0 -> ReadingpinacothecaStage.Bare
        hung >= spec.wallCount -> ReadingpinacothecaStage.Full
        else -> ReadingpinacothecaStage.Hanging
    }

    /**
     * 分发事件；返回迁移后的状态。
     * 判据③：挂画数封顶 wallCount、落地 0。
     * 判据④：hung >= wallCount → Full。
     * 判据⑤：满墙再 Hang / 空墙再 Unhang / 同照度重复下发，不改状态，幂等计数 +1。
     */
    fun dispatch(ev: ReadingpinacothecaEvent): PinacothecaState {
        val next: PinacothecaState
        val idempotent: Boolean
        when (ev) {
            is ReadingpinacothecaEvent.Hang -> {
                val cap = state.spec.wallCount
                idempotent = state.hung >= cap // 判据⑤：满墙再挂幂等
                next = if (idempotent) state else {
                    val hung = minOf(cap, state.hung + 1) // 判据③封顶
                    PinacothecaState(state.spec, hung, state.glow, stageOf(state.spec, hung))
                }
            }
            is ReadingpinacothecaEvent.Unhang -> {
                idempotent = state.hung <= 0 // 判据⑤：空墙再摘幂等
                next = if (idempotent) state else {
                    val hung = maxOf(0, state.hung - 1) // 判据③落地
                    PinacothecaState(state.spec, hung, state.glow, stageOf(state.spec, hung))
                }
            }
            is ReadingpinacothecaEvent.SetLight -> {
                val newSpec = PinacothecaSpec(state.spec.wallCount, ev.l) // 判据②越界抛 IllegalArgumentException
                idempotent = newSpec == state.spec
                next = if (idempotent) state else {
                    PinacothecaState(newSpec, state.hung, newSpec.lightLevel, state.stage)
                }
            }
            is ReadingpinacothecaEvent.Reset -> {
                idempotent = false
                val resetSpec = resetSpec()
                next = PinacothecaState(resetSpec, 0, 0f, ReadingpinacothecaStage.Closed)
            }
        }
        state = next
        stats = if (idempotent) stats.bumpEvent().bumpIdempotent() else stats.bumpEvent().bumpSuccess()
        return next
    }

    /** 只读快照。 */
    fun snapshot(): PinacothecaState = state
}
