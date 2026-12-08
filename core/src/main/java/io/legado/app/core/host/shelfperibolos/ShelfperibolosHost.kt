package io.legado.app.core.host.shelfperibolos

import io.legado.app.core.host.shelfperibolos.PeribolosEvent
import io.legado.app.core.host.shelfperibolos.PeribolosMark
import io.legado.app.core.host.shelfperibolos.PeribolosStage
import io.legado.app.core.host.shelfperibolos.PeribolosState
import io.legado.app.core.host.shelfperibolos.ShelfperibolosStats
import kotlin.math.floor

/**
 * 外沿排布状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，规格钳制、
 * 列数与留白折算收口在本类，接线侧只能发事件不能就地改状态；不依赖系统时钟、不碰平台类型）。
 * 判据：① n=floor((W+g)/(s+g))，W<s 时 n=0；② 留白=余量/2；③ 占用=n×s+(n-1)×g；
 * ④ 规格越界钳制计 clamped；⑤ 零列 Pack 被拒；⑥ 四态 Ready/Degraded/Empty/Failed。
 */
class ShelfperibolosHost {

    private companion object {
        const val WIDTH_MIN = 0f
        const val WIDTH_MAX = 4096f
        const val SPINE_MIN = 1f
        const val SPINE_MAX = 400f
        const val GAP_MIN = 0f
        const val GAP_MAX = 200f
        const val MARGIN_MIN = 0f
        const val MARGIN_MAX = 200f
    }

    var state: PeribolosState = PeribolosState(0, 0f, 0f, 0f)
        private set

    var stage: PeribolosStage = PeribolosStage.Empty
        private set

    var reason: String? = null
        private set

    var lastMark: PeribolosMark = PeribolosMark.PLAIN
        private set

    var stats: ShelfperibolosStats = ShelfperibolosStats.Empty
        private set

    private var width: Float = 0f
    private var spine: Float = SPINE_MIN
    private var gap: Float = 0f
    private var margin: Float = 0f
    private var canvasSet: Boolean = false
    private var degraded: Boolean = false

    fun dispatch(event: PeribolosEvent): PeribolosState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PeribolosEvent.SetCanvas -> onSetCanvas(event.widthPx)
            is PeribolosEvent.SetSpine -> onSetSpine(event.spinePx)
            is PeribolosEvent.SetGap -> onSetGap(event.gapPx)
            is PeribolosEvent.SetMargin -> onSetMargin(event.marginPx)
            is PeribolosEvent.Pack -> onPack()
            is PeribolosEvent.Reset -> onReset()
        }
    }

    private fun onSetCanvas(raw: Float): PeribolosState {
        if (!applyClamp(raw, WIDTH_MIN, WIDTH_MAX, "屏宽") { width = it }) return state
        canvasSet = true
        afterAccept()
        return publish()
    }

    private fun onSetSpine(raw: Float): PeribolosState {
        if (!applyClamp(raw, SPINE_MIN, SPINE_MAX, "书脊宽") { spine = it }) return state
        afterAccept()
        return publish()
    }

    private fun onSetGap(raw: Float): PeribolosState {
        if (!applyClamp(raw, GAP_MIN, GAP_MAX, "列间距") { gap = it }) return state
        afterAccept()
        return publish()
    }

    private fun onSetMargin(raw: Float): PeribolosState {
        if (!applyClamp(raw, MARGIN_MIN, MARGIN_MAX, "外边距") { margin = it }) return state
        afterAccept()
        return publish()
    }

    private fun onPack(): PeribolosState {
        if (stage == PeribolosStage.Failed) return reject()
        if (!canvasSet) return reject()
        val columns = packColumns()
        if (columns == 0) {
            degraded = true
            return reject()
        }
        lastMark = PeribolosMark.PLAIN
        stats = stats.copy(packedCount = stats.packedCount + 1)
        afterAccept()
        return publish()
    }

    private fun onReset(): PeribolosState {
        width = 0f
        spine = SPINE_MIN
        gap = 0f
        margin = 0f
        canvasSet = false
        degraded = false
        reason = null
        stage = PeribolosStage.Empty
        lastMark = PeribolosMark.PLAIN
        return publish()
    }

    /** 列数：n=floor((W+g)/(s+g))（判据①）。 */
    private fun packColumns(): Int {
        if (width < spine) return 0
        val denom = spine + gap
        if (denom <= 0f) return 0
        return floor((width + gap) / denom).toInt().coerceAtLeast(0)
    }

    private fun occupiedOf(columns: Int): Float {
        val between = (columns - 1).coerceAtLeast(0).toFloat()
        return columns.toFloat() * spine + between * gap
    }

    /** 钳制并回写字段；非法输入落 Failed；返回是否可继续接受。 */
    private fun applyClamp(raw: Float, min: Float, max: Float, label: String, set: (Float) -> Unit): Boolean {
        if (stage == PeribolosStage.Failed) return false
        if (raw.isNaN() || raw.isInfinite()) {
            fail("$label 含非有限浮点值：$raw")
            return false
        }
        val clamped = raw < min || raw > max
        set(raw.coerceIn(min, max))
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) PeribolosMark.CLAMPED else PeribolosMark.PLAIN
        return true
    }

    private fun afterAccept() {
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
    }

    private fun refreshStage() {
        if (stage == PeribolosStage.Failed) return
        stage = when {
            !canvasSet -> PeribolosStage.Empty
            degraded -> PeribolosStage.Degraded
            else -> PeribolosStage.Ready
        }
    }

    private fun reject(): PeribolosState {
        lastMark = PeribolosMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = PeribolosStage.Failed
        lastMark = PeribolosMark.INVALID
    }

    private fun publish(): PeribolosState {
        val columns = if (canvasSet) packColumns() else 0
        val occupied = occupiedOf(columns)
        val leftover = (width - occupied).coerceAtLeast(0f)
        state = PeribolosState(columns, occupied, leftover / 2f, leftover)
        return state
    }
}
