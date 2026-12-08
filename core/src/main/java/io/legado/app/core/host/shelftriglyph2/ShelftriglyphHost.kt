package io.legado.app.core.host.shelftriglyph2

/**
 * 三联槽 Host：用途为接收 [ShelftriglyphEvent]，收口规格校验、派生量、阈值判定与四态迁移；
 * 适用条件：纯 JVM，无 android / androidx / 协程 / IO / 日志 / 时间 / 随机依赖。
 * 派生量只走 [derive] 一处，阈值只在 [dispatch] 一处判，when 分支覆盖 sealed 全部成员（判据⑥穷尽）。
 */
class ShelftriglyphHost(initial: TriglyphSpec) {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: TriglyphState = TriglyphState(
        spec = initial,
        carved = derive(initial, initial.glyphCount),
        glyphs = initial.glyphCount,
        stage = if (initial.grooveDepth > 0f) ShelftriglyphStage.Grooved else ShelftriglyphStage.Blank,
    )
        private set

    /** 累计只读统计，不参与状态判定。 */
    var stats: ShelftriglyphStats = ShelftriglyphStats()
        private set

    /** 派生量唯一入口（判据③）：carved = min(1f, grooveDepth*0.7f + glyphs*0.025f)。 */
    private fun derive(spec: TriglyphSpec, glyphs: Int): Float =
        minOf(1f, spec.grooveDepth * 0.7f + glyphs * 0.025f)

    /** 复位默认规格：槽深 0、刻符 1。 */
    private fun resetSpec(): TriglyphSpec = TriglyphSpec(0f, 1)

    /** 设参后的未雕刻态：槽深 > 0 为 Grooved，否则 Blank。 */
    private fun stageAfterSet(spec: TriglyphSpec): ShelftriglyphStage =
        if (spec.grooveDepth > 0f) ShelftriglyphStage.Grooved else ShelftriglyphStage.Blank

    /**
     * 分发事件；返回迁移后的状态。
     * 为什么事件收口在这一个分派：规格校验、派生量折算与阈值判定只此一处改内部快照，
     * 外部不就地改槽深刻符数，保证 Blank/Grooved/Carved/Reset 四态迁移与派生口径一致。
     * 判据④：Carve 后 carved > 0.65f → Carved，否则留在 Grooved。
     * 判据⑤：同参重复下发不改状态，幂等计数 +1。
     */
    fun dispatch(ev: ShelftriglyphEvent): TriglyphState {
        val next: TriglyphState
        val idempotent: Boolean
        when (ev) {
            is ShelftriglyphEvent.SetGroove -> {
                val newSpec = TriglyphSpec(ev.d, state.spec.glyphCount) // 判据①越界抛 IllegalArgumentException
                idempotent = newSpec == state.spec
                next = if (idempotent) state else {
                    val carved = derive(newSpec, state.glyphs)
                    TriglyphState(newSpec, carved, state.glyphs, stageAfterSet(newSpec))
                }
            }
            is ShelftriglyphEvent.SetGlyphs -> {
                val newSpec = TriglyphSpec(state.spec.grooveDepth, ev.n) // 判据②越界抛 IllegalArgumentException
                idempotent = newSpec == state.spec
                next = if (idempotent) state else {
                    val carved = derive(newSpec, ev.n)
                    TriglyphState(newSpec, carved, ev.n, stageAfterSet(newSpec))
                }
            }
            is ShelftriglyphEvent.Carve -> {
                idempotent = false
                val carved = derive(state.spec, state.glyphs)
                // 判据④：阈值只在此一处判
                val stage = if (carved > 0.65f) ShelftriglyphStage.Carved else ShelftriglyphStage.Grooved
                next = TriglyphState(state.spec, carved, state.glyphs, stage)
            }
            is ShelftriglyphEvent.Reset -> {
                idempotent = false
                val resetSpec = resetSpec()
                next = TriglyphState(resetSpec, 0f, 1, ShelftriglyphStage.Reset)
            }
        }
        state = next
        stats = if (idempotent) stats.bumpEvent().bumpIdempotent() else stats.bumpEvent().bumpSuccess()
        return next
    }

    /** 只读快照。 */
    fun snapshot(): TriglyphState = state
}
