package io.legado.app.core.host.inkcinnabar4

import io.legado.app.core.host.inkcinnabar4.Cinnabar4Spec
import io.legado.app.core.host.inkcinnabar4.Cinnabar4State
import io.legado.app.core.host.inkcinnabar4.Inkcinnabar4Event
import io.legado.app.core.host.inkcinnabar4.Inkcinnabar4Mark
import io.legado.app.core.host.inkcinnabar4.Inkcinnabar4Stage
import io.legado.app.core.host.inkcinnabar4.Inkcinnabar4Stats

/**
 * 朱砂配色状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，品级 / 火候钳制与
 * 焦暗判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① grade 钳到 [0, 12]，越界计 clamped。
 * - ② temper 钳到 [0, 1]，非有限浮点值（NaN / Inf）落 Failed 计 invalid。
 * - ③ vermilion = min(1, 品级/12×0.7 + 火候×0.3)，再钳到 [0,1]。
 * - ④ temper > 0.9f 时 burnt=true，计 burnt（0.9 不判）。
 * - ⑤ 同品级同火候重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / burnt）/ Empty（未设品级）/ Failed。
 */
class Inkcinnabar4Host {

    private companion object {
        /** 品级下限（判据①）。 */
        const val GRADE_MIN = 0

        /** 品级上限（判据①）。 */
        const val GRADE_MAX = 12

        /** 品级归一基准：12 档时品级项为 1（判据③）。 */
        const val GRADE_BASE = 12f

        /** 品级项权重（判据③）。 */
        const val GRADE_WEIGHT = 0.7f

        /** 火候下限（判据②）。 */
        const val TEMPER_MIN = 0f

        /** 火候上限（判据②）。 */
        const val TEMPER_MAX = 1f

        /** 火候项权重（判据③）。 */
        const val TEMPER_WEIGHT = 0.3f

        /** 焦暗闸门：火候严格大于此值判 burnt（判据④）。 */
        const val BURNT_ABOVE = 0.9f

        /** 朱红调下限（判据③）。 */
        const val VERMILION_MIN = 0f

        /** 朱红调上限（判据③）。 */
        const val VERMILION_MAX = 1f
    }

    /** 当前朱砂快照（不可变，外部只读）；未设品级时规格为零值。 */
    var state: Cinnabar4State = Cinnabar4State(
        spec = Cinnabar4Spec(grade = GRADE_MIN, temper = TEMPER_MIN),
        vermilion = 0f,
        burnt = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkcinnabar4Stage = Inkcinnabar4Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkcinnabar4Mark = Inkcinnabar4Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkcinnabar4Stats = Inkcinnabar4Stats.Empty
        private set

    /** 当前品级（已钳制）。 */
    private var grade: Int = GRADE_MIN

    /** 当前火候（已钳制）。 */
    private var temper: Float = TEMPER_MIN

    /** 是否已设品级（判据⑥ Empty 口径）。 */
    private var gradeKnown: Boolean = false

    /** 是否已设火候；未设前不触发焦暗回读，避免空数据误报。 */
    private var temperKnown: Boolean = false

    /** 当前焦暗标记（快照回读）。 */
    private var burnt: Boolean = false

    /** 当前朱红调（快照回读）。 */
    private var vermilion: Float = 0f

    /** 上一条原始品级；用于判据⑤幂等比对。 */
    private var rawGrade: Int? = null

    /** 上一条原始火候；用于判据⑤幂等比对。 */
    private var rawTemper: Float? = null

    /** 降级置位：发生过 clamped / burnt 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkcinnabar4Event): Cinnabar4State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkcinnabar4Event.SetGrade -> onSetGrade(event.n)
            is Inkcinnabar4Event.SetTemper -> onSetTemper(event.v)
            Inkcinnabar4Event.Reset -> onReset()
        }
    }

    private fun onSetGrade(n: Int): Cinnabar4State {
        if (stage == Inkcinnabar4Stage.Failed) {
            return reject()
        }

        // 判据⑤：两值均已设且品级未变才幂等，早退不改状态，避免重复累加钳制 / 焦暗计数。
        val idempotent = rawGrade != null && rawGrade == n && temperKnown
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkcinnabar4Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < GRADE_MIN || n > GRADE_MAX
        grade = n.coerceIn(GRADE_MIN, GRADE_MAX)
        rawGrade = n
        gradeKnown = true

        recomputeVermilion()
        // 判据④：次维未上报时不据默认零值判焦暗；齐套后按 false→true 跃迁落账一次。
        val wasBurnt = burnt
        val burntNow = temperKnown && temper > BURNT_ABOVE
        burnt = burntNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkcinnabar4Mark.CLAMPED
            }
            burntNow -> {
                degraded = true
                if (!wasBurnt) {
                    stats = stats.copy(burntCount = stats.burntCount + 1)
                }
                lastMark = Inkcinnabar4Mark.BURNT
            }
            else -> lastMark = Inkcinnabar4Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTemper(v: Float): Cinnabar4State {
        if (stage == Inkcinnabar4Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设品级时火候上报被拒，快照保持 Empty（火候先于品级判 rejected）。
        if (!gradeKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("火候含非有限浮点值：$v")
            return state
        }

        val idempotent = rawGrade != null && rawTemper != null && rawTemper == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkcinnabar4Mark.IDEMPOTENT
            return publish()
        }

        val clamped = v < TEMPER_MIN || v > TEMPER_MAX
        temper = v.coerceIn(TEMPER_MIN, TEMPER_MAX)
        rawTemper = v
        temperKnown = true

        recomputeVermilion()
        val wasBurnt = burnt
        val burntNow = temper > BURNT_ABOVE
        burnt = burntNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkcinnabar4Mark.CLAMPED
            }
            burntNow -> {
                degraded = true
                if (!wasBurnt) {
                    stats = stats.copy(burntCount = stats.burntCount + 1)
                }
                lastMark = Inkcinnabar4Mark.BURNT
            }
            else -> lastMark = Inkcinnabar4Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：朱红调 = min(1, 品级/12×0.7 + 火候×0.3)，再钳到 [0, 1]。 */
    private fun recomputeVermilion() {
        val gradePart = grade.toFloat() / GRADE_BASE * GRADE_WEIGHT
        val temperPart = temper * TEMPER_WEIGHT
        val rawVermilion = gradePart + temperPart
        vermilion = minOf(VERMILION_MAX, rawVermilion.coerceIn(VERMILION_MIN, VERMILION_MAX))
    }

    private fun onReset(): Cinnabar4State {
        grade = GRADE_MIN
        temper = TEMPER_MIN
        gradeKnown = false
        temperKnown = false
        burnt = false
        vermilion = 0f
        rawGrade = null
        rawTemper = null
        degraded = false
        stage = Inkcinnabar4Stage.Empty
        reason = null
        lastMark = Inkcinnabar4Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkcinnabar4Stage.Failed) {
            return
        }
        stage = when {
            !gradeKnown -> Inkcinnabar4Stage.Empty
            degraded -> Inkcinnabar4Stage.Degraded
            else -> Inkcinnabar4Stage.Ready
        }
    }

    private fun reject(): Cinnabar4State {
        lastMark = Inkcinnabar4Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = Inkcinnabar4Stage.Failed
        lastMark = Inkcinnabar4Mark.INVALID
    }

    private fun publish(): Cinnabar4State {
        state = Cinnabar4State(
            spec = Cinnabar4Spec(grade = grade, temper = temper),
            vermilion = vermilion,
            burnt = burnt,
        )
        return state
    }
}
