package io.legado.app.core.host.shelfmetoche

import io.legado.app.core.host.shelfmetoche.MetocheEvent
import io.legado.app.core.host.shelfmetoche.MetocheMark
import io.legado.app.core.host.shelfmetoche.MetocheStage
import io.legado.app.core.host.shelfmetoche.MetocheState
import io.legado.app.core.host.shelfmetoche.ShelfmetocheStats
import kotlin.math.abs

/**
 * 层间对齐状态机迁移器（纯 JVM，可单测；为什么这样做：首末错位、修正量与容差判定收口在本类，
 * 接线侧只发层位序列不就地拼对齐规则，避免同一对层在壳层各算一套；适用条件：不依赖系统时钟、不碰平台类型）。
 * 判据：① 首列错位=lower.first-upper.first；② 末列错位=lower.last-upper.last；
 * ③ 修正量=(首+末)/2；④ 首末错位均在容差内判对齐；⑤ 空层 / 错长被拒；⑥ 四态。
 */
class ShelfmetocheHost {

    private companion object {
        const val TOL_MIN = 0f
        const val TOL_MAX = 400f
    }

    var state: MetocheState = MetocheState(0f, 0f, 0f, true, 0, 0)
        private set

    var stage: MetocheStage = MetocheStage.Empty
        private set

    var reason: String? = null
        private set

    var lastMark: MetocheMark = MetocheMark.PLAIN
        private set

    var stats: ShelfmetocheStats = ShelfmetocheStats.Empty
        private set

    private var tol: Float = 0f
    private var upper: List<Float>? = null
    private var lower: List<Float>? = null
    private var layersSet: Boolean = false
    private var degraded: Boolean = false

    fun dispatch(event: MetocheEvent): MetocheState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is MetocheEvent.SetTolerance -> onSetTolerance(event.tolerancePx)
            is MetocheEvent.SetUpper -> onSetUpper(event.positions)
            is MetocheEvent.SetLower -> onSetLower(event.positions)
            is MetocheEvent.Align -> onAlign()
            is MetocheEvent.Reset -> onReset()
        }
    }

    private fun onSetTolerance(raw: Float): MetocheState {
        if (stage == MetocheStage.Failed) return reject()
        if (raw.isNaN() || raw.isInfinite()) {
            fail("容差含非有限浮点值：$raw")
            return state
        }
        val clamped = raw < TOL_MIN || raw > TOL_MAX
        tol = raw.coerceIn(TOL_MIN, TOL_MAX)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = MetocheMark.PLAIN
        afterAccept()
        return publish()
    }

    private fun onSetUpper(positions: List<Float>): MetocheState {
        if (stage == MetocheStage.Failed) return reject()
        if (hasNonFinite(positions)) {
            fail("上层列位含非有限浮点值")
            return state
        }
        if (positions.isEmpty()) return reject()
        upper = positions
        layersSet = lower != null
        lastMark = MetocheMark.PLAIN
        afterAccept()
        return publish()
    }

    private fun onSetLower(positions: List<Float>): MetocheState {
        if (stage == MetocheStage.Failed) return reject()
        if (hasNonFinite(positions)) {
            fail("下层列位含非有限浮点值")
            return state
        }
        if (positions.isEmpty()) return reject()
        lower = positions
        layersSet = upper != null
        lastMark = MetocheMark.PLAIN
        afterAccept()
        return publish()
    }

    private fun onAlign(): MetocheState {
        if (stage == MetocheStage.Failed) return reject()
        val up = upper
        val lo = lower
        if (!layersSet || up == null || lo == null || up.size != lo.size) {
            stage = MetocheStage.Empty
            return reject()
        }
        val first = lo[0] - up[0]
        val last = lo[lo.size - 1] - up[up.size - 1]
        val correction = (first + last) / 2f
        val aligned = abs(first) <= tol && abs(last) <= tol
        if (aligned) {
            stats = stats.copy(alignedCount = stats.alignedCount + 1)
            lastMark = MetocheMark.PLAIN
        } else {
            degraded = true
            stats = stats.copy(misalignedCount = stats.misalignedCount + 1)
            lastMark = MetocheMark.MISALIGNED
        }
        state = MetocheState(first, last, correction, aligned, up.size, lo.size)
        afterAccept()
        return state
    }

    private fun onReset(): MetocheState {
        tol = 0f
        upper = null
        lower = null
        layersSet = false
        degraded = false
        reason = null
        stage = MetocheStage.Empty
        lastMark = MetocheMark.PLAIN
        return publish()
    }

    private fun hasNonFinite(list: List<Float>): Boolean {
        for (v in list) if (v.isNaN() || v.isInfinite()) return true
        return false
    }

    private fun afterAccept() {
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
    }

    private fun refreshStage() {
        if (stage == MetocheStage.Failed) return
        stage = when {
            !layersSet -> MetocheStage.Empty
            degraded -> MetocheStage.Degraded
            else -> MetocheStage.Ready
        }
    }

    private fun reject(): MetocheState {
        lastMark = MetocheMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = MetocheStage.Failed
        lastMark = MetocheMark.INVALID
    }

    private fun publish(): MetocheState {
        val up = upper
        val lo = lower
        if (up == null || lo == null) {
            state = MetocheState(0f, 0f, 0f, true, up?.size ?: 0, lo?.size ?: 0)
        }
        return state
    }
}
