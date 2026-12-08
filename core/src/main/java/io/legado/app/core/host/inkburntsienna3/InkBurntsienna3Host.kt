package io.legado.app.core.host.inkburntsienna3

import kotlin.math.min

import io.legado.app.core.host.inkburntsienna3.Burntsienna3Spec
import io.legado.app.core.host.inkburntsienna3.Burntsienna3State
import io.legado.app.core.host.inkburntsienna3.Inkburntsienna3Event
import io.legado.app.core.host.inkburntsienna3.Inkburntsienna3Mark
import io.legado.app.core.host.inkburntsienna3.Inkburntsienna3Stage
import io.legado.app.core.host.inkburntsienna3.Inkburntsienna3Stats

/**
 * 熟赭配色状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，烧结 / 铁比钳制、
 * 赭红调折算与发粉判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① sinter 钳到 [0, 15]，越界计 clamped。
 * - ② ironRatio 钳到 [0, 1]，越界计 clamped；NaN / Inf 落 Failed 计 invalid。
 * - ③ russet = 烧结/15×0.6 + 铁比×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ ironRatio < 0.25f 时 chalky=true，计 chalky（0.25 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / chalky）/ Empty（未设烧结）/ Failed；未设烧结时铁比动作被拒。
 */
class InkBurntsienna3Host {

    private companion object {
        /** 烧结度下限（判据①）。 */
        const val SINTER_MIN = 0

        /** 烧结度上限（判据①）。 */
        const val SINTER_MAX = 15

        /** 铁比下限（判据②）。 */
        const val IRON_MIN = 0f

        /** 铁比上限（判据②）。 */
        const val IRON_MAX = 1f

        /** 发粉闸门：铁比严格小于此值判 chalky（判据④）。 */
        const val CHALKY_BELOW = 0.25f

        /** 烧结度折合赭红调权重（判据③）。 */
        const val WEIGHT_SINTER = 0.6f

        /** 铁比折合赭红调权重（判据③）。 */
        const val WEIGHT_IRON = 0.4f

        /** 烧结度归一分母（判据③）。 */
        const val SINTER_NORM = 15f

        /** 赭红调归一上限（判据③）。 */
        const val RUSSET_MAX = 1f
    }

    /** 当前熟赭快照（不可变，外部只读）；未设烧结时规格为零值。 */
    var state: Burntsienna3State = Burntsienna3State(
        spec = Burntsienna3Spec(sinter = 0, ironRatio = 0f),
        russet = 0f,
        chalky = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkburntsienna3Stage = Inkburntsienna3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkburntsienna3Mark = Inkburntsienna3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkburntsienna3Stats = Inkburntsienna3Stats.Empty
        private set

    /** 当前归一后的烧结度。 */
    private var sinter: Int = 0

    /** 烧结度是否已设置；未设置落 Empty（判据⑥）。 */
    private var sinterSet: Boolean = false

    /** 当前归一后的铁比。 */
    private var iron: Float = 0f

    /** 铁比是否已设置；未设置前不触发赭红调折算与发粉判定（边界守卫）。 */
    private var ironSet: Boolean = false

    /** 当前赭红调折算值。 */
    private var russet: Float = 0f

    /** 当前是否发粉。 */
    private var chalky: Boolean = false

    /** 降级置位：发生过 clamped / chalky 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkburntsienna3Event): Burntsienna3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkburntsienna3Event.SetSinter -> onSetSinter(event.n)
            is Inkburntsienna3Event.SetIron -> onSetIron(event.v)
            Inkburntsienna3Event.Reset -> onReset()
        }
    }

    private fun onSetSinter(n: Int): Burntsienna3State {
        if (stage == Inkburntsienna3Stage.Failed) {
            return reject()
        }
        val clamped = n < SINTER_MIN || n > SINTER_MAX
        val sinterClamped = n.coerceIn(SINTER_MIN, SINTER_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (sinterSet && sinter == sinterClamped && iron == this.iron) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkburntsienna3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        sinter = sinterClamped
        sinterSet = true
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
            chalky -> Inkburntsienna3Mark.CHALKY
            clamped -> Inkburntsienna3Mark.CLAMPED
            else -> Inkburntsienna3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetIron(v: Float): Burntsienna3State {
        if (stage == Inkburntsienna3Stage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("铁比含非有限浮点值：$v")
            return state
        }
        // 判据⑥：未设烧结时铁比动作被拒，快照保持空态。
        if (!sinterSet) {
            return reject()
        }
        val clamped = v < IRON_MIN || v > IRON_MAX
        val ironClamped = v.coerceIn(IRON_MIN, IRON_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (ironSet && iron == ironClamped && sinter == this.sinter) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkburntsienna3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        iron = ironClamped
        ironSet = true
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
            chalky -> Inkburntsienna3Mark.CHALKY
            clamped -> Inkburntsienna3Mark.CLAMPED
            else -> Inkburntsienna3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 赭红调 = min(1, 烧结/15×0.6 + 铁比×0.4)；发粉 = 铁比 < 0.25（判据③④）。 */
    private fun recompute() {
        if (!sinterSet) {
            russet = 0f
            chalky = false
            return
        }
        // W586 教训：第二字段未设前不回读发粉判定，避免拿默认值误判。
        if (!ironSet) {
            russet = 0f
            chalky = false
            return
        }
        val sinterPart = sinter.toFloat() / SINTER_NORM * WEIGHT_SINTER
        val ironPart = iron * WEIGHT_IRON
        val raw = sinterPart + ironPart
        russet = min(RUSSET_MAX, raw).coerceIn(0f, RUSSET_MAX)
        chalky = iron < CHALKY_BELOW
    }

    private fun onReset(): Burntsienna3State {
        sinter = 0
        sinterSet = false
        iron = 0f
        ironSet = false
        russet = 0f
        chalky = false
        degraded = false
        stage = Inkburntsienna3Stage.Empty
        reason = null
        lastMark = Inkburntsienna3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkburntsienna3Stage.Failed) {
            return
        }
        stage = when {
            !sinterSet -> Inkburntsienna3Stage.Empty
            degraded -> Inkburntsienna3Stage.Degraded
            else -> Inkburntsienna3Stage.Ready
        }
    }

    private fun reject(): Burntsienna3State {
        lastMark = Inkburntsienna3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkburntsienna3Stage.Failed
        lastMark = Inkburntsienna3Mark.INVALID
    }

    private fun publish(): Burntsienna3State {
        state = Burntsienna3State(
            spec = Burntsienna3Spec(sinter = sinter, ironRatio = iron),
            russet = russet,
            chalky = chalky,
        )
        return state
    }
}
