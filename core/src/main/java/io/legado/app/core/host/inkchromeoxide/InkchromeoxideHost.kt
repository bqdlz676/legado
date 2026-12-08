package io.legado.app.core.host.inkchromeoxide

import kotlin.math.min

import io.legado.app.core.host.inkchromeoxide.ChromeoxideSpec
import io.legado.app.core.host.inkchromeoxide.ChromeoxideState
import io.legado.app.core.host.inkchromeoxide.InkchromeoxideEvent
import io.legado.app.core.host.inkchromeoxide.InkchromeoxideMark
import io.legado.app.core.host.inkchromeoxide.InkchromeoxideStage
import io.legado.app.core.host.inkchromeoxide.InkchromeoxideStats

/**
 * 铬绿状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，绿份 / 碱比钳制与
 * 鲜绿饱和 / 发暗判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① greenParts 钳到 [0, 14]，越界计 clamped。
 * - ② alkaliRatio 钳到 [0, 1]，非有限浮点落 Failed 计 invalid；未设绿份时碱比上报被拒。
 * - ③ vividness = 绿份/14×0.7 + (1 − 碱比)×0.3，取 min(1) 后钳 [0,1]。
 * - ④ alkaliRatio > 0.7f 时 dull=true，计 dull（0.7 不判）。
 * - ⑤ 同绿份 / 同碱比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / dull）/ Empty（未设绿份）/ Failed。
 */
class InkchromeoxideHost {

    private companion object {
        /** 绿份下限（判据①）。 */
        const val GREEN_MIN = 0

        /** 绿份上限（判据①）。 */
        const val GREEN_MAX = 14

        /** 绿份折算基准：14 份时绿份项为 1（判据③）。 */
        const val GREEN_BASE = 14f

        /** 碱比下限（判据②）。 */
        const val ALKALI_MIN = 0f

        /** 碱比上限（判据②）。 */
        const val ALKALI_MAX = 1f

        /** 发暗闸门：碱比严格大于此值判 dull（判据④）。 */
        const val DULL_ABOVE = 0.7f

        /** 绿份项权重（判据③）。 */
        const val WEIGHT_GREEN = 0.7f

        /** 碱比项权重（判据③）。 */
        const val WEIGHT_ALKALI = 0.3f
    }

    /** 当前铬绿快照（不可变，外部只读）；未设绿份时规格为零值。 */
    var state: ChromeoxideState = ChromeoxideState(
        spec = ChromeoxideSpec(greenParts = GREEN_MIN, alkaliRatio = 0f),
        vividness = 0f,
        dull = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkchromeoxideStage = InkchromeoxideStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkchromeoxideMark = InkchromeoxideMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkchromeoxideStats = InkchromeoxideStats.Empty
        private set

    /** 当前绿份（已钳制）；null 表示未设绿份（Empty）。 */
    private var green: Int? = null

    /** 当前碱比（已钳制）。 */
    private var alkali: Float = 0f

    /** 是否已设绿份；未设落 Empty（判据⑥）。 */
    private var greenSet: Boolean = false

    /** 是否已设碱比；用于区分首次下发与同值幂等。 */
    private var alkaliSet: Boolean = false

    /** 上一条原始绿份；用于判据⑤幂等比对。 */
    private var rawGreen: Int? = null

    /** 上一条原始碱比；用于判据⑤幂等比对。 */
    private var rawAlkali: Float? = null

    /** 降级置位：发生过 clamped / dull 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkchromeoxideEvent): ChromeoxideState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkchromeoxideEvent.SetGreen -> onSetGreen(event.n)
            is InkchromeoxideEvent.SetAlkali -> onSetAlkali(event.v)
            is InkchromeoxideEvent.Reset -> onReset()
        }
    }

    private fun onSetGreen(raw: Int): ChromeoxideState {
        if (stage == InkchromeoxideStage.Failed) {
            return reject()
        }
        val stored = green
        if (greenSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkchromeoxideMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < GREEN_MIN || raw > GREEN_MAX
        green = raw.coerceIn(GREEN_MIN, GREEN_MAX)
        rawGreen = raw
        greenSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) InkchromeoxideMark.CLAMPED else InkchromeoxideMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAlkali(raw: Float): ChromeoxideState {
        if (stage == InkchromeoxideStage.Failed) {
            return reject()
        }
        // 判据⑥：未设绿份时碱比上报被拒，快照保持 Empty。
        if (!greenSet) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("碱比含非有限浮点值：$raw")
            return state
        }
        if (alkaliSet && rawAlkali != null && raw == rawAlkali) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkchromeoxideMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < ALKALI_MIN || raw > ALKALI_MAX
        alkali = raw.coerceIn(ALKALI_MIN, ALKALI_MAX)
        rawAlkali = raw
        alkaliSet = true
        val dull = dullOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (dull) {
            degraded = true
            stats = stats.copy(dullCount = stats.dullCount + 1)
        }
        lastMark = when {
            dull -> InkchromeoxideMark.DULL
            clamped -> InkchromeoxideMark.CLAMPED
            else -> InkchromeoxideMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 鲜绿饱和：绿份/14×0.7 + (1 − 碱比)×0.3，取 min(1) 后钳 [0,1]（判据③）。 */
    private fun vividnessOf(): Float {
        val greenPart = (green ?: 0).toFloat() / GREEN_BASE * WEIGHT_GREEN
        val alkaliPart = (1f - alkali) * WEIGHT_ALKALI
        val raw = min(1f, greenPart + alkaliPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 发暗：碱比严格大于 0.7（判据④）。 */
    private fun dullOf(): Boolean = alkali > DULL_ABOVE

    private fun onReset(): ChromeoxideState {
        green = null
        alkali = 0f
        greenSet = false
        alkaliSet = false
        rawGreen = null
        rawAlkali = null
        degraded = false
        reason = null
        stage = InkchromeoxideStage.Empty
        lastMark = InkchromeoxideMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkchromeoxideStage.Failed) {
            return
        }
        stage = when {
            !greenSet -> InkchromeoxideStage.Empty
            degraded -> InkchromeoxideStage.Degraded
            else -> InkchromeoxideStage.Ready
        }
    }

    private fun reject(): ChromeoxideState {
        lastMark = InkchromeoxideMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkchromeoxideStage.Failed
        lastMark = InkchromeoxideMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): ChromeoxideState {
        val spec = ChromeoxideSpec(greenParts = green ?: 0, alkaliRatio = alkali)
        state = ChromeoxideState(spec = spec, vividness = vividnessOf(), dull = dullOf())
        return state
    }
}
