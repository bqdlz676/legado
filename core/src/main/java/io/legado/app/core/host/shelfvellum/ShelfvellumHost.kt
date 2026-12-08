package io.legado.app.core.host.shelfvellum

import io.legado.app.core.host.shelfvellum.ShelfvellumEvent
import io.legado.app.core.host.shelfvellum.ShelfvellumMark
import io.legado.app.core.host.shelfvellum.ShelfvellumStage
import io.legado.app.core.host.shelfvellum.ShelfvellumStats
import io.legado.app.core.host.shelfvellum.VellumSpec
import io.legado.app.core.host.shelfvellum.VellumState

/**
 * 犊皮衬状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，年代泛黄折算与
 * 绒面钝化规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① year ≤0 视为未知年代，按 2000 处理，计 invalid。
 * - ② yellowing = min(1, (2026 - year) / 200)，钳到 [0, 1]。
 * - ③ lit=false 时 rough 减 0.15（背光看不出绒），计 dulled。
 * - ④ rough 基线 0.45，钳到 [0, 0.6]。
 * - ⑤ 同 year+lit 重复下发幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（invalid / dulled）/ Empty（未设年代）/ Failed。
 */
class ShelfvellumHost {

    private companion object {
        /** 未知年代折算用的基准年（判据①）。 */
        const val UNKNOWN_YEAR = 2000

        /** 泛黄折算基准年（判据②）。 */
        const val BASE_YEAR = 2026

        /** 泛黄折算除数：每 200 年泛黄满格（判据②）。 */
        const val YELLOW_DIVISOR = 200f

        /** 绒面粗糙基线（判据④）。 */
        const val ROUGH_BASE = 0.45f

        /** 背光钝化扣减（判据③）。 */
        const val ROUGH_DULL = 0.15f

        /** 粗糙下限（判据④）。 */
        const val ROUGH_MIN = 0f

        /** 粗糙上限（判据④）。 */
        const val ROUGH_MAX = 0.6f
    }

    /** 当前犊皮衬快照（不可变，外部只读）；未设年代时规格为零值。 */
    var state: VellumState = VellumState(VellumSpec(year = 0, lit = false), yellowing = 0f, rough = 0f)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfvellumStage = ShelfvellumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfvellumMark = ShelfvellumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfvellumStats = ShelfvellumStats.Empty
        private set

    /** 当前折算年代；null 表示未设年代（Empty）。 */
    private var effYear: Int? = null

    /** 当前受光面（判据③）。 */
    private var lit: Boolean = false

    /** 当前是否含未知年代（判据①，重算口径）。 */
    private var invalid: Boolean = false

    /** 当前是否背光钝化（判据③，重算口径）。 */
    private var dulled: Boolean = false

    /** 是否已设过年代；未设落 Empty（判据⑥）。 */
    private var yearSet: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfvellumEvent): VellumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfvellumEvent.SetYear -> onSetYear(event.y)
            is ShelfvellumEvent.SetLit -> onSetLit(event.flag)
            is ShelfvellumEvent.Reset -> onReset()
        }
    }

    private fun onSetYear(rawYear: Int): VellumState {
        if (stage == ShelfvellumStage.Failed) {
            return reject()
        }
        val normalized = normalizeYear(rawYear)
        // 判据⑤：同 year+lit 重复下发，幂等不改状态。
        if (yearSet && normalized == effYear) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfvellumMark.IDEMPOTENT
            return publish()
        }
        invalid = rawYear <= 0
        effYear = normalized
        yearSet = true
        dulled = !lit

        if (invalid) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        lastMark = when {
            invalid -> ShelfvellumMark.INVALID
            dulled -> ShelfvellumMark.DULLED
            else -> ShelfvellumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLit(flag: Boolean): VellumState {
        if (stage == ShelfvellumStage.Failed) {
            return reject()
        }
        // 判据⑤：同 year+lit 重复下发，幂等不改状态。
        if (yearSet && flag == lit) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfvellumMark.IDEMPOTENT
            return publish()
        }
        lit = flag
        dulled = !flag
        if (dulled) {
            stats = stats.copy(dulledCount = stats.dulledCount + 1)
        }
        lastMark = if (dulled) ShelfvellumMark.DULLED else ShelfvellumMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): VellumState {
        effYear = null
        lit = false
        yearSet = false
        invalid = false
        dulled = false
        reason = null
        stage = ShelfvellumStage.Empty
        lastMark = ShelfvellumMark.PLAIN
        return publish()
    }

    /** 年代归一：≤0 未知年代按 2000 折算（判据①）。 */
    private fun normalizeYear(rawYear: Int): Int = if (rawYear <= 0) UNKNOWN_YEAR else rawYear

    /** 泛黄度：(基准年 - 年代) / 200，钳到 [0, 1]（判据②）。 */
    private fun yellowingOf(year: Int): Float {
        val raw = (BASE_YEAR - year) / YELLOW_DIVISOR
        return raw.coerceIn(0f, 1f)
    }

    /** 绒面粗糙：基线 0.45，背光减 0.15，钳到 [0, 0.6]（判据③④）。 */
    private fun roughOf(): Float {
        val raw = if (lit) ROUGH_BASE else ROUGH_BASE - ROUGH_DULL
        return raw.coerceIn(ROUGH_MIN, ROUGH_MAX)
    }

    private fun refreshStage() {
        if (stage == ShelfvellumStage.Failed) {
            return
        }
        stage = when {
            !yearSet -> ShelfvellumStage.Empty
            invalid || dulled -> ShelfvellumStage.Degraded
            else -> ShelfvellumStage.Ready
        }
    }

    private fun reject(): VellumState {
        lastMark = ShelfvellumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): VellumState {
        val spec = VellumSpec(year = effYear ?: 0, lit = lit)
        state = VellumState(spec = spec, yellowing = yellowingOf(effYear ?: 0), rough = roughOf())
        return state
    }
}
