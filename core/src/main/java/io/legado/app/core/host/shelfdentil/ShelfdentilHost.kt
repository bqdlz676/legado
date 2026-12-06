package io.legado.app.core.host.shelfdentil

import kotlin.math.min

/**
 * 书架齿饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，齿数钳制、
 * 节奏匀称度折算与崩齿判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① dentilCount 钳到 [4, 64]，越界计 clamped。
 * - ② gapMm 钳到 [2, 30]，越界计 clamped。
 * - ③ rhythm = min(1, 齿数/64×0.5 + (1 - 间距/30)×0.5)，钳到 [0, 1]。
 * - ④ rhythm < 0.25 时 chipped=true，计 chipped。
 * - ⑤ 同齿数同间距幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / chipped）/ Empty（未设齿数）/ Failed。
 */
class ShelfdentilHost {

    private companion object {
        /** 齿数下限（判据①）。 */
        const val COUNT_MIN = 4

        /** 齿数上限（判据①）。 */
        const val COUNT_MAX = 64

        /** 齿数折算基准：满匀称度对应齿数 64（判据③）。 */
        const val COUNT_BASE = 64f

        /** 间距下限（判据②）。 */
        const val GAP_MIN = 2f

        /** 间距上限（判据②）。 */
        const val GAP_MAX = 30f

        /** 间距折算基准：满匀称度对应间距 30mm（判据③）。 */
        const val GAP_BASE = 30f

        /** 齿数项权重（判据③）。 */
        const val COUNT_WEIGHT = 0.5f

        /** 间距项权重（判据③）。 */
        const val GAP_WEIGHT = 0.5f

        /** 匀称度归一上限（判据③）。 */
        const val RHYTHM_MAX = 1f

        /** 崩齿闸门：匀称度严格小于该值判崩齿（判据④）。 */
        const val CHIP_GATE = 0.25f
    }

    /** 当前齿饰快照（不可变，外部只读）。 */
    var state: DentilState = DentilState(
        spec = DentilSpec(dentilCount = 0, gapMm = 0f),
        rhythm = 0f,
        chipped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfdentilStage = ShelfdentilStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfdentilMark = ShelfdentilMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfdentilStats = ShelfdentilStats.Empty
        private set

    /** 当前齿数（已钳制）。 */
    private var count: Int = 0

    /** 当前间距（已钳制）。 */
    private var gap: Float = 0f

    /** 是否已设齿数（判据⑥ Empty 口径）。 */
    private var countKnown: Boolean = false

    /** 是否已设间距；未设前不触发崩齿标记，避免空数据误报。 */
    private var gapKnown: Boolean = false

    /** 当前崩齿标记（快照回读）。 */
    private var chipped: Boolean = false

    /** 当前节奏匀称度（快照回读）。 */
    private var rhythm: Float = 0f

    /** 上一条原始齿数；用于判据⑤幂等比对。 */
    private var rawCount: Int? = null

    /** 上一条原始间距；用于判据⑤幂等比对。 */
    private var rawGap: Float? = null

    /** 降级置位：发生过 clamped / chipped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfdentilEvent): DentilState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfdentilEvent.SetDentils -> onSetDentils(event.n)
            is ShelfdentilEvent.SetGap -> onSetGap(event.g)
            ShelfdentilEvent.Reset -> onReset()
        }
    }

    private fun onSetDentils(n: Int): DentilState {
        if (stage == ShelfdentilStage.Failed) {
            return reject()
        }
        countKnown = true

        // 判据⑤：连续同齿数同间距幂等，早退不改状态，避免重复累加崩齿 / 钳制计数。
        val idempotent = rawCount != null && rawCount == n && rawGap != null && rawGap == gap
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfdentilMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < COUNT_MIN || n > COUNT_MAX
        count = n.coerceIn(COUNT_MIN, COUNT_MAX)
        rawCount = n
        rawGap = gap

        recomputeRhythm()
        // 崩齿由匀称度闸门判定：齿数事件只回读快照标记，不重复累计崩齿计数，避免同态双计。
        chipped = gapKnown && rhythm < CHIP_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfdentilMark.CLAMPED
        } else {
            lastMark = ShelfdentilMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGap(g: Float): DentilState {
        if (stage == ShelfdentilStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("间距非有限值：$g")
            return state
        }
        // 判据⑥：未设齿数时间距上报被拒，快照保持 Empty。
        if (!countKnown) {
            return reject()
        }
        gapKnown = true

        // 判据⑤：连续同间距同齿数幂等，早退不改状态。
        val idempotent = rawCount != null && rawGap != null && rawGap == g
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfdentilMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < GAP_MIN || g > GAP_MAX
        gap = g.coerceIn(GAP_MIN, GAP_MAX)
        rawGap = g

        recomputeRhythm()
        chipped = rhythm < CHIP_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfdentilMark.CLAMPED
            }
            chipped -> {
                degraded = true
                stats = stats.copy(chippedCount = stats.chippedCount + 1)
                lastMark = ShelfdentilMark.CHIPPED
            }
            else -> lastMark = ShelfdentilMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：匀称度 = min(1, 齿数/64×0.5 + (1 - 间距/30)×0.5)，再钳到 [0, 1]。 */
    private fun recomputeRhythm() {
        val countPart = count.toFloat() / COUNT_BASE * COUNT_WEIGHT
        val gapPart = (1f - gap / GAP_BASE) * GAP_WEIGHT
        val rawRhythm = countPart + gapPart
        rhythm = min(RHYTHM_MAX, rawRhythm.coerceIn(0f, RHYTHM_MAX))
    }

    private fun onReset(): DentilState {
        count = 0
        gap = 0f
        countKnown = false
        gapKnown = false
        chipped = false
        rhythm = 0f
        rawCount = null
        rawGap = null
        degraded = false
        stage = ShelfdentilStage.Empty
        reason = null
        lastMark = ShelfdentilMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfdentilStage.Failed) {
            return
        }
        stage = when {
            !countKnown -> ShelfdentilStage.Empty
            degraded -> ShelfdentilStage.Degraded
            else -> ShelfdentilStage.Ready
        }
    }

    private fun reject(): DentilState {
        lastMark = ShelfdentilMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfdentilStage.Failed
        lastMark = ShelfdentilMark.INVALID
    }

    private fun publish(): DentilState {
        state = DentilState(
            spec = DentilSpec(dentilCount = count, gapMm = gap),
            rhythm = rhythm,
            chipped = chipped,
        )
        return state
    }
}
