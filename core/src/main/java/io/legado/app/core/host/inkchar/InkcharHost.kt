package io.legado.app.core.host.inkchar

import io.legado.app.core.host.inkchar.CharSpec
import io.legado.app.core.host.inkchar.CharState
import io.legado.app.core.host.inkchar.InkcharEvent
import io.legado.app.core.host.inkchar.InkcharMark
import io.legado.app.core.host.inkchar.InkcharStage
import io.legado.app.core.host.inkchar.InkcharStats
import kotlin.math.min

/**
 * 墨焦状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，面积 / 墨焦度钳制与
 * 脏污判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① scorchAreaRatio 钳到 [0, 1]，越界计 clamped。
 * - ② inkScorch 钳到 [0, 1]，越界计 clamped。
 * - ③ remnant = min(1, area × 0.6 + scorch × 0.4)，钳到 [0, 1]。
 * - ④ area > 0.75 且 scorch > 0.75 时 smudged=true，计 smudged。
 * - ⑤ 同面积同墨焦度重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / smudged）/ Empty（未设面积）/ Failed。
 */
class InkcharHost {

    private companion object {
        /** 面积占比下限（判据①）。 */
        const val AREA_MIN = 0f

        /** 面积占比上限（判据①）。 */
        const val AREA_MAX = 1f

        /** 墨焦度下限（判据②）。 */
        const val SCORCH_MIN = 0f

        /** 墨焦度上限（判据②）。 */
        const val SCORCH_MAX = 1f

        /** 残意归一上限（判据③）。 */
        const val REMNANT_MAX = 1f

        /** 面积权重（判据③）。 */
        const val AREA_WEIGHT = 0.6f

        /** 墨焦度权重（判据③）。 */
        const val SCORCH_WEIGHT = 0.4f

        /** 脏污面积阈值：严格大于此值才计入（判据④）。 */
        const val SMUDGE_AREA = 0.75f

        /** 脏污墨焦度阈值：严格大于此值才计入（判据④）。 */
        const val SMUDGE_SCORCH = 0.75f
    }

    /** 当前墨焦快照（不可变，外部只读）。 */
    var state: CharState = CharState(
        spec = CharSpec(scorchAreaRatio = AREA_MIN, inkScorch = SCORCH_MIN),
        remnant = 0f,
        smudged = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkcharStage = InkcharStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkcharMark = InkcharMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkcharStats = InkcharStats.Empty
        private set

    /** 面积占比是否已设置；未设置落 Empty（判据⑥）。 */
    private var hasArea: Boolean = false

    /** 当前面积占比（钳制后）。 */
    private var area: Float = AREA_MIN

    /** 当前墨焦度（钳制后）。 */
    private var scorch: Float = SCORCH_MIN

    /** 上一条原始面积占比；用于判据⑤幂等比对。 */
    private var lastRawArea: Float? = null

    /** 上一条原始墨焦度；用于判据⑤幂等比对。 */
    private var lastRawScorch: Float? = null

    /** 降级置位：发生过 clamped / smudged 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkcharEvent): CharState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkcharEvent.SetArea -> onSetArea(event.a)
            is InkcharEvent.SetScorch -> onSetScorch(event.s)
            InkcharEvent.Reset -> onReset()
        }
    }

    private fun onSetArea(a: Float): CharState {
        if (stage == InkcharStage.Failed) {
            return reject()
        }
        if (!a.isFinite()) {
            return fail("面积占比非有限值：$a")
        }

        val clamped = a < AREA_MIN || a > AREA_MAX
        area = a.coerceIn(AREA_MIN, AREA_MAX)
        hasArea = true
        val idempotent = lastRawArea != null && lastRawScorch != null &&
            lastRawArea == a && lastRawScorch == scorch
        lastRawArea = a
        lastRawScorch = scorch

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkcharMark.CLAMPED
            }
            isSmudged() -> {
                degraded = true
                stats = stats.copy(smudgedCount = stats.smudgedCount + 1)
                lastMark = InkcharMark.SMUDGED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkcharMark.IDEMPOTENT
            }
            else -> lastMark = InkcharMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetScorch(s: Float): CharState {
        if (stage == InkcharStage.Failed) {
            return reject()
        }
        // 判据⑥：未设面积时墨焦度动作被拒，快照保持空态。
        if (!hasArea) {
            return reject()
        }
        if (!s.isFinite()) {
            return fail("墨焦度非有限值：$s")
        }

        val clamped = s < SCORCH_MIN || s > SCORCH_MAX
        scorch = s.coerceIn(SCORCH_MIN, SCORCH_MAX)
        val idempotent = lastRawArea != null && lastRawScorch != null &&
            lastRawArea == area && lastRawScorch == s
        lastRawArea = area
        lastRawScorch = s

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkcharMark.CLAMPED
            }
            isSmudged() -> {
                degraded = true
                stats = stats.copy(smudgedCount = stats.smudgedCount + 1)
                lastMark = InkcharMark.SMUDGED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkcharMark.IDEMPOTENT
            }
            else -> lastMark = InkcharMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): CharState {
        area = AREA_MIN
        scorch = SCORCH_MIN
        hasArea = false
        lastRawArea = null
        lastRawScorch = null
        degraded = false
        stage = InkcharStage.Empty
        reason = null
        lastMark = InkcharMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkcharStage.Failed) {
            return
        }
        stage = when {
            !hasArea -> InkcharStage.Empty
            degraded -> InkcharStage.Degraded
            else -> InkcharStage.Ready
        }
    }

    private fun reject(): CharState {
        lastMark = InkcharMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): CharState {
        stage = InkcharStage.Failed
        reason = message
        lastMark = InkcharMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): CharState {
        val remnant = computeRemnant()
        state = CharState(
            spec = CharSpec(scorchAreaRatio = area, inkScorch = scorch),
            remnant = remnant,
            smudged = isSmudged(),
        )
        return state
    }

    /** 残意 = min(1, area × 0.6 + scorch × 0.4)，钳到 [0, 1]（判据③）。 */
    private fun computeRemnant(): Float {
        val raw = area * AREA_WEIGHT + scorch * SCORCH_WEIGHT
        return min(REMNANT_MAX, raw.coerceIn(0f, REMNANT_MAX))
    }

    /** 面积与墨焦度同时严格高于 0.75 即脏污（判据④）。 */
    private fun isSmudged(): Boolean = area > SMUDGE_AREA && scorch > SMUDGE_SCORCH
}
