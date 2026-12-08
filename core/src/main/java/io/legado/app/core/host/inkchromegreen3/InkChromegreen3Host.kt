package io.legado.app.core.host.inkchromegreen3

import io.legado.app.core.host.inkchromegreen3.Chromegreen3Spec
import io.legado.app.core.host.inkchromegreen3.Chromegreen3State
import io.legado.app.core.host.inkchromegreen3.Inkchromegreen3Event
import io.legado.app.core.host.inkchromegreen3.Inkchromegreen3Mark
import io.legado.app.core.host.inkchromegreen3.Inkchromegreen3Stage
import io.legado.app.core.host.inkchromegreen3.Inkchromegreen3Stats

/**
 * 铬绿（chrome green）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，熔块 / 铬比钳制与翠绿折算、发浊判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① frit 钳到 [0, 18]，越界计 clamped。
 * - ② chromiumRatio 钳到 [0, 1]，越界计 clamped；NaN / ±Inf 落 Failed 计 INVALID。
 * - ③ emerald = 熔块/18×0.6 + 铬比×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ chromiumRatio > 0.88f 时 muddy=true，计 muddy（0.88 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / muddy）/ Empty（未设熔块）/ Failed；未设熔块时铬比动作被拒。
 */
class InkChromegreen3Host {

    private companion object {
        /** 熔块数下限（判据①）。 */
        const val FRIT_MIN = 0

        /** 熔块数上限（判据①）。 */
        const val FRIT_MAX = 18

        /** 铬比下限（判据②）。 */
        const val CHROM_MIN = 0f

        /** 铬比上限（判据②）。 */
        const val CHROM_MAX = 1f

        /** 发浊闸门：铬比严格大于此值判 muddy（判据④）。 */
        const val MUDDY_ABOVE = 0.88f

        /** 熔块折合翠绿调权重（判据③）。 */
        const val WEIGHT_FRIT = 0.6f

        /** 铬比折合翠绿调权重（判据③）。 */
        const val WEIGHT_CHROM = 0.4f

        /** 熔块归一分母（判据③）。 */
        const val FRIT_NORM = 18f

        /** 翠绿调归一上限（判据③）。 */
        const val EMERALD_MAX = 1f
    }

    /** 当前铬绿快照（不可变，外部只读）；未设熔块时规格为零值。 */
    var state: Chromegreen3State = Chromegreen3State(
        spec = Chromegreen3Spec(frit = 0, chromiumRatio = 0f),
        emerald = 0f,
        muddy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkchromegreen3Stage = Inkchromegreen3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkchromegreen3Mark = Inkchromegreen3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkchromegreen3Stats = Inkchromegreen3Stats.Empty
        private set

    /** 当前归一后的熔块数。 */
    private var frit: Int = 0

    /** 熔块数是否已设置；未设置落 Empty（判据⑥）。 */
    private var fritSet: Boolean = false

    /** 当前归一后的铬比。 */
    private var chromium: Float = 0f

    /** 铬比是否已设置；未设置前不触发翠绿折算与发浊判定（边界守卫）。 */
    private var chromSet: Boolean = false

    /** 当前翠绿调折算值。 */
    private var emerald: Float = 0f

    /** 当前是否发浊。 */
    private var muddy: Boolean = false

    /** 降级置位：发生过 clamped / muddy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkchromegreen3Event): Chromegreen3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkchromegreen3Event.SetFrit -> onSetFrit(event.n)
            is Inkchromegreen3Event.SetChromium -> onSetChromium(event.v)
            Inkchromegreen3Event.Reset -> onReset()
        }
    }

    private fun onSetFrit(n: Int): Chromegreen3State {
        if (stage == Inkchromegreen3Stage.Failed) {
            return reject()
        }
        val clamped = n < FRIT_MIN || n > FRIT_MAX
        val fritClamped = n.coerceIn(FRIT_MIN, FRIT_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (fritSet && frit == fritClamped && chromium == this.chromium) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkchromegreen3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        frit = fritClamped
        fritSet = true
        // 判据④：只在 false→true 跃迁时落一次坏账，重复落定事件不重复累计。
        val wasMuddy = muddy
        recompute()
        val muddyNow = muddy
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (muddyNow) {
            degraded = true
            if (!wasMuddy) {
                stats = stats.copy(muddyCount = stats.muddyCount + 1)
            }
        }
        lastMark = when {
            muddyNow -> Inkchromegreen3Mark.MUDDY
            clamped -> Inkchromegreen3Mark.CLAMPED
            else -> Inkchromegreen3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetChromium(v: Float): Chromegreen3State {
        if (stage == Inkchromegreen3Stage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("铬比含非有限浮点值：$v")
            return state
        }
        // 判据⑥：未设熔块时铬比动作被拒，快照保持空态。
        if (!fritSet) {
            return reject()
        }
        val clamped = v < CHROM_MIN || v > CHROM_MAX
        val chromClamped = v.coerceIn(CHROM_MIN, CHROM_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (chromSet && chromium == chromClamped && frit == this.frit) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkchromegreen3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        chromium = chromClamped
        chromSet = true
        // 判据④：只在 false→true 跃迁时落一次坏账，重复落定事件不重复累计。
        val wasMuddy = muddy
        recompute()
        val muddyNow = muddy
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (muddyNow) {
            degraded = true
            if (!wasMuddy) {
                stats = stats.copy(muddyCount = stats.muddyCount + 1)
            }
        }
        lastMark = when {
            muddyNow -> Inkchromegreen3Mark.MUDDY
            clamped -> Inkchromegreen3Mark.CLAMPED
            else -> Inkchromegreen3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 翠绿调 = min(1, 熔块/18×0.6 + 铬比×0.4)；发浊 = 铬比 > 0.88（判据③④）。 */
    private fun recompute() {
        if (!fritSet) {
            emerald = 0f
            muddy = false
            return
        }
        // W586 教训：第二字段未设前不回读发浊判定，避免拿默认值误判。
        if (!chromSet) {
            emerald = 0f
            muddy = false
            return
        }
        val fritPart = frit.toFloat() / FRIT_NORM * WEIGHT_FRIT
        val chromPart = chromium * WEIGHT_CHROM
        val raw = fritPart + chromPart
        emerald = minOf(EMERALD_MAX, raw).coerceIn(0f, EMERALD_MAX)
        muddy = chromium > MUDDY_ABOVE
    }

    private fun onReset(): Chromegreen3State {
        frit = 0
        fritSet = false
        chromium = 0f
        chromSet = false
        emerald = 0f
        muddy = false
        degraded = false
        stage = Inkchromegreen3Stage.Empty
        reason = null
        lastMark = Inkchromegreen3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkchromegreen3Stage.Failed) {
            return
        }
        stage = when {
            !fritSet -> Inkchromegreen3Stage.Empty
            degraded -> Inkchromegreen3Stage.Degraded
            else -> Inkchromegreen3Stage.Ready
        }
    }

    private fun reject(): Chromegreen3State {
        lastMark = Inkchromegreen3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkchromegreen3Stage.Failed
        lastMark = Inkchromegreen3Mark.INVALID
    }

    private fun publish(): Chromegreen3State {
        state = Chromegreen3State(
            spec = Chromegreen3Spec(frit = frit, chromiumRatio = chromium),
            emerald = emerald,
            muddy = muddy,
        )
        return state
    }
}
