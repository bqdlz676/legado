package io.legado.app.core.host.inkbrocade

import io.legado.app.core.host.inkbrocade.BrocadeSpec
import io.legado.app.core.host.inkbrocade.InkbrocadeEvent
import io.legado.app.core.host.inkbrocade.InkbrocadeMark
import io.legado.app.core.host.inkbrocade.InkbrocadeStage
import io.legado.app.core.host.inkbrocade.InkbrocadeState
import io.legado.app.core.host.inkbrocade.InkbrocadeStats

/**
 * 墨锦状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 锦种只允许 云锦 / 宋锦 / 蜀锦 / 素织，其他回落素织，计 invalid。
 * - ② unitCount = ceil(书名长度/4)；长度 ≤0 时单元数恒 0，计 rejected。
 * - ③ unitCount 钳到 [1, 24]，越界计 clamped。
 * - ④ repeatDensity = unitCount / 24，恒在 [0,1]。
 * - ⑤ SetWeave 保留既有 unitCount，计 kept。
 * - ⑥ 四态 Ready / Degraded(有 invalid/clamped) / Empty(未设锦种) / Failed。
 *
 * Host 不取系统时钟、不碰平台类型。
 */
class InkbrocadeHost {

    private companion object {
        /** 锦种白名单（判据①）。 */
        val ALLOWED_WEAVES = listOf("云锦", "宋锦", "蜀锦", "素织")

        /** 兜底锦种：未知名回落素织。 */
        const val FALLBACK_WEAVE = "素织"

        /** 重复单元数下限（判据③）。 */
        const val UNIT_MIN = 1

        /** 重复单元数上限。 */
        const val UNIT_MAX = 24

        /** 密度分母：单元数上限（判据④）。 */
        const val DENSITY_DENOM = 24
    }

    /** 当前墨锦快照（不可变，外部只读）。 */
    var state: InkbrocadeState = InkbrocadeState(
        spec = BrocadeSpec(weave = FALLBACK_WEAVE, unitCount = 0),
        repeatDensity = 0f,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkbrocadeStage = InkbrocadeStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkbrocadeMark = InkbrocadeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkbrocadeStats = InkbrocadeStats.Empty
        private set

    /** 是否已设锦种（判据⑥ Empty 判据）。 */
    private var weaveSet = false

    /** 当前锦种。 */
    private var weave = FALLBACK_WEAVE

    /** 当前重复单元数。 */
    private var unitCount = 0

    /** 降级置位：发生过 invalid / clamped 即保持，Reset 才清。 */
    private var degraded = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkbrocadeEvent): InkbrocadeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkbrocadeEvent.SetWeave -> onSetWeave(event.kind)
            is InkbrocadeEvent.SetTitleLength -> onSetTitleLength(event.n)
            is InkbrocadeEvent.Reset -> onReset()
        }
    }

    private fun onSetWeave(kind: String): InkbrocadeState {
        if (stage == InkbrocadeStage.Failed) {
            return reject()
        }
        val allowed = kind in ALLOWED_WEAVES
        val resolved = if (allowed) kind else FALLBACK_WEAVE
        // 判据⑤：换锦种保留既有单元数；此前已排过单元才算一次保留。
        val kept = weaveSet && unitCount > 0
        if (!allowed) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        if (kept) {
            stats = stats.copy(keptCount = stats.keptCount + 1)
        }
        weaveSet = true
        weave = resolved
        lastMark = when {
            !allowed -> InkbrocadeMark.INVALID
            kept -> InkbrocadeMark.KEPT
            else -> InkbrocadeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTitleLength(n: Int): InkbrocadeState {
        if (stage == InkbrocadeStage.Failed) {
            return reject()
        }
        if (n <= 0) {
            // 判据②：长度非正，单元数恒 0，驳回。
            unitCount = 0
            lastMark = InkbrocadeMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return publish()
        }
        val raw = (n + 3) / 4
        val clamped = raw > UNIT_MAX
        val units = raw.coerceIn(UNIT_MIN, UNIT_MAX)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        unitCount = units
        lastMark = if (clamped) InkbrocadeMark.CLAMPED else InkbrocadeMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): InkbrocadeState {
        weaveSet = false
        weave = FALLBACK_WEAVE
        unitCount = 0
        degraded = false
        stage = InkbrocadeStage.Empty
        lastMark = InkbrocadeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkbrocadeStage.Failed) {
            return
        }
        stage = when {
            !weaveSet -> InkbrocadeStage.Empty
            degraded -> InkbrocadeStage.Degraded
            else -> InkbrocadeStage.Ready
        }
    }

    private fun reject(): InkbrocadeState {
        lastMark = InkbrocadeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun computeDensity(): Float {
        if (unitCount == 0) {
            return 0f
        }
        return (unitCount.toFloat() / DENSITY_DENOM.toFloat()).coerceIn(0f, 1f)
    }

    private fun publish(): InkbrocadeState {
        state = InkbrocadeState(
            spec = BrocadeSpec(weave = weave, unitCount = unitCount),
            repeatDensity = computeDensity(),
        )
        return state
    }
}
