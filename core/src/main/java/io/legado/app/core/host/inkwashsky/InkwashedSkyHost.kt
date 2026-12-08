package io.legado.app.core.host.inkwashsky

import io.legado.app.core.host.inkwashsky.InkwashedSkyEvent
import io.legado.app.core.host.inkwashsky.InkwashedSkyMark
import io.legado.app.core.host.inkwashsky.InkwashedSkyStage
import io.legado.app.core.host.inkwashsky.InkwashedSkyStats
import io.legado.app.core.host.inkwashsky.SkyLayer
import io.legado.app.core.host.inkwashsky.SkyState

/**
 * 水墨天幕状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① depth 重复的层保留最先出现者计 deduped。
 * - ② ink 钳到 [0,1]、speed 钳到 [0,2]，越界各计 clamped。
 * - ③ Advance 按 phaseMs 累加并回绕到 [0, 60_000)，deltaMs ≤0 被拒计 rejected。
 * - ④ layers 为空时 Advance 仍可推进 phaseMs（空态不阻断动画）计 advancing。
 * - ⑤ tint 钳到 [0,1] 计 clamped。
 * - ⑥ 四态 Ready / Degraded（有 deduped / clamped / rejected）/ Empty（无层）/ Failed。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 状态。
 */
class InkwashedSkyHost {

    private companion object {
        /** 相位回绕周期（毫秒，判据③）。 */
        const val PHASE_WRAP: Long = 60_000L

        /** 墨浓度归一区间（判据②）。 */
        const val INK_MIN = 0f

        /** 墨浓度上限。 */
        const val INK_MAX = 1f

        /** 晕染速度归一区间下限。 */
        const val SPEED_MIN = 0f

        /** 晕染速度上限（判据②）。 */
        const val SPEED_MAX = 2f

        /** 色调归一区间（判据⑤）。 */
        const val TINT_MIN = 0f

        /** 色调上限。 */
        const val TINT_MAX = 1f
    }

    /** 当前天幕快照（不可变，外部只读）。 */
    var state: SkyState = SkyState(layers = emptyList(), phaseMs = 0L, tint = 0f)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkwashedSkyStage = InkwashedSkyStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkwashedSkyMark = InkwashedSkyMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkwashedSkyStats = InkwashedSkyStats.Empty
        private set

    /** 当前归一后的天幕层。 */
    private var layers: List<SkyLayer> = emptyList()

    /** 当前相位毫秒。 */
    private var phaseMs: Long = 0L

    /** 当前色调。 */
    private var tint: Float = 0f

    /** 降级置位：发生过 deduped / clamped / rejected 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkwashedSkyEvent): SkyState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkwashedSkyEvent.DataReady -> onDataReady(event.layers)
            is InkwashedSkyEvent.Advance -> onAdvance(event.deltaMs)
            is InkwashedSkyEvent.SetTint -> onSetTint(event.tint)
            is InkwashedSkyEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(raw: List<SkyLayer>): SkyState {
        if (stage == InkwashedSkyStage.Failed) {
            return reject()
        }
        val nonFinite = raw.any {
            it.ink.isNaN() || it.ink.isInfinite() || it.speed.isNaN() || it.speed.isInfinite()
        }
        if (nonFinite) {
            fail("层参数含非有限浮点值：$raw")
            return state
        }

        val firstByDepth = LinkedHashMap<Int, SkyLayer>()
        for (layer in raw) {
            if (!firstByDepth.containsKey(layer.depth)) {
                firstByDepth[layer.depth] = layer
            }
        }
        val deduped = raw.size - firstByDepth.size

        var clampedFields = 0
        val normalized = firstByDepth.values.map { layer ->
            val ink = layer.ink.coerceIn(INK_MIN, INK_MAX)
            if (ink != layer.ink) {
                clampedFields += 1
            }
            val speed = layer.speed.coerceIn(SPEED_MIN, SPEED_MAX)
            if (speed != layer.speed) {
                clampedFields += 1
            }
            SkyLayer(depth = layer.depth, ink = ink, speed = speed)
        }

        layers = normalized
        if (deduped > 0) {
            degraded = true
            stats = stats.copy(dedupedCount = stats.dedupedCount + deduped)
        }
        if (clampedFields > 0) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + clampedFields)
        }
        lastMark = when {
            deduped > 0 -> InkwashedSkyMark.DEDUPED
            clampedFields > 0 -> InkwashedSkyMark.CLAMPED
            else -> InkwashedSkyMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onAdvance(deltaMs: Long): SkyState {
        if (stage == InkwashedSkyStage.Failed) {
            return reject()
        }
        if (deltaMs <= 0L) {
            return reject()
        }
        phaseMs = (phaseMs + deltaMs) % PHASE_WRAP
        if (layers.isEmpty()) {
            stats = stats.copy(advancingCount = stats.advancingCount + 1)
            lastMark = InkwashedSkyMark.ADVANCING
        } else {
            lastMark = InkwashedSkyMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTint(raw: Float): SkyState {
        if (stage == InkwashedSkyStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("色调为非有限浮点值：$raw")
            return state
        }
        val clamped = raw < TINT_MIN || raw > TINT_MAX
        tint = raw.coerceIn(TINT_MIN, TINT_MAX)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkwashedSkyMark.CLAMPED
        } else {
            lastMark = InkwashedSkyMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SkyState {
        layers = emptyList()
        phaseMs = 0L
        tint = 0f
        degraded = false
        stage = InkwashedSkyStage.Empty
        reason = null
        lastMark = InkwashedSkyMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkwashedSkyStage.Failed) {
            return
        }
        stage = when {
            layers.isEmpty() -> InkwashedSkyStage.Empty
            degraded -> InkwashedSkyStage.Degraded
            else -> InkwashedSkyStage.Ready
        }
    }

    private fun reject(): SkyState {
        degraded = true
        lastMark = InkwashedSkyMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkwashedSkyStage.Failed
        lastMark = InkwashedSkyMark.REJECTED
    }

    private fun publish(): SkyState {
        val next = SkyState(layers = layers, phaseMs = phaseMs, tint = tint)
        state = next
        return next
    }
}
