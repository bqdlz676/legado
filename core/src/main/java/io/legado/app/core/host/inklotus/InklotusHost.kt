package io.legado.app.core.host.inklotus

import io.legado.app.core.host.inklotus.InklotusEvent
import io.legado.app.core.host.inklotus.InklotusMark
import io.legado.app.core.host.inklotus.InklotusStage
import io.legado.app.core.host.inklotus.InklotusStats
import io.legado.app.core.host.inklotus.LotusSpec
import io.legado.app.core.host.inklotus.LotusState
import kotlin.math.min

/**
 * 墨荷状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层次感折算与
 * 糊片判定、钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① petalLayers 钳到 [1,9]，越界计 clamped。
 * - ② inkLightness 钳到 [0,1]，越界计 clamped。
 * - ③ layering = min(1, 层数/9 × 0.7 + 墨淡 × 0.3)，钳到 [0,1]。
 * - ④ layering < 0.25 时 mushy = true，计 mushy。
 * - ⑤ 同一 (petalLayers, inkLightness) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / mushy）/ Empty（未设花瓣层数）/ Failed。
 */
class InklotusHost {

    private companion object {
        /** 花瓣层数下限（判据①）。 */
        const val LAYERS_MIN = 1

        /** 花瓣层数上限（判据①）。 */
        const val LAYERS_MAX = 9

        /** 墨淡下限（判据②）。 */
        const val LIGHTNESS_MIN = 0f

        /** 墨淡上限（判据②）。 */
        const val LIGHTNESS_MAX = 1f

        /** 层数满档折算分母（判据③）。 */
        const val LAYERS_FULL = 9

        /** 层数在层次感中的权重（判据③）。 */
        const val LAYERS_WEIGHT = 0.7f

        /** 墨淡在层次感中的权重（判据③）。 */
        const val LIGHTNESS_WEIGHT = 0.3f

        /** 层次感下限（判据③）。 */
        const val LAYERING_MIN = 0f

        /** 层次感上限（判据③）。 */
        const val LAYERING_MAX = 1f

        /** 糊片触发层次感阈值（判据④）。 */
        const val MUSHY_THRESHOLD = 0.25f
    }

    /** 当前墨荷快照（不可变，外部只读）。 */
    var state: LotusState = LotusState(
        spec = LotusSpec(petalLayers = 1, inkLightness = 0f),
        layering = 0f,
        mushy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InklotusStage = InklotusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InklotusMark = InklotusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InklotusStats = InklotusStats.Empty
        private set

    /** 花瓣层数是否已设置；未设置落 Empty（判据⑥）。 */
    private var layersSet: Boolean = false
    private var lightnessSet: Boolean = false

    /** 当前归一后的花瓣层数。 */
    private var petalLayers: Int = 1

    /** 当前归一后的墨淡。 */
    private var inkLightness: Float = 0f

    /** 当前层次感。 */
    private var layering: Float = 0f

    /** 当前是否糊成一片。 */
    private var mushy: Boolean = false

    /** 降级置位：发生过 clamped / mushy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InklotusEvent): LotusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InklotusEvent.SetLayers -> onSetLayers(event.n)
            is InklotusEvent.SetLightness -> onSetLightness(event.v)
            InklotusEvent.Reset -> onReset()
        }
    }

    private fun onSetLayers(n: Int): LotusState {
        if (stage == InklotusStage.Failed) {
            return reject()
        }

        val clamped = n < LAYERS_MIN || n > LAYERS_MAX
        val layers = n.coerceIn(LAYERS_MIN, LAYERS_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (layersSet && layers == petalLayers && inkLightness == this.inkLightness) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InklotusMark.IDEMPOTENT
            return publish()
        }

        val wasMushy = mushy
        petalLayers = layers
        layersSet = true
        recompute()
        // 判据④：次维未齐套前不据默认零值判糊；齐套后按 false→true 跃迁落账一次。
        val mushyNow = lightnessSet && layering < MUSHY_THRESHOLD
        mushy = mushyNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (mushyNow) {
            degraded = true
            if (!wasMushy) {
                stats = stats.copy(mushyCount = stats.mushyCount + 1)
            }
        }
        lastMark = when {
            clamped -> InklotusMark.CLAMPED
            mushyNow -> InklotusMark.MUSHY
            else -> InklotusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLightness(v: Float): LotusState {
        if (stage == InklotusStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("墨淡含非有限浮点：$v")
            return state
        }

        val clamped = v < LIGHTNESS_MIN || v > LIGHTNESS_MAX
        val lightness = v.coerceIn(LIGHTNESS_MIN, LIGHTNESS_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (layersSet && lightnessSet && lightness == inkLightness && petalLayers == this.petalLayers) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InklotusMark.IDEMPOTENT
            return publish()
        }

        val wasMushy = mushy
        inkLightness = lightness
        lightnessSet = true
        recompute()
        // 判据④：首维未齐套前不据默认零值判糊；齐套后按 false→true 跃迁落账一次。
        val mushyNow = layersSet && layering < MUSHY_THRESHOLD
        mushy = mushyNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (mushyNow) {
            degraded = true
            if (!wasMushy) {
                stats = stats.copy(mushyCount = stats.mushyCount + 1)
            }
        }
        lastMark = when {
            clamped -> InklotusMark.CLAMPED
            mushyNow -> InklotusMark.MUSHY
            else -> InklotusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 层次感 = 层数/9 × 0.7 + 墨淡 × 0.3（钳到 [0,1]）；糊片 = 层次感 < 0.25（判据③④）。 */
    private fun recompute() {
        val layersPart = petalLayers.toFloat() / LAYERS_FULL.toFloat() * LAYERS_WEIGHT
        val lightPart = inkLightness * LIGHTNESS_WEIGHT
        layering = min(LAYERING_MAX, (layersPart + lightPart).coerceIn(LAYERING_MIN, LAYERING_MAX))
        mushy = layering < MUSHY_THRESHOLD
    }

    private fun onReset(): LotusState {
        layersSet = false
        lightnessSet = false
        petalLayers = 1
        inkLightness = 0f
        layering = 0f
        mushy = false
        degraded = false
        stage = InklotusStage.Empty
        reason = null
        lastMark = InklotusMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InklotusStage.Failed) {
            return
        }
        stage = when {
            !layersSet -> InklotusStage.Empty
            degraded -> InklotusStage.Degraded
            else -> InklotusStage.Ready
        }
    }

    private fun reject(): LotusState {
        lastMark = InklotusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InklotusStage.Failed
        lastMark = InklotusMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): LotusState {
        state = LotusState(
            spec = LotusSpec(petalLayers = petalLayers, inkLightness = inkLightness),
            layering = layering,
            mushy = mushy,
        )
        return state
    }
}
