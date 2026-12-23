package io.legado.app.core.host.inkvarnish

import io.legado.app.core.host.inkvarnish.InkvarnishEvent
import io.legado.app.core.host.inkvarnish.InkvarnishMark
import io.legado.app.core.host.inkvarnish.InkvarnishStage
import io.legado.app.core.host.inkvarnish.InkvarnishStats
import io.legado.app.core.host.inkvarnish.VarnishSpec
import io.legado.app.core.host.inkvarnish.VarnishState
import kotlin.math.min

/**
 * 墨漆层状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层数 / 磨损钳制与露底
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① layers 钳到 [1, 7]，越界计 clamped。
 * - ② wear 钳到 [0, 1]，越界计 clamped。
 * - ③ gloss = min(0.9, layers×0.16)×(1-wear)，钳到 [0, 0.9]。
 * - ④ wear > 0.75 磨穿见底 exposed=true，计 exposed。
 * - ⑤ 同 layers+wear 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / exposed）/ Empty（未设漆层）/ Failed。
 */
class InkvarnishHost {

    private companion object {
        /** 漆层下限（判据①）。 */
        const val LAYER_MIN = 1

        /** 漆层上限（判据①）。 */
        const val LAYER_MAX = 7

        /** 磨损度下限（判据②）。 */
        const val WEAR_MIN = 0f

        /** 磨损度上限（判据②）。 */
        const val WEAR_MAX = 1f

        /** 单层贡献光泽系数（判据③）。 */
        const val LAYER_GLOSS = 0.16f

        /** 光泽上限（判据③）。 */
        const val GLOSS_MAX = 0.9f

        /** 磨穿见底磨损阈值（判据④）。 */
        const val EXPOSED_WEAR = 0.75f
    }

    /** 当前墨漆快照（不可变，外部只读）。 */
    var state: VarnishState = VarnishState(
        spec = VarnishSpec(layers = 0, wear = 0f),
        gloss = 0f,
        exposed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkvarnishStage = InkvarnishStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkvarnishMark = InkvarnishMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkvarnishStats = InkvarnishStats.Empty
        private set

    /** 漆层是否已设置；未设置落 Empty（判据⑥）。 */
    private var layersSet: Boolean = false

    /** 当前漆层数（钳制后）。 */
    private var layers: Int = 0

    /** 当前磨损度（钳制后）。 */
    private var wear: Float = 0f

    /** 降级置位：发生过 clamped / exposed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkvarnishEvent): VarnishState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkvarnishEvent.SetLayers -> onSetLayers(event.n)
            is InkvarnishEvent.SetWear -> onSetWear(event.v)
            InkvarnishEvent.Reset -> onReset()
        }
    }

    private fun onSetLayers(n: Int): VarnishState {
        if (stage == InkvarnishStage.Failed) {
            return reject()
        }

        val idempotent = layersSet && n == layers
        val clamped = n < LAYER_MIN || n > LAYER_MAX
        layers = n.coerceIn(LAYER_MIN, LAYER_MAX)
        layersSet = true
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkvarnishMark.CLAMPED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkvarnishMark.IDEMPOTENT
            }
            else -> lastMark = InkvarnishMark.PLAIN
        }
        applyExposedIfNeeded()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWear(v: Float): VarnishState {
        if (stage == InkvarnishStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            return reject()
        }

        val idempotent = layersSet && v == wear
        val clamped = v < WEAR_MIN || v > WEAR_MAX
        wear = v.coerceIn(WEAR_MIN, WEAR_MAX)
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkvarnishMark.CLAMPED
            }
            wear > EXPOSED_WEAR -> {
                degraded = true
                stats = stats.copy(exposedCount = stats.exposedCount + 1)
                lastMark = InkvarnishMark.EXPOSED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkvarnishMark.IDEMPOTENT
            }
            else -> lastMark = InkvarnishMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 磨损已超阈值时置降级；露底随磨损度在快照里重算，不单独存布尔。 */
    private fun applyExposedIfNeeded() {
        if (wear > EXPOSED_WEAR) {
            degraded = true
        }
    }

    private fun onReset(): VarnishState {
        layersSet = false
        layers = 0
        wear = 0f
        degraded = false
        stage = InkvarnishStage.Empty
        reason = null
        lastMark = InkvarnishMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkvarnishStage.Failed) {
            return
        }
        stage = when {
            !layersSet -> InkvarnishStage.Empty
            degraded -> InkvarnishStage.Degraded
            else -> InkvarnishStage.Ready
        }
    }

    private fun reject(): VarnishState {
        lastMark = InkvarnishMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): VarnishState {
        state = VarnishState(
            spec = VarnishSpec(layers = layers, wear = wear),
            gloss = computeGloss(),
            exposed = wear > EXPOSED_WEAR,
        )
        return state
    }

    /** 光泽 = min(0.9, 层数×0.16)×(1-磨损)，钳到 [0, 0.9]（判据③）。 */
    private fun computeGloss(): Float {
        val layerGloss = min(GLOSS_MAX, layers.toFloat() * LAYER_GLOSS)
        val raw = layerGloss * (1f - wear)
        return raw.coerceIn(0f, GLOSS_MAX)
    }
}
