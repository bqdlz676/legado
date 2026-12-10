package io.legado.app.core.host.shelfspicatum

import io.legado.app.core.host.shelfspicatum.SpicatumSpec
import io.legado.app.core.host.shelfspicatum.SpicatumState
import io.legado.app.core.host.shelfspicatum.ShelfspicatumEvent
import io.legado.app.core.host.shelfspicatum.ShelfspicatumMark
import io.legado.app.core.host.shelfspicatum.ShelfspicatumStage
import io.legado.app.core.host.shelfspicatum.ShelfspicatumStats

/**
 * 麦穗饰（spicatum）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，穗数 / 秆长钳制与稀疏判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① ears 钳到 [1, 16]，越界计 clamped。
 * - ② stalkMm 钳到 [100, 800]，越界计 clamped。
 * - ③ fullness = min(1, 穗数/16×0.7 + 秆长/800×0.3)，钳到 [0,1]。
 * - ④ ears < 4 时 sparse=true，计 sparse（4 不判）。
 * - ⑤ 同一 (ears, stalkMm) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / sparse）/ Empty（未设穗数）/ Failed。
 * - ⑦ 未设穗数时秆长动作被拒，计 rejected。
 */
class ShelfspicatumHost {

    private companion object {
        /** 穗数下限（判据①）。 */
        const val EARS_MIN = 1

        /** 穗数上限（判据①）。 */
        const val EARS_MAX = 16

        /** 秆长下限 mm（判据②）。 */
        const val STALK_MIN = 100

        /** 秆长上限 mm（判据②）。 */
        const val STALK_MAX = 800

        /** 稀疏阈值：穗数严格小于此值判 sparse（判据④）。 */
        const val SPARSE_BELOW = 4

        /** 穗数折合丰茂度权重（判据③）。 */
        const val WEIGHT_EARS = 0.7f

        /** 秆长折合丰茂度权重（判据③）。 */
        const val WEIGHT_STALK = 0.3f

        /** 穗数归一满量程（判据③）。 */
        const val EARS_FULL = 16f

        /** 秆长归一满量程（判据③）。 */
        const val STALK_FULL = 800f
    }

    /** 当前麦穗饰快照（不可变，外部只读）；未设穗数时规格为零值。 */
    var state: SpicatumState = SpicatumState(
        spec = SpicatumSpec(ears = EARS_MIN, stalkMm = STALK_MIN),
        fullness = 0f,
        sparse = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfspicatumStage = ShelfspicatumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfspicatumMark = ShelfspicatumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfspicatumStats = ShelfspicatumStats.Empty
        private set

    /** 穗数是否已设置；未设置落 Empty（判据⑥）。 */
    private var earsSet: Boolean = false

    /** 秆长是否已设置；未设置前首条秆长事件不算幂等（判据⑤）。 */
    private var stalkSet: Boolean = false

    /** 当前归一后的穗数。 */
    private var ears: Int = EARS_MIN

    /** 当前归一后的秆长 mm。 */
    private var stalk: Int = STALK_MIN

    /** 当前丰茂度。 */
    private var fullness: Float = 0f

    /** 当前是否稀疏。 */
    private var sparse: Boolean = false

    /** 降级置位：发生过 clamped / sparse 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfspicatumEvent): SpicatumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfspicatumEvent.SetEars -> onSetEars(event.n)
            is ShelfspicatumEvent.SetStalk -> onSetStalk(event.mm)
            ShelfspicatumEvent.Reset -> onReset()
        }
    }

    private fun onSetEars(n: Int): SpicatumState {
        if (stage == ShelfspicatumStage.Failed) {
            return reject()
        }
        val clamped = n < EARS_MIN || n > EARS_MAX
        val earsClamped = n.coerceIn(EARS_MIN, EARS_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (earsSet && earsClamped == ears && stalk == this.stalk) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfspicatumMark.IDEMPOTENT
            return publish()
        }

        ears = earsClamped
        earsSet = true
        val wasSparse = sparse
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (sparse && !wasSparse) {
            degraded = true
            stats = stats.copy(sparseCount = stats.sparseCount + 1)
        }
        lastMark = when {
            sparse -> ShelfspicatumMark.SPARSE
            clamped -> ShelfspicatumMark.CLAMPED
            else -> ShelfspicatumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetStalk(mm: Int): SpicatumState {
        if (stage == ShelfspicatumStage.Failed) {
            return reject()
        }
        // 判据⑦：未设穗数时秆长动作被拒，快照保持空态。
        if (!earsSet) {
            return reject()
        }

        val clamped = mm < STALK_MIN || mm > STALK_MAX
        val stalkClamped = mm.coerceIn(STALK_MIN, STALK_MAX)
        // 判据⑤：归一后规格完全相同即幂等早退；首条钳到下限 100 撞上初始秆长 100 同样早退，不计 clamp。
        if (stalkClamped == stalk && ears == this.ears) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfspicatumMark.IDEMPOTENT
            return publish()
        }

        stalk = stalkClamped
        stalkSet = true
        val wasSparse = sparse
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (sparse && !wasSparse) {
            degraded = true
            stats = stats.copy(sparseCount = stats.sparseCount + 1)
        }
        lastMark = when {
            sparse -> ShelfspicatumMark.SPARSE
            clamped -> ShelfspicatumMark.CLAMPED
            else -> ShelfspicatumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 丰茂度 = 穗数/16×0.7 + 秆长/800×0.3，钳到 [0,1]；稀疏 = 穗数 < 4（判据③④）。 */
    private fun recompute() {
        val earsPart = ears.toFloat() / EARS_FULL * WEIGHT_EARS
        val stalkPart = stalk.toFloat() / STALK_FULL * WEIGHT_STALK
        fullness = minOf(1f, earsPart + stalkPart).coerceIn(0f, 1f)
        sparse = ears < SPARSE_BELOW
    }

    private fun onReset(): SpicatumState {
        earsSet = false
        stalkSet = false
        ears = EARS_MIN
        stalk = STALK_MIN
        fullness = 0f
        sparse = false
        degraded = false
        stage = ShelfspicatumStage.Empty
        reason = null
        lastMark = ShelfspicatumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfspicatumStage.Failed) {
            return
        }
        stage = when {
            !earsSet -> ShelfspicatumStage.Empty
            degraded -> ShelfspicatumStage.Degraded
            else -> ShelfspicatumStage.Ready
        }
    }

    private fun reject(): SpicatumState {
        lastMark = ShelfspicatumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): SpicatumState {
        state = SpicatumState(
            spec = SpicatumSpec(ears = ears, stalkMm = stalk),
            fullness = fullness,
            sparse = sparse,
        )
        return state
    }
}
