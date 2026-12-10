package io.legado.app.core.host.shelfmitre

import io.legado.app.core.host.shelfmitre.MitreSpec
import io.legado.app.core.host.shelfmitre.MitreState
import io.legado.app.core.host.shelfmitre.ShelfmitreEvent
import io.legado.app.core.host.shelfmitre.ShelfmitreMark
import io.legado.app.core.host.shelfmitre.ShelfmitreStage
import io.legado.app.core.host.shelfmitre.ShelfmitreStats
import kotlin.math.abs
import kotlin.math.min

/**
 * 书架斜接角状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，斜接角 / 接缝长钳制、
 * 严密度折算与开裂判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① mitreAngleDeg 钳到 [30, 60]，越界计 clamped。
 * - ② jointLengthMm 钳到 [20, 300]，越界计 clamped。
 * - ③ tightness = min(1, (1 - |角-45|/15) × 0.7 + 接缝长/300 × 0.3)，钳到 [0, 1]。
 * - ④ tightness < 0.3 时 cracked=true，计 cracked（false→true 跳变计一次，持续开裂不重复计数）。
 * - ⑤ 同角同长幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / cracked）/ Empty（未设斜接角）/ Failed。
 */
class ShelfmitreHost {

    private companion object {
        /** 斜接角下限（度，判据①）。 */
        const val ANGLE_MIN = 30f

        /** 斜接角上限（度，判据①）。 */
        const val ANGLE_MAX = 60f

        /** 接缝长下限（毫米，判据②）。 */
        const val LENGTH_MIN = 20f

        /** 接缝长上限（毫米，判据②）。 */
        const val LENGTH_MAX = 300f

        /** 理想斜接角（度，判据③）：45° 时角度项权重拿满。 */
        const val ANGLE_IDEAL = 45f

        /** 角度离差满档基准（度，判据③）：偏离 15° 时角度项归零。 */
        const val ANGLE_DEVIATION_BASE = 15f

        /** 接缝长满档基准（毫米，判据③）。 */
        const val LENGTH_BASE = 300f

        /** 角度项权重（判据③）。 */
        const val ANGLE_WEIGHT = 0.7f

        /** 接缝长项权重（判据③）。 */
        const val LENGTH_WEIGHT = 0.3f

        /** 严密度下限（判据③）。 */
        const val TIGHT_MIN = 0f

        /** 严密度上限（判据③）。 */
        const val TIGHT_MAX = 1f

        /** 开裂闸门（判据④）：严密度严格小于 0.3 才开裂，等号不判。 */
        const val CRACK_GATE = 0.3f
    }

    /** 当前斜接角快照（不可变，外部只读）。 */
    var state: MitreState = MitreState(
        spec = MitreSpec(mitreAngleDeg = 0f, jointLengthMm = LENGTH_MIN),
        tightness = 0f,
        cracked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfmitreStage = ShelfmitreStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfmitreMark = ShelfmitreMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfmitreStats = ShelfmitreStats.Empty
        private set

    /** 斜接角是否已设置；未设置落 Empty（判据⑥）。 */
    private var angleKnown: Boolean = false

    /** 当前斜接角（钳制后）。 */
    private var angle: Float = ANGLE_MIN

    /** 当前接缝长（钳制后）。 */
    private var jointLength: Float = LENGTH_MIN

    /** 上一条原始斜接角；用于判据⑤幂等比对。 */
    private var rawAngle: Float? = null

    /** 上一条原始接缝长；用于判据⑤幂等比对。 */
    private var rawLength: Float? = null

    /** 上一轮开裂标记；false→true 跳变才计 cracked，避免持续开裂重复计数。 */
    private var crackedLatched: Boolean = false

    /** 降级置位：发生过 clamped / cracked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 当前严密度（快照回读）；Reset 后按下限口径重算，不归零。 */
    private var tightness: Float = 0f

    /** 当前开裂标记（快照回读）。 */
    private var cracked: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfmitreEvent): MitreState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfmitreEvent.SetAngle -> onSetAngle(event.a)
            is ShelfmitreEvent.SetLength -> onSetLength(event.l)
            ShelfmitreEvent.Reset -> onReset()
        }
    }

    private fun onSetAngle(a: Float): MitreState {
        if (stage == ShelfmitreStage.Failed) {
            return reject()
        }
        if (!a.isFinite()) {
            fail("斜接角非有限值：$a")
            return state
        }
        angleKnown = true

        // 判据⑤：连续同角同长幂等，早退不改状态，避免重复累加开裂 / 钳制计数。
        val idempotent = rawAngle != null && rawLength != null && rawAngle == a
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfmitreMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < ANGLE_MIN || a > ANGLE_MAX
        angle = a.coerceIn(ANGLE_MIN, ANGLE_MAX)
        rawAngle = a
        applyChange(clamped)
        return publish()
    }

    private fun onSetLength(l: Float): MitreState {
        if (stage == ShelfmitreStage.Failed) {
            return reject()
        }
        // 判据⑥：未设斜接角时接缝长动作被拒，快照保持空态。
        if (!angleKnown) {
            return reject()
        }
        if (!l.isFinite()) {
            fail("接缝长非有限值：$l")
            return state
        }

        // 判据⑤：连续同长同角幂等，早退不改状态。
        val idempotent = rawAngle != null && rawLength != null && rawLength == l
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfmitreMark.IDEMPOTENT
            return publish()
        }

        val clamped = l < LENGTH_MIN || l > LENGTH_MAX
        jointLength = l.coerceIn(LENGTH_MIN, LENGTH_MAX)
        rawLength = l
        applyChange(clamped)
        return publish()
    }

    /** 成功路径收口：钳制计数、开裂跳变计数、标记与态刷新统一在此落账。 */
    private fun applyChange(clamped: Boolean) {
        val crackedNow = crackedNow()
        tightness = computeTightness()
        cracked = crackedNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (crackedNow && !crackedLatched) {
            degraded = true
            stats = stats.copy(crackedCount = stats.crackedCount + 1)
        }
        crackedLatched = crackedNow
        lastMark = when {
            clamped -> ShelfmitreMark.CLAMPED
            crackedNow -> ShelfmitreMark.CRACKED
            else -> ShelfmitreMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
    }

    /** 判据③：严密度 = min(1, 角度项×0.7 + 长度项×0.3)，再钳到 [0, 1]。 */
    private fun computeTightness(): Float {
        val deviation = abs(angle - ANGLE_IDEAL) / ANGLE_DEVIATION_BASE
        val anglePart = (1f - deviation) * ANGLE_WEIGHT
        val lengthPart = jointLength / LENGTH_BASE * LENGTH_WEIGHT
        val raw = anglePart + lengthPart
        return min(TIGHT_MAX, raw.coerceIn(TIGHT_MIN, TIGHT_MAX))
    }

    /** 判据④：严密度严格小于闸门即开裂。 */
    private fun crackedNow(): Boolean = computeTightness() < CRACK_GATE

    private fun onReset(): MitreState {
        angle = ANGLE_MIN
        jointLength = LENGTH_MIN
        angleKnown = false
        rawAngle = null
        rawLength = null
        crackedLatched = false
        tightness = computeTightness()
        cracked = false
        degraded = false
        stage = ShelfmitreStage.Empty
        reason = null
        lastMark = ShelfmitreMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfmitreStage.Failed) {
            return
        }
        stage = when {
            !angleKnown -> ShelfmitreStage.Empty
            degraded -> ShelfmitreStage.Degraded
            else -> ShelfmitreStage.Ready
        }
    }

    private fun reject(): MitreState {
        lastMark = ShelfmitreMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfmitreStage.Failed
        lastMark = ShelfmitreMark.INVALID
    }

    private fun publish(): MitreState {
        state = MitreState(
            spec = MitreSpec(mitreAngleDeg = angle, jointLengthMm = jointLength),
            tightness = tightness,
            cracked = cracked,
        )
        return state
    }
}
