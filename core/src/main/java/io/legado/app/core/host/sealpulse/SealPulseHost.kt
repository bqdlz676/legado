package io.legado.app.core.host.sealpulse

import io.legado.app.core.host.sealpulse.SealMark
import io.legado.app.core.host.sealpulse.SealPhase
import io.legado.app.core.host.sealpulse.SealSpec
import io.legado.app.core.host.sealpulse.SealStage
import io.legado.app.core.host.sealpulse.SealState
import io.legado.app.core.host.sealpulse.SealPulseEvent
import io.legado.app.core.host.sealpulse.SealPulseStats

/**
 * 印章脉冲状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 压力越大墨色浓度越高，线性映射 0.2..1.0；压力超 1 浓度封顶 1.0，计 saturated。
 * - ② sizeDp 钳到 [24, 96]，越界计 clamped。
 * - ③ 阶段只允许 IDLE / PRESSED / STAMPED，未知名回落 IDLE（白名单见 [SealPhase.fromName]）。
 * - ④ 非 IDLE 态再次 [SealPulseEvent.Press] 被拒，防连续盖印，计 rejected。
 * - ⑤ [SealPulseEvent.Release] 后 pulseCount +1 计 stamped，直接回 IDLE，不依赖 Tick / 时间。
 * - ⑥ 四态 Ready / Degraded(saturated/clamped/invalid) / Empty(尚无被接受事件) / Failed。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 快照。
 */
class SealPulseHost {

    private companion object {
        /** 印面尺寸下限（dp，判据②）。 */
        const val SIZE_MIN = 24f

        /** 印面尺寸上限（dp，判据②）。 */
        const val SIZE_MAX = 96f

        /** 浓度映射下限（判据①）。 */
        const val DENSITY_MIN = 0.2f

        /** 浓度映射上限。 */
        const val DENSITY_MAX = 1.0f

        /** 压力归一区间下限。 */
        const val PRESSURE_MIN = 0f

        /** 压力归一区间上限。 */
        const val PRESSURE_MAX = 1f

        /** 兜底印面尺寸（dp）。 */
        const val DEFAULT_SIZE = 48f

        /** 兜底压力。 */
        const val DEFAULT_PRESSURE = 0.5f

        /** 兜底浓度。 */
        const val DEFAULT_DENSITY = 0.6f
    }

    /** 当前印章快照（不可变，外部只读）。 */
    var state: SealState = SealState(
        spec = SealSpec(sizeDp = DEFAULT_SIZE, pressure = DEFAULT_PRESSURE, inkDensity = DEFAULT_DENSITY),
        phase = SealPhase.IDLE.name,
        pulseCount = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SealStage = SealStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SealMark = SealMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SealPulseStats = SealPulseStats.Empty
        private set

    /** 当前印面尺寸（dp）。 */
    private var sizeDp = DEFAULT_SIZE

    /** 当前压力。 */
    private var pressure = DEFAULT_PRESSURE

    /** 当前墨色浓度。 */
    private var inkDensity = DEFAULT_DENSITY

    /** 当前阶段。 */
    private var phase: SealPhase = SealPhase.IDLE

    /** 累计盖印次数。 */
    private var pulseCount = 0

    /** 是否已有被接受落定的事件；Empty 以「尚未交互」为口径，而非零盖印次数。 */
    private var interacted: Boolean = false

    /** 降级置位：发生过 saturated / clamped / invalid 即保持，Reset 才清。 */
    private var degraded = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SealPulseEvent): SealState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SealPulseEvent.Press -> onPress(event.pressure)
            is SealPulseEvent.Release -> onRelease()
            is SealPulseEvent.SetSpec -> onSetSpec(event.spec)
            is SealPulseEvent.Reset -> onReset()
        }
    }

    private fun onPress(rawPressure: Float): SealState {
        if (stage == SealStage.Failed) {
            return reject()
        }
        if (phase != SealPhase.IDLE) {
            // 判据④：防连续盖印，非 IDLE 态重复按下被挡回。
            return reject()
        }
        if (!rawPressure.isFinite()) {
            fail("压力含非有限浮点：$rawPressure")
            return publish()
        }
        val saturated = rawPressure > PRESSURE_MAX
        val p = rawPressure.coerceIn(PRESSURE_MIN, PRESSURE_MAX)
        var density = DENSITY_MIN + (DENSITY_MAX - DENSITY_MIN) * p
        density = density.coerceIn(DENSITY_MIN, DENSITY_MAX)
        if (saturated) {
            degraded = true
            density = DENSITY_MAX
            stats = stats.copy(saturatedCount = stats.saturatedCount + 1)
        }
        pressure = p
        inkDensity = density
        phase = SealPhase.PRESSED
        interacted = true
        lastMark = if (saturated) SealMark.SATURATED else SealMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onRelease(): SealState {
        if (stage == SealStage.Failed) {
            return reject()
        }
        if (phase != SealPhase.PRESSED) {
            return reject()
        }
        // 判据⑤：完成一次盖印，计数 +1，直接回 IDLE，不依赖 Tick 或系统时间。
        pulseCount += 1
        phase = SealPhase.IDLE
        interacted = true
        lastMark = SealMark.STAMPED
        stats = stats.copy(stampedCount = stats.stampedCount + 1)
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpec(raw: SealSpec): SealState {
        if (stage == SealStage.Failed) {
            return reject()
        }
        if (!raw.sizeDp.isFinite() || !raw.pressure.isFinite() || !raw.inkDensity.isFinite()) {
            fail("规格含非有限浮点：$raw")
            return publish()
        }
        var clampedFields = 0
        val size = raw.sizeDp.coerceIn(SIZE_MIN, SIZE_MAX)
        if (size != raw.sizeDp) {
            clampedFields += 1
        }
        val density = raw.inkDensity.coerceIn(DENSITY_MIN, DENSITY_MAX)
        if (density != raw.inkDensity) {
            clampedFields += 1
        }
        val p = raw.pressure.coerceIn(PRESSURE_MIN, PRESSURE_MAX)
        if (clampedFields > 0) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + clampedFields)
        }
        sizeDp = size
        pressure = p
        inkDensity = density
        interacted = true
        lastMark = if (clampedFields > 0) SealMark.CLAMPED else SealMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SealState {
        sizeDp = DEFAULT_SIZE
        pressure = DEFAULT_PRESSURE
        inkDensity = DEFAULT_DENSITY
        phase = SealPhase.IDLE
        pulseCount = 0
        interacted = false
        degraded = false
        stage = SealStage.Empty
        reason = null
        lastMark = SealMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == SealStage.Failed) {
            return
        }
        // 判据⑥：Empty 只表示尚无被接受事件；已交互后出现 saturated/clamped/invalid 即落 Degraded，
        // 空态判定不得抢占降级判定。
        stage = when {
            !interacted -> SealStage.Empty
            degraded -> SealStage.Degraded
            else -> SealStage.Ready
        }
    }

    private fun reject(): SealState {
        lastMark = SealMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = SealStage.Failed
        lastMark = SealMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): SealState {
        val next = SealState(
            spec = SealSpec(sizeDp = sizeDp, pressure = pressure, inkDensity = inkDensity),
            phase = phase.name,
            pulseCount = pulseCount,
        )
        state = next
        return next
    }
}
