package io.legado.app.core.host.inkdaub

import io.legado.app.core.host.inkdaub.DaubSpec
import io.legado.app.core.host.inkdaub.DaubState
import io.legado.app.core.host.inkdaub.InkdaubEvent
import io.legado.app.core.host.inkdaub.InkdaubMark
import io.legado.app.core.host.inkdaub.InkdaubStage
import io.legado.app.core.host.inkdaub.InkdaubStats
import kotlin.math.min

/**
 * 墨皴状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层数 / 墨积钳制、
 * 质感折算与板滞判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① strokeLayers 钳到 [1, 12]，越界计 clamped。
 * - ② inkBuildup 钳到 [0, 1]，越界计 clamped。
 * - ③ texture = min(1, strokeLayers/12 × 0.6 + inkBuildup × 0.4)，钳到 [0, 1]。
 * - ④ texture < 0.25 时 rigid=true，计 rigid。
 * - ⑤ 同层同墨积幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / rigid）/ Empty（未设层数）/ Failed。
 */
class InkdaubHost {

    private companion object {
        /** 层数下限（判据①）。 */
        const val LAYER_MIN = 1

        /** 层数上限（判据①）。 */
        const val LAYER_MAX = 12

        /** 墨积下限（判据②）。 */
        const val BUILD_MIN = 0f

        /** 墨积上限（判据②）。 */
        const val BUILD_MAX = 1f

        /** 层数满档除数（判据③）。 */
        const val LAYER_DIV = 12f

        /** 层数项权重（判据③）。 */
        const val LAYER_WEIGHT = 0.6f

        /** 墨积项权重（判据③）。 */
        const val BUILD_WEIGHT = 0.4f

        /** 质感下限（判据③）。 */
        const val TEXTURE_MIN = 0f

        /** 质感上限（判据③）。 */
        const val TEXTURE_MAX = 1f

        /** 板滞闸门：质感严格小于 0.25 才板滞（判据④）。 */
        const val RIGID_GATE = 0.25f
    }

    /** 当前墨皴快照（不可变，外部只读）。 */
    var state: DaubState = DaubState(
        spec = DaubSpec(strokeLayers = 0, inkBuildup = 0f),
        texture = 0f,
        rigid = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkdaubStage = InkdaubStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkdaubMark = InkdaubMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkdaubStats = InkdaubStats.Empty
        private set

    /** 当前层数（已钳制）。 */
    private var layers: Int = 0

    /** 当前墨积（已钳制）。 */
    private var buildup: Float = 0f

    /** 是否已设层数（判据⑥ Empty 口径）。 */
    private var layersKnown: Boolean = false

    /** 当前板滞标记（快照回读）。 */
    private var rigid: Boolean = false

    /** 板滞是否已进入过；跃迁单次落账，避免同态二次累计。 */
    private var rigidLatched: Boolean = false

    /** 当前质感（快照回读）。 */
    private var texture: Float = 0f

    /** 上一条原始层数；用于判据⑤幂等比对。 */
    private var rawLayers: Int? = null

    /** 上一条原始墨积；用于判据⑤幂等比对。 */
    private var rawBuildup: Float? = null

    /** 降级置位：发生过 clamped / rigid 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkdaubEvent): DaubState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkdaubEvent.SetLayers -> onSetLayers(event.n)
            is InkdaubEvent.SetBuildup -> onSetBuildup(event.b)
            InkdaubEvent.Reset -> onReset()
        }
    }

    private fun onSetLayers(n: Int): DaubState {
        if (stage == InkdaubStage.Failed) {
            return reject()
        }
        layersKnown = true

        // 判据⑤：连续同层同墨积幂等，早退不改状态，避免重复累加板滞 / 钳制计数。
        val idempotent = rawLayers != null && rawLayers == n && rawBuildup != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkdaubMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < LAYER_MIN || n > LAYER_MAX
        layers = n.coerceIn(LAYER_MIN, LAYER_MAX)
        rawLayers = n

        recomputeTexture()
        val nowRigid = texture < RIGID_GATE
        val rigidTurnedOn = nowRigid && !rigidLatched
        rigidLatched = nowRigid
        rigid = nowRigid
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkdaubMark.CLAMPED
            }
            rigidTurnedOn -> {
                degraded = true
                stats = stats.copy(rigidCount = stats.rigidCount + 1)
                lastMark = InkdaubMark.RIGID
            }
            rigid -> lastMark = InkdaubMark.RIGID
            else -> lastMark = InkdaubMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBuildup(b: Float): DaubState {
        if (stage == InkdaubStage.Failed) {
            return reject()
        }
        // 判据⑥：未设层数时墨积上报被拒，快照保持 Empty。
        if (!layersKnown) {
            return reject()
        }
        if (b.isNaN() || b.isInfinite()) {
            fail("墨积非有限值：$b")
            return state
        }

        // 判据⑤：连续同墨积同层幂等，早退不改状态。
        val idempotent = rawLayers != null && rawBuildup != null && rawBuildup == b
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkdaubMark.IDEMPOTENT
            return publish()
        }

        val clamped = b < BUILD_MIN || b > BUILD_MAX
        buildup = b.coerceIn(BUILD_MIN, BUILD_MAX)
        rawBuildup = b

        recomputeTexture()
        val nowRigid = texture < RIGID_GATE
        val rigidTurnedOn = nowRigid && !rigidLatched
        rigidLatched = nowRigid
        rigid = nowRigid
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkdaubMark.CLAMPED
            }
            rigidTurnedOn -> {
                degraded = true
                stats = stats.copy(rigidCount = stats.rigidCount + 1)
                lastMark = InkdaubMark.RIGID
            }
            rigid -> lastMark = InkdaubMark.RIGID
            else -> lastMark = InkdaubMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): DaubState {
        layers = 0
        buildup = 0f
        layersKnown = false
        rigid = false
        rigidLatched = false
        texture = 0f
        rawLayers = null
        rawBuildup = null
        degraded = false
        stage = InkdaubStage.Empty
        reason = null
        lastMark = InkdaubMark.PLAIN
        return publish()
    }

    /** 判据③：层数项 ×0.6 + 墨积项 ×0.4，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeTexture() {
        val layerPart = layers.toFloat() / LAYER_DIV * LAYER_WEIGHT
        val buildPart = buildup * BUILD_WEIGHT
        val rawTexture = layerPart + buildPart
        texture = min(TEXTURE_MAX, rawTexture.coerceIn(TEXTURE_MIN, TEXTURE_MAX))
    }

    private fun refreshStage() {
        if (stage == InkdaubStage.Failed) {
            return
        }
        stage = when {
            !layersKnown -> InkdaubStage.Empty
            degraded -> InkdaubStage.Degraded
            else -> InkdaubStage.Ready
        }
    }

    private fun reject(): DaubState {
        lastMark = InkdaubMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkdaubStage.Failed
        lastMark = InkdaubMark.INVALID
    }

    private fun publish(): DaubState {
        state = DaubState(
            spec = DaubSpec(strokeLayers = layers, inkBuildup = buildup),
            texture = texture,
            rigid = rigid,
        )
        return state
    }
}
