package io.legado.app.core.host.inkverdigris2

import kotlin.math.min

/**
 * 铜绿墨 Host：用途为接收 [InkverdigrisEvent]，收口规格校验、派生量、阈值判定与四态迁移；
 * 适用条件：纯 JVM，无 android / androidx / 协程 / IO / 日志 / 时间 / 随机依赖。
 * 派生量只走 [derive] 一处，阈值只在 [dispatch] 一处判，when 分支覆盖 sealed 全部成员（判据⑥穷尽）。
 */
class InkverdigrisHost(initial: VerdigrisSpec) {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: VerdigrisState = VerdigrisState(
        spec = initial,
        patina = derive(initial),
        sealed = false,
        stage = stageAfterSet(initial),
    )
        private set

    /** 累计只读统计，不参与状态判定。 */
    var stats: InkverdigrisStats = InkverdigrisStats()
        private set

    /** 派生量唯一入口（判据③）：patina = min(1f, oxidationRatio*0.72f + saltRatio*0.22f)。 */
    private fun derive(spec: VerdigrisSpec): Float =
        min(1f, spec.oxidationRatio * 0.72f + spec.saltRatio * 0.22f)

    /** 复位默认规格：氧化比 0、盐析比 0。 */
    private fun resetSpec(): VerdigrisSpec = VerdigrisSpec(0f, 0f)

    /** 设参后的未封釉态：两项皆 0 为 Fresh，否则 Oxidizing。 */
    private fun stageAfterSet(spec: VerdigrisSpec): InkverdigrisStage =
        if (spec.oxidationRatio == 0f && spec.saltRatio == 0f) InkverdigrisStage.Fresh
        else InkverdigrisStage.Oxidizing

    /**
     * 分发事件；返回迁移后的状态。
     * 判据④：Seal 后 patina > 0.55f → sealed=true 且转入 Patina，否则 sealed=false 留在 Oxidizing。
     * 判据⑤：同参重复下发不改状态，幂等计数 +1。
     */
    fun dispatch(ev: InkverdigrisEvent): VerdigrisState {
        val next: VerdigrisState
        val idempotent: Boolean
        when (ev) {
            is InkverdigrisEvent.SetOxidation -> {
                val newSpec = VerdigrisSpec(ev.o, state.spec.saltRatio) // 判据①越界抛 IllegalArgumentException
                idempotent = newSpec == state.spec
                next = if (idempotent) state else {
                    VerdigrisState(newSpec, derive(newSpec), false, stageAfterSet(newSpec))
                }
            }
            is InkverdigrisEvent.SetSalt -> {
                val newSpec = VerdigrisSpec(state.spec.oxidationRatio, ev.s) // 判据②越界抛 IllegalArgumentException
                idempotent = newSpec == state.spec
                next = if (idempotent) state else {
                    VerdigrisState(newSpec, derive(newSpec), false, stageAfterSet(newSpec))
                }
            }
            is InkverdigrisEvent.Seal -> {
                idempotent = false
                val patina = derive(state.spec)
                // 判据④：阈值只在此一处判
                val sealed = patina > 0.55f
                val stage = if (sealed) InkverdigrisStage.Patina else InkverdigrisStage.Oxidizing
                next = VerdigrisState(state.spec, patina, sealed, stage)
            }
            is InkverdigrisEvent.Reset -> {
                idempotent = false
                val resetSpec = resetSpec()
                next = VerdigrisState(resetSpec, 0f, false, InkverdigrisStage.Reset)
            }
        }
        state = next
        stats = if (idempotent) stats.bumpEvent().bumpIdempotent() else stats.bumpEvent().bumpSuccess()
        return next
    }

    /** 只读快照。 */
    fun snapshot(): VerdigrisState = state
}
