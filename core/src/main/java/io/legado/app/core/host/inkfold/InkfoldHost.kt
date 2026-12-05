package io.legado.app.core.host.inkfold

import io.legado.app.core.host.inkfold.Fold
import io.legado.app.core.host.inkfold.InkfoldEvent
import io.legado.app.core.host.inkfold.InkfoldMark
import io.legado.app.core.host.inkfold.InkfoldStage
import io.legado.app.core.host.inkfold.InkfoldState
import io.legado.app.core.host.inkfold.InkfoldStats

/**
 * 墨褶状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，去重与积深规则
 * 收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① foldIndex 重复保留先到者，计 deduped。
 * - ② distanceMm 钳到 [0, 60] mm，越界计 clamped。
 * - ③ 单道暗度 = 0.6 × (1 − distanceMm/60)，整体 inkDepth 取均值，钳到 [0, 0.6]。
 * - ④ folds 为空时 inkDepth 恒 0，计 empty。
 * - ⑤ SetInkDepth 越界钳到 [0, 0.6]，计 clamped。
 * - ⑥ 四态 Ready / Degraded（有 deduped / clamped）/ Empty（无折痕）/ Failed。
 */
class InkfoldHost {

    private companion object {
        /** 距离下限 mm（判据②）。 */
        const val DIST_MIN = 0f

        /** 距离上限 mm（判据②）。 */
        const val DIST_MAX = 60f

        /** 单道暗度满值（判据③）。 */
        const val DEPTH_MAX = 0.6f

        /** 积深下限（判据③⑤）。 */
        const val DEPTH_MIN = 0f
    }

    /** 当前墨褶快照（不可变，外部只读）。 */
    var state: InkfoldState = InkfoldState(folds = emptyList(), inkDepth = 0f)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkfoldStage = InkfoldStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkfoldMark = InkfoldMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkfoldStats = InkfoldStats.Empty
        private set

    /** 当前归一折痕序列。 */
    private var folds: List<Fold> = emptyList()

    /** 当前积深。 */
    private var inkDepth: Float = 0f

    /** 降级置位：发生过 deduped / clamped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkfoldEvent): InkfoldState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkfoldEvent.DataReady -> onDataReady(event.folds)
            is InkfoldEvent.SetInkDepth -> onSetInkDepth(event.value)
            is InkfoldEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(rawFolds: List<Fold>): InkfoldState {
        if (stage == InkfoldStage.Failed) {
            return reject()
        }
        for (fold in rawFolds) {
            if (fold.distanceMm.isNaN() || fold.distanceMm.isInfinite()) {
                fail("折痕距离含非有限浮点值：$fold")
                return state
            }
        }

        var deduped = 0
        var clamped = 0
        val byIndex = LinkedHashMap<Int, Fold>()
        for (raw in rawFolds) {
            val distChanged = raw.distanceMm < DIST_MIN || raw.distanceMm > DIST_MAX
            val dist = raw.distanceMm.coerceIn(DIST_MIN, DIST_MAX)
            if (distChanged) {
                clamped += 1
            }
            val normalized = Fold(foldIndex = raw.foldIndex, distanceMm = dist)
            val existing = byIndex[raw.foldIndex]
            if (existing == null) {
                byIndex[raw.foldIndex] = normalized
            } else {
                deduped += 1
            }
        }

        folds = byIndex.values.toList()
        if (folds.isEmpty()) {
            inkDepth = 0f
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = InkfoldMark.EMPTY
            refreshStage()
            return publish()
        }

        var darknessSum = 0f
        for (fold in folds) {
            darknessSum += DEPTH_MAX * (1f - fold.distanceMm / DIST_MAX)
        }
        val rawMean = darknessSum / folds.size
        val meanClamped = rawMean < DEPTH_MIN || rawMean > DEPTH_MAX
        inkDepth = rawMean.coerceIn(DEPTH_MIN, DEPTH_MAX)
        if (meanClamped) {
            clamped += 1
        }

        if (deduped > 0) {
            degraded = true
            stats = stats.copy(dedupedCount = stats.dedupedCount + deduped)
        }
        if (clamped > 0) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + clamped)
        }
        lastMark = when {
            deduped > 0 -> InkfoldMark.DEDUPED
            clamped > 0 -> InkfoldMark.CLAMPED
            else -> InkfoldMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetInkDepth(rawValue: Float): InkfoldState {
        if (stage == InkfoldStage.Failed) {
            return reject()
        }
        if (rawValue.isNaN() || rawValue.isInfinite()) {
            fail("积深含非有限浮点值：$rawValue")
            return state
        }
        val clamped = rawValue < DEPTH_MIN || rawValue > DEPTH_MAX
        inkDepth = rawValue.coerceIn(DEPTH_MIN, DEPTH_MAX)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkfoldMark.CLAMPED
        } else {
            lastMark = InkfoldMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): InkfoldState {
        folds = emptyList()
        inkDepth = 0f
        degraded = false
        stage = InkfoldStage.Empty
        reason = null
        lastMark = InkfoldMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkfoldStage.Failed) {
            return
        }
        stage = when {
            folds.isEmpty() -> InkfoldStage.Empty
            degraded -> InkfoldStage.Degraded
            else -> InkfoldStage.Ready
        }
    }

    private fun reject(): InkfoldState {
        lastMark = InkfoldMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkfoldStage.Failed
        lastMark = InkfoldMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): InkfoldState {
        state = InkfoldState(folds = folds, inkDepth = inkDepth)
        return state
    }
}
