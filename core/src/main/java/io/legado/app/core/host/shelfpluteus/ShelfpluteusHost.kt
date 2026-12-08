package io.legado.app.core.host.shelfpluteus

import io.legado.app.core.host.shelfpluteus.PluteusEvent
import io.legado.app.core.host.shelfpluteus.PluteusMark
import io.legado.app.core.host.shelfpluteus.PluteusStage
import io.legado.app.core.host.shelfpluteus.PluteusState
import io.legado.app.core.host.shelfpluteus.PluteusSpec
import io.legado.app.core.host.shelfpluteus.ShelfpluteusStats

/**
 * 托板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，板长 / 托架钳制与
 * 下弯判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① shelfMm 钳到 [200, 1600]，越界计 clamped。
 * - ② brackets 钳到 [2, 8]，越界计 clamped。
 * - ③ rigidity = (1600−板长)/1400×0.6 + 托架/8×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ shelfMm > 1200 时 sagging=true，计 sagging；只在 false→true 跃迁时落一次账，
 *   重复落定事件不重复累计。
 * - ⑤ 同板长 / 托架数重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / sagging）/ Empty（未设板长）/ Failed。
 */
class ShelfpluteusHost {

    private companion object {
        /** 板长下限（判据①）。 */
        const val SHELF_MIN = 200

        /** 板长上限（判据①）。 */
        const val SHELF_MAX = 1600

        /** 托架数下限（判据②）。 */
        const val BRACKET_MIN = 2

        /** 托架数上限（判据②）。 */
        const val BRACKET_MAX = 8

        /** 下弯阈值：板长严格大于此值判 sagging（判据④）。 */
        const val SAGGING_ABOVE = 1200

        /** 板长折算刚度权重（判据③）。 */
        const val WEIGHT_SHELF = 0.6f

        /** 托架折算刚度权重（判据③）。 */
        const val WEIGHT_BRACKET = 0.4f

        /** 板长满额参考上限（判据③）。 */
        const val SHELF_FULL = 1600

        /** 板长折算跨度（判据③）。 */
        const val SHELF_SPAN = 1400

        /** 托架满额数（判据③）。 */
        const val BRACKET_FULL = 8
    }

    /** 当前托板快照（不可变，外部只读）；未设板长时规格为零值。 */
    var state: PluteusState = PluteusState(
        spec = PluteusSpec(shelfMm = 0, brackets = 0),
        rigidity = 0f,
        sagging = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: PluteusStage = PluteusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PluteusMark = PluteusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfpluteusStats = ShelfpluteusStats.Empty
        private set

    /** 当前板长；null 表示未设板长（Empty）。 */
    private var shelf: Int? = null

    /** 当前托架数（判据②）。 */
    private var brackets: Int = 0

    /** 是否已设过板长；未设落 Empty（判据⑥）。 */
    private var shelfSet: Boolean = false

    /** 托架数是否已设过；用于区分首次下发与同值幂等。 */
    private var bracketsSet: Boolean = false

    /** 当前下弯标记（快照回读）。 */
    private var sagging: Boolean = false

    /** 降级置位：发生过 clamped / sagging 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: PluteusEvent): PluteusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PluteusEvent.SetShelf -> onSetShelf(event.mm)
            is PluteusEvent.SetBrackets -> onSetBrackets(event.n)
            is PluteusEvent.Reset -> onReset()
        }
    }

    private fun onSetShelf(raw: Int): PluteusState {
        if (stage == PluteusStage.Failed) {
            return reject()
        }
        val stored = shelf
        if (shelfSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = PluteusMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < SHELF_MIN || raw > SHELF_MAX
        shelf = raw.coerceIn(SHELF_MIN, SHELF_MAX)
        shelfSet = true
        // 判据④：下弯只在 false→true 跃迁时落一次账，重复落定事件不重复累计。
        val wasSagging = sagging
        sagging = (shelf ?: 0) > SAGGING_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (sagging) {
            degraded = true
            if (!wasSagging) {
                stats = stats.copy(saggingCount = stats.saggingCount + 1)
            }
        }
        lastMark = when {
            sagging -> PluteusMark.SAGGING
            clamped -> PluteusMark.CLAMPED
            else -> PluteusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBrackets(raw: Int): PluteusState {
        if (stage == PluteusStage.Failed) {
            return reject()
        }
        if (!shelfSet) {
            return reject()
        }
        if (bracketsSet && raw == brackets) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = PluteusMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < BRACKET_MIN || raw > BRACKET_MAX
        brackets = raw.coerceIn(BRACKET_MIN, BRACKET_MAX)
        bracketsSet = true
        sagging = (shelf ?: 0) > SAGGING_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) PluteusMark.CLAMPED else PluteusMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PluteusState {
        shelf = null
        brackets = 0
        shelfSet = false
        bracketsSet = false
        sagging = false
        degraded = false
        reason = null
        stage = PluteusStage.Empty
        lastMark = PluteusMark.PLAIN
        return publish()
    }

    /** 刚度：(1600−板长)/1400×0.6 + 托架/8×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun rigidityOf(): Float {
        val shelfPart = (SHELF_FULL - (shelf ?: 0)).toFloat() / SHELF_SPAN * WEIGHT_SHELF
        val bracketPart = brackets.toFloat() / BRACKET_FULL * WEIGHT_BRACKET
        val raw = minOf(1f, shelfPart + bracketPart)
        return raw.coerceIn(0f, 1f)
    }

    private fun refreshStage() {
        if (stage == PluteusStage.Failed) {
            return
        }
        stage = when {
            !shelfSet -> PluteusStage.Empty
            degraded -> PluteusStage.Degraded
            else -> PluteusStage.Ready
        }
    }

    private fun reject(): PluteusState {
        lastMark = PluteusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /** Failed 收口（Int-only 包当前不可达，四态契约预留；后续接浮点事件须先补有限值校验）。 */
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = PluteusStage.Failed
        lastMark = PluteusMark.INVALID
    }

    private fun publish(): PluteusState {
        val spec = PluteusSpec(shelfMm = shelf ?: 0, brackets = brackets)
        state = PluteusState(spec = spec, rigidity = rigidityOf(), sagging = shelfSet && sagging)
        return state
    }
}
