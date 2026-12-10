package io.legado.app.core.host.inkcloud

import io.legado.app.core.host.inkcloud.CloudLayer
import io.legado.app.core.host.inkcloud.CloudState
import io.legado.app.core.host.inkcloud.InkcloudEvent
import io.legado.app.core.host.inkcloud.InkcloudMark
import io.legado.app.core.host.inkcloud.InkcloudStage
import io.legado.app.core.host.inkcloud.InkcloudStats

/**
 * 翻页墨云状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，归一去重与
 * 扩散规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① radius / density 各钳到 [0, 1]，越界各计 clamped。
 * - ② 同一 radius 重复保留 density 大者，计 deduped。
 * - ③ layers 按 radius 升序稳定排序。
 * - ④ Expand 使 spread 累加 delta，钳到 [0, 1]；delta ≤ 0 被拒计 rejected。
 * - ⑤ 超 6 层只保留 radius 最大的 6 层，计 trimmed。
 * - ⑥ 四态 Ready / Degraded（clamped / deduped / trimmed）/ Empty（无层）/ Failed。
 */
class InkcloudHost {

    private companion object {
        /** 半径上下限（判据①）。 */
        const val RADIUS_MIN = 0f
        const val RADIUS_MAX = 1f

        /** 浓度上下限（判据①）。 */
        const val DENSITY_MIN = 0f
        const val DENSITY_MAX = 1f

        /** 扩散幅度上下限（判据④）。 */
        const val SPREAD_MIN = 0f
        const val SPREAD_MAX = 1f

        /** 层数硬上限（判据⑤）。 */
        const val MAX_LAYERS = 6
    }

    /** 当前墨云快照（不可变，外部只读）。 */
    var state: CloudState = CloudState(layers = emptyList(), spread = 0f)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkcloudStage = InkcloudStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkcloudMark = InkcloudMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkcloudStats = InkcloudStats.Empty
        private set

    /** 当前墨云层序列。 */
    private var layers: List<CloudLayer> = emptyList()

    /** 当前整体扩散幅度。 */
    private var spread: Float = 0f

    /** 降级置位：发生过 clamped / deduped / trimmed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkcloudEvent): CloudState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkcloudEvent.DataReady -> onDataReady(event.layers)
            is InkcloudEvent.Expand -> onExpand(event.delta)
            is InkcloudEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(rawLayers: List<CloudLayer>): CloudState {
        if (stage == InkcloudStage.Failed) {
            return reject()
        }
        for (layer in rawLayers) {
            if (layer.radius.isNaN() || layer.radius.isInfinite() ||
                layer.density.isNaN() || layer.density.isInfinite()
            ) {
                fail("墨云层含非有限浮点值：$layer")
                return state
            }
        }

        var clampedFields = 0
        var deduped = 0
        val byRadius = LinkedHashMap<Float, CloudLayer>()
        for (raw in rawLayers) {
            if (raw.radius < RADIUS_MIN || raw.radius > RADIUS_MAX) {
                clampedFields += 1
            }
            if (raw.density < DENSITY_MIN || raw.density > DENSITY_MAX) {
                clampedFields += 1
            }
            val normalized = CloudLayer(
                radius = raw.radius.coerceIn(RADIUS_MIN, RADIUS_MAX),
                density = raw.density.coerceIn(DENSITY_MIN, DENSITY_MAX),
            )
            val existing = byRadius[normalized.radius]
            if (existing == null) {
                byRadius[normalized.radius] = normalized
            } else {
                // 判据②：同半径折叠一条，保留密度更大者。
                deduped += 1
                if (normalized.density > existing.density) {
                    byRadius[normalized.radius] = normalized
                }
            }
        }

        val sorted = byRadius.values.sortedWith(compareBy { layer -> layer.radius })
        val trimmed = sorted.size > MAX_LAYERS
        layers = if (trimmed) sorted.takeLast(MAX_LAYERS) else sorted

        if (clampedFields > 0) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + clampedFields)
        }
        if (deduped > 0) {
            degraded = true
            stats = stats.copy(dedupedCount = stats.dedupedCount + deduped)
        }
        if (trimmed) {
            degraded = true
            stats = stats.copy(trimmedCount = stats.trimmedCount + 1)
        }
        lastMark = when {
            trimmed -> InkcloudMark.TRIMMED
            deduped > 0 -> InkcloudMark.DEDUPED
            clampedFields > 0 -> InkcloudMark.CLAMPED
            else -> InkcloudMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onExpand(delta: Float): CloudState {
        if (stage == InkcloudStage.Failed) {
            return reject()
        }
        if (delta.isNaN() || delta.isInfinite()) {
            fail("扩散增量非有限值：$delta")
            return state
        }
        // 判据④：非正增量被拒。
        if (delta <= 0f) {
            return reject()
        }
        val rawSpread = spread + delta
        val spreadClamped = rawSpread > SPREAD_MAX
        spread = rawSpread.coerceIn(SPREAD_MIN, SPREAD_MAX)
        if (spreadClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkcloudMark.CLAMPED
        } else {
            lastMark = InkcloudMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CloudState {
        layers = emptyList()
        spread = 0f
        degraded = false
        stage = InkcloudStage.Empty
        reason = null
        lastMark = InkcloudMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkcloudStage.Failed) {
            return
        }
        stage = when {
            degraded -> InkcloudStage.Degraded
            layers.isEmpty() -> InkcloudStage.Empty
            else -> InkcloudStage.Ready
        }
    }

    private fun reject(): CloudState {
        lastMark = InkcloudMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkcloudStage.Failed
        lastMark = InkcloudMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): CloudState {
        state = CloudState(layers = layers, spread = spread)
        return state
    }
}
