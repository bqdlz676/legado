package io.legado.app.core.host.readingxystus

import io.legado.app.core.host.readingxystus.ReadingxystusMark
import io.legado.app.core.host.readingxystus.ReadingxystusStage
import io.legado.app.core.host.readingxystus.ReadingxystusStats
import io.legado.app.core.host.readingxystus.XystusEvent
import io.legado.app.core.host.readingxystus.XystusSpec
import io.legado.app.core.host.readingxystus.XystusState

/**
 * 林荫廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，廊长 / 树数钳制与
 * 光秃判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① lengthMm 钳到 [800, 6000]，越界计 clamped。
 * - ② trees 钳到 [0, 20]，越界计 clamped。
 * - ③ calm = 廊长/6000×0.45 + 树数/20×0.55，取 min(1) 后钳到 [0,1]。
 * - ④ trees < 3 时 bare=true，计 bare（3 不判）。
 * - ⑤ 同廊长同树数重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped/bare）/ Empty（未设廊长）/ Failed。
 */
class ReadingxystusHost {

    private companion object {
        /** 廊长下限（判据①）。 */
        const val LENGTH_MIN = 800

        /** 廊长上限（判据①）。 */
        const val LENGTH_MAX = 6000

        /** 树数下限（判据②）。 */
        const val TREES_MIN = 0

        /** 树数上限（判据②）。 */
        const val TREES_MAX = 20

        /** 光秃阈值：树数严格小于此值判 bare（判据④）。 */
        const val BARE_BELOW = 3

        /** 廊长折合静气度权重（判据③）。 */
        const val WEIGHT_LENGTH = 0.45f

        /** 树数折合静气度权重（判据③）。 */
        const val WEIGHT_TREES = 0.55f

        /** 廊长折算满额（判据③）。 */
        const val LENGTH_DENOM = 6000f

        /** 树数折算满额（判据③）。 */
        const val TREES_DENOM = 20f
    }

    /** 当前林荫廊快照（不可变，外部只读）；未设廊长时规格为零值。 */
    var state: XystusState = XystusState(
        spec = XystusSpec(lengthMm = 0, trees = 0),
        calm = 0f,
        bare = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingxystusStage = ReadingxystusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingxystusMark = ReadingxystusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingxystusStats = ReadingxystusStats.Empty
        private set

    /** 当前廊长；null 表示未设廊长（Empty）。 */
    private var length: Int? = null

    /** 当前树数（判据②）。 */
    private var trees: Int = 0

    /** 是否已设过廊长；未设落 Empty（判据⑥）。 */
    private var lengthSet: Boolean = false

    /** 树数是否已设过；用于区分首次下发与同值幂等。 */
    private var treesSet: Boolean = false

    /** 降级置位：发生过 clamped / bare 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: XystusEvent): XystusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is XystusEvent.SetLength -> onSetLength(event.mm)
            is XystusEvent.SetTrees -> onSetTrees(event.n)
            is XystusEvent.Reset -> onReset()
        }
    }

    private fun onSetLength(raw: Int): XystusState {
        if (stage == ReadingxystusStage.Failed) {
            return reject()
        }
        val stored = length
        if (lengthSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingxystusMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < LENGTH_MIN || raw > LENGTH_MAX
        length = raw.coerceIn(LENGTH_MIN, LENGTH_MAX)
        lengthSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) ReadingxystusMark.CLAMPED else ReadingxystusMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTrees(raw: Int): XystusState {
        if (stage == ReadingxystusStage.Failed) {
            return reject()
        }
        if (!lengthSet) {
            return reject()
        }
        if (treesSet && raw == trees) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingxystusMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < TREES_MIN || raw > TREES_MAX
        trees = raw.coerceIn(TREES_MIN, TREES_MAX)
        treesSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (bareOf()) {
            degraded = true
            stats = stats.copy(bareCount = stats.bareCount + 1)
        }
        lastMark = when {
            bareOf() -> ReadingxystusMark.BARE
            clamped -> ReadingxystusMark.CLAMPED
            else -> ReadingxystusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): XystusState {
        length = null
        trees = 0
        lengthSet = false
        treesSet = false
        degraded = false
        reason = null
        stage = ReadingxystusStage.Empty
        lastMark = ReadingxystusMark.PLAIN
        return publish()
    }

    /** 静气度：廊长/6000×0.45 + 树数/20×0.55，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun calmOf(): Float {
        if (!lengthSet) {
            return 0f
        }
        val lengthPart = (length ?: 0).toFloat() / LENGTH_DENOM * WEIGHT_LENGTH
        val treesPart = trees.toFloat() / TREES_DENOM * WEIGHT_TREES
        val raw = minOf(1f, lengthPart + treesPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 光秃：树数已设且严格小于 3（判据④）。 */
    private fun bareOf(): Boolean = treesSet && trees < BARE_BELOW

    private fun refreshStage() {
        if (stage == ReadingxystusStage.Failed) {
            return
        }
        stage = when {
            !lengthSet -> ReadingxystusStage.Empty
            degraded -> ReadingxystusStage.Degraded
            else -> ReadingxystusStage.Ready
        }
    }

    private fun reject(): XystusState {
        lastMark = ReadingxystusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingxystusStage.Failed
        lastMark = ReadingxystusMark.INVALID
    }

    private fun publish(): XystusState {
        val spec = XystusSpec(lengthMm = length ?: 0, trees = trees)
        state = XystusState(spec = spec, calm = calmOf(), bare = bareOf())
        return state
    }
}
