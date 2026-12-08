package io.legado.app.core.host.shelftympanum

import io.legado.app.core.host.shelftympanum.TympanumEvent
import io.legado.app.core.host.shelftympanum.TympanumMark
import io.legado.app.core.host.shelftympanum.TympanumStage
import io.legado.app.core.host.shelftympanum.TympanumState
import io.legado.app.core.host.shelftympanum.ShelftympanumStats

/**
 * 三角区占位状态机迁移器（纯 JVM，可单测；事件进、快照出；不依赖系统时钟、不碰平台类型）。
 * 判据：① 第 i 行=max(0,base-(rows-1-i)×step)；② 总占位=Σ各行；③ 顶端非空才 safe；
 * ④ 规格越界钳制；⑤ 行号越界被拒；⑥ 四态 Ready/Degraded/Empty/Failed。
 * 为什么这样做：逐行占位折算、越界钳制与顶端安全判定收口在本类，接线侧只能发事件
 * 不就地改状态，避免壳层各算一套；适用条件不读系统时钟、不碰平台类型。
 */
class ShelftympanumHost {

    private companion object {
        const val BASE_MIN = 1
        const val BASE_MAX = 64
        const val ROWS_MIN = 1
        const val ROWS_MAX = 12
        const val STEP_MIN = 0
        const val STEP_MAX = 8
    }

    var state: TympanumState = TympanumState(listOf(0), 0, 0, false)
        private set

    var stage: TympanumStage = TympanumStage.Empty
        private set

    var lastMark: TympanumMark = TympanumMark.PLAIN
        private set

    var stats: ShelftympanumStats = ShelftympanumStats.Empty
        private set

    private var base: Int = BASE_MIN
    private var rows: Int = ROWS_MIN
    private var step: Int = STEP_MIN
    private var baseSet: Boolean = false
    private var degraded: Boolean = false

    fun dispatch(event: TympanumEvent): TympanumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TympanumEvent.SetBase -> onSetBase(event.baseCount)
            is TympanumEvent.SetRows -> onSetRows(event.rows)
            is TympanumEvent.SetStep -> onSetStep(event.step)
            is TympanumEvent.ProbeRow -> onProbeRow(event.index)
            is TympanumEvent.Shape -> onShape()
            is TympanumEvent.Reset -> onReset()
        }
    }

    private fun onSetBase(raw: Int): TympanumState {
        applyClamp(raw, BASE_MIN, BASE_MAX) { base = it }
        baseSet = true
        afterAccept()
        return publish()
    }

    private fun onSetRows(raw: Int): TympanumState {
        applyClamp(raw, ROWS_MIN, ROWS_MAX) { rows = it }
        afterAccept()
        return publish()
    }

    private fun onSetStep(raw: Int): TympanumState {
        applyClamp(raw, STEP_MIN, STEP_MAX) { step = it }
        afterAccept()
        return publish()
    }

    private fun onProbeRow(index: Int): TympanumState {
        if (!baseSet || index < 0 || index >= rows) return reject()
        lastMark = TympanumMark.PLAIN
        afterAccept()
        return publish()
    }

    private fun onShape(): TympanumState {
        if (!baseSet) return reject()
        if (rowCountAt(0) == 0) degraded = true
        lastMark = TympanumMark.PLAIN
        stats = stats.copy(shapedCount = stats.shapedCount + 1)
        afterAccept()
        return publish()
    }

    private fun onReset(): TympanumState {
        base = BASE_MIN
        rows = ROWS_MIN
        step = STEP_MIN
        baseSet = false
        degraded = false
        stage = TympanumStage.Empty
        lastMark = TympanumMark.PLAIN
        return publish()
    }

    /** 第 i 行占位（判据①）。 */
    private fun rowCountAt(i: Int): Int = (base - (rows - 1 - i) * step).coerceAtLeast(0)

    private fun applyClamp(raw: Int, min: Int, max: Int, set: (Int) -> Unit) {
        val clamped = raw < min || raw > max
        set(raw.coerceIn(min, max))
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) TympanumMark.CLAMPED else TympanumMark.PLAIN
    }

    private fun afterAccept() {
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
    }

    private fun refreshStage() {
        if (stage == TympanumStage.Failed) return
        stage = when {
            !baseSet -> TympanumStage.Empty
            degraded -> TympanumStage.Degraded
            else -> TympanumStage.Ready
        }
    }

    private fun reject(): TympanumState {
        lastMark = TympanumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): TympanumState {
        if (!baseSet) {
            state = TympanumState(listOf(0), 0, 0, false)
            return state
        }
        val counts = ArrayList<Int>(rows)
        var total = 0
        for (i in 0 until rows) {
            val c = rowCountAt(i)
            counts.add(c)
            total += c
        }
        val top = counts.first()
        state = TympanumState(counts, total, top, top > 0)
        return state
    }
}
