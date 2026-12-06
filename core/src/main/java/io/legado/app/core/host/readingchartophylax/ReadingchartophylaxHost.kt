package io.legado.app.core.host.readingchartophylax

import kotlin.math.min

/**
 * 阅读典籍掌守处状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，函匣钳制、
 * 权限层级折算与滞办判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① capsaCount 钳到 [1, 60]，越界计 clamped。
 * - ② sealGrade 钳到 [0, 6]，越界计 clamped。
 * - ③ authority = min(1, 函匣/60×0.4 + 印级/6×0.6)，钳到 [0, 1]。
 * - ④ sealGrade <= 1 且 capsaCount > 30 时 pending=true，计 pending。
 * - ⑤ 同函匣同印级幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / pending）/ Empty（未设函匣）/ Failed（保留终态）。
 *
 * 边界说明：本包两个输入均为 Int，不存在非有限通道；Failed 终态与 INVALID 标记按兄弟包
 * 对称保留，供后续接入异常输入时收口，当前事件集不会主动进入 Failed。
 */
class ReadingchartophylaxHost {

    private companion object {
        /** 函匣数下限（判据①）。 */
        const val CAPSA_MIN = 1

        /** 函匣数上限（判据①）。 */
        const val CAPSA_MAX = 60

        /** 函匣折算基准：满权限对应函匣 60（判据③）。 */
        const val CAPSA_BASE = 60f

        /** 印级下限（判据②）。 */
        const val SEAL_MIN = 0

        /** 印级上限（判据②）。 */
        const val SEAL_MAX = 6

        /** 印级折算基准：满权限对应印级 6（判据③）。 */
        const val SEAL_BASE = 6f

        /** 函匣项权重（判据③）。 */
        const val CAPSA_WEIGHT = 0.4f

        /** 印级项权重（判据③）。 */
        const val SEAL_WEIGHT = 0.6f

        /** 权限归一上限（判据③）。 */
        const val AUTH_MAX = 1f

        /** 滞办印级闸门：印级不高于该值判低印级（判据④）。 */
        const val PENDING_SEAL_MAX = 1

        /** 滞办函匣闸门：函匣数严格大于该值判多函匣（判据④）。 */
        const val PENDING_CAPSA_MIN = 30
    }

    /** 当前掌守快照（不可变，外部只读）。 */
    var state: ChartophylaxState = ChartophylaxState(
        spec = ChartophylaxSpec(capsaCount = 0, sealGrade = 0),
        authority = 0f,
        pending = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingchartophylaxStage = ReadingchartophylaxStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingchartophylaxMark = ReadingchartophylaxMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingchartophylaxStats = ReadingchartophylaxStats.Empty
        private set

    /** 当前函匣数（已钳制）。 */
    private var capsae: Int = 0

    /** 当前印级（已钳制）。 */
    private var seal: Int = 0

    /** 是否已设函匣数（判据⑥ Empty 口径）。 */
    private var capsaKnown: Boolean = false

    /** 是否已设印级；未设前不触发滞办标记，避免空数据误报。 */
    private var sealKnown: Boolean = false

    /** 当前滞办标记（快照回读）。 */
    private var pending: Boolean = false

    /** 当前权限层级（快照回读）。 */
    private var authority: Float = 0f

    /** 上一条原始函匣数；用于判据⑤幂等比对。 */
    private var rawCapsa: Int? = null

    /** 上一条原始印级；用于判据⑤幂等比对。 */
    private var rawSeal: Int? = null

    /** 降级置位：发生过 clamped / pending 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingchartophylaxEvent): ChartophylaxState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingchartophylaxEvent.SetCapsae -> onSetCapsae(event.n)
            is ReadingchartophylaxEvent.SetSeal -> onSetSeal(event.g)
            ReadingchartophylaxEvent.Reset -> onReset()
        }
    }

    private fun onSetCapsae(n: Int): ChartophylaxState {
        if (stage == ReadingchartophylaxStage.Failed) {
            return reject()
        }
        capsaKnown = true

        // 判据⑤：连续同函匣同印级幂等，早退不改状态，避免重复累加滞办 / 钳制计数。
        val idempotent = rawCapsa != null && rawCapsa == n && rawSeal != null && rawSeal == seal
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingchartophylaxMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < CAPSA_MIN || n > CAPSA_MAX
        capsae = n.coerceIn(CAPSA_MIN, CAPSA_MAX)
        rawCapsa = n
        rawSeal = seal

        recomputeAuthority()
        // 滞办由印级与函匣双闸门判定：函匣事件只回读快照标记，不重复累计滞办计数，避免同态双计。
        pending = sealKnown && seal <= PENDING_SEAL_MAX && capsae > PENDING_CAPSA_MIN
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingchartophylaxMark.CLAMPED
        } else {
            lastMark = ReadingchartophylaxMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSeal(g: Int): ChartophylaxState {
        if (stage == ReadingchartophylaxStage.Failed) {
            return reject()
        }
        // 判据⑥：未设函匣时印级上报被拒，快照保持 Empty。
        if (!capsaKnown) {
            return reject()
        }
        sealKnown = true

        // 判据⑤：连续同印级同函匣幂等，早退不改状态。
        val idempotent = rawCapsa != null && rawSeal != null && rawSeal == g
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingchartophylaxMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < SEAL_MIN || g > SEAL_MAX
        seal = g.coerceIn(SEAL_MIN, SEAL_MAX)
        rawSeal = g

        recomputeAuthority()
        pending = seal <= PENDING_SEAL_MAX && capsae > PENDING_CAPSA_MIN
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingchartophylaxMark.CLAMPED
            }
            pending -> {
                degraded = true
                stats = stats.copy(pendingCount = stats.pendingCount + 1)
                lastMark = ReadingchartophylaxMark.PENDING
            }
            else -> lastMark = ReadingchartophylaxMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：权限 = min(1, 函匣/60×0.4 + 印级/6×0.6)，再钳到 [0, 1]。 */
    private fun recomputeAuthority() {
        val capsaPart = capsae.toFloat() / CAPSA_BASE * CAPSA_WEIGHT
        val sealPart = seal.toFloat() / SEAL_BASE * SEAL_WEIGHT
        val rawAuthority = capsaPart + sealPart
        authority = min(AUTH_MAX, rawAuthority.coerceIn(0f, AUTH_MAX))
    }

    private fun onReset(): ChartophylaxState {
        capsae = 0
        seal = 0
        capsaKnown = false
        sealKnown = false
        pending = false
        authority = 0f
        rawCapsa = null
        rawSeal = null
        degraded = false
        stage = ReadingchartophylaxStage.Empty
        reason = null
        lastMark = ReadingchartophylaxMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingchartophylaxStage.Failed) {
            return
        }
        stage = when {
            !capsaKnown -> ReadingchartophylaxStage.Empty
            degraded -> ReadingchartophylaxStage.Degraded
            else -> ReadingchartophylaxStage.Ready
        }
    }

    private fun reject(): ChartophylaxState {
        lastMark = ReadingchartophylaxMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 终态保留收口：当前 Int 事件集不触发，留待后续接入异常输入时置 Failed 并给原因。
        reason = reasonText
        stage = ReadingchartophylaxStage.Failed
        lastMark = ReadingchartophylaxMark.INVALID
    }

    private fun publish(): ChartophylaxState {
        state = ChartophylaxState(
            spec = ChartophylaxSpec(capsaCount = capsae, sealGrade = seal),
            authority = authority,
            pending = pending,
        )
        return state
    }
}
