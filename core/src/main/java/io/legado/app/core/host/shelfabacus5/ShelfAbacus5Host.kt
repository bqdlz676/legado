package io.legado.app.core.host.shelfabacus5

import io.legado.app.core.host.shelfabacus5.Abacus5Spec
import io.legado.app.core.host.shelfabacus5.Abacus5State
import io.legado.app.core.host.shelfabacus5.Shelfabacus5Event
import io.legado.app.core.host.shelfabacus5.Shelfabacus5Mark
import io.legado.app.core.host.shelfabacus5.Shelfabacus5Stage
import io.legado.app.core.host.shelfabacus5.Shelfabacus5Stats

/**
 * 柱顶平板（abacus）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，板格 / 倒角钳制与缺损判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① tiles 钳到 [1, 9]，越界计 clamped。
 * - ② bevelMm 钳到 [4, 36]，越界计 clamped。
 * - ③ plate = min(1, 板格/9×0.55 + 倒角/36×0.45)，钳到 [0,1]。
 * - ④ bevelMm < 10mm 时 chipped=true，计 chipped（10 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / chipped）/ Empty（未设板格）/ Failed；未设板格时倒角动作被拒。
 */
class ShelfAbacus5Host {

    private companion object {
        /** 板格数下限（判据①）。 */
        const val TILE_MIN = 1

        /** 板格数上限（判据①）。 */
        const val TILE_MAX = 9

        /** 倒角下限 mm（判据②）。 */
        const val BEVEL_MIN = 4

        /** 倒角上限 mm（判据②）。 */
        const val BEVEL_MAX = 36

        /** 缺损闸门：倒角严格小于此值判 chipped（判据④）。 */
        const val CHIPPED_BELOW = 10

        /** 板格折合平板感权重（判据③）。 */
        const val WEIGHT_TILE = 0.55f

        /** 倒角折合平板感权重（判据③）。 */
        const val WEIGHT_BEVEL = 0.45f

        /** 板格归一分母（判据③）。 */
        const val TILE_NORM = 9f

        /** 倒角归一分母 mm（判据③）。 */
        const val BEVEL_NORM = 36f

        /** 平板感归一上限（判据③）。 */
        const val PLATE_MAX = 1f
    }

    /** 当前平板快照（不可变，外部只读）；未设板格时规格为零值。 */
    var state: Abacus5State = Abacus5State(
        spec = Abacus5Spec(tiles = 0, bevelMm = 0),
        plate = 0f,
        chipped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfabacus5Stage = Shelfabacus5Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfabacus5Mark = Shelfabacus5Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfabacus5Stats = Shelfabacus5Stats.Empty
        private set

    /** 当前归一后的板格数。 */
    private var tiles: Int = 0

    /** 板格数是否已设置；未设置落 Empty（判据⑥）。 */
    private var tilesSet: Boolean = false

    /** 当前归一后的倒角 mm。 */
    private var bevel: Int = 0

    /** 倒角是否已设置；未设置前不触发平板感折算与缺损判定（边界守卫）。 */
    private var bevelSet: Boolean = false

    /** 当前平板感折算值。 */
    private var plate: Float = 0f

    /** 当前是否缺损。 */
    private var chipped: Boolean = false

    /** 降级置位：发生过 clamped / chipped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么事件收口在这一个分派：板格/倒角钳制、平板感折算与缺损判定只此一处改内部规格，
     * 外部不就地改板格倒角，保证 Ready/Degraded/Empty/Failed 四态迁移与折算口径一致。
     */
    fun dispatch(event: Shelfabacus5Event): Abacus5State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfabacus5Event.SetTiles -> onSetTiles(event.n)
            is Shelfabacus5Event.SetBevel -> onSetBevel(event.mm)
            Shelfabacus5Event.Reset -> onReset()
        }
    }

    private fun onSetTiles(n: Int): Abacus5State {
        if (stage == Shelfabacus5Stage.Failed) {
            return reject()
        }
        val clamped = n < TILE_MIN || n > TILE_MAX
        val tilesClamped = n.coerceIn(TILE_MIN, TILE_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (tilesSet && tiles == tilesClamped && bevel == this.bevel) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfabacus5Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        tiles = tilesClamped
        tilesSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (chipped) {
            degraded = true
            stats = stats.copy(chippedCount = stats.chippedCount + 1)
        }
        lastMark = when {
            chipped -> Shelfabacus5Mark.CHIPPED
            clamped -> Shelfabacus5Mark.CLAMPED
            else -> Shelfabacus5Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBevel(mm: Int): Abacus5State {
        if (stage == Shelfabacus5Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设板格时倒角动作被拒，快照保持空态。
        if (!tilesSet) {
            return reject()
        }
        val clamped = mm < BEVEL_MIN || mm > BEVEL_MAX
        val bevelClamped = mm.coerceIn(BEVEL_MIN, BEVEL_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (bevelSet && bevel == bevelClamped && tiles == this.tiles) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfabacus5Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        bevel = bevelClamped
        bevelSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (chipped) {
            degraded = true
            stats = stats.copy(chippedCount = stats.chippedCount + 1)
        }
        lastMark = when {
            chipped -> Shelfabacus5Mark.CHIPPED
            clamped -> Shelfabacus5Mark.CLAMPED
            else -> Shelfabacus5Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 平板感 = min(1, 板格/9×0.55 + 倒角/36×0.45)；缺损 = 倒角 < 10（判据③④）。 */
    private fun recompute() {
        if (!tilesSet) {
            plate = 0f
            chipped = false
            return
        }
        // W586 教训：第二字段未设前不回读缺损判定，避免拿默认值误判。
        if (!bevelSet) {
            plate = 0f
            chipped = false
            return
        }
        val tilePart = tiles.toFloat() / TILE_NORM * WEIGHT_TILE
        val bevelPart = bevel.toFloat() / BEVEL_NORM * WEIGHT_BEVEL
        val raw = tilePart + bevelPart
        plate = minOf(PLATE_MAX, raw).coerceIn(0f, PLATE_MAX)
        chipped = bevel < CHIPPED_BELOW
    }

    private fun onReset(): Abacus5State {
        tiles = 0
        tilesSet = false
        bevel = 0
        bevelSet = false
        plate = 0f
        chipped = false
        degraded = false
        stage = Shelfabacus5Stage.Empty
        reason = null
        lastMark = Shelfabacus5Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfabacus5Stage.Failed) {
            return
        }
        stage = when {
            !tilesSet -> Shelfabacus5Stage.Empty
            degraded -> Shelfabacus5Stage.Degraded
            else -> Shelfabacus5Stage.Ready
        }
    }

    private fun reject(): Abacus5State {
        lastMark = Shelfabacus5Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Abacus5State {
        state = Abacus5State(
            spec = Abacus5Spec(tiles = tiles, bevelMm = bevel),
            plate = plate,
            chipped = chipped,
        )
        return state
    }
}
