package io.legado.app.core.host.inkmist

import io.legado.app.core.host.inkmist.InkmistEvent
import io.legado.app.core.host.inkmist.InkmistMark
import io.legado.app.core.host.inkmist.InkmistStage
import io.legado.app.core.host.inkmist.InkmistState
import io.legado.app.core.host.inkmist.InkmistStats
import io.legado.app.core.host.inkmist.MistLayer

/**
 * 墨雾状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，密度钳制、层满挤出与
 * 超龄消退收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① density 钳到 [0, 0.35]，越界计 clamped。
 * - ② 同时最多 3 层，超出时最早的消散，计 displaced。
 * - ③ Fade 按 (nowMs - bornMs) 超 400ms 的层移除，计 expired。
 * - ④ nowMs < bornMs 被拒，计 rejected。
 * - ⑤ opacity 为各层 density 之和，钳到 [0, 1]，越顶计 clamped。
 * - ⑥ 四态 Ready / Degraded（clamped / displaced / expired）/ Empty（无雾）/ Failed。
 */
class InkmistHost {

    private companion object {
        /** 密度下限（判据①）。 */
        const val DENSITY_MIN = 0f

        /** 密度上限（判据①）。 */
        const val DENSITY_MAX = 0.35f

        /** 同时留存的最大层数（判据②）。 */
        const val MAX_LAYERS = 3

        /** 雾层超龄阈值 ms（判据③）。 */
        const val EXPIRE_AFTER_MS = 400L

        /** 不透明度下限（判据⑤）。 */
        const val OPACITY_MIN = 0f

        /** 不透明度上限（判据⑤）。 */
        const val OPACITY_MAX = 1f
    }

    /** 当前墨雾快照（不可变，外部只读）。 */
    var state: InkmistState = InkmistState(layers = emptyList(), opacity = 0f)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkmistStage = InkmistStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkmistMark = InkmistMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkmistStats = InkmistStats.Empty
        private set

    /** 当前留存雾层，按插入序排列。 */
    private var layers: List<MistLayer> = emptyList()

    /** 降级置位：发生过 clamped / displaced / expired 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkmistEvent): InkmistState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkmistEvent.Spawn -> onSpawn(event.density, event.atMs)
            is InkmistEvent.Fade -> onFade(event.nowMs)
            is InkmistEvent.Reset -> onReset()
        }
    }

    private fun onSpawn(rawDensity: Float, atMs: Long): InkmistState {
        if (stage == InkmistStage.Failed) {
            return reject()
        }
        if (rawDensity.isNaN() || rawDensity.isInfinite()) {
            fail("雾层密度含非有限浮点值：$rawDensity")
            return state
        }
        val clamped = rawDensity < DENSITY_MIN || rawDensity > DENSITY_MAX
        val density = rawDensity.coerceIn(DENSITY_MIN, DENSITY_MAX)
        val next = layers.toMutableList()
        var displaced = false
        if (next.size >= MAX_LAYERS) {
            val oldest = next.minByOrNull { layer -> layer.bornMs }
            if (oldest != null) {
                next.remove(oldest)
                displaced = true
            }
        }
        next.add(MistLayer(bornMs = atMs, density = density))
        layers = next.toList()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (displaced) {
            degraded = true
            stats = stats.copy(displacedCount = stats.displacedCount + 1)
        }
        lastMark = when {
            displaced -> InkmistMark.DISPLACED
            clamped -> InkmistMark.CLAMPED
            else -> InkmistMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish(withOpacityClamp = true)
    }

    private fun onFade(nowMs: Long): InkmistState {
        if (stage == InkmistStage.Failed) {
            return reject()
        }
        for (layer in layers) {
            if (nowMs < layer.bornMs) {
                return reject()
            }
        }
        val kept = mutableListOf<MistLayer>()
        var expired = 0
        for (layer in layers) {
            val age = nowMs - layer.bornMs
            if (age > EXPIRE_AFTER_MS) {
                expired += 1
            } else {
                kept.add(layer)
            }
        }
        layers = kept.toList()
        if (expired > 0) {
            degraded = true
            stats = stats.copy(expiredCount = stats.expiredCount + expired)
            lastMark = InkmistMark.EXPIRED
        } else {
            lastMark = InkmistMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish(withOpacityClamp = true)
    }

    private fun onReset(): InkmistState {
        layers = emptyList()
        degraded = false
        stage = InkmistStage.Empty
        reason = null
        lastMark = InkmistMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkmistStage.Failed) {
            return
        }
        stage = when {
            layers.isEmpty() -> InkmistStage.Empty
            degraded -> InkmistStage.Degraded
            else -> InkmistStage.Ready
        }
    }

    private fun reject(): InkmistState {
        lastMark = InkmistMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkmistStage.Failed
        lastMark = InkmistMark.INVALID
    }

    /**
     * 构造对外快照。
     *
     * @param withOpacityClamp 仅成功落盘路径为 true：和越 [0, 1] 顶时计一次 clamped；
     * 拒入 / 复位路径不传，避免派生快照重复累计同一份雾层。
     */
    private fun publish(withOpacityClamp: Boolean = false): InkmistState {
        var sum = 0f
        for (layer in layers) {
            sum += layer.density
        }
        if (withOpacityClamp && sum > OPACITY_MAX) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        val opacity = sum.coerceIn(OPACITY_MIN, OPACITY_MAX)
        state = InkmistState(layers = layers, opacity = opacity)
        return state
    }
}
