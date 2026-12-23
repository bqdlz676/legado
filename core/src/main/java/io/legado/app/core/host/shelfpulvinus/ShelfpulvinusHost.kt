package io.legado.app.core.host.shelfpulvinus

import io.legado.app.core.host.shelfpulvinus.ShelfpulvinusEvent
import io.legado.app.core.host.shelfpulvinus.ShelfpulvinusMark
import io.legado.app.core.host.shelfpulvinus.ShelfpulvinusStage
import io.legado.app.core.host.shelfpulvinus.ShelfpulvinusStats
import io.legado.app.core.host.shelfpulvinus.PulvinusSpec
import io.legado.app.core.host.shelfpulvinus.PulvinusState
import kotlin.math.min

/**
 * 垫石状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，垫高 / 承压面钳制、
 * 缓冲减震度折算与压裂判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① padHeightMm 钳到 [5, 120]，越界计 clamped。
 * - ② bearingAreaCm2 钳到 [20, 900]，越界计 clamped。
 * - ③ cushioning = min(1, 垫高/120×0.45 + 承压面/900×0.55)，钳到 [0, 1]。
 * - ④ bearingAreaCm2 < 60 时 cracked=true，计 cracked。
 * - ⑤ 同垫高同承压面幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / cracked）/ Empty（未设垫高）/ Failed。
 */
class ShelfpulvinusHost {

    private companion object {
        /** 垫高下限（判据①）。 */
        const val HEIGHT_MIN = 5f

        /** 垫高上限（判据①）。 */
        const val HEIGHT_MAX = 120f

        /** 承压面下限（判据②）。 */
        const val AREA_MIN = 20f

        /** 承压面上限（判据②）。 */
        const val AREA_MAX = 900f

        /** 垫高归一基准（判据③）。 */
        const val HEIGHT_NORM = 120f

        /** 承压面归一基准（判据③）。 */
        const val AREA_NORM = 900f

        /** 垫高折算权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.45f

        /** 承压面折算权重（判据③）。 */
        const val AREA_WEIGHT = 0.55f

        /** 减震度下限（判据③）。 */
        const val CUSHION_MIN = 0f

        /** 减震度上限（判据③）。 */
        const val CUSHION_MAX = 1f

        /** 压裂阈值：承压面严格小于该值判压裂（判据④）。 */
        const val CRACKED_GATE = 60f
    }

    /** 当前垫石快照（不可变，外部只读）。 */
    var state: PulvinusState = PulvinusState(
        spec = PulvinusSpec(padHeightMm = 0f, bearingAreaCm2 = 0f),
        cushioning = 0f,
        cracked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfpulvinusStage = ShelfpulvinusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfpulvinusMark = ShelfpulvinusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfpulvinusStats = ShelfpulvinusStats.Empty
        private set

    /** 当前垫高（已钳制）。 */
    private var heightMm: Float = 0f

    /** 当前承压面（已钳制）。 */
    private var areaCm2: Float = 0f

    /** 是否已设垫高（判据⑥ Empty 口径）。 */
    private var heightKnown: Boolean = false

    /** 是否已设承压面；未设时压裂标记不按默认 0 误判（第二维默认值不触发负向标记）。 */
    private var areaKnown: Boolean = false

    /** 当前压裂标记（快照回读）。 */
    private var cracked: Boolean = false

    /** 当前减震度（快照回读）。 */
    private var cushioning: Float = 0f

    /** 上一条原始垫高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始承压面；用于判据⑤幂等比对。 */
    private var rawArea: Float? = null

    /** 降级置位：发生过 clamped / cracked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfpulvinusEvent): PulvinusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfpulvinusEvent.SetHeight -> onSetHeight(event.v)
            is ShelfpulvinusEvent.SetArea -> onSetArea(event.v)
            ShelfpulvinusEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(v: Float): PulvinusState {
        if (stage == ShelfpulvinusStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("垫高非有限值：$v")
            return state
        }
        heightKnown = true

        // 判据⑤：连续同垫高同承压面幂等，早退不改状态，避免重复累加压裂 / 钳制计数。
        val idempotent = rawHeight != null && rawHeight == v && rawArea != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfpulvinusMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < HEIGHT_MIN || v > HEIGHT_MAX
        heightMm = v.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = v

        recomputeCushioning()
        // 判据④（空维度豁免）：面积维未设时高度事件不按默认 0 误判开裂；按 false→true 跃迁落账一次。
        val wasCracked = cracked
        val crackNow = areaKnown && areaCm2 < CRACKED_GATE
        cracked = crackNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfpulvinusMark.CLAMPED
            }
            crackNow -> {
                degraded = true
                if (!wasCracked) {
                    stats = stats.copy(crackedCount = stats.crackedCount + 1)
                }
                lastMark = ShelfpulvinusMark.CRACKED
            }
            else -> lastMark = ShelfpulvinusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetArea(v: Float): PulvinusState {
        if (stage == ShelfpulvinusStage.Failed) {
            return reject()
        }
        // 判据⑥：未设垫高时承压面上报被拒，快照保持 Empty。
        if (!heightKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("承压面非有限值：$v")
            return state
        }

        // 判据⑤：连续同承压面同垫高幂等，早退不改状态。
        val idempotent = rawArea != null && rawArea == v && rawHeight != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfpulvinusMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < AREA_MIN || v > AREA_MAX
        areaCm2 = v.coerceIn(AREA_MIN, AREA_MAX)
        rawArea = v
        areaKnown = true

        recomputeCushioning()
        val wasCracked = cracked
        val crackNow = areaCm2 < CRACKED_GATE
        cracked = crackNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfpulvinusMark.CLAMPED
            }
            crackNow -> {
                degraded = true
                if (!wasCracked) {
                    stats = stats.copy(crackedCount = stats.crackedCount + 1)
                }
                lastMark = ShelfpulvinusMark.CRACKED
            }
            else -> lastMark = ShelfpulvinusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PulvinusState {
        heightMm = 0f
        areaCm2 = 0f
        heightKnown = false
        areaKnown = false
        cracked = false
        cushioning = 0f
        rawHeight = null
        rawArea = null
        degraded = false
        stage = ShelfpulvinusStage.Empty
        reason = null
        lastMark = ShelfpulvinusMark.PLAIN
        return publish()
    }

    /** 判据③：减震度 = min(1, 垫高/120×0.45 + 承压面/900×0.55)，再钳到 [0, 1]。 */
    private fun recomputeCushioning() {
        val heightPart = heightMm / HEIGHT_NORM * HEIGHT_WEIGHT
        val areaPart = areaCm2 / AREA_NORM * AREA_WEIGHT
        val rawValue = heightPart + areaPart
        cushioning = min(CUSHION_MAX, rawValue).coerceIn(CUSHION_MIN, CUSHION_MAX)
    }

    private fun refreshStage() {
        if (stage == ShelfpulvinusStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ShelfpulvinusStage.Empty
            degraded -> ShelfpulvinusStage.Degraded
            else -> ShelfpulvinusStage.Ready
        }
    }

    private fun reject(): PulvinusState {
        lastMark = ShelfpulvinusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfpulvinusStage.Failed
        lastMark = ShelfpulvinusMark.INVALID
    }

    private fun publish(): PulvinusState {
        state = PulvinusState(
            spec = PulvinusSpec(padHeightMm = heightMm, bearingAreaCm2 = areaCm2),
            cushioning = cushioning,
            cracked = cracked,
        )
        return state
    }
}
