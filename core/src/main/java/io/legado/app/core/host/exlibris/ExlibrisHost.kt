package io.legado.app.core.host.exlibris

import io.legado.app.core.host.exlibris.ExlibrisEvent
import io.legado.app.core.host.exlibris.ExlibrisMark
import io.legado.app.core.host.exlibris.ExlibrisStage
import io.legado.app.core.host.exlibris.ExlibrisState
import io.legado.app.core.host.exlibris.ExlibrisStats
import io.legado.app.core.host.exlibris.PlateRect
import kotlin.math.min

/**
 * 贴附度量状态机迁移器（纯 JVM 整数几何，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 负尺寸判 Failed，拒入并保持 Failed 挡回后续事件。
 * - ② 票大过版心即需缩印；缩印比例取宽高方向最小整数百分比，钳到 [1,100]。
 * - ③ 票或版心任一尺寸为 0 判 Empty，不落框。
 * - ④ 票芯内边距钳到 [0,40] dp，越界计 clamped。
 * - ⑤ 边距 = 版心与贴附框之差的整数一半，左右 / 上下对称。
 * - ⑥ 四态 Ready / Degraded(缩印或钳制) / Empty / Failed。
 *
 * Host 不取系统时钟、不碰平台类型，除法前先判零。
 */
class ExlibrisHost {

    private companion object {
        /** 内边距下限 dp（判据④）。 */
        const val PADDING_MIN = 0

        /** 内边距上限 dp（判据④）。 */
        const val PADDING_MAX = 40

        /** 兜底内边距 dp。 */
        const val DEFAULT_PADDING = 8

        /** 缩印比例下限：至少保留一格，防除空除透。 */
        const val SCALE_MIN = 1

        /** 缩印比例上限：原值贴附。 */
        const val SCALE_MAX = 100
    }

    /** 当前贴附度量快照（不可变，外部只读）。 */
    var state: ExlibrisState = ExlibrisState(
        plate = PlateRect(0, 0),
        box = PlateRect(0, 0),
        frame = PlateRect(0, 0),
        marginX = 0,
        marginY = 0,
        padding = DEFAULT_PADDING,
        shrinkNeeded = false,
        scalePercent = SCALE_MAX,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ExlibrisStage = ExlibrisStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ExlibrisMark = ExlibrisMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ExlibrisStats = ExlibrisStats.Empty
        private set

    private var plateW = 0
    private var plateH = 0
    private var boxW = 0
    private var boxH = 0
    private var frameW = 0
    private var frameH = 0
    private var marginX = 0
    private var marginY = 0
    private var padding = DEFAULT_PADDING
    private var shrinkNeeded = false
    private var scalePercent = SCALE_MAX
    private var degraded = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ExlibrisEvent): ExlibrisState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ExlibrisEvent.Measure -> onMeasure(event.plateW, event.plateH, event.boxW, event.boxH)
            is ExlibrisEvent.SetPadding -> onSetPadding(event.v)
            is ExlibrisEvent.Reset -> onReset()
        }
    }

    private fun onMeasure(pW: Int, pH: Int, bW: Int, bH: Int): ExlibrisState {
        if (stage == ExlibrisStage.Failed) {
            return reject()
        }
        if (pW < 0 || pH < 0 || bW < 0 || bH < 0) {
            stage = ExlibrisStage.Failed
            degraded = false
            lastMark = ExlibrisMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return publish()
        }
        plateW = pW
        plateH = pH
        boxW = bW
        boxH = bH
        if (pW == 0 || pH == 0 || bW == 0 || bH == 0) {
            frameW = 0
            frameH = 0
            marginX = 0
            marginY = 0
            shrinkNeeded = false
            scalePercent = SCALE_MAX
            lastMark = ExlibrisMark.EMPTY
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            refreshStage()
            return publish()
        }
        val shrink = pW > bW || pH > bH
        scalePercent = if (shrink) {
            // 判零：pW、pH、bW、bH 均已 > 0，除方可安全。
            val sx = bW * SCALE_MAX / pW
            val sy = bH * SCALE_MAX / pH
            min(sx, sy).coerceIn(SCALE_MIN, SCALE_MAX)
        } else {
            SCALE_MAX
        }
        frameW = pW * scalePercent / SCALE_MAX
        frameH = pH * scalePercent / SCALE_MAX
        marginX = (bW - frameW) / 2
        marginY = (bH - frameH) / 2
        shrinkNeeded = shrink
        if (shrink) {
            degraded = true
            stats = stats.copy(shrunkCount = stats.shrunkCount + 1)
            lastMark = ExlibrisMark.SHRUNK
        } else {
            lastMark = ExlibrisMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPadding(v: Int): ExlibrisState {
        if (stage == ExlibrisStage.Failed) {
            return reject()
        }
        val clamped = v < PADDING_MIN || v > PADDING_MAX
        padding = v.coerceIn(PADDING_MIN, PADDING_MAX)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ExlibrisMark.CLAMPED
        } else {
            lastMark = ExlibrisMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ExlibrisState {
        plateW = 0
        plateH = 0
        boxW = 0
        boxH = 0
        frameW = 0
        frameH = 0
        marginX = 0
        marginY = 0
        padding = DEFAULT_PADDING
        shrinkNeeded = false
        scalePercent = SCALE_MAX
        degraded = false
        stage = ExlibrisStage.Empty
        lastMark = ExlibrisMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ExlibrisStage.Failed) {
            return
        }
        stage = when {
            plateW == 0 || plateH == 0 || boxW == 0 || boxH == 0 -> ExlibrisStage.Empty
            degraded -> ExlibrisStage.Degraded
            else -> ExlibrisStage.Ready
        }
    }

    private fun reject(): ExlibrisState {
        lastMark = ExlibrisMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): ExlibrisState {
        state = ExlibrisState(
            plate = PlateRect(plateW, plateH),
            box = PlateRect(boxW, boxH),
            frame = PlateRect(frameW, frameH),
            marginX = marginX,
            marginY = marginY,
            padding = padding,
            shrinkNeeded = shrinkNeeded,
            scalePercent = scalePercent,
        )
        return state
    }
}
