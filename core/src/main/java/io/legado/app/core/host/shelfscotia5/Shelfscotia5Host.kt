package io.legado.app.core.host.shelfscotia5

import io.legado.app.core.host.shelfscotia5.Scotia5Spec
import io.legado.app.core.host.shelfscotia5.Scotia5State
import io.legado.app.core.host.shelfscotia5.Shelfscotia5Event
import io.legado.app.core.host.shelfscotia5.Shelfscotia5Mark
import io.legado.app.core.host.shelfscotia5.Shelfscotia5Stage
import io.legado.app.core.host.shelfscotia5.Shelfscotia5Stats

/**
 * 凹弧线脚状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，弧深 / 唇厚钳制与夹窄判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① channelMm 钳到 [4, 60]，越界计 clamped。
 * - ② lipMm 钳到 [6, 50]，越界计 clamped。
 * - ③ shadow = min(1, 弧深/60×0.55 + 唇厚/50×0.45)，钳到 [0,1]。
 * - ④ channelMm < 12 时 pinched=true，计 pinched（12 不判）。
 * - ⑤ 同一 (channelMm, lipMm) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / pinched）/ Empty（未设弧深）/ Failed。
 * - ⑦ 未设弧深时唇厚动作被拒，计 rejected。
 */
class Shelfscotia5Host {

    private companion object {
        /** 弧深下限 mm（判据①）。 */
        const val CHANNEL_MIN = 4

        /** 弧深上限 mm（判据①）。 */
        const val CHANNEL_MAX = 60

        /** 唇厚下限 mm（判据②）。 */
        const val LIP_MIN = 6

        /** 唇厚上限 mm（判据②）。 */
        const val LIP_MAX = 50

        /** 夹窄阈值：弧深严格小于此值判 pinched（判据④）。 */
        const val PINCHED_BELOW = 12

        /** 弧深折合阴影层次权重（判据③）。 */
        const val WEIGHT_CHANNEL = 0.55f

        /** 唇厚折合阴影层次权重（判据③）。 */
        const val WEIGHT_LIP = 0.45f

        /** 弧深归一满量程 mm（判据③）。 */
        const val CHANNEL_FULL = 60f

        /** 唇厚归一满量程 mm（判据③）。 */
        const val LIP_FULL = 50f
    }

    /** 当前线脚快照（不可变，外部只读）；未设弧深时规格为下限值。 */
    var state: Scotia5State = Scotia5State(
        spec = Scotia5Spec(channelMm = CHANNEL_MIN, lipMm = LIP_MIN),
        shadow = 0f,
        pinched = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfscotia5Stage = Shelfscotia5Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfscotia5Mark = Shelfscotia5Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfscotia5Stats = Shelfscotia5Stats.Empty
        private set

    /** 弧深是否已设置；未设置落 Empty（判据⑥）。 */
    private var channelSet: Boolean = false
    /** 唇厚是否已设置；未设置前钳后默认值与初值相撞会被误判幂等。 */
    private var lipSet: Boolean = false

    /** 当前归一后的弧深 mm。 */
    private var channel: Int = CHANNEL_MIN

    /** 当前归一后的唇厚 mm。 */
    private var lip: Int = LIP_MIN

    /** 当前阴影层次。 */
    private var shadow: Float = 0f

    /** 当前是否夹窄。 */
    private var pinched: Boolean = false

    /** 降级置位：发生过 clamped / pinched 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfscotia5Event): Scotia5State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfscotia5Event.SetChannel -> onSetChannel(event.mm)
            is Shelfscotia5Event.SetLip -> onSetLip(event.mm)
            Shelfscotia5Event.Reset -> onReset()
        }
    }

    private fun onSetChannel(mm: Int): Scotia5State {
        if (stage == Shelfscotia5Stage.Failed) {
            return reject()
        }
        val clamped = mm < CHANNEL_MIN || mm > CHANNEL_MAX
        val channelClamped = mm.coerceIn(CHANNEL_MIN, CHANNEL_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (channelSet && channelClamped == channel && lip == this.lip) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfscotia5Mark.IDEMPOTENT
            return publish()
        }

        channel = channelClamped
        channelSet = true
        val wasPinched = pinched
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (pinched && !wasPinched) {
            degraded = true
            stats = stats.copy(pinchedCount = stats.pinchedCount + 1)
        }
        lastMark = when {
            pinched -> Shelfscotia5Mark.PINCHED
            clamped -> Shelfscotia5Mark.CLAMPED
            else -> Shelfscotia5Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLip(mm: Int): Scotia5State {
        if (stage == Shelfscotia5Stage.Failed) {
            return reject()
        }
        // 判据⑦：未设弧深时唇厚动作被拒，快照保持空态。
        if (!channelSet) {
            return reject()
        }

        val clamped = mm < LIP_MIN || mm > LIP_MAX
        val lipClamped = mm.coerceIn(LIP_MIN, LIP_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (lipSet && lipClamped == lip && channel == this.channel) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfscotia5Mark.IDEMPOTENT
            return publish()
        }

        lip = lipClamped
        lipSet = true
        val wasPinched = pinched
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (pinched && !wasPinched) {
            degraded = true
            stats = stats.copy(pinchedCount = stats.pinchedCount + 1)
        }
        lastMark = when {
            pinched -> Shelfscotia5Mark.PINCHED
            clamped -> Shelfscotia5Mark.CLAMPED
            else -> Shelfscotia5Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 阴影层次 = 弧深/60×0.55 + 唇厚/50×0.45，钳到 [0,1]；夹窄 = 弧深 < 12（判据③④）。 */
    private fun recompute() {
        val channelPart = channel.toFloat() / CHANNEL_FULL * WEIGHT_CHANNEL
        val lipPart = lip.toFloat() / LIP_FULL * WEIGHT_LIP
        shadow = minOf(1f, channelPart + lipPart).coerceIn(0f, 1f)
        pinched = channel < PINCHED_BELOW
    }

    private fun onReset(): Scotia5State {
        channelSet = false
        lipSet = false
        channel = CHANNEL_MIN
        lip = LIP_MIN
        shadow = 0f
        pinched = false
        degraded = false
        stage = Shelfscotia5Stage.Empty
        reason = null
        lastMark = Shelfscotia5Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfscotia5Stage.Failed) {
            return
        }
        stage = when {
            !channelSet -> Shelfscotia5Stage.Empty
            degraded -> Shelfscotia5Stage.Degraded
            else -> Shelfscotia5Stage.Ready
        }
    }

    private fun reject(): Scotia5State {
        lastMark = Shelfscotia5Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Scotia5State {
        state = Scotia5State(
            spec = Scotia5Spec(channelMm = channel, lipMm = lip),
            shadow = shadow,
            pinched = pinched,
        )
        return state
    }
}
