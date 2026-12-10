package io.legado.app.core.host.inkmalachite5

import kotlin.math.min

import io.legado.app.core.host.inkmalachite5.Inkmalachite5Event
import io.legado.app.core.host.inkmalachite5.Inkmalachite5Mark
import io.legado.app.core.host.inkmalachite5.Inkmalachite5Stage
import io.legado.app.core.host.inkmalachite5.Inkmalachite5Stats
import io.legado.app.core.host.inkmalachite5.Malachite5Spec
import io.legado.app.core.host.inkmalachite5.Malachite5State

/**
 * 石绿状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，条带 / 绿比钳制与
 * 显纹判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① band 钳到 [0, 14]，越界计 clamped。
 * - ② greenRatio 钳到 [0, 1]；NaN / ±Inf 在钳制前拦截落 Failed 计 INVALID。
 * - ③ verdant = 条带/14×0.6 + 绿比×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ band >= 12 时 banded=true，计 banded（11 不判）。
 * - ⑤ 同条带 / 同绿比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / banded）/ Empty（未设条带）/ Failed。
 *
 * 幂等口径（D5）：守卫按本维原始入参 + 已设标志比对，不拿钳制后回读值比对。
 */
class Inkmalachite5Host {

    private companion object {
        /** 条带下限（判据①）。 */
        const val BAND_MIN = 0

        /** 条带上限（判据①）。 */
        const val BAND_MAX = 14

        /** 绿比下限（判据②）。 */
        const val GREEN_MIN = 0f

        /** 绿比上限（判据②）。 */
        const val GREEN_MAX = 1f

        /** 显纹阈值：条带大于等于此值判 banded（判据④）。 */
        const val BANDED_AT = 12

        /** 条带折合苍翠调权重（判据③）。 */
        const val WEIGHT_BAND = 0.6f

        /** 绿比折合苍翠调权重（判据③）。 */
        const val WEIGHT_GREEN = 0.4f
    }

    /** 当前石绿快照（不可变，外部只读）；未设条带时规格为零值。 */
    var state: Malachite5State = Malachite5State(
        spec = Malachite5Spec(band = 0, greenRatio = 0f),
        verdant = 0f,
        banded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkmalachite5Stage = Inkmalachite5Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkmalachite5Mark = Inkmalachite5Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkmalachite5Stats = Inkmalachite5Stats.Empty
        private set

    /** 当前条带层数；null 表示未设条带（Empty）。 */
    private var band: Int? = null

    /** 当前绿比（判据②）。 */
    private var green: Float = 0f

    /** 是否已设过条带；未设落 Empty（判据⑥）。 */
    private var bandSet: Boolean = false

    /** 绿比是否已设过；用于区分首次下发与同值幂等。 */
    private var greenSet: Boolean = false

    /** 显纹判定是否已有条带 setter 成功回读；首字段未配给时默认值不参与从属判定。 */
    private var bandedSet: Boolean = false

    /** 上一条原始条带；幂等守卫按 raw 入参比对（判据⑤）。 */
    private var lastRawBand: Int? = null

    /** 上一条原始绿比；幂等守卫按 raw 入参比对（判据⑤）。 */
    private var lastRawGreen: Float? = null

    /** 降级置位：发生过 clamped / banded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkmalachite5Event): Malachite5State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkmalachite5Event.SetBand -> onSetBand(event.n)
            is Inkmalachite5Event.SetGreen -> onSetGreen(event.v)
            is Inkmalachite5Event.Reset -> onReset()
        }
    }

    private fun onSetBand(raw: Int): Malachite5State {
        if (stage == Inkmalachite5Stage.Failed) {
            return reject()
        }
        if (bandSet && lastRawBand != null && raw == lastRawBand) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkmalachite5Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val wasBanded = bandedOf()
        val clamped = raw < BAND_MIN || raw > BAND_MAX
        band = raw.coerceIn(BAND_MIN, BAND_MAX)
        bandSet = true
        bandedSet = true
        lastRawBand = raw
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        // 判据④：只在 false→true 跃迁时落一次显纹坏账，同态不双计。
        val bandedNow = bandedOf()
        if (bandedNow) {
            degraded = true
            if (!wasBanded) {
                stats = stats.copy(bandedCount = stats.bandedCount + 1)
            }
        }
        lastMark = when {
            bandedNow -> Inkmalachite5Mark.BANDED
            clamped -> Inkmalachite5Mark.CLAMPED
            else -> Inkmalachite5Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGreen(raw: Float): Malachite5State {
        if (stage == Inkmalachite5Stage.Failed) {
            return reject()
        }
        if (!bandSet) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("绿比含非有限浮点值：$raw")
            return state
        }
        if (greenSet && lastRawGreen != null && raw == lastRawGreen) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkmalachite5Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < GREEN_MIN || raw > GREEN_MAX
        green = raw.coerceIn(GREEN_MIN, GREEN_MAX)
        greenSet = true
        lastRawGreen = raw
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Inkmalachite5Mark.CLAMPED else Inkmalachite5Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Malachite5State {
        band = null
        green = 0f
        bandSet = false
        greenSet = false
        bandedSet = false
        lastRawBand = null
        lastRawGreen = null
        degraded = false
        reason = null
        stage = Inkmalachite5Stage.Empty
        lastMark = Inkmalachite5Mark.PLAIN
        return publish()
    }

    /** 苍翠调：条带/14×0.6 + 绿比×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun verdantOf(): Float {
        val bandPart = (band ?: 0).toFloat() / BAND_MAX.toFloat() * WEIGHT_BAND
        val greenPart = green * WEIGHT_GREEN
        val raw = min(1f, bandPart + greenPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 显纹：条带大于等于 12（判据④）；仅条带 setter 成功后回读。 */
    private fun bandedOf(): Boolean = bandedSet && (band ?: 0) >= BANDED_AT

    private fun refreshStage() {
        if (stage == Inkmalachite5Stage.Failed) {
            return
        }
        stage = when {
            !bandSet -> Inkmalachite5Stage.Empty
            degraded -> Inkmalachite5Stage.Degraded
            else -> Inkmalachite5Stage.Ready
        }
    }

    private fun reject(): Malachite5State {
        lastMark = Inkmalachite5Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkmalachite5Stage.Failed
        lastMark = Inkmalachite5Mark.INVALID
    }

    private fun publish(): Malachite5State {
        val spec = Malachite5Spec(band = band ?: 0, greenRatio = green)
        state = Malachite5State(spec = spec, verdant = verdantOf(), banded = bandedOf())
        return state
    }
}
