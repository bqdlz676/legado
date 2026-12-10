package io.legado.app.core.host.mapparchment

import io.legado.app.core.host.mapparchment.InkAge
import io.legado.app.core.host.mapparchment.ParchmentEvent
import io.legado.app.core.host.mapparchment.ParchmentMark
import io.legado.app.core.host.mapparchment.ParchmentSpec
import io.legado.app.core.host.mapparchment.ParchmentStage
import io.legado.app.core.host.mapparchment.ParchmentState
import io.legado.app.core.host.mapparchment.MapParchmentStats

/**
 * 羊皮纸地图状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 三种墨龄各有规范墨水色：FRESH 0xFF1B1B1B、AGED 0xFF4A3B2A、FADED 0xFF7A6A55；
 *   未知墨龄回落 AGED，计 `invalid`。
 * - ② vignette 钳到 [0, 0.6]，越界计 `clamped`。
 * - ③ mapScale 小于 0.6 时自动隐藏地名标注（防糊字），计 `autoHidden`。
 * - ④ mapScale 钳到 [0.3, 4.0]，越界计 `clamped`。
 * - ⑤ `ToggleLabels` 在 autoHidden 状态下不生效，计 `ignored`。
 * - ⑥ 四态 Ready / Degraded（有 invalid / clamped / autoHidden）/ Empty（未设规格）/ Failed（携带 reason）。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 状态。
 */
class MapParchmentHost {

    private companion object {
        const val VIGNETTE_MIN = 0f
        const val VIGNETTE_MAX = 0.6f
        const val SCALE_MIN = 0.3f
        const val SCALE_MAX = 4.0f

        /** 低缩放藏字阈值（判据③）。 */
        const val AUTOHIDE_SCALE = 0.6f

        /** 墨龄 → 规范墨水色（判据①）。 */
        val INK: Map<InkAge, Int> = mapOf(
            InkAge.FRESH to 0xFF1B1B1B.toInt(),
            InkAge.AGED to 0xFF4A3B2A.toInt(),
            InkAge.FADED to 0xFF7A6A55.toInt(),
        )

        /** 未知墨龄回落的兜底墨龄。 */
        val FALLBACK_AGE: InkAge = InkAge.AGED
    }

    /** 当前视图快照（不可变，外部只读）。 */
    var state: ParchmentState = ParchmentState(
        spec = ParchmentSpec(0xFFFFFFFF.toInt(), INK.getValue(FALLBACK_AGE), FALLBACK_AGE, 0f),
        mapScale = 1f,
        labelsVisible = true,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ParchmentStage = ParchmentStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ParchmentMark = ParchmentMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: MapParchmentStats = MapParchmentStats.Empty
        private set

    private var spec: ParchmentSpec? = null
    private var scale: Float = 1f
    private var labelsOn: Boolean = true
    private var autoHidden: Boolean = false
    private var specSet: Boolean = false
    private var degraded: Boolean = false

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么墨龄回落、暗角/缩放钳制与低缩放藏字收口在本入口：规格校验、域值钳制与标注显隐只随本入口推进，
     * 外部不就地改快照字段，保证同一组事件重复迁移四态结论一致，复位只清视图而累计台账不清零。
     */
    fun dispatch(event: ParchmentEvent): ParchmentState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ParchmentEvent.SetSpec -> onSetSpec(event.spec)
            is ParchmentEvent.SetScale -> onSetScale(event.scale)
            ParchmentEvent.ToggleLabels -> onToggleLabels()
            ParchmentEvent.Reset -> onReset()
        }
    }

    private fun onSetSpec(raw: ParchmentSpec): ParchmentState {
        if (stage == ParchmentStage.Failed) {
            reject()
            return state
        }
        if (!raw.vignette.isFinite()) {
            fail("暗角强度非有限值：$raw")
            return state
        }
        var age = raw.age
        var invalid = false
        var ink = INK[age]
        if (ink == null) {
            age = FALLBACK_AGE
            ink = INK.getValue(FALLBACK_AGE)
            invalid = true
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }

        var clamped = false
        val vignette = raw.vignette.coerceIn(VIGNETTE_MIN, VIGNETTE_MAX)
        if (vignette != raw.vignette) clamped = true

        val clean = ParchmentSpec(
            paperArgb = raw.paperArgb,
            inkArgb = ink,
            age = age,
            vignette = vignette,
        )
        spec = clean
        specSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        applyAutoHide()
        lastMark = when {
            invalid -> ParchmentMark.INVALID
            clamped -> ParchmentMark.CLAMPED
            else -> ParchmentMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return state
    }

    private fun onSetScale(raw: Float): ParchmentState {
        if (stage == ParchmentStage.Failed) {
            reject()
            return state
        }
        if (!raw.isFinite()) {
            fail("缩放倍率非有限值：$raw")
            return state
        }
        var clamped = false
        val clean = raw.coerceIn(SCALE_MIN, SCALE_MAX)
        if (clean != raw) clamped = true
        scale = clean

        autoHidden = scale < AUTOHIDE_SCALE
        if (autoHidden) {
            degraded = true
            stats = stats.copy(autoHiddenCount = stats.autoHiddenCount + 1)
        }
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        applyAutoHide()
        lastMark = when {
            autoHidden -> ParchmentMark.AUTOHIDDEN
            clamped -> ParchmentMark.CLAMPED
            else -> ParchmentMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return state
    }

    private fun onToggleLabels(): ParchmentState {
        if (stage == ParchmentStage.Failed || stage == ParchmentStage.Empty) {
            reject()
            return state
        }
        if (autoHidden) {
            lastMark = ParchmentMark.IGNORED
            stats = stats.copy(ignoredCount = stats.ignoredCount + 1)
            return state
        }
        labelsOn = !labelsOn
        applyAutoHide()
        lastMark = ParchmentMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return state
    }

    private fun onReset(): ParchmentState {
        spec = null
        scale = 1f
        labelsOn = true
        autoHidden = false
        specSet = false
        degraded = false
        reason = null
        lastMark = ParchmentMark.PLAIN
        state = ParchmentState(
            spec = ParchmentSpec(0xFFFFFFFF.toInt(), INK.getValue(FALLBACK_AGE), FALLBACK_AGE, 0f),
            mapScale = 1f,
            labelsVisible = true,
        )
        stage = ParchmentStage.Empty
        return state
    }

    /** 低缩放藏字：autoHidden 时标注强制隐藏，否则跟随切换开关（判据③⑤）。 */
    private fun applyAutoHide() {
        val visible = !autoHidden && labelsOn
        state = state.copy(
            spec = spec ?: state.spec,
            mapScale = scale,
            labelsVisible = visible,
        )
    }

    private fun refreshStage() {
        stage = when {
            stage == ParchmentStage.Failed -> ParchmentStage.Failed
            !specSet -> ParchmentStage.Empty
            degraded -> ParchmentStage.Degraded
            else -> ParchmentStage.Ready
        }
    }

    private fun reject() {
        lastMark = ParchmentMark.REJECTED
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = ParchmentStage.Failed
        lastMark = ParchmentMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
