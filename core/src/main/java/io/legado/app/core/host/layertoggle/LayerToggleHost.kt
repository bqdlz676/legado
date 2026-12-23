package io.legado.app.core.host.layertoggle

import io.legado.app.core.host.layertoggle.LayerEvent
import io.legado.app.core.host.layertoggle.LayerKind
import io.legado.app.core.host.layertoggle.LayerSnapshot
import io.legado.app.core.host.layertoggle.LayerStage
import io.legado.app.core.host.layertoggle.LayerState
import io.legado.app.core.host.layertoggle.Mark

/**
 * 图层开关状态机迁移器（纯 JVM，可单测）。
 *
 * 职责：接收 [LayerEvent]，依据本包冻结的迁移规则产出下一个 [LayerSnapshot] 与显式
 * [LayerStage]。视觉侧不得就地改状态，只能发事件；规则全部收口在这里。
 *
 * 迁移要点（对应派单 §2 判据）：
 * - 默认可见集合 = { TERRAIN, ROUTE, LABEL }，[LayerEvent.Reset] 回到该集合；
 * - 同时可见上限 [MAX_VISIBLE]，超限拒开，可见性不变，mark = [Mark.REJECTED]；
 * - 互斥对 TERRAIN×STAR、RIVER×PHENOLOGY：后开者生效，先开者隐式关闭，
 *   mark = [Mark.IMPLICIT_OFF]，并给可读替代提示码；
 * - 档位越界钳到 [0,3]，mark = [Mark.CLAMPED]；tier=0 等价不可见，回到 ≥1 恢复可见；
 * - focus 为最近一次被操作图层；被隐式关闭者不得成为 focus；全部不可见时 focus = null。
 *
 * @param maxVisible 同时可见上限，生产口径恒为 [MAX_VISIBLE]；留作构造参数仅为让
 * 「超限拒开」路径可在单测里确定性触发，不改生产默认行为。
 */
class LayerToggleHost(
    private val maxVisible: Int = MAX_VISIBLE,
) {

    /** 当前图层快照（不可变，外部只读）。 */
    var snapshot: LayerSnapshot = defaultSnapshot()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: LayerStage = LayerStage.Ready
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Mark = Mark.PLAIN
        private set

    /** 最近一次互斥关闭的可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LayerToggleStats = LayerToggleStats.Empty
        private set

    /** 是否曾收到过非空图层清单：占位图层恒在，空态必须靠这个标志判，不能看列表长度。 */
    private var hasLayers: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: LayerEvent): LayerSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LayerEvent.Toggle -> onToggle(event.id)
            is LayerEvent.SetOpacity -> onSetOpacity(event.id, event.tier)
            is LayerEvent.Focus -> onFocus(event.id)
            LayerEvent.Reset -> onReset()
            is LayerEvent.DataReady -> onDataReady(event.layers)
            is LayerEvent.DataMissing -> onDataMissing(event.reason)
        }
    }

    private fun onToggle(id: LayerKind): LayerSnapshot {
        val idx = snapshot.layers.indexOfFirst { it.id == id }
        if (idx < 0) {
            lastMark = Mark.INVALID
            lastHint = null
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return snapshot
        }
        val current = snapshot.layers[idx]

        if (current.visible) {
            // 关闭：tier 归 0；若关完全不可见，focus 一并清空。
            val layers = snapshot.layers.toMutableList()
            layers[idx] = current.copy(visible = false, opacityTier = 0)
            val focus = if (layers.none { it.visible }) null else id
            snapshot = LayerSnapshot(layers = layers, focus = focus)
            lastMark = Mark.PLAIN
            lastHint = null
            stats = stats.copy(successCount = stats.successCount + 1)
            return snapshot
        }

        // 开启：先查上限，超限拒开，本次可见性不变、focus 不变。
        val visibleCount = snapshot.layers.count { it.visible }
        if (visibleCount >= maxVisible) {
            lastMark = Mark.REJECTED
            lastHint = null
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot
        }

        val layers = snapshot.layers.toMutableList()
        var implicitClosed = 0
        var hint: String? = null
        val partner = MUTEX[id]
        if (partner != null) {
            val partnerIdx = layers.indexOfFirst { it.id == partner }
            if (partnerIdx >= 0 && layers[partnerIdx].visible) {
                layers[partnerIdx] = layers[partnerIdx].copy(visible = false, opacityTier = 0)
                implicitClosed = 1
                hint = "${id.name}_HIDES_${partner.name}"
            }
        }
        layers[idx] = current.copy(visible = true, opacityTier = DEFAULT_TIER)
        snapshot = LayerSnapshot(layers = layers, focus = id)
        lastMark = if (implicitClosed > 0) Mark.IMPLICIT_OFF else Mark.PLAIN
        lastHint = hint
        stats = stats.copy(
            successCount = stats.successCount + 1,
            implicitOffCount = stats.implicitOffCount + implicitClosed,
        )
        return snapshot
    }

    private fun onSetOpacity(id: LayerKind, tier: Int): LayerSnapshot {
        val idx = snapshot.layers.indexOfFirst { it.id == id }
        if (idx < 0) {
            lastMark = Mark.INVALID
            lastHint = null
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return snapshot
        }
        val clamped = tier !in MIN_TIER..MAX_TIER
        val newTier = tier.coerceIn(MIN_TIER, MAX_TIER)
        val newVisible = newTier >= 1
        val layers = snapshot.layers.toMutableList()
        layers[idx] = snapshot.layers[idx].copy(opacityTier = newTier, visible = newVisible)
        // 与关闭路径对齐：调档后全部不可见时清空 focus，否则 focus 落被操作图层。
        val focus = if (layers.none { it.visible }) null else id
        snapshot = LayerSnapshot(layers = layers, focus = focus)
        lastMark = if (clamped) Mark.CLAMPED else Mark.PLAIN
        lastHint = null
        stats = stats.copy(
            clampedCount = stats.clampedCount + if (clamped) 1 else 0,
            successCount = stats.successCount + 1,
        )
        return snapshot
    }

    private fun onFocus(id: LayerKind): LayerSnapshot {
        if (snapshot.layers.none { it.id == id }) {
            lastMark = Mark.INVALID
            lastHint = null
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return snapshot
        }
        snapshot = snapshot.copy(focus = id)
        lastMark = Mark.PLAIN
        lastHint = null
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot
    }

    private fun onReset(): LayerSnapshot {
        snapshot = defaultSnapshot()
        stage = LayerStage.Ready
        reason = null
        lastMark = Mark.PLAIN
        lastHint = null
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot
    }

    private fun onDataReady(layers: List<LayerState>): LayerSnapshot {
        val byId = layers.associateBy { it.id }
        val merged = LayerKind.values().map { kind ->
            byId[kind] ?: LayerState(id = kind, visible = false, opacityTier = 0, zIndex = kind.ordinal)
        }
        val focus = snapshot.focus?.takeIf { f -> merged.any { it.id == f && it.visible } }
        snapshot = LayerSnapshot(layers = merged, focus = focus)
        hasLayers = layers.isNotEmpty()
        stage = when {
            layers.isEmpty() -> LayerStage.Empty
            byId.size < LayerKind.values().size -> LayerStage.Degraded
            else -> LayerStage.Ready
        }
        reason = null
        lastMark = Mark.PLAIN
        lastHint = null
        return snapshot
    }

    private fun onDataMissing(reason: String): LayerSnapshot {
        this.reason = reason
        stage = if (!hasLayers) LayerStage.Empty else LayerStage.Failed
        lastMark = Mark.PLAIN
        lastHint = null
        return snapshot
    }

    private fun defaultSnapshot(): LayerSnapshot {
        val layers = LayerKind.values().map { kind ->
            LayerState(
                id = kind,
                visible = kind in DEFAULT_VISIBLE,
                opacityTier = if (kind in DEFAULT_VISIBLE) DEFAULT_TIER else 0,
                zIndex = kind.ordinal,
            )
        }
        return LayerSnapshot(layers = layers, focus = null)
    }

    companion object {
        /** 同时可见上限（判据 2）。 */
        const val MAX_VISIBLE: Int = 8

        /** 档位下限 / 上限（判据 4）。 */
        const val MIN_TIER: Int = 0
        const val MAX_TIER: Int = 3

        /** 默认可见档位；隐藏图层 tier 归 0。 */
        private const val DEFAULT_TIER: Int = 2

        /** 默认可见集合（判据 1）。 */
        private val DEFAULT_VISIBLE: Set<LayerKind> = setOf(
            LayerKind.TERRAIN, LayerKind.ROUTE, LayerKind.LABEL,
        )

        /** 互斥对：双向映射，后开者胜。 */
        private val MUTEX: Map<LayerKind, LayerKind> = mapOf(
            LayerKind.TERRAIN to LayerKind.STAR,
            LayerKind.STAR to LayerKind.TERRAIN,
            LayerKind.RIVER to LayerKind.PHENOLOGY,
            LayerKind.PHENOLOGY to LayerKind.RIVER,
        )
    }
}
