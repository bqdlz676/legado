package io.legado.app.core.host.exlibpos

import io.legado.app.core.host.exlibpos.ExlibposEvent
import io.legado.app.core.host.exlibpos.ExlibposMark
import io.legado.app.core.host.exlibpos.ExlibposStage
import io.legado.app.core.host.exlibpos.ExlibposState
import io.legado.app.core.host.exlibpos.ExlibposStats
import io.legado.app.core.host.exlibpos.PosSlot

/**
 * 书脊票位状态机迁移器（纯 JVM 整数几何，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 书脊厚度或票高为 0 判 Empty；负尺寸判 Failed。
 * - ② 票位比例为千分比，钳到 [0,1000]；距上沿 = 厚度 × 比例 / 1000，除前已判零。
 * - ③ 票身纵段 [offsetTop, offsetTop+票高] 与文字区 [textTop, textBottom] 相交即撞区；
 *    两端恰好相贴不算相交（开区间判定）。
 * - ④ 撞区建议移入侧带；未撞区按比例分上沿 / 居中 / 下沿三档。
 * - ⑤ 四态 Ready / Degraded(撞区或钳制) / Empty / Failed。
 */
class ExlibposHost {

    private companion object {
        /** 比例下限（千分比，判据②）。 */
        const val RATIO_MIN = 0

        /** 比例上限（千分比，判据②）。 */
        const val RATIO_MAX = 1000

        /** 比例分母：千分比常量，非零。 */
        const val PER_MILLE = 1000

        /** 上沿档分界：比例 < 333 归 TOP。 */
        const val TOP_BOUND = 333

        /** 居中档分界：比例 < 667 归 MIDDLE，否则 BOTTOM。 */
        const val MID_BOUND = 667
    }

    /** 当前票位度量快照（不可变，外部只读）。 */
    var state: ExlibposState = ExlibposState(
        spineThickness = 0,
        ratioPerMille = RATIO_MIN,
        plateH = 0,
        textTop = 0,
        textBottom = 0,
        offsetTop = 0,
        conflict = false,
        suggestion = PosSlot.TOP,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ExlibposStage = ExlibposStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ExlibposMark = ExlibposMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ExlibposStats = ExlibposStats.Empty
        private set

    private var thickness = 0
    private var ratio = RATIO_MIN
    private var plateH = 0
    private var textTop = 0
    private var textBottom = 0
    private var offsetTop = 0
    private var conflict = false
    private var suggestion = PosSlot.TOP
    private var degraded = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ExlibposEvent): ExlibposState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ExlibposEvent.Place -> onPlace(
                event.spineThickness,
                event.ratioPerMille,
                event.plateH,
                event.textTop,
                event.textBottom,
            )
            is ExlibposEvent.Reset -> onReset()
        }
    }

    private fun onPlace(
        t: Int,
        rawRatio: Int,
        pH: Int,
        top: Int,
        bottom: Int,
    ): ExlibposState {
        if (stage == ExlibposStage.Failed) {
            return reject()
        }
        if (t < 0 || pH < 0 || top < 0 || bottom < 0) {
            stage = ExlibposStage.Failed
            degraded = false
            lastMark = ExlibposMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return publish()
        }
        thickness = t
        plateH = pH
        textTop = top
        textBottom = bottom
        if (t == 0 || pH == 0) {
            ratio = rawRatio.coerceIn(RATIO_MIN, RATIO_MAX)
            offsetTop = 0
            conflict = false
            suggestion = PosSlot.TOP
            lastMark = ExlibposMark.EMPTY
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            refreshStage()
            return publish()
        }
        val clamped = rawRatio < RATIO_MIN || rawRatio > RATIO_MAX
        ratio = rawRatio.coerceIn(RATIO_MIN, RATIO_MAX)
        offsetTop = t * ratio / PER_MILLE
        val plateBottom = offsetTop + pH
        conflict = offsetTop < bottom && plateBottom > top
        suggestion = when {
            conflict -> PosSlot.SIDEBAND
            ratio < TOP_BOUND -> PosSlot.TOP
            ratio < MID_BOUND -> PosSlot.MIDDLE
            else -> PosSlot.BOTTOM
        }
        degraded = conflict || clamped
        if (conflict) {
            stats = stats.copy(conflictCount = stats.conflictCount + 1)
        }
        if (clamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            conflict -> ExlibposMark.CONFLICT
            clamped -> ExlibposMark.CLAMPED
            else -> ExlibposMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ExlibposState {
        thickness = 0
        ratio = RATIO_MIN
        plateH = 0
        textTop = 0
        textBottom = 0
        offsetTop = 0
        conflict = false
        suggestion = PosSlot.TOP
        degraded = false
        stage = ExlibposStage.Empty
        lastMark = ExlibposMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ExlibposStage.Failed) {
            return
        }
        stage = when {
            thickness == 0 || plateH == 0 -> ExlibposStage.Empty
            degraded -> ExlibposStage.Degraded
            else -> ExlibposStage.Ready
        }
    }

    private fun reject(): ExlibposState {
        lastMark = ExlibposMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): ExlibposState {
        val snapshot = ExlibposState(
            spineThickness = thickness,
            ratioPerMille = ratio,
            plateH = plateH,
            textTop = textTop,
            textBottom = textBottom,
            offsetTop = offsetTop,
            conflict = conflict,
            suggestion = suggestion,
        )
        state = snapshot
        return snapshot
    }
}
