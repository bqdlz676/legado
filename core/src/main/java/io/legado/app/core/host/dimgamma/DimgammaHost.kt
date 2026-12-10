package io.legado.app.core.host.dimgamma

import io.legado.app.core.host.dimgamma.DimgammaEvent
import io.legado.app.core.host.dimgamma.DimgammaMark
import io.legado.app.core.host.dimgamma.DimgammaStage
import io.legado.app.core.host.dimgamma.DimgammaStats
import io.legado.app.core.host.dimgamma.GammaGain
import io.legado.app.core.host.dimgamma.GammaGrade
import io.legado.app.core.host.dimgamma.GammaState
import kotlin.math.roundToInt

/**
 * 伽马校正查表状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 三档内置查表：SOFT 235/238/240、STANDARD 255/255/255、VIVID 250/245/238。
 * - ② 色温偏置 bias ∈ [-100, 100]，每 10 点折 1 通道：偏暖 R 抬 B 压，偏冷 R 压 B 抬。
 * - ③ 伽马系数 gamma ∈ [1.0, 2.6]，通道增益先除伽马取整，再叠偏置，两端钳到 [0, 255]。
 * - ④ 偏置 / 伽马越界钳回合法域，计 `clamped`。
 * - ⑤ 伽马非有限浮点（NaN / Inf）进 Failed，不产生 NaN 通道。
 * - ⑥ 四态 Ready / Degraded（越界钳制）/ Empty（未设档位）/ Failed（携带 reason）。
 */
class DimgammaHost {

    private companion object {
        val LUT: Map<GammaGrade, GammaGain> = mapOf(
            GammaGrade.SOFT to GammaGain(235, 238, 240),
            GammaGrade.STANDARD to GammaGain(255, 255, 255),
            GammaGrade.VIVID to GammaGain(250, 245, 238),
        )

        const val MIN_BIAS = -100
        const val MAX_BIAS = 100
        const val MIN_GAMMA = 1.0f
        const val MAX_GAMMA = 2.6f
        const val CHANNEL_MAX = 255
    }

    /** 当前查表快照（不可变，外部只读）。 */
    var state: GammaState = GammaState(
        grade = GammaGrade.STANDARD,
        bias = 0,
        gamma = 1.0f,
        gain = LUT.getValue(GammaGrade.STANDARD),
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed；视觉层按枚举分流，Failed 一旦落定不被常规事件覆盖。 */
    var stage: DimgammaStage = DimgammaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null；原因只读透出供界面提示，不再参与判定。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记；逐分支可观测，测试按标记判定走了哪条迁移路径。 */
    var lastMark: DimgammaMark = DimgammaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DimgammaStats = DimgammaStats.Empty
        private set

    private var grade: GammaGrade = GammaGrade.STANDARD
    private var bias: Int = 0
    private var gamma: Float = 1.0f
    private var everSet: Boolean = false
    private var degraded: Boolean = false
    private var lastClamped: Boolean = false
    private var shifted: Boolean = false
    private var tableHit: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: DimgammaEvent): GammaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DimgammaEvent.SetGrade -> onSetGrade(event.grade)
            is DimgammaEvent.SetTempBias -> onSetTempBias(event.bias)
            is DimgammaEvent.SetGamma -> onSetGamma(event.gamma)
            is DimgammaEvent.Reset -> onReset()
        }
    }

    private fun onSetGrade(target: GammaGrade): GammaState {
        if (stage == DimgammaStage.Failed) {
            reject()
            return state
        }
        grade = target
        everSet = true
        tableHit = true
        shifted = false
        lastClamped = false
        apply()
        return state
    }

    private fun onSetTempBias(raw: Int): GammaState {
        if (stage == DimgammaStage.Failed) {
            reject()
            return state
        }
        val b = raw.coerceIn(MIN_BIAS, MAX_BIAS)
        lastClamped = b != raw
        if (lastClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        bias = b
        everSet = true
        shifted = true
        tableHit = false
        stats = stats.copy(shiftedCount = stats.shiftedCount + 1)
        apply()
        return state
    }

    private fun onSetGamma(raw: Float): GammaState {
        if (stage == DimgammaStage.Failed) {
            reject()
            return state
        }
        if (!raw.isFinite()) {
            fail("伽马系数含非有限浮点值：$raw")
            return state
        }
        val g = raw.coerceIn(MIN_GAMMA, MAX_GAMMA)
        lastClamped = g != raw
        if (lastClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        gamma = g
        everSet = true
        shifted = false
        tableHit = false
        apply()
        return state
    }

    private fun onReset(): GammaState {
        grade = GammaGrade.STANDARD
        bias = 0
        gamma = 1.0f
        everSet = false
        degraded = false
        lastClamped = false
        shifted = false
        tableHit = false
        reason = null
        lastMark = DimgammaMark.PLAIN
        state = GammaState(
            grade = GammaGrade.STANDARD,
            bias = 0,
            gamma = 1.0f,
            gain = LUT.getValue(GammaGrade.STANDARD),
        )
        stage = DimgammaStage.Empty
        return state
    }

    /** 查表 → 除伽马取整 → 叠色温偏置 → 通道两端钳制。 */
    private fun apply() {
        val base = LUT.getValue(grade)
        val shift = bias / 10
        val r = (base.r / gamma).roundToInt()
        val g = (base.g / gamma).roundToInt()
        val b = (base.b / gamma).roundToInt()
        val gain = GammaGain(
            r = (r + shift).coerceIn(0, CHANNEL_MAX),
            g = g.coerceIn(0, CHANNEL_MAX),
            b = (b - shift).coerceIn(0, CHANNEL_MAX),
        )
        state = GammaState(grade = grade, bias = bias, gamma = gamma, gain = gain)
        lastMark = when {
            lastClamped -> DimgammaMark.CLAMPED
            shifted -> DimgammaMark.SHIFTED
            tableHit -> DimgammaMark.TABLEHIT
            else -> DimgammaMark.PLAIN
        }
        shifted = false
        tableHit = false
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
    }

    private fun refreshStage() {
        stage = when {
            stage == DimgammaStage.Failed -> DimgammaStage.Failed
            !everSet -> DimgammaStage.Empty
            degraded -> DimgammaStage.Degraded
            else -> DimgammaStage.Ready
        }
    }

    private fun reject() {
        lastMark = DimgammaMark.REJECTED
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = DimgammaStage.Failed
        lastMark = DimgammaMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
