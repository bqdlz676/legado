package io.legado.app.core.host.tagpeel

/**
 * 便签粘力 · 损耗迁移器（纯 JVM，可单测；为什么这样做：事件进、整数粘力快照出，
 * 残余、脱落与更换规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 残余粘力 = 初始粘力 − 翻动次数 × 单次损耗，下限取 0，不出现负粘力。
 * - ② 残余 < 脱落阈值 200 判脱；残余 < 更换阈值 100 建议更换。
 * - ③ 粘力区间 0–1000、翻动次数非负，越界进 Failed；粘力为 0 落 Empty。
 * - ④ Failed 下动作被拒；连续相同输入幂等，不改状态。
 * - ⑤ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class TagpeelHost {

    private companion object {
        /** 单次翻动损耗：每翻一次扣减的粘力（判据①）。 */
        const val PER_FLIP_LOSS = 12

        /** 脱落阈值：残余低于该值判脱（判据②）。 */
        const val DETACH_AT = 200

        /** 更换阈值：残余低于该值建议更换（判据②）。 */
        const val REPLACE_AT = 100

        /** 粘力上限（判据③）。 */
        const val MAX_ADHESION = 1000

        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前粘力快照（不可变，外部只读）。 */
    var state: PeelResult = PeelResult(
        adhesion = 0,
        flips = 0,
        residual = 0,
        detached = false,
        replaceRecommended = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: PeelStage = PeelStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PeelMark = PeelMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TagpeelStats = TagpeelStats.Empty
        private set

    /** 当前初始粘力。 */
    private var adhesion: Int = 0

    /** 当前翻动次数。 */
    private var flips: Int = 0

    /** 是否已携入粘力规格（判据③ Empty 口径）。 */
    private var peelKnown: Boolean = false

    /** 上一条原始粘力；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawAdhesion: Int = RAW_NONE

    /** 上一条原始翻动次数；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawFlips: Int = RAW_NONE

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: PeelEvent): PeelResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PeelEvent.Peel -> onPeel(event.adhesion, event.flips, event.nowMs)
            is PeelEvent.Reset -> onReset()
        }
    }

    private fun onPeel(rawAdhesion: Int, rawFlips: Int, nowMs: Long): PeelResult {
        if (stage == PeelStage.Failed) {
            return reject()
        }
        if (rawAdhesion < 0 || rawAdhesion > MAX_ADHESION || rawFlips < 0) {
            fail("粘力参数非法：adhesion=$rawAdhesion flips=$rawFlips")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawAdhesion == lastRawAdhesion && rawFlips == lastRawFlips) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = PeelMark.IDEMPOTENT
            return publish()
        }
        lastRawAdhesion = rawAdhesion
        lastRawFlips = rawFlips
        peelKnown = true
        adhesion = rawAdhesion
        flips = rawFlips

        val residual = resolveResidual(rawAdhesion, rawFlips)
        val detached = residual < DETACH_AT
        val replace = residual < REPLACE_AT

        when {
            replace -> {
                stats = stats.copy(replaceCount = stats.replaceCount + 1)
                lastMark = PeelMark.REPLACE
            }
            detached -> {
                stats = stats.copy(looseCount = stats.looseCount + 1)
                lastMark = PeelMark.LOOSE
            }
            else -> lastMark = PeelMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage(rawAdhesion, residual)
        return publish()
    }

    private fun onReset(): PeelResult {
        adhesion = 0
        flips = 0
        peelKnown = false
        lastRawAdhesion = RAW_NONE
        lastRawFlips = RAW_NONE
        stage = PeelStage.Empty
        reason = ""
        lastMark = PeelMark.RESET
        return publish()
    }

    /** 残余粘力：扣减后下限取 0，不出现负粘力。 */
    private fun resolveResidual(start: Int, times: Int): Int {
        val burnt = times * PER_FLIP_LOSS
        val left = start - burnt
        return if (left < 0) 0 else left
    }

    private fun refreshStage(rawAdhesion: Int, residual: Int) {
        if (stage == PeelStage.Failed) {
            return
        }
        stage = when {
            rawAdhesion == 0 -> PeelStage.Empty
            residual < DETACH_AT -> PeelStage.Degraded
            else -> PeelStage.Ready
        }
    }

    private fun reject(): PeelResult {
        lastMark = PeelMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = PeelStage.Failed
        lastMark = PeelMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): PeelResult {
        val residual = resolveResidual(adhesion, flips)
        state = PeelResult(
            adhesion = adhesion,
            flips = flips,
            residual = residual,
            detached = residual < DETACH_AT,
            replaceRecommended = residual < REPLACE_AT,
        )
        return state
    }
}
