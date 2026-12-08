package io.legado.app.core.host.inkbonewhite2

import kotlin.math.min

import io.legado.app.core.host.inkbonewhite2.Bonewhite2Spec
import io.legado.app.core.host.inkbonewhite2.Bonewhite2State
import io.legado.app.core.host.inkbonewhite2.Inkbonewhite2Event
import io.legado.app.core.host.inkbonewhite2.Inkbonewhite2Mark
import io.legado.app.core.host.inkbonewhite2.Inkbonewhite2Stage
import io.legado.app.core.host.inkbonewhite2.Inkbonewhite2Stats

/**
 * 骨白（bone white）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，灰份 / 石灰比钳制与象牙调折算、粉化判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① ash 钳到 [0, 20]，越界计 clamped。
 * - ② limeRatio 钳到 [0, 1]，越界计 clamped；NaN / ±Inf 落 Failed 计 INVALID。
 * - ③ ivory = 灰份/20×0.6 + 石灰比×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ limeRatio > 0.86f 时 chalky=true，计 chalky（0.86 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / chalky）/ Empty（未设灰份）/ Failed；未设灰份时石灰比动作被拒。
 */
class Inkbonewhite2Host {

    private companion object {
        /** 灰份下限（判据①）。 */
        const val ASH_MIN = 0

        /** 灰份上限（判据①）。 */
        const val ASH_MAX = 20

        /** 石灰比下限（判据②）。 */
        const val LIME_MIN = 0f

        /** 石灰比上限（判据②）。 */
        const val LIME_MAX = 1f

        /** 粉化闸门：石灰比严格大于此值判 chalky（判据④）。 */
        const val CHALKY_ABOVE = 0.86f

        /** 灰份折合象牙调权重（判据③）。 */
        const val WEIGHT_ASH = 0.6f

        /** 石灰比折合象牙调权重（判据③）。 */
        const val WEIGHT_LIME = 0.4f

        /** 灰份归一分母（判据③）。 */
        const val ASH_NORM = 20f

        /** 象牙调归一上限（判据③）。 */
        const val IVORY_MAX = 1f
    }

    /** 当前骨白快照（不可变，外部只读）；未设灰份时规格为零值。 */
    var state: Bonewhite2State = Bonewhite2State(
        spec = Bonewhite2Spec(ash = 0, limeRatio = 0f),
        ivory = 0f,
        chalky = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkbonewhite2Stage = Inkbonewhite2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkbonewhite2Mark = Inkbonewhite2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkbonewhite2Stats = Inkbonewhite2Stats.Empty
        private set

    /** 当前归一后的灰份。 */
    private var ash: Int = 0

    /** 灰份是否已设置；未设置落 Empty（判据⑥）。 */
    private var ashSet: Boolean = false

    /** 当前归一后的石灰比。 */
    private var lime: Float = 0f

    /** 石灰比是否已设置；未设置前不触发象牙调折算与粉化判定（边界守卫）。 */
    private var limeSet: Boolean = false

    /** 当前象牙调折算值。 */
    private var ivory: Float = 0f

    /** 当前是否粉化。 */
    private var chalky: Boolean = false

    /** 降级置位：发生过 clamped / chalky 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkbonewhite2Event): Bonewhite2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkbonewhite2Event.SetAsh -> onSetAsh(event.n)
            is Inkbonewhite2Event.SetLime -> onSetLime(event.v)
            Inkbonewhite2Event.Reset -> onReset()
        }
    }

    private fun onSetAsh(n: Int): Bonewhite2State {
        if (stage == Inkbonewhite2Stage.Failed) {
            return reject()
        }
        val clamped = n < ASH_MIN || n > ASH_MAX
        val ashClamped = n.coerceIn(ASH_MIN, ASH_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (ashSet && ash == ashClamped && lime == this.lime) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkbonewhite2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        ash = ashClamped
        ashSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (chalky) {
            degraded = true
            stats = stats.copy(chalkyCount = stats.chalkyCount + 1)
        }
        lastMark = when {
            chalky -> Inkbonewhite2Mark.CHALKY
            clamped -> Inkbonewhite2Mark.CLAMPED
            else -> Inkbonewhite2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLime(v: Float): Bonewhite2State {
        if (stage == Inkbonewhite2Stage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("石灰比含非有限浮点值：$v")
            return state
        }
        // 判据⑥：未设灰份时石灰比动作被拒，快照保持空态。
        if (!ashSet) {
            return reject()
        }
        val clamped = v < LIME_MIN || v > LIME_MAX
        val limeClamped = v.coerceIn(LIME_MIN, LIME_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (limeSet && lime == limeClamped && ash == this.ash) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkbonewhite2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        lime = limeClamped
        limeSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (chalky) {
            degraded = true
            stats = stats.copy(chalkyCount = stats.chalkyCount + 1)
        }
        lastMark = when {
            chalky -> Inkbonewhite2Mark.CHALKY
            clamped -> Inkbonewhite2Mark.CLAMPED
            else -> Inkbonewhite2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 象牙调 = min(1, 灰份/20×0.6 + 石灰比×0.4)；粉化 = 石灰比 > 0.86（判据③④）。 */
    private fun recompute() {
        if (!ashSet) {
            ivory = 0f
            chalky = false
            return
        }
        // W586 教训：第二字段未设前不回读粉化判定，避免拿默认值误判。
        if (!limeSet) {
            ivory = 0f
            chalky = false
            return
        }
        val ashPart = ash.toFloat() / ASH_NORM * WEIGHT_ASH
        val limePart = lime * WEIGHT_LIME
        val raw = ashPart + limePart
        ivory = min(IVORY_MAX, raw).coerceIn(0f, IVORY_MAX)
        chalky = lime > CHALKY_ABOVE
    }

    private fun onReset(): Bonewhite2State {
        ash = 0
        ashSet = false
        lime = 0f
        limeSet = false
        ivory = 0f
        chalky = false
        degraded = false
        stage = Inkbonewhite2Stage.Empty
        reason = null
        lastMark = Inkbonewhite2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkbonewhite2Stage.Failed) {
            return
        }
        stage = when {
            !ashSet -> Inkbonewhite2Stage.Empty
            degraded -> Inkbonewhite2Stage.Degraded
            else -> Inkbonewhite2Stage.Ready
        }
    }

    private fun reject(): Bonewhite2State {
        lastMark = Inkbonewhite2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkbonewhite2Stage.Failed
        lastMark = Inkbonewhite2Mark.INVALID
    }

    private fun publish(): Bonewhite2State {
        state = Bonewhite2State(
            spec = Bonewhite2Spec(ash = ash, limeRatio = lime),
            ivory = ivory,
            chalky = chalky,
        )
        return state
    }
}
