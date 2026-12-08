package io.legado.app.core.host.shelfantefix2

import io.legado.app.core.host.shelfantefix2.Antefix2Spec
import io.legado.app.core.host.shelfantefix2.Antefix2State
import io.legado.app.core.host.shelfantefix2.Shelfantefix2Event
import io.legado.app.core.host.shelfantefix2.Shelfantefix2Mark
import io.legado.app.core.host.shelfantefix2.Shelfantefix2Stage
import io.legado.app.core.host.shelfantefix2.Shelfantefix2Stats

/**
 * 瓦当状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，瓦宽钳制与
 * 密封 / 渗漏判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① tileMm 钳到 [60, 320]，越界计 clamped。
 * - ② fixed 为布尔，无前置依赖：未设瓦宽前 SetFixed 不判 rejected。
 * - ③ seal = 压紧时 min(1, 瓦宽/320)，再钳到 [0,1]；未压紧恒 0。
 * - ④ leaking = 未压紧 或 瓦宽 < 100（100 不判），计 leaking；Empty 态不预判渗漏。
 * - ⑤ 同瓦宽 / 同压紧态重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / leaking）/ Empty（未设瓦宽）/ Failed。
 */
class Shelfantefix2Host {

    private companion object {
        /** 瓦宽下限（毫米，判据①）。 */
        const val TILE_MIN = 60

        /** 瓦宽上限（毫米，判据①）。 */
        const val TILE_MAX = 320

        /** 瓦宽折算基准：320mm 时密封度项为 1（判据③）。 */
        const val TILE_BASE = 320f

        /** 密封度下限（判据③）。 */
        const val SEAL_MIN = 0f

        /** 密封度上限（判据③）。 */
        const val SEAL_MAX = 1f

        /** 渗漏闸门：瓦宽严格小于此值判 leaking（判据④）。 */
        const val LEAK_BELOW = 100
    }

    /** 当前瓦当快照（不可变，外部只读）；未设瓦宽时规格为下限零值。 */
    var state: Antefix2State = Antefix2State(
        spec = Antefix2Spec(tileMm = TILE_MIN, fixed = false),
        seal = 0f,
        leaking = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfantefix2Stage = Shelfantefix2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfantefix2Mark = Shelfantefix2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfantefix2Stats = Shelfantefix2Stats.Empty
        private set

    /** 当前瓦宽（已钳制）。 */
    private var tile: Int = TILE_MIN

    /** 当前压紧态。 */
    private var fixed: Boolean = false

    /** 是否已设瓦宽；未设落 Empty（判据⑥）。 */
    private var tileSet: Boolean = false

    /** 是否已设压紧态；用于区分首次下发与同值幂等。 */
    private var fixedSet: Boolean = false

    /** 上一条原始瓦宽；用于判据⑤幂等比对。 */
    private var rawTile: Int? = null

    /** 上一条原始压紧态；用于判据⑤幂等比对。 */
    private var rawFixed: Boolean? = null

    /** 降级置位：发生过 clamped / leaking 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 渗漏边沿记忆：仅 false→true 新进入渗漏累计 leakingCount，延续态后续事件只回读不重复累计。 */
    private var wasLeaking: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfantefix2Event): Antefix2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfantefix2Event.SetTile -> onSetTile(event.mm)
            is Shelfantefix2Event.SetFixed -> onSetFixed(event.v)
            Shelfantefix2Event.Reset -> onReset()
        }
    }

    private fun onSetTile(raw: Int): Antefix2State {
        if (stage == Shelfantefix2Stage.Failed) {
            return reject()
        }
        if (tileSet && rawTile != null && raw == rawTile) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfantefix2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < TILE_MIN || raw > TILE_MAX
        tile = raw.coerceIn(TILE_MIN, TILE_MAX)
        rawTile = raw
        tileSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        val leaking = leakingOf()
        if (leaking) {
            degraded = true
            if (!wasLeaking) {
                stats = stats.copy(leakingCount = stats.leakingCount + 1)
            }
        }
        wasLeaking = leaking
        lastMark = when {
            leaking -> Shelfantefix2Mark.LEAKING
            clamped -> Shelfantefix2Mark.CLAMPED
            else -> Shelfantefix2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetFixed(raw: Boolean): Antefix2State {
        if (stage == Shelfantefix2Stage.Failed) {
            return reject()
        }
        // 判据②：布尔无前置依赖，未设瓦宽前不判 rejected；拒数只保留 Failed 态挡回口径。
        if (fixedSet && rawFixed != null && raw == rawFixed) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfantefix2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        fixed = raw
        rawFixed = raw
        fixedSet = true
        // Empty 态（瓦宽未设）不预判渗漏；瓦宽到位后再按压紧态回判。
        val leaking = tileSet && leakingOf()
        if (leaking) {
            degraded = true
            if (!wasLeaking) {
                stats = stats.copy(leakingCount = stats.leakingCount + 1)
            }
        }
        wasLeaking = leaking
        lastMark = if (leaking) Shelfantefix2Mark.LEAKING else Shelfantefix2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 密封度：压紧时 = 瓦宽/320，取 min(1) 后钳到 [0,1]；未压紧恒 0（判据③）。 */
    private fun sealOf(): Float {
        if (!fixed) {
            return 0f
        }
        val rawSeal = tile.toFloat() / TILE_BASE
        return minOf(1f, rawSeal).coerceIn(SEAL_MIN, SEAL_MAX)
    }

    /** 渗漏：瓦宽未设不预判；否则未压紧 或 瓦宽严格小于 100（判据④）。 */
    private fun leakingOf(): Boolean {
        if (!tileSet) {
            return false
        }
        return !fixed || tile < LEAK_BELOW
    }

    private fun onReset(): Antefix2State {
        tile = TILE_MIN
        fixed = false
        tileSet = false
        fixedSet = false
        rawTile = null
        rawFixed = null
        wasLeaking = false
        degraded = false
        reason = null
        stage = Shelfantefix2Stage.Empty
        lastMark = Shelfantefix2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfantefix2Stage.Failed) {
            return
        }
        stage = when {
            !tileSet -> Shelfantefix2Stage.Empty
            degraded -> Shelfantefix2Stage.Degraded
            else -> Shelfantefix2Stage.Ready
        }
    }

    private fun reject(): Antefix2State {
        lastMark = Shelfantefix2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 本包入参全 Int，Failed/INVALID 路径不可达；保留私有收口与同族体例对称。
        reason = reasonText
        stage = Shelfantefix2Stage.Failed
        lastMark = Shelfantefix2Mark.INVALID
    }

    private fun publish(): Antefix2State {
        val spec = Antefix2Spec(tileMm = tile, fixed = fixed)
        state = Antefix2State(spec = spec, seal = sealOf(), leaking = leakingOf())
        return state
    }
}
