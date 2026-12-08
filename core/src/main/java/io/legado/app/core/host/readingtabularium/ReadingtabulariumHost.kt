package io.legado.app.core.host.readingtabularium

import kotlin.math.min

/**
 * 阅读档案库状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柜列钳制、
 * 查档速率折算与积压判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cabinetColumnCount 钳到 [2, 40]，越界计 clamped。
 * - ② tagCount 钳到 [10, 4000]，越界计 clamped。
 * - ③ lookupRate = min(1, 柜列/40×0.3 + 检索牌/4000×0.7)，钳到 [0, 1]。
 * - ④ 检索牌 / 柜列 < 40 时 backlogged=true，计 backlogged。
 * - ⑤ 同柜列同检索牌幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / backlogged）/ Empty（未设柜列）/ Failed。
 */
class ReadingtabulariumHost {

    private companion object {
        /** 柜列下限（判据①）。 */
        const val COL_MIN = 2

        /** 柜列上限（判据①）。 */
        const val COL_MAX = 40

        /** 检索牌下限（判据②）。 */
        const val TAG_MIN = 10

        /** 检索牌上限（判据②）。 */
        const val TAG_MAX = 4000

        /** 柜列折算分母：满速率对应柜列 40（判据③）。 */
        const val COL_BASE = 40

        /** 检索牌折算分母：满速率对应检索牌 4000（判据③）。 */
        const val TAG_BASE = 4000

        /** 柜列权重（判据③）。 */
        const val COL_WEIGHT = 0.3f

        /** 检索牌权重（判据③）。 */
        const val TAG_WEIGHT = 0.7f

        /** 查档速率归一上限（判据③）。 */
        const val RATE_MAX = 1f

        /** 积压阈值：检索牌 / 柜列严格小于该值判积压（判据④）。 */
        const val BACKLOG_GATE = 40f
    }

    /** 当前档案库快照（不可变，外部只读）。 */
    var state: TabulariumState = TabulariumState(
        spec = TabulariumSpec(cabinetColumnCount = 0, tagCount = 0),
        lookupRate = 0f,
        backlogged = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingtabulariumStage = ReadingtabulariumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingtabulariumMark = ReadingtabulariumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingtabulariumStats = ReadingtabulariumStats.Empty
        private set

    /** 当前柜列数（已钳制）。 */
    private var cabinetColumnCount: Int = 0

    /** 当前检索牌数（已钳制）。 */
    private var tagCount: Int = 0

    /** 是否已设柜列数（判据⑥ Empty 口径）。 */
    private var columnsKnown: Boolean = false

    /** 是否已设检索牌数（空数据不误报积压的守卫）。 */
    private var tagsKnown: Boolean = false

    /** 当前积压标记（快照回读）。 */
    private var backlogged: Boolean = false

    /** 当前查档速率（快照回读）。 */
    private var lookupRate: Float = 0f

    /** 上一条原始柜列数；用于判据⑤幂等比对。 */
    private var rawColumns: Int? = null

    /** 上一条原始检索牌数；用于判据⑤幂等比对。 */
    private var rawTags: Int? = null

    /** 降级置位：发生过 clamped / backlogged 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一帧积压标记：边沿触发计数，false→true 才累计 backloggedCount。 */
    private var wasBacklogged: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingtabulariumEvent): TabulariumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingtabulariumEvent.SetColumns -> onSetColumns(event.n)
            is ReadingtabulariumEvent.SetTags -> onSetTags(event.t)
            ReadingtabulariumEvent.Reset -> onReset()
        }
    }

    private fun onSetColumns(n: Int): TabulariumState {
        if (stage == ReadingtabulariumStage.Failed) {
            return reject()
        }
        columnsKnown = true

        // 判据⑤：连续同柜列同检索牌幂等，早退不改状态，避免重复累加积压 / 钳制计数。
        val idempotent = rawColumns != null && rawColumns == n && rawTags != null && rawTags == tagCount
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingtabulariumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < COL_MIN || n > COL_MAX
        cabinetColumnCount = n.coerceIn(COL_MIN, COL_MAX)
        rawColumns = n
        rawTags = tagCount

        recomputeRate()
        commitBackloggedTransition()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingtabulariumMark.CLAMPED
            }
            backlogged -> {
                degraded = true
                lastMark = ReadingtabulariumMark.BACKLOGGED
            }
            else -> lastMark = ReadingtabulariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTags(t: Int): TabulariumState {
        if (stage == ReadingtabulariumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设柜列时检索牌上报被拒，快照保持 Empty。
        if (!columnsKnown) {
            return reject()
        }

        // 判据⑤：连续同检索牌同柜列幂等，早退不改状态。
        val idempotent = rawColumns != null && rawTags != null && rawTags == t
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingtabulariumMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < TAG_MIN || t > TAG_MAX
        tagCount = t.coerceIn(TAG_MIN, TAG_MAX)
        rawTags = t
        tagsKnown = true

        recomputeRate()
        commitBackloggedTransition()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingtabulariumMark.CLAMPED
            }
            backlogged -> {
                degraded = true
                lastMark = ReadingtabulariumMark.BACKLOGGED
            }
            else -> lastMark = ReadingtabulariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): TabulariumState {
        cabinetColumnCount = 0
        tagCount = 0
        columnsKnown = false
        tagsKnown = false
        backlogged = false
        wasBacklogged = false
        lookupRate = 0f
        rawColumns = null
        rawTags = null
        degraded = false
        stage = ReadingtabulariumStage.Empty
        reason = null
        lastMark = ReadingtabulariumMark.PLAIN
        return publish()
    }

    /** 判据③：速率 = min(1, 柜列/40×0.3 + 检索牌/4000×0.7)，再钳到 [0, 1]。 */
    private fun recomputeRate() {
        val colRatio = cabinetColumnCount.toFloat() / COL_BASE
        val tagRatio = tagCount.toFloat() / TAG_BASE
        val raw = colRatio * COL_WEIGHT + tagRatio * TAG_WEIGHT
        lookupRate = min(RATE_MAX, raw.coerceIn(0f, RATE_MAX))
        backlogged = tagsKnown && isBacklogged()
    }

    /** 积压为检索牌/柜列合取派生：边沿触发，仅 false→true 累计一次，避免同条记录双计。 */
    private fun commitBackloggedTransition() {
        if (backlogged && !wasBacklogged) {
            stats = stats.copy(backloggedCount = stats.backloggedCount + 1)
        }
        wasBacklogged = backlogged
    }

    /** 判据④：检索牌 / 柜列严格小于 40 判积压；柜列钳制后恒 ≥2，不会除零。 */
    private fun isBacklogged(): Boolean {
        val ratio = tagCount.toFloat() / cabinetColumnCount.toFloat()
        return ratio < BACKLOG_GATE
    }

    private fun refreshStage() {
        if (stage == ReadingtabulariumStage.Failed) {
            return
        }
        stage = when {
            !columnsKnown -> ReadingtabulariumStage.Empty
            degraded -> ReadingtabulariumStage.Degraded
            else -> ReadingtabulariumStage.Ready
        }
    }

    private fun reject(): TabulariumState {
        lastMark = ReadingtabulariumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingtabulariumStage.Failed
        lastMark = ReadingtabulariumMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): TabulariumState {
        state = TabulariumState(
            spec = TabulariumSpec(cabinetColumnCount = cabinetColumnCount, tagCount = tagCount),
            lookupRate = lookupRate,
            backlogged = backlogged,
        )
        return state
    }
}
