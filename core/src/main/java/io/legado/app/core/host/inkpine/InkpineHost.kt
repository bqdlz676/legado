package io.legado.app.core.host.inkpine

import io.legado.app.core.host.inkpine.InkpineEvent
import io.legado.app.core.host.inkpine.InkpineMark
import io.legado.app.core.host.inkpine.InkpineStage
import io.legado.app.core.host.inkpine.InkpineStats
import io.legado.app.core.host.inkpine.PineSpec
import io.legado.app.core.host.inkpine.PineState
import kotlin.math.min

/**
 * 墨松状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，苍劲度折算与
 * 僵硬判定、钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① branchLayers 钳到 [2,9]，越界计 clamped。
 * - ② inkDryness 钳到 [0,1]，越界计 clamped。
 * - ③ vigor = min(1, 枝层数/9 × 0.5 + 墨枯度 × 0.5)，钳到 [0,1]。
 * - ④ vigor < 0.3 时 rigid = true，计 rigid。
 * - ⑤ 同一 (branchLayers, inkDryness) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / rigid）/ Empty（未设枝层）/ Failed。
 */
class InkpineHost {

    private companion object {
        /** 枝层数下限（判据①）。 */
        const val LAYERS_MIN = 2

        /** 枝层数上限（判据①）。 */
        const val LAYERS_MAX = 9

        /** 墨枯度下限（判据②）。 */
        const val DRY_MIN = 0f

        /** 墨枯度上限（判据②）。 */
        const val DRY_MAX = 1f

        /** 枝层满档折算分母（判据③）。 */
        const val LAYERS_FULL = 9f

        /** 枝层数在苍劲度中的权重（判据③）。 */
        const val LAYER_WEIGHT = 0.5f

        /** 墨枯度在苍劲度中的权重（判据③）。 */
        const val DRY_WEIGHT = 0.5f

        /** 苍劲度下限（判据③）。 */
        const val VIGOR_MIN = 0f

        /** 苍劲度上限（判据③）。 */
        const val VIGOR_MAX = 1f

        /** 僵硬触发苍劲度阈值（判据④）。 */
        const val RIGID_THRESHOLD = 0.3f
    }

    /** 当前墨松快照（不可变，外部只读）。 */
    var state: PineState = PineState(
        spec = PineSpec(branchLayers = 0, inkDryness = 0f),
        vigor = 0f,
        rigid = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkpineStage = InkpineStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkpineMark = InkpineMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkpineStats = InkpineStats.Empty
        private set

    /** 枝层数是否已设置；未设置落 Empty（判据⑥）。 */
    private var layersSet: Boolean = false
    private var drynessSet: Boolean = false

    /** 当前归一后的枝层数。 */
    private var branchLayers: Int = 0

    /** 当前归一后的墨枯度。 */
    private var inkDryness: Float = 0f

    /** 当前苍劲度。 */
    private var vigor: Float = 0f

    /** 当前是否僵硬。 */
    private var rigid: Boolean = false

    /** 降级置位：发生过 clamped / rigid 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkpineEvent): PineState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkpineEvent.SetLayers -> onSetLayers(event.n)
            is InkpineEvent.SetDryness -> onSetDryness(event.d)
            InkpineEvent.Reset -> onReset()
        }
    }

    private fun onSetLayers(n: Int): PineState {
        if (stage == InkpineStage.Failed) {
            return reject()
        }

        val clamped = n < LAYERS_MIN || n > LAYERS_MAX
        val layers = n.coerceIn(LAYERS_MIN, LAYERS_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (layersSet && layers == branchLayers && inkDryness == this.inkDryness) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpineMark.IDEMPOTENT
            return publish()
        }

        val wasRigid = rigid
        branchLayers = layers
        layersSet = true
        recompute()
        // 判据④：次维未齐套前不据默认零值判僵硬；齐套后按 false→true 跃迁落账一次。
        val rigidNow = drynessSet && vigor < RIGID_THRESHOLD
        rigid = rigidNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (rigidNow) {
            degraded = true
            if (!wasRigid) {
                stats = stats.copy(rigidCount = stats.rigidCount + 1)
            }
        }
        lastMark = when {
            clamped -> InkpineMark.CLAMPED
            rigidNow -> InkpineMark.RIGID
            else -> InkpineMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDryness(d: Float): PineState {
        if (stage == InkpineStage.Failed) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("墨枯度含非有限浮点：$d")
            return state
        }

        val clamped = d < DRY_MIN || d > DRY_MAX
        val dry = d.coerceIn(DRY_MIN, DRY_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (layersSet && drynessSet && dry == inkDryness && branchLayers == this.branchLayers) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpineMark.IDEMPOTENT
            return publish()
        }

        val wasRigid = rigid
        inkDryness = dry
        drynessSet = true
        recompute()
        // 判据④：首维未齐套前不据默认零值判僵硬；齐套后按 false→true 跃迁落账一次。
        val rigidNow = layersSet && vigor < RIGID_THRESHOLD
        rigid = rigidNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (rigidNow) {
            degraded = true
            if (!wasRigid) {
                stats = stats.copy(rigidCount = stats.rigidCount + 1)
            }
        }
        lastMark = when {
            clamped -> InkpineMark.CLAMPED
            rigidNow -> InkpineMark.RIGID
            else -> InkpineMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 苍劲度 = 枝层数/9 × 0.5 + 墨枯度 × 0.5（钳到 [0,1]）；僵硬 = 苍劲度 < 0.3（判据③④）。 */
    private fun recompute() {
        val layerPart = branchLayers.toFloat() / LAYERS_FULL * LAYER_WEIGHT
        val dryPart = inkDryness * DRY_WEIGHT
        vigor = min(VIGOR_MAX, (layerPart + dryPart).coerceIn(VIGOR_MIN, VIGOR_MAX))
        rigid = vigor < RIGID_THRESHOLD
    }

    private fun onReset(): PineState {
        layersSet = false
        drynessSet = false
        branchLayers = 0
        inkDryness = 0f
        vigor = 0f
        rigid = false
        degraded = false
        stage = InkpineStage.Empty
        reason = null
        lastMark = InkpineMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkpineStage.Failed) {
            return
        }
        stage = when {
            !layersSet -> InkpineStage.Empty
            degraded -> InkpineStage.Degraded
            else -> InkpineStage.Ready
        }
    }

    private fun reject(): PineState {
        lastMark = InkpineMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkpineStage.Failed
        lastMark = InkpineMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): PineState {
        state = PineState(
            spec = PineSpec(branchLayers = branchLayers, inkDryness = inkDryness),
            vigor = vigor,
            rigid = rigid,
        )
        return state
    }
}
