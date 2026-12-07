package io.legado.app.core.host.inkbilberry

import io.legado.app.core.host.inkbilberry.BlotSeed
import io.legado.app.core.host.inkbilberry.InkbilberryEvent
import io.legado.app.core.host.inkbilberry.InkbilberryMark
import io.legado.app.core.host.inkbilberry.InkbilberryStage
import io.legado.app.core.host.inkbilberry.InkbilberryState
import io.legado.app.core.host.inkbilberry.InkbilberryStats

/**
 * 扩散曲线迁移器（纯 JVM，可单测）：时间只认入参 nowMs，不读系统时钟。
 * 判据①非有限半径丢弃；②半径越界被钳且 max≥born；③ease-out 增长钳 [born,max]；
 * ④指数衰减低于地板记 0；⑤负时差丢弃不动快照；⑥Ready/Degraded/Empty/Failed 四态分流。
 */
class InkbilberryHost {

    /** 当前扩散快照（不可变，外部只读）。 */
    var state: InkbilberryState = InkbilberryState(
        seed = null,
        radius = 0f,
        decay = 0f,
        elapsedMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkbilberryStage = InkbilberryStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkbilberryMark = InkbilberryMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkbilberryStats = InkbilberryStats.Empty
        private set

    /** 是否出现过 rejected / clamped；一旦出现持续保持 Degraded。 */
    private var degradedSeen: Boolean = false

    /** 事件入口；事件总数无条件累计。 */
    fun dispatch(event: InkbilberryEvent): InkbilberryState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkbilberryEvent.Plant -> onPlant(event.startMs, event.bornRadius, event.maxRadius)
            is InkbilberryEvent.Grow -> onGrow(event.nowMs)
            is InkbilberryEvent.Reset -> onReset()
        }
    }

    private fun onPlant(startMs: Long, rawBorn: Float, rawMax: Float): InkbilberryState {
        // 判据①：非有限半径丢弃，不更新种子。
        if (!rawBorn.isFinite() || !rawMax.isFinite()) {
            lastMark = InkbilberryMark.REJECTED
            degradedSeen = true
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }
        // 判据②：半径钳到合法区间，钳后保证 max ≥ born。
        val bornClamped = rawBorn < RADIUS_MIN || rawBorn > RADIUS_MAX
        val maxClamped = rawMax < RADIUS_MIN || rawMax > RADIUS_MAX
        val born = rawBorn.coerceIn(RADIUS_MIN, RADIUS_MAX)
        val max = rawMax.coerceIn(RADIUS_MIN, RADIUS_MAX).let { if (it < born) born else it }
        val seed = BlotSeed(startMs = startMs, bornRadius = born, maxRadius = max)
        state = InkbilberryState(seed = seed, radius = born, decay = 1f, elapsedMs = 0L)
        lastMark = if (bornClamped || maxClamped) InkbilberryMark.CLAMPED else InkbilberryMark.PLAIN
        if (bornClamped || maxClamped) {
            degradedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        refreshStage()
        return state
    }

    private fun onGrow(nowMs: Long): InkbilberryState {
        val seed = state.seed
        // 未播种：拒绝推进，保持 Empty。
        if (seed == null) {
            lastMark = InkbilberryMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }
        val elapsed = nowMs - seed.startMs
        // 判据⑤：负时差丢弃，不动既有半径与衰减。
        if (elapsed < 0L) {
            lastMark = InkbilberryMark.REJECTED
            degradedSeen = true
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }
        // 判据③： ease-out 增长曲线，钳 [born, max]。
        val growth = 1.0 - Math.exp(-elapsed.toDouble() / TAU_MS)
        val rawRadius = seed.maxRadius * growth.toFloat()
        val radius = rawRadius.coerceIn(seed.bornRadius, seed.maxRadius)
        // 判据④：指数衰减，低于地板值记 0。
        val rawDecay = Math.exp(-elapsed.toDouble() / DECAY_MS).toFloat()
        val decay = if (rawDecay < DECAY_FLOOR) 0f else rawDecay.coerceIn(0f, 1f)
        state = state.copy(radius = radius, decay = decay, elapsedMs = elapsed)
        lastMark = InkbilberryMark.PLAIN
        stats = stats.copy(grownCount = stats.grownCount + 1)
        refreshStage()
        return state
    }

    private fun onReset(): InkbilberryState {
        state = InkbilberryState(seed = null, radius = 0f, decay = 0f, elapsedMs = 0L)
        lastMark = InkbilberryMark.CLEARED
        refreshStage()
        return state
    }

    /** 按播种状态与降级标记落四态；统计累计值不在复位时清零。 */
    private fun refreshStage() {
        stage = when {
            degradedSeen -> InkbilberryStage.Degraded
            state.seed == null -> InkbilberryStage.Empty
            else -> InkbilberryStage.Ready
        }
    }

    companion object {
        /** 判据②：半径合法区间（单位：相对像素）。 */
        const val RADIUS_MIN: Float = 0f
        const val RADIUS_MAX: Float = 200f

        /** 判据③：增长时间常数（毫秒），越大扩散越缓。 */
        const val TAU_MS: Double = 400.0

        /** 判据④：衰减时间常数（毫秒）与衰减地板值。 */
        const val DECAY_MS: Double = 1200.0
        const val DECAY_FLOOR: Float = 1e-4f
    }
}
