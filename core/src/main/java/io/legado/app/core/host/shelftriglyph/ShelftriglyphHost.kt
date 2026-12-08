package io.legado.app.core.host.shelftriglyph

import kotlin.math.min

/**
 * 书架三陇板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，陇槽数与槽深钳制、
 * 节奏分隔折算与开裂判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① grooveCount 钳到 [1, 9]，越界计 clamped。
 * - ② grooveDepthMm 钳到 [1, 16]，越界计 clamped。
 * - ③ rhythm = min(1, 陇槽/9×0.6 + 槽深/16×0.4)，钳到 [0, 1]。
 * - ④ 槽深 > 12 时 cracked=true，计 cracked。
 * - ⑤ 同槽同深重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / cracked）/ Empty（未设陇槽）/ Failed。
 */
class ShelftriglyphHost {

    private companion object {
        /** 陇槽数下限（判据①）。 */
        const val GROOVE_MIN = 1

        /** 陇槽数上限（判据①）。 */
        const val GROOVE_MAX = 9

        /** 槽深下限 mm（判据②）。 */
        const val DEPTH_MIN = 1f

        /** 槽深上限 mm（判据②）。 */
        const val DEPTH_MAX = 16f

        /** 陇槽折算分母：满节奏对应陇槽 9（判据③）。 */
        const val GROOVE_BASE = 9f

        /** 槽深折算分母：满节奏对应槽深 16（判据③）。 */
        const val DEPTH_BASE = 16f

        /** 陇槽权重（判据③）。 */
        const val GROOVE_WEIGHT = 0.6f

        /** 槽深权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.4f

        /** 节奏归一上限（判据③）。 */
        const val RHYTHM_MAX = 1f

        /** 开裂槽深闸门：严格大于 12mm 才判开裂（判据④）。 */
        const val CRACK_DEPTH_GATE = 12f
    }

    /** 当前三陇板快照（不可变，外部只读）。 */
    var state: TriglyphState = TriglyphState(
        spec = TriglyphSpec(grooveCount = GROOVE_MIN, grooveDepthMm = DEPTH_MIN),
        rhythm = 0f,
        cracked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelftriglyphStage = ShelftriglyphStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelftriglyphMark = ShelftriglyphMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelftriglyphStats = ShelftriglyphStats.Empty
        private set

    /** 当前陇槽数（已钳制）。 */
    private var grooves: Int = GROOVE_MIN

    /** 当前槽深 mm（已钳制）。 */
    private var depth: Float = DEPTH_MIN

    /** 是否已设陇槽数（判据⑥ Empty 口径）。 */
    private var groovesKnown: Boolean = false

    /** 当前开裂标记（快照回读）。 */
    private var cracked: Boolean = false

    /** 当前节奏分隔（快照回读）。 */
    private var rhythm: Float = 0f

    /** 上一条原始陇槽数；用于判据⑤幂等比对。 */
    private var rawGroove: Int? = null

    /** 上一条原始槽深；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 降级置位：发生过 clamped / cracked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelftriglyphEvent): TriglyphState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelftriglyphEvent.SetGrooves -> onSetGrooves(event.n)
            is ShelftriglyphEvent.SetDepth -> onSetDepth(event.d)
            ShelftriglyphEvent.Reset -> onReset()
        }
    }

    private fun onSetGrooves(n: Int): TriglyphState {
        if (stage == ShelftriglyphStage.Failed) {
            return reject()
        }

        val clamped = n < GROOVE_MIN || n > GROOVE_MAX
        grooves = n.coerceIn(GROOVE_MIN, GROOVE_MAX)
        val idempotent = rawGroove != null && rawDepth != null && rawGroove == n && rawDepth == depth
        rawGroove = n
        groovesKnown = true

        recomputeRhythm()
        cracked = isCracked()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelftriglyphMark.CLAMPED
            }
            cracked -> {
                // 开裂归属槽深维度：陇槽事件只回读标记，不重复累计 crackedCount。
                degraded = true
                lastMark = ShelftriglyphMark.CRACKED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelftriglyphMark.IDEMPOTENT
            }
            else -> lastMark = ShelftriglyphMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetDepth(d: Float): TriglyphState {
        if (stage == ShelftriglyphStage.Failed) {
            return reject()
        }
        // 判据⑥：未设陇槽时槽深上报被拒，快照保持 Empty。
        if (!groovesKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("槽深非有限值：$d")
            return state
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        depth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        val idempotent = rawGroove != null && rawDepth != null && rawGroove == grooves && rawDepth == d
        rawDepth = d

        recomputeRhythm()
        cracked = isCracked()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelftriglyphMark.CLAMPED
            }
            cracked -> {
                degraded = true
                stats = stats.copy(crackedCount = stats.crackedCount + 1)
                lastMark = ShelftriglyphMark.CRACKED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelftriglyphMark.IDEMPOTENT
            }
            else -> lastMark = ShelftriglyphMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): TriglyphState {
        grooves = GROOVE_MIN
        depth = DEPTH_MIN
        groovesKnown = false
        cracked = false
        rhythm = 0f
        rawGroove = null
        rawDepth = null
        degraded = false
        stage = ShelftriglyphStage.Empty
        reason = null
        lastMark = ShelftriglyphMark.PLAIN
        return publish()
    }

    /** 判据③：节奏 = min(1, 陇槽/9×0.6 + 槽深/16×0.4)，再钳到 [0, 1]。 */
    private fun recomputeRhythm() {
        val grooveTerm = grooves.toFloat() / GROOVE_BASE * GROOVE_WEIGHT
        val depthTerm = depth / DEPTH_BASE * DEPTH_WEIGHT
        rhythm = min(RHYTHM_MAX, (grooveTerm + depthTerm).coerceIn(0f, RHYTHM_MAX))
    }

    /** 判据④：钳制后槽深严格大于 12mm 判开裂。 */
    private fun isCracked(): Boolean {
        return depth > CRACK_DEPTH_GATE
    }

    private fun refreshStage() {
        if (stage == ShelftriglyphStage.Failed) {
            return
        }
        stage = when {
            !groovesKnown -> ShelftriglyphStage.Empty
            degraded -> ShelftriglyphStage.Degraded
            else -> ShelftriglyphStage.Ready
        }
    }

    private fun reject(): TriglyphState {
        lastMark = ShelftriglyphMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelftriglyphStage.Failed
        lastMark = ShelftriglyphMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): TriglyphState {
        state = TriglyphState(
            spec = TriglyphSpec(grooveCount = grooves, grooveDepthMm = depth),
            rhythm = rhythm,
            cracked = cracked,
        )
        return state
    }
}
