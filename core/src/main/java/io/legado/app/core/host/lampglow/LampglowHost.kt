package io.legado.app.core.host.lampglow

import io.legado.app.core.host.lampglow.LampSpec
import io.legado.app.core.host.lampglow.LampState
import io.legado.app.core.host.lampglow.LampglowEvent
import io.legado.app.core.host.lampglow.LampglowMark
import io.legado.app.core.host.lampglow.LampglowStage
import io.legado.app.core.host.lampglow.LampglowStats
import kotlin.math.floor

/**
 * 烛光晕状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 环境亮度 level 钳到 [0, 1]，越界计 clamped。
 * - ② tempK 由 warmth 线性映射到 [2200, 4200]，向下取整到 100 的倍数计 quantized。
 * - ③ breath 在 [0.85, 1.0] 之间，按 warmth 反向。
 * - ④ 非夜间模式 breathing 恒 1.0、tempK 回落 6500 计 reset。
 * - ⑤ 连续相同 ambient 幂等计 idempotent。
 * - ⑥ 四态 Ready / Degraded(clamped/quantized) / Empty(未设环境) / Failed。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，快照内不产生 NaN。
 */
class LampglowHost {

    private companion object {
        /** 环境亮度下限（判据①）。 */
        const val LEVEL_MIN = 0f

        /** 环境亮度上限。 */
        const val LEVEL_MAX = 1f

        /** 夜间色温下限（K，判据②）。 */
        const val TEMP_MIN = 2200

        /** 夜间色温上限（K）。 */
        const val TEMP_MAX = 4200

        /** 呼吸强度下限（判据③）。 */
        const val BREATH_MIN = 0.85f

        /** 呼吸强度上限。 */
        const val BREATH_MAX = 1.0f

        /** 白天回落色温（K，判据④）。 */
        const val DAY_TEMP = 6500

        /** 色温量化步长（K，判据②）。 */
        const val TEMP_STEP = 100

        /** 兜底环境亮度（未设前的快照值）。 */
        const val DEFAULT_LEVEL = 0f
    }

    /** 当前烛光快照（不可变，外部只读）。 */
    var state: LampState = LampState(
        spec = LampSpec(warmth = 0f, breath = BREATH_MAX, tempK = DAY_TEMP),
        nightMode = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: LampglowStage = LampglowStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LampglowMark = LampglowMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LampglowStats = LampglowStats.Empty
        private set

    /** 是否已接过一次有效环境亮度；未接过落 Empty（判据⑥）。 */
    private var ambientKnown: Boolean = false

    /** 上次被接受的原始亮度，用于幂等比对（判据⑤）。 */
    private var lastRaw: Float? = null

    /** 当前归一化环境亮度 [0,1]。 */
    private var level: Float = DEFAULT_LEVEL

    /** 当前是否夜间模式。 */
    private var nightMode: Boolean = false

    /** 当前暖度 [0,1]。 */
    private var warmth: Float = 0f

    /** 当前呼吸强度 [0.85, 1.0]。 */
    private var breath: Float = BREATH_MAX

    /** 当前色温（K）。 */
    private var tempK: Int = DAY_TEMP

    /** 本轮夜间色温是否被向下取整到 100 倍数（判据②）。 */
    private var tempKQuantizedThisRound: Boolean = false

    /** 降级置位：发生过 clamped / quantized 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: LampglowEvent): LampState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LampglowEvent.SetAmbient -> onSetAmbient(event.level)
            is LampglowEvent.SetNight -> onSetNight(event.flag)
            is LampglowEvent.Reset -> onReset()
        }
    }

    private fun onSetAmbient(raw: Float): LampState {
        if (stage == LampglowStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("环境亮度含非有限浮点值：$raw")
            return publish()
        }
        val previous = lastRaw
        if (previous != null && previous == raw) {
            // 判据⑤：连续相同 ambient 幂等，不重算不改状态。
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = LampglowMark.IDEMPOTENT
            return publish()
        }
        val clamped = raw < LEVEL_MIN || raw > LEVEL_MAX
        level = raw.coerceIn(LEVEL_MIN, LEVEL_MAX)
        ambientKnown = true
        lastRaw = raw
        applyAmbientSpec()
        val quantized = tempKQuantizedThisRound
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (quantized) {
            degraded = true
            stats = stats.copy(quantizedCount = stats.quantizedCount + 1)
        }
        if (!nightMode) {
            // 判据④：非夜间回落 6500 与满呼吸。
            stats = stats.copy(resetCount = stats.resetCount + 1)
        }
        lastMark = when {
            clamped -> LampglowMark.CLAMPED
            quantized -> LampglowMark.QUANTIZED
            !nightMode -> LampglowMark.RESET
            else -> LampglowMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetNight(flag: Boolean): LampState {
        if (stage == LampglowStage.Failed) {
            return reject()
        }
        nightMode = flag
        if (ambientKnown) {
            applyAmbientSpec()
        }
        if (!flag) {
            // 判据④：切回白天，呼吸满档、色温回落 6500。
            stats = stats.copy(resetCount = stats.resetCount + 1)
            lastMark = LampglowMark.RESET
        } else {
            lastMark = LampglowMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): LampState {
        ambientKnown = false
        lastRaw = null
        level = DEFAULT_LEVEL
        nightMode = false
        warmth = 0f
        breath = BREATH_MAX
        tempK = DAY_TEMP
        tempKQuantizedThisRound = false
        degraded = false
        stage = LampglowStage.Empty
        reason = null
        lastMark = LampglowMark.PLAIN
        return publish()
    }

    /** 按当前 level / nightMode 重算暖度、呼吸与色温。 */
    private fun applyAmbientSpec() {
        warmth = LEVEL_MAX - level
        if (nightMode) {
            val rawTemp = TEMP_MIN + warmth * (TEMP_MAX - TEMP_MIN)
            val rounded = floor(rawTemp / TEMP_STEP.toFloat()).toInt() * TEMP_STEP
            tempKQuantizedThisRound = rounded.toFloat() != rawTemp
            tempK = rounded
            breath = BREATH_MAX - warmth * (BREATH_MAX - BREATH_MIN)
        } else {
            breath = BREATH_MAX
            tempK = DAY_TEMP
            tempKQuantizedThisRound = false
        }
    }

    private fun refreshStage() {
        if (stage == LampglowStage.Failed) {
            return
        }
        stage = when {
            !ambientKnown -> LampglowStage.Empty
            degraded -> LampglowStage.Degraded
            else -> LampglowStage.Ready
        }
    }

    private fun reject(): LampState {
        lastMark = LampglowMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = LampglowStage.Failed
        lastMark = LampglowMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): LampState {
        state = LampState(
            spec = LampSpec(warmth = warmth, breath = breath, tempK = tempK),
            nightMode = nightMode,
        )
        return state
    }
}
