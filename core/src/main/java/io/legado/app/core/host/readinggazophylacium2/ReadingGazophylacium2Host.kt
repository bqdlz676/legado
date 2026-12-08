package io.legado.app.core.host.readinggazophylacium2

import io.legado.app.core.host.readinggazophylacium2.Gazophylacium2Spec
import io.legado.app.core.host.readinggazophylacium2.Gazophylacium2State
import io.legado.app.core.host.readinggazophylacium2.Readinggazophylacium2Event
import io.legado.app.core.host.readinggazophylacium2.Readinggazophylacium2Mark
import io.legado.app.core.host.readinggazophylacium2.Readinggazophylacium2Stage
import io.legado.app.core.host.readinggazophylacium2.ReadingGazophylacium2Stats

/**
 * 宝库（gazophylacium2）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，柜数 / 过道宽钳制与封塞判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① chests 钳到 [1, 9]，越界计 clamped。
 * - ② aisleMm 钳到 [700, 2000]，越界计 clamped。
 * - ③ hoard = min(1, 柜数/9×0.5 + 过道宽/2000×0.5)，钳到 [0,1]。
 * - ④ aisleMm < 850 时 sealed=true，计 sealed（850 不判）。
 * - ⑤ 未设柜数时过道宽动作被拒，计 rejected。
 * - ⑥ 四态 Ready / Degraded（有 clamped / sealed）/ Empty（未设柜数）/ Failed。
 *
 * 二阶口径：sealed 由第二字段过道宽决定；首字段刚设、过道宽仍是默认值时不回读封塞，
 * 只在过道宽 setter 成功后置位（防 W586 式误判）。
 */
class ReadingGazophylacium2Host {

    private companion object {
        /** 柜数下限（判据①）。 */
        const val CHESTS_MIN = 1

        /** 柜数上限（判据①）。 */
        const val CHESTS_MAX = 9

        /** 过道宽下限（判据②）。 */
        const val AISLE_MIN = 700

        /** 过道宽上限（判据②）。 */
        const val AISLE_MAX = 2000

        /** 封塞阈值：过道宽严格小于此值判 sealed（判据④）。 */
        const val SEALED_BELOW = 850

        /** 柜数折合珍藏感权重（判据③）。 */
        const val WEIGHT_CHESTS = 0.5f

        /** 过道宽折合珍藏感权重（判据③）。 */
        const val WEIGHT_AISLE = 0.5f

        /** 柜数归一满量程（判据③）。 */
        const val CHESTS_FULL = 9f

        /** 过道宽归一满量程（判据③）。 */
        const val AISLE_FULL = 2000f
    }

    /** 当前宝库快照（不可变，外部只读）；未设柜数时规格为钳制下限。 */
    var state: Gazophylacium2State = Gazophylacium2State(
        spec = Gazophylacium2Spec(chests = CHESTS_MIN, aisleMm = AISLE_MIN),
        hoard = 0f,
        sealed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readinggazophylacium2Stage = Readinggazophylacium2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readinggazophylacium2Mark = Readinggazophylacium2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingGazophylacium2Stats = ReadingGazophylacium2Stats.Empty
        private set

    /** 柜数是否已设置；未设置落 Empty（判据⑥）。 */
    private var chestsSet: Boolean = false

    /** 当前归一后的柜数。 */
    private var chests: Int = CHESTS_MIN

    /** 过道宽是否已设置；未设置不回读封塞（二阶口径）。 */
    private var aisleSet: Boolean = false

    /** 当前归一后的过道宽（毫米）。 */
    private var aisle: Int = AISLE_MIN

    /** 当前珍藏感。 */
    private var hoard: Float = 0f

    /** 当前是否封塞。 */
    private var sealed: Boolean = false

    /** 降级置位：发生过 clamped / sealed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readinggazophylacium2Event): Gazophylacium2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readinggazophylacium2Event.SetChests -> onSetChests(event.n)
            is Readinggazophylacium2Event.SetAisle -> onSetAisle(event.mm)
            Readinggazophylacium2Event.Reset -> onReset()
        }
    }

    private fun onSetChests(n: Int): Gazophylacium2State {
        if (stage == Readinggazophylacium2Stage.Failed) {
            return reject()
        }
        val clamped = n < CHESTS_MIN || n > CHESTS_MAX
        val chestsClamped = n.coerceIn(CHESTS_MIN, CHESTS_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (chestsSet && chestsClamped == chests && aisle == this.aisle) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readinggazophylacium2Mark.IDEMPOTENT
            return publish()
        }

        chests = chestsClamped
        chestsSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (sealed) {
            degraded = true
            stats = stats.copy(sealedCount = stats.sealedCount + 1)
        }
        lastMark = when {
            sealed -> Readinggazophylacium2Mark.SEALED
            clamped -> Readinggazophylacium2Mark.CLAMPED
            else -> Readinggazophylacium2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAisle(mm: Int): Gazophylacium2State {
        if (stage == Readinggazophylacium2Stage.Failed) {
            return reject()
        }
        // 判据⑤：未设柜数时过道宽动作被拒，快照保持空态。
        if (!chestsSet) {
            return reject()
        }
        val clamped = mm < AISLE_MIN || mm > AISLE_MAX
        val aisleClamped = mm.coerceIn(AISLE_MIN, AISLE_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (chestsSet && aisleSet && aisleClamped == aisle && chests == this.chests) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readinggazophylacium2Mark.IDEMPOTENT
            return publish()
        }

        aisle = aisleClamped
        aisleSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (sealed) {
            degraded = true
            stats = stats.copy(sealedCount = stats.sealedCount + 1)
        }
        lastMark = when {
            sealed -> Readinggazophylacium2Mark.SEALED
            clamped -> Readinggazophylacium2Mark.CLAMPED
            else -> Readinggazophylacium2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 珍藏感 = 柜数/9×0.5 + 过道宽/2000×0.5，钳到 [0,1]；封塞 = 过道宽已设且 < 850（判据③④）。 */
    private fun recompute() {
        val chestsPart = chests.toFloat() / CHESTS_FULL * WEIGHT_CHESTS
        val aislePart = aisle.toFloat() / AISLE_FULL * WEIGHT_AISLE
        hoard = minOf(1f, chestsPart + aislePart).coerceIn(0f, 1f)
        sealed = aisleSet && aisle < SEALED_BELOW
    }

    private fun onReset(): Gazophylacium2State {
        chestsSet = false
        aisleSet = false
        chests = CHESTS_MIN
        aisle = AISLE_MIN
        hoard = 0f
        sealed = false
        degraded = false
        stage = Readinggazophylacium2Stage.Empty
        reason = null
        lastMark = Readinggazophylacium2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Readinggazophylacium2Stage.Failed) {
            return
        }
        stage = when {
            !chestsSet -> Readinggazophylacium2Stage.Empty
            degraded -> Readinggazophylacium2Stage.Degraded
            else -> Readinggazophylacium2Stage.Ready
        }
    }

    private fun reject(): Gazophylacium2State {
        lastMark = Readinggazophylacium2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Gazophylacium2State {
        state = Gazophylacium2State(
            spec = Gazophylacium2Spec(chests = chests, aisleMm = aisle),
            hoard = hoard,
            sealed = sealed,
        )
        return state
    }
}
