package io.legado.app.core.host.wmarkpos

import io.legado.app.core.host.wmarkpos.PosSpec
import io.legado.app.core.host.wmarkpos.PosState
import io.legado.app.core.host.wmarkpos.WmarkposEvent
import io.legado.app.core.host.wmarkpos.WmarkposMark
import io.legado.app.core.host.wmarkpos.WmarkposStage
import io.legado.app.core.host.wmarkpos.WmarkposStats

/**
 * 落点状态机迁移器（纯 JVM 纯数据，可单测；不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 画布宽高为负、水印宽高 ≤ 0 进 Failed；负间距 / 负边距钳到 0 并计钳制。
 * - ② 行列按完整容纳口径推算，节拍为零或画布装不下一枚时行列记 0；除法前先判节拍非零。
 * - ③ 序号 0 起：col = index % cols，row = index / cols；x = col × pitchX，y = row × pitchY。
 * - ④ 旋转角按棋盘交替：(row + col) 偶为 0 度，奇为 45 度。
 * - ⑤ 安全区：左上角与右下角都须落在 [margin, canvas − margin] 之内，否则判出界。
 * - ⑥ 四态 Ready / Degraded（钳制或出界）/ Empty（未设布局）/ Failed（reason 空串表正常，无 null 兜底）。
 */
class WmarkposHost {

    private companion object {

        /** 未设值哨兵：用 -1 占位，避免可空字段兜底。 */
        const val UNKNOWN = -1

        /** 棋盘偶数格旋转角（度）。 */
        const val ROTATION_FLAT = 0

        /** 棋盘奇数格旋转角（度）。 */
        const val ROTATION_TILT = 45
    }

    /** 当前落点快照（不可变，外部只读）。 */
    var state: PosState = PosState(
        spec = PosSpec(0, 0, 0, 0, 0, 0, 0),
        index = 0,
        x = 0,
        y = 0,
        rotation = ROTATION_FLAT,
        insideSafe = false,
        lastEventMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WmarkposStage = WmarkposStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，无 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WmarkposMark = WmarkposMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WmarkposStats = WmarkposStats.Empty
        private set

    private var canvasW: Int = 0; private var canvasH: Int = 0
    private var tileW: Int = 0; private var tileH: Int = 0
    private var gapX: Int = 0; private var gapY: Int = 0
    private var margin: Int = 0
    private var layoutKnown: Boolean = false; private var degraded: Boolean = false
    private var cols: Int = 0; private var rows: Int = 0; private var total: Int = 0
    private var lastMs: Long = 0L

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: WmarkposEvent): PosState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WmarkposEvent.SetLayout -> onSetLayout(event, event.nowMs)
            is WmarkposEvent.Locate -> onLocate(event.index, event.nowMs)
            is WmarkposEvent.Reset -> onReset()
        }
    }

    private fun onSetLayout(event: WmarkposEvent.SetLayout, nowMs: Long): PosState {
        if (stage is WmarkposStage.Failed) {
            return reject()
        }
        if (event.canvasW < 0 || event.canvasH < 0) {
            fail("画布宽高为负：w=${event.canvasW} h=${event.canvasH}")
            return state
        }
        if (event.tileW <= 0 || event.tileH <= 0) {
            fail("水印尺寸非法：w=${event.tileW} h=${event.tileH}")
            return state
        }
        val clamped = event.gapX < 0 || event.gapY < 0 || event.safeMargin < 0
        canvasW = event.canvasW
        canvasH = event.canvasH
        tileW = event.tileW
        tileH = event.tileH
        gapX = if (event.gapX < 0) 0 else event.gapX
        gapY = if (event.gapY < 0) 0 else event.gapY
        margin = if (event.safeMargin < 0) 0 else event.safeMargin
        lastMs = nowMs
        val pitchX = tileW + gapX
        val pitchY = tileH + gapY
        cols = if (pitchX > 0 && canvasW >= tileW) (canvasW - tileW) / pitchX + 1 else 0
        rows = if (pitchY > 0 && canvasH >= tileH) (canvasH - tileH) / pitchY + 1 else 0
        total = cols * rows
        layoutKnown = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = WmarkposMark.CLAMPED
        } else {
            lastMark = WmarkposMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = if (degraded) WmarkposStage.Degraded else WmarkposStage.Ready
        return publish()
    }

    private fun onLocate(index: Int, nowMs: Long): PosState {
        if (stage is WmarkposStage.Failed) {
            return reject()
        }
        if (!layoutKnown) {
            return reject()
        }
        if (index < 0) {
            fail("定位序号为负：index=$index")
            return state
        }
        if (cols == 0 || index >= total) {
            return reject()
        }
        val col = index % cols
        val row = index / cols
        val pitchX = tileW + gapX
        val pitchY = tileH + gapY
        val x = col * pitchX
        val y = row * pitchY
        val rotation = if ((row + col) % 2 == 0) ROTATION_FLAT else ROTATION_TILT
        val inside = x >= margin &&
            y >= margin &&
            x + tileW <= canvasW - margin &&
            y + tileH <= canvasH - margin
        lastMs = nowMs
        when {
            !inside -> {
                stage = WmarkposStage.Degraded
                lastMark = WmarkposMark.OUTSIDE
                stats = stats.copy(outsideCount = stats.outsideCount + 1)
            }
            degraded -> {
                stage = WmarkposStage.Degraded
                lastMark = WmarkposMark.PLAIN
            }
            else -> {
                stage = WmarkposStage.Ready
                lastMark = WmarkposMark.PLAIN
            }
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        state = PosState(
            spec = PosSpec(canvasW, canvasH, tileW, tileH, gapX, gapY, margin),
            index = index,
            x = x,
            y = y,
            rotation = rotation,
            insideSafe = inside,
            lastEventMs = lastMs,
        )
        return state
    }

    private fun onReset(): PosState {
        canvasW = 0
        canvasH = 0
        tileW = 0
        tileH = 0
        gapX = 0
        gapY = 0
        margin = 0
        layoutKnown = false
        degraded = false
        cols = 0
        rows = 0
        total = 0
        lastMs = 0L
        reason = ""
        lastMark = WmarkposMark.PLAIN
        stage = WmarkposStage.Empty
        state = PosState(PosSpec(0, 0, 0, 0, 0, 0, 0), 0, 0, 0, ROTATION_FLAT, false, 0L)
        return publish()
    }

    private fun reject(): PosState {
        lastMark = WmarkposMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = WmarkposStage.Failed
        lastMark = WmarkposMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): PosState = state
}
