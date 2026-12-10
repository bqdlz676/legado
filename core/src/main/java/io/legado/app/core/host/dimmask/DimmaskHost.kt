package io.legado.app.core.host.dimmask

import io.legado.app.core.host.dimmask.DimmaskEvent
import io.legado.app.core.host.dimmask.DimmaskMark
import io.legado.app.core.host.dimmask.DimmaskStage
import io.legado.app.core.host.dimmask.DimmaskStats
import io.legado.app.core.host.dimmask.MaskState

/**
 * 遮罩合成状态机迁移器（纯 JVM，可单测，不碰 WindowManager）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 合成公式：系统暗度 sysDark = 1 - sys，与遮罩按并联合成 merged = sysDark + mask
 *   - sysDark * mask；全亮无遮罩时 merged = 0。
 * - ② 叠加上限：合成暗度超过 [MAX_MASK] 时压回 0.85，计 `capped`。
 * - ③ 下限保护：可见度 = 1 - merged 不得低于 [MIN_VISIBLE]，跌破即记 `floorHold`。
 * - ④ 亮度 / 遮罩越界钳到 [0, 1]，越界计 `clamped`。
 * - ⑤ 非有限浮点（NaN / Inf）进 Failed，不产生 NaN 合成值。
 * - ⑥ 四态 Ready / Degraded（钳制 / 保底 / 上限）/ Empty（未下发任何值）/ Failed（携带 reason）。
 */
class DimmaskHost {

    private companion object {
        /** 最低可见度：合成后画面不得暗到看不清（判据③）。 */
        const val MIN_VISIBLE = 0.12f

        /** 遮罩叠加上限：合成暗度封顶于此（判据②）。 */
        const val MAX_MASK = 0.85f

        const val MIN_VAL = 0f
        const val MAX_VAL = 1f
    }

    /** 当前合成快照（不可变，外部只读）。 */
    var state: MaskState = MaskState(
        sysBrightness = 1f,
        maskAlpha = 0f,
        combinedAlpha = 0f,
        floorKept = false,
        capped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed；视觉层按枚举分流，Failed 一旦落定不被常规事件覆盖。 */
    var stage: DimmaskStage = DimmaskStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null；原因只读透出供界面提示，不再参与判定。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记；逐分支可观测，测试按标记判定走了哪条迁移路径。 */
    var lastMark: DimmaskMark = DimmaskMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DimmaskStats = DimmaskStats.Empty
        private set

    private var sys: Float = 1f
    private var mask: Float = 0f
    private var everSet: Boolean = false
    private var degraded: Boolean = false
    private var lastClamped: Boolean = false
    private var wasFloorKept: Boolean = false
    private var wasCapped: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: DimmaskEvent): MaskState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DimmaskEvent.SetSystemBrightness -> onSetSystemBrightness(event.raw)
            is DimmaskEvent.SetMaskAlpha -> onSetMaskAlpha(event.raw)
            is DimmaskEvent.Reset -> onReset()
        }
    }

    private fun onSetSystemBrightness(raw: Float): MaskState {
        if (stage == DimmaskStage.Failed) {
            reject()
            return state
        }
        if (!raw.isFinite()) {
            fail("系统亮度含非有限浮点值：$raw")
            return state
        }
        val v = raw.coerceIn(MIN_VAL, MAX_VAL)
        lastClamped = v != raw
        if (lastClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        sys = v
        everSet = true
        apply()
        return state
    }

    private fun onSetMaskAlpha(raw: Float): MaskState {
        if (stage == DimmaskStage.Failed) {
            reject()
            return state
        }
        if (!raw.isFinite()) {
            fail("遮罩不透明度含非有限浮点值：$raw")
            return state
        }
        val v = raw.coerceIn(MIN_VAL, MAX_VAL)
        lastClamped = v != raw
        if (lastClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        mask = v
        everSet = true
        apply()
        return state
    }

    private fun onReset(): MaskState {
        sys = 1f
        mask = 0f
        everSet = false
        degraded = false
        lastClamped = false
        wasFloorKept = false
        wasCapped = false
        reason = null
        lastMark = DimmaskMark.PLAIN
        state = MaskState(
            sysBrightness = 1f,
            maskAlpha = 0f,
            combinedAlpha = 0f,
            floorKept = false,
            capped = false,
        )
        stage = DimmaskStage.Empty
        return state
    }

    /** 并联合成 → 下限保护记录 → 叠加上限封顶；保底与上限可同时命中。 */
    private fun apply() {
        val sysDark = 1f - sys
        val merged = sysDark + mask - sysDark * mask
        val floorCap = 1f - MIN_VISIBLE
        val floorKept = merged > floorCap
        val capped = merged > MAX_MASK
        val combined = merged.coerceAtMost(MAX_MASK)
        if (floorKept && !wasFloorKept) {
            degraded = true
            stats = stats.copy(floorHoldCount = stats.floorHoldCount + 1)
        }
        if (capped && !wasCapped) {
            degraded = true
            stats = stats.copy(cappedCount = stats.cappedCount + 1)
        }
        wasFloorKept = floorKept
        wasCapped = capped
        state = MaskState(
            sysBrightness = sys,
            maskAlpha = mask,
            combinedAlpha = combined,
            floorKept = floorKept,
            capped = capped,
        )
        lastMark = when {
            floorKept -> DimmaskMark.FLOORHOLD
            capped -> DimmaskMark.CAPPED
            lastClamped -> DimmaskMark.CLAMPED
            else -> DimmaskMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
    }

    private fun refreshStage() {
        stage = when {
            stage == DimmaskStage.Failed -> DimmaskStage.Failed
            !everSet -> DimmaskStage.Empty
            degraded -> DimmaskStage.Degraded
            else -> DimmaskStage.Ready
        }
    }

    private fun reject() {
        lastMark = DimmaskMark.REJECTED
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = DimmaskStage.Failed
        lastMark = DimmaskMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
