package io.legado.app.core.host.inkchromegreen4

import io.legado.app.core.host.inkchromegreen4.Chromegreen4Spec
import io.legado.app.core.host.inkchromegreen4.Chromegreen4State
import io.legado.app.core.host.inkchromegreen4.Inkchromegreen4Event
import io.legado.app.core.host.inkchromegreen4.InkChromegreen4Mark
import io.legado.app.core.host.inkchromegreen4.InkChromegreen4Stage
import io.legado.app.core.host.inkchromegreen4.InkChromegreen4Stats

/**
 * 铬绿（chrome green）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，氧化份 / 铬比钳制与墨绿折算、花斑判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① oxide 钳到 [0, 19]，越界计 clamped。
 * - ② chromeRatio 钳到 [0, 1]，越界计 clamped；NaN / ±Inf 落 Failed 计 INVALID。
 * - ③ bottle = min(1, 氧化份/19×0.6 + 铬比×0.4)，取 min(1) 后钳到 [0,1]。
 * - ④ chromeRatio > 0.86f 时 speckled=true，计 speckled（0.86 不判）；花斑判定需
 *   铬比齐套，且只在 false→true 跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / speckled）/ Empty（未设氧化份）/ Failed；未设氧化份时铬比动作被拒。
 */
class InkChromegreen4Host {

    private companion object {
        /** 氧化份下限（判据①）。 */
        const val OXIDE_MIN = 0

        /** 氧化份上限（判据①）。 */
        const val OXIDE_MAX = 19

        /** 铬比下限（判据②）。 */
        const val CHROME_MIN = 0f

        /** 铬比上限（判据②）。 */
        const val CHROME_MAX = 1f

        /** 花斑闸门：铬比严格大于此值判 speckled（判据④）。 */
        const val SPECKLED_ABOVE = 0.86f

        /** 氧化份折合墨绿调权重（判据③）。 */
        const val WEIGHT_OXIDE = 0.6f

        /** 铬比折合墨绿调权重（判据③）。 */
        const val WEIGHT_CHROME = 0.4f

        /** 氧化份归一分母（判据③）。 */
        const val OXIDE_NORM = 19f

        /** 墨绿调归一上限（判据③）。 */
        const val BOTTLE_MAX = 1f
    }

    /** 当前铬绿快照（不可变，外部只读）；未设氧化份时规格为零值。 */
    var state: Chromegreen4State = Chromegreen4State(
        spec = Chromegreen4Spec(oxide = 0, chromeRatio = 0f),
        bottle = 0f,
        speckled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkChromegreen4Stage = InkChromegreen4Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkChromegreen4Mark = InkChromegreen4Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkChromegreen4Stats = InkChromegreen4Stats.Empty
        private set

    /** 当前归一后的氧化份。 */
    private var oxide: Int = 0

    /** 氧化份是否已设置；未设置落 Empty（判据⑥）。 */
    private var oxideSet: Boolean = false

    /** 当前归一后的铬比。 */
    private var chrome: Float = 0f

    /** 铬比是否已设置；未设置前不触发墨绿折算与花斑判定（边界守卫）。 */
    private var chromeSet: Boolean = false

    /** 当前墨绿调折算值。 */
    private var bottle: Float = 0f

    /** 当前是否花斑。 */
    private var speckled: Boolean = false

    /** 降级置位：发生过 clamped / speckled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkchromegreen4Event): Chromegreen4State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkchromegreen4Event.SetOxide -> onSetOxide(event.n)
            is Inkchromegreen4Event.SetChrome -> onSetChrome(event.v)
            Inkchromegreen4Event.Reset -> onReset()
        }
    }

    private fun onSetOxide(n: Int): Chromegreen4State {
        if (stage == InkChromegreen4Stage.Failed) {
            return reject()
        }
        val clamped = n < OXIDE_MIN || n > OXIDE_MAX
        val oxideClamped = n.coerceIn(OXIDE_MIN, OXIDE_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (oxideSet && oxide == oxideClamped && chrome == this.chrome) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkChromegreen4Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        oxide = oxideClamped
        oxideSet = true
        val wasSpeckled = speckled
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (speckled) {
            degraded = true
            if (!wasSpeckled) {
                stats = stats.copy(speckledCount = stats.speckledCount + 1)
            }
        }
        lastMark = when {
            speckled -> InkChromegreen4Mark.SPECKLED
            clamped -> InkChromegreen4Mark.CLAMPED
            else -> InkChromegreen4Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetChrome(v: Float): Chromegreen4State {
        if (stage == InkChromegreen4Stage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("铬比含非有限浮点值：$v")
            return state
        }
        // 判据⑥：未设氧化份时铬比动作被拒，快照保持空态。
        if (!oxideSet) {
            return reject()
        }
        val clamped = v < CHROME_MIN || v > CHROME_MAX
        val chromeClamped = v.coerceIn(CHROME_MIN, CHROME_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (chromeSet && chrome == chromeClamped && oxide == this.oxide) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkChromegreen4Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        chrome = chromeClamped
        chromeSet = true
        val wasSpeckled = speckled
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (speckled) {
            degraded = true
            if (!wasSpeckled) {
                stats = stats.copy(speckledCount = stats.speckledCount + 1)
            }
        }
        lastMark = when {
            speckled -> InkChromegreen4Mark.SPECKLED
            clamped -> InkChromegreen4Mark.CLAMPED
            else -> InkChromegreen4Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 墨绿调 = min(1, 氧化份/19×0.6 + 铬比×0.4)；花斑 = 铬比 > 0.86f（判据③④）。 */
    private fun recompute() {
        if (!oxideSet) {
            bottle = 0f
            speckled = false
            return
        }
        // W586 教训：第二字段未设前不回读花斑判定，避免拿默认值误判。
        if (!chromeSet) {
            bottle = 0f
            speckled = false
            return
        }
        val oxidePart = oxide.toFloat() / OXIDE_NORM * WEIGHT_OXIDE
        val chromePart = chrome * WEIGHT_CHROME
        val raw = oxidePart + chromePart
        bottle = minOf(BOTTLE_MAX, raw).coerceIn(0f, BOTTLE_MAX)
        speckled = chrome > SPECKLED_ABOVE
    }

    private fun onReset(): Chromegreen4State {
        oxide = 0
        oxideSet = false
        chrome = 0f
        chromeSet = false
        bottle = 0f
        speckled = false
        degraded = false
        stage = InkChromegreen4Stage.Empty
        reason = null
        lastMark = InkChromegreen4Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkChromegreen4Stage.Failed) {
            return
        }
        stage = when {
            !oxideSet -> InkChromegreen4Stage.Empty
            degraded -> InkChromegreen4Stage.Degraded
            else -> InkChromegreen4Stage.Ready
        }
    }

    private fun reject(): Chromegreen4State {
        lastMark = InkChromegreen4Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkChromegreen4Stage.Failed
        lastMark = InkChromegreen4Mark.INVALID
    }

    private fun publish(): Chromegreen4State {
        state = Chromegreen4State(
            spec = Chromegreen4Spec(oxide = oxide, chromeRatio = chrome),
            bottle = bottle,
            speckled = speckled,
        )
        return state
    }
}
