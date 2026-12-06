package io.legado.app.core.host.readingcella

import kotlin.math.min

/**
 * 阅读内室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，墙厚 / 神龛钳制、
 * 专注隔离折算与回音判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① wallThicknessMm 钳到 [200, 2000]，越界计 clamped。
 * - ② nicheCount 钳到 [0, 6]，越界计 clamped。
 * - ③ seclusion = min(1, 墙厚/2000×0.6 + 神龛/6×0.4)，钳到 [0, 1]。
 * - ④ nicheCount > 4 时 echoing=true，计 echoing。
 * - ⑤ 同墙同龛幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / echoing）/ Empty（未设墙厚）/ Failed。
 */
class ReadingcellaHost {

    private companion object {
        /** 墙厚下限（毫米，判据①）。 */
        const val WALL_MIN = 200

        /** 墙厚上限（毫米，判据①）。 */
        const val WALL_MAX = 2000

        /** 墙厚折算基准：2000mm 时墙厚项为 1（判据③）。 */
        const val WALL_BASE = 2000f

        /** 墙厚项权重（判据③）。 */
        const val WALL_WEIGHT = 0.6f

        /** 神龛数下限（判据②）。 */
        const val NICHE_MIN = 0

        /** 神龛数上限（判据②）。 */
        const val NICHE_MAX = 6

        /** 神龛折算基准：6 龛时神龛项为 1（判据③）。 */
        const val NICHE_BASE = 6f

        /** 神龛项权重（判据③）。 */
        const val NICHE_WEIGHT = 0.4f

        /** 专注隔离下限（判据③）。 */
        const val SECLUSION_MIN = 0f

        /** 专注隔离上限（判据③）。 */
        const val SECLUSION_MAX = 1f

        /** 回音闸门：神龛数严格大于 4 才计入回音（判据④）。 */
        const val ECHO_GATE = 4
    }

    /** 当前阅读内室快照（不可变，外部只读）。 */
    var state: CellaState = CellaState(
        spec = CellaSpec(wallThicknessMm = WALL_MIN, nicheCount = NICHE_MIN),
        seclusion = 0f,
        echoing = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcellaStage = ReadingcellaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcellaMark = ReadingcellaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcellaStats = ReadingcellaStats.Empty
        private set

    /** 当前墙厚（已钳制）。 */
    private var wall: Int = WALL_MIN

    /** 当前神龛数（已钳制）。 */
    private var niches: Int = NICHE_MIN

    /** 是否已设墙厚（判据⑥ Empty 口径）。 */
    private var wallKnown: Boolean = false

    /** 是否已设神龛；未设前不触发回音标记，避免空数据误报。 */
    private var nichesKnown: Boolean = false

    /** 当前回音标记（快照回读）。 */
    private var echoing: Boolean = false

    /** 当前专注隔离（快照回读）。 */
    private var seclusion: Float = 0f

    /** 上一条原始墙厚；用于判据⑤幂等比对。 */
    private var rawWall: Int? = null

    /** 上一条原始神龛数；用于判据⑤幂等比对。 */
    private var rawNiches: Int? = null

    /** 降级置位：发生过 clamped / echoing 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcellaEvent): CellaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcellaEvent.SetWall -> onSetWall(event.n)
            is ReadingcellaEvent.SetNiches -> onSetNiches(event.n)
            ReadingcellaEvent.Reset -> onReset()
        }
    }

    private fun onSetWall(n: Int): CellaState {
        if (stage == ReadingcellaStage.Failed) {
            return reject()
        }
        wallKnown = true

        // 判据⑤：连续同墙同龛幂等，早退不改状态，避免重复累加回音 / 钳制计数。
        val idempotent = rawWall != null && rawWall == n && rawNiches != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcellaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < WALL_MIN || n > WALL_MAX
        wall = n.coerceIn(WALL_MIN, WALL_MAX)
        rawWall = n

        recomputeSeclusion()
        // 回音由神龛闸门判定：墙厚事件只回读快照标记，不重复累计回音计数，避免同态双计。
        echoing = nichesKnown && niches > ECHO_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingcellaMark.CLAMPED
        } else {
            lastMark = ReadingcellaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetNiches(n: Int): CellaState {
        if (stage == ReadingcellaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设墙厚时神龛上报被拒，快照保持 Empty。
        if (!wallKnown) {
            return reject()
        }
        nichesKnown = true

        // 判据⑤：连续同龛同墙幂等，早退不改状态。
        val idempotent = rawWall != null && rawNiches != null && rawNiches == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcellaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < NICHE_MIN || n > NICHE_MAX
        niches = n.coerceIn(NICHE_MIN, NICHE_MAX)
        rawNiches = n

        recomputeSeclusion()
        echoing = niches > ECHO_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcellaMark.CLAMPED
            }
            echoing -> {
                degraded = true
                stats = stats.copy(echoingCount = stats.echoingCount + 1)
                lastMark = ReadingcellaMark.ECHOING
            }
            else -> lastMark = ReadingcellaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：隔离 = min(1, 墙厚/2000×0.6 + 神龛/6×0.4)，再钳到 [0, 1]。 */
    private fun recomputeSeclusion() {
        val wallPart = wall.toFloat() / WALL_BASE * WALL_WEIGHT
        val nichePart = niches.toFloat() / NICHE_BASE * NICHE_WEIGHT
        val rawSeclusion = wallPart + nichePart
        seclusion = min(SECLUSION_MAX, rawSeclusion.coerceIn(SECLUSION_MIN, SECLUSION_MAX))
    }

    private fun onReset(): CellaState {
        wall = WALL_MIN
        niches = NICHE_MIN
        wallKnown = false
        nichesKnown = false
        echoing = false
        seclusion = 0f
        rawWall = null
        rawNiches = null
        degraded = false
        stage = ReadingcellaStage.Empty
        reason = null
        lastMark = ReadingcellaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingcellaStage.Failed) {
            return
        }
        stage = when {
            !wallKnown -> ReadingcellaStage.Empty
            degraded -> ReadingcellaStage.Degraded
            else -> ReadingcellaStage.Ready
        }
    }

    private fun reject(): CellaState {
        lastMark = ReadingcellaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingcellaStage.Failed
        lastMark = ReadingcellaMark.INVALID
    }

    private fun publish(): CellaState {
        state = CellaState(
            spec = CellaSpec(wallThicknessMm = wall, nicheCount = niches),
            seclusion = seclusion,
            echoing = echoing,
        )
        return state
    }
}
