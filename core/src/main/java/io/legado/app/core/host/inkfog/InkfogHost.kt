package io.legado.app.core.host.inkfog

import io.legado.app.core.host.inkfog.FogSpec
import io.legado.app.core.host.inkfog.FogState
import io.legado.app.core.host.inkfog.InkfogEvent
import io.legado.app.core.host.inkfog.InkfogMark
import io.legado.app.core.host.inkfog.InkfogStage
import io.legado.app.core.host.inkfog.InkfogStats

/**
 * 墨雾状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，雾层 / 墨淡钳制与
 * 浑浊判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① fogLayers 钳到 [1, 8]，越界计 clamped。
 * - ② inkPale 钳到 [0, 1]，越界计 clamped。
 * - ③ haze = min(1, 雾层/8 × 0.6 + 墨淡 × 0.4)，钳到 [0, 1]。
 * - ④ haze < 0.25 时 murky=true，计 murky；浑浊判定需两维齐套，且只在 false→true
 *   跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同 layers+pale 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / murky）/ Empty（未设雾层）/ Failed。
 */
class InkfogHost {

    private companion object {
        /** 雾层下限（判据①）。 */
        const val LAYERS_MIN = 1

        /** 雾层上限（判据①）。 */
        const val LAYERS_MAX = 8

        /** 墨淡下限（判据②）。 */
        const val PALE_MIN = 0f

        /** 墨淡上限（判据②）。 */
        const val PALE_MAX = 1f

        /** 浑浊朦胧度阈值（判据④）：严格小于才浑浊。 */
        const val MURKY_HAZE = 0.25f
    }

    /** 当前墨雾快照（不可变，外部只读）。 */
    var state: FogState = FogState(
        spec = FogSpec(fogLayers = LAYERS_MIN, inkPale = PALE_MIN),
        haze = 0f,
        murky = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkfogStage = InkfogStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkfogMark = InkfogMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkfogStats = InkfogStats.Empty
        private set

    /** 雾层是否已设置；未设置落 Empty（判据⑥）。 */
    private var hasLayers: Boolean = false

    /** 墨淡是否已上报；浑浊判定需两维齐套（判据④）。 */
    private var paleSet: Boolean = false

    /** 当前雾层（钳制后）。 */
    private var layers: Int = LAYERS_MIN

    /** 当前墨淡（钳制后）。 */
    private var pale: Float = PALE_MIN

    /** 上一条原始雾层；用于判据⑤幂等比对。 */
    private var lastRawLayers: Int? = null

    /** 上一条原始墨淡；用于判据⑤幂等比对。 */
    private var lastRawPale: Float? = null

    /** 降级置位：发生过 clamped / murky 即保持，Reset 才清。 */
    private var degraded: Boolean = false
    /** ④ 的负向标记上次值：用于 false→true 跃迁落账，Reset 清。 */
    private var murky: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkfogEvent): FogState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkfogEvent.SetLayers -> onSetLayers(event.n)
            is InkfogEvent.SetPale -> onSetPale(event.p)
            InkfogEvent.Reset -> onReset()
        }
    }

    private fun onSetLayers(n: Int): FogState {
        if (stage == InkfogStage.Failed) {
            return reject()
        }

        val clamped = n < LAYERS_MIN || n > LAYERS_MAX
        layers = n.coerceIn(LAYERS_MIN, LAYERS_MAX)
        hasLayers = true
        val idempotent = lastRawLayers != null && lastRawPale != null &&
            lastRawLayers == n && lastRawPale == pale
        lastRawLayers = n
        lastRawPale = pale

        // 判据④：次维未上报时不据默认零值判浑浊；齐套后按 false→true 跃迁落账一次。
        val wasMurky = murky
        val murkyNow = paleSet && computeHaze() < MURKY_HAZE
        murky = murkyNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkfogMark.CLAMPED
            }
            murkyNow -> {
                degraded = true
                if (!wasMurky) {
                    stats = stats.copy(murkyCount = stats.murkyCount + 1)
                }
                lastMark = InkfogMark.MURKY
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkfogMark.IDEMPOTENT
            }
            else -> lastMark = InkfogMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetPale(p: Float): FogState {
        if (stage == InkfogStage.Failed) {
            return reject()
        }
        // 判据⑥：未设雾层时墨淡动作被拒，快照保持空态。
        if (!hasLayers) {
            return reject()
        }
        if (!p.isFinite()) {
            return fail("墨淡非有限值：$p")
        }

        val clamped = p < PALE_MIN || p > PALE_MAX
        pale = p.coerceIn(PALE_MIN, PALE_MAX)
        paleSet = true
        val idempotent = lastRawLayers != null && lastRawPale != null &&
            lastRawLayers == layers && lastRawPale == p
        lastRawLayers = layers
        lastRawPale = p

        val wasMurky = murky
        val murkyNow = computeHaze() < MURKY_HAZE
        murky = murkyNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkfogMark.CLAMPED
            }
            murkyNow -> {
                degraded = true
                if (!wasMurky) {
                    stats = stats.copy(murkyCount = stats.murkyCount + 1)
                }
                lastMark = InkfogMark.MURKY
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkfogMark.IDEMPOTENT
            }
            else -> lastMark = InkfogMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): FogState {
        murky = false
        layers = LAYERS_MIN
        pale = PALE_MIN
        hasLayers = false
        paleSet = false
        lastRawLayers = null
        lastRawPale = null
        degraded = false
        stage = InkfogStage.Empty
        reason = null
        lastMark = InkfogMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkfogStage.Failed) {
            return
        }
        stage = when {
            !hasLayers -> InkfogStage.Empty
            degraded -> InkfogStage.Degraded
            else -> InkfogStage.Ready
        }
    }

    private fun reject(): FogState {
        lastMark = InkfogMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): FogState {
        stage = InkfogStage.Failed
        reason = message
        lastMark = InkfogMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): FogState {
        // 空态派生量回零：未设雾层时不按钳制下限默认值重算朦胧度。
        val haze = if (hasLayers) computeHaze() else 0f
        state = FogState(
            spec = FogSpec(fogLayers = layers, inkPale = pale),
            haze = haze,
            murky = hasLayers && murky,
        )
        return state
    }

    /** 朦胧度 = 雾层/8 × 0.6 + 墨淡 × 0.4，封顶 1 后钳到 [0, 1]（判据③）。 */
    private fun computeHaze(): Float {
        val raw = layers.toFloat() / LAYERS_MAX.toFloat() * 0.6f + pale * 0.4f
        return raw.coerceIn(0f, 1f)
    }
}
