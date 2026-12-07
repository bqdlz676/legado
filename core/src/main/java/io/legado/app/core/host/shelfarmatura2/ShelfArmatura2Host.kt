package io.legado.app.core.host.shelfarmatura2

import io.legado.app.core.host.shelfarmatura2.Armatura2Spec
import io.legado.app.core.host.shelfarmatura2.Armatura2State
import io.legado.app.core.host.shelfarmatura2.Shelfarmatura2Event
import io.legado.app.core.host.shelfarmatura2.ShelfArmatura2Mark
import io.legado.app.core.host.shelfarmatura2.ShelfArmatura2Stage
import io.legado.app.core.host.shelfarmatura2.ShelfArmatura2Stats

/**
 * 托臂（armatura）状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，托石 / 柱头钳制与
 * 开裂判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① corbels 钳到 [2, 10]，越界计 clamped。
 * - ② capitalMm 钳到 [80, 420]，越界计 clamped；未设托石数时 SetCapital 拒入。
 * - ③ brace = 托石/10×0.5 + 柱头厚/420×0.5，取 min(1) 后钳到 [0,1]。
 * - ④ capitalMm < 130mm 时 cracked=true，计 cracked（130 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / cracked）/ Empty（未设托石数）/ Failed；未设托石数时柱头动作被拒。
 */
class ShelfArmatura2Host {

    private companion object {
        /** 托石数下限（判据①）。 */
        const val CORBELS_MIN = 2

        /** 托石数上限（判据①）。 */
        const val CORBELS_MAX = 10

        /** 柱头厚下限 mm（判据②）。 */
        const val CAPITAL_MIN = 80

        /** 柱头厚上限 mm（判据②）。 */
        const val CAPITAL_MAX = 420

        /** 开裂阈值：柱头厚严格小于此值判 cracked（判据④）。 */
        const val CRACK_BELOW = 130

        /** 托石折合支撑感权重（判据③）。 */
        const val WEIGHT_CORBELS = 0.5f

        /** 柱头厚折合支撑感权重（判据③）。 */
        const val WEIGHT_CAPITAL = 0.5f

        /** 托石归一分母（判据③）。 */
        const val CORBELS_NORM = 10f

        /** 柱头厚归一分母 mm（判据③）。 */
        const val CAPITAL_NORM = 420f

        /** 支撑感归一上限（判据③）。 */
        const val BRACE_MAX = 1f
    }

    /** 当前托臂快照（不可变，外部只读）；未设托石数时规格为零值。 */
    var state: Armatura2State = Armatura2State(
        spec = Armatura2Spec(corbels = 0, capitalMm = 0),
        brace = 0f,
        cracked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfArmatura2Stage = ShelfArmatura2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfArmatura2Mark = ShelfArmatura2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfArmatura2Stats = ShelfArmatura2Stats.Empty
        private set

    /** 当前归一后的托石数。 */
    private var corbels: Int = 0

    /** 托石数是否已设置；未设置落 Empty（判据⑥）。 */
    private var corbelsSet: Boolean = false

    /** 当前归一后的柱头厚 mm。 */
    private var capital: Int = 0

    /** 柱头厚是否已设置；未设置前不触发支撑感折算与开裂判定（边界守卫）。 */
    private var capitalSet: Boolean = false

    /** 当前支撑感折算值。 */
    private var brace: Float = 0f

    /** 当前是否开裂。 */
    private var cracked: Boolean = false

    /** 降级置位：发生过 clamped / cracked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfarmatura2Event): Armatura2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfarmatura2Event.SetCorbels -> onSetCorbels(event.n)
            is Shelfarmatura2Event.SetCapital -> onSetCapital(event.mm)
            Shelfarmatura2Event.Reset -> onReset()
        }
    }

    private fun onSetCorbels(n: Int): Armatura2State {
        if (stage == ShelfArmatura2Stage.Failed) {
            return reject()
        }
        val clamped = n < CORBELS_MIN || n > CORBELS_MAX
        val corbelsClamped = n.coerceIn(CORBELS_MIN, CORBELS_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (corbelsSet && corbels == corbelsClamped && capital == this.capital) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfArmatura2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        corbels = corbelsClamped
        corbelsSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (cracked) {
            degraded = true
            stats = stats.copy(crackedCount = stats.crackedCount + 1)
        }
        lastMark = when {
            cracked -> ShelfArmatura2Mark.CRACKED
            clamped -> ShelfArmatura2Mark.CLAMPED
            else -> ShelfArmatura2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCapital(mm: Int): Armatura2State {
        if (stage == ShelfArmatura2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设托石数时柱头动作被拒，快照保持空态。
        if (!corbelsSet) {
            return reject()
        }
        val clamped = mm < CAPITAL_MIN || mm > CAPITAL_MAX
        val capitalClamped = mm.coerceIn(CAPITAL_MIN, CAPITAL_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (capitalSet && capital == capitalClamped && corbels == this.corbels) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfArmatura2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        capital = capitalClamped
        capitalSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (cracked) {
            degraded = true
            stats = stats.copy(crackedCount = stats.crackedCount + 1)
        }
        lastMark = when {
            cracked -> ShelfArmatura2Mark.CRACKED
            clamped -> ShelfArmatura2Mark.CLAMPED
            else -> ShelfArmatura2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 支撑感 = min(1, 托石/10×0.5 + 柱头厚/420×0.5)；开裂 = 柱头厚 < 130mm（判据③④）。 */
    private fun recompute() {
        if (!corbelsSet) {
            brace = 0f
            cracked = false
            return
        }
        // W586 教训：第二字段未设前不回读开裂判定，避免拿默认值误判。
        if (!capitalSet) {
            brace = 0f
            cracked = false
            return
        }
        val corbelPart = corbels.toFloat() / CORBELS_NORM * WEIGHT_CORBELS
        val capitalPart = capital.toFloat() / CAPITAL_NORM * WEIGHT_CAPITAL
        val raw = corbelPart + capitalPart
        brace = minOf(BRACE_MAX, raw).coerceIn(0f, BRACE_MAX)
        cracked = capital < CRACK_BELOW
    }

    private fun onReset(): Armatura2State {
        corbels = 0
        corbelsSet = false
        capital = 0
        capitalSet = false
        brace = 0f
        cracked = false
        degraded = false
        stage = ShelfArmatura2Stage.Empty
        reason = null
        lastMark = ShelfArmatura2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfArmatura2Stage.Failed) {
            return
        }
        stage = when {
            !corbelsSet -> ShelfArmatura2Stage.Empty
            degraded -> ShelfArmatura2Stage.Degraded
            else -> ShelfArmatura2Stage.Ready
        }
    }

    private fun reject(): Armatura2State {
        lastMark = ShelfArmatura2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /**
     * Failed 收口（预留）：本包两字段恒为 Int，不存在 NaN / 无穷大入口，当前公共事件不可达；
     * 后续若接入浮点事件，须先补有限值校验再激活本分支。
     */
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfArmatura2Stage.Failed
        lastMark = ShelfArmatura2Mark.INVALID
    }

    private fun publish(): Armatura2State {
        state = Armatura2State(
            spec = Armatura2Spec(corbels = corbels, capitalMm = capital),
            brace = brace,
            cracked = cracked,
        )
        return state
    }
}
