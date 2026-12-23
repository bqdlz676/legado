package io.legado.app.core.host.inkwash

import io.legado.app.core.host.inkwash.WashSpec
import io.legado.app.core.host.inkwash.WashState
import io.legado.app.core.host.inkwash.InkwashEvent
import io.legado.app.core.host.inkwash.InkwashMark
import io.legado.app.core.host.inkwash.InkwashStage
import io.legado.app.core.host.inkwash.InkwashStats
import kotlin.math.min

/**
 * 墨洗状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层数钳制、
 * 氤氲折算与漫漶判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① washLayers 钳到 [1, 8]，越界计 clamped。
 * - ② inkSeepage 钳到 [0, 1]，越界计 clamped。
 * - ③ diffusion = min(1, washLayers/8 × 0.5 + inkSeepage × 0.5)，钳到 [0,1]。
 * - ④ inkSeepage > 0.9 时 bled=true，计 bled。
 * - ⑤ 同层同渗度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / bled）/ Empty（未设层数）/ Failed。
 */
class InkwashHost {

    private companion object {
        /** 层数下限（判据①）。 */
        const val LAYERS_MIN = 1

        /** 层数上限（判据①）。 */
        const val LAYERS_MAX = 8

        /** 渗度下限（判据②）。 */
        const val SEEPAGE_MIN = 0f

        /** 渗度上限（判据②）。 */
        const val SEEPAGE_MAX = 1f

        /** 漫漶渗度阈值：渗度严格大于该值才判漫漶（判据④）。 */
        const val BLEED_SEEPAGE = 0.9f
    }

    /** 当前墨洗快照（不可变，外部只读）。 */
    var state: WashState = WashState(
        spec = WashSpec(washLayers = LAYERS_MIN, inkSeepage = 0f),
        diffusion = 0f,
        bled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkwashStage = InkwashStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkwashMark = InkwashMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkwashStats = InkwashStats.Empty
        private set

    /** 当前水洗层数（已钳制）。 */
    private var layers: Int = LAYERS_MIN

    /** 当前墨渗度（已钳制）。 */
    private var seepage: Float = 0f

    /** 是否已设层数（判据⑥ Empty 口径）。 */
    private var layersKnown: Boolean = false

    /** 渗度是否已上报；漫漶判定需两维齐套（判据④）。 */
    private var seepageSet: Boolean = false

    /** 当前漫漶标记（快照回读）。 */
    private var bled: Boolean = false

    /** 当前氤氲度（快照回读）。 */
    private var diffusion: Float = 0f

    /** 上一条原始层数；用于判据⑤幂等比对。 */
    private var rawLayers: Int? = null

    /** 上一条原始渗度；用于判据⑤幂等比对。 */
    private var rawSeepage: Float? = null

    /** 降级置位：发生过 clamped / bled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkwashEvent): WashState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkwashEvent.SetLayers -> onSetLayers(event.n)
            is InkwashEvent.SetSeepage -> onSetSeepage(event.s)
            InkwashEvent.Reset -> onReset()
        }
    }

    private fun onSetLayers(n: Int): WashState {
        if (stage == InkwashStage.Failed) {
            return reject()
        }
        layersKnown = true

        // 判据⑤：连续同层幂等（渗度未动），早退不改状态，避免重复累加漫漶 / 钳制计数。
        val idempotent = rawLayers != null && rawLayers == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkwashMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < LAYERS_MIN || n > LAYERS_MAX
        layers = n.coerceIn(LAYERS_MIN, LAYERS_MAX)
        rawLayers = n

        recomputeDiffusion()
        // 判据④：次维未上报时不据默认零值判漫漶；齐套后按 false→true 跃迁落账一次。
        val wasBled = bled
        val bledNow = seepageSet && seepage > BLEED_SEEPAGE
        bled = bledNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkwashMark.CLAMPED
            }
            bledNow -> {
                degraded = true
                if (!wasBled) {
                    stats = stats.copy(bledCount = stats.bledCount + 1)
                }
                lastMark = InkwashMark.BLED
            }
            else -> lastMark = InkwashMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSeepage(s: Float): WashState {
        if (stage == InkwashStage.Failed) {
            return reject()
        }
        // 判据⑥：未设层数时渗度上报被拒，快照保持 Empty。
        if (!layersKnown) {
            return reject()
        }
        if (s.isNaN() || s.isInfinite()) {
            fail("墨渗度非有限值：$s")
            return state
        }

        // 判据⑤：连续同渗度幂等（层数未动），早退不改状态。
        val idempotent = rawSeepage != null && rawSeepage == s
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkwashMark.IDEMPOTENT
            return publish()
        }

        val clamped = s < SEEPAGE_MIN || s > SEEPAGE_MAX
        seepage = s.coerceIn(SEEPAGE_MIN, SEEPAGE_MAX)
        rawSeepage = s
        seepageSet = true

        recomputeDiffusion()
        val wasBled = bled
        val bledNow = seepage > BLEED_SEEPAGE
        bled = bledNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkwashMark.CLAMPED
            }
            bledNow -> {
                degraded = true
                if (!wasBled) {
                    stats = stats.copy(bledCount = stats.bledCount + 1)
                }
                lastMark = InkwashMark.BLED
            }
            else -> lastMark = InkwashMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): WashState {
        layers = LAYERS_MIN
        seepage = 0f
        layersKnown = false
        seepageSet = false
        bled = false
        diffusion = 0f
        rawLayers = null
        rawSeepage = null
        degraded = false
        stage = InkwashStage.Empty
        reason = null
        lastMark = InkwashMark.PLAIN
        return publish()
    }

    /** 判据③：氤氲度 = min(1, 层数/8 × 0.5 + 渗度 × 0.5)，再钳到 [0,1]。 */
    private fun recomputeDiffusion() {
        val layersPart = layers.toFloat() / LAYERS_MAX.toFloat() * 0.5f
        val seepagePart = seepage * 0.5f
        diffusion = min(1f, layersPart + seepagePart).coerceIn(0f, 1f)
    }

    private fun refreshStage() {
        if (stage == InkwashStage.Failed) {
            return
        }
        stage = when {
            !layersKnown -> InkwashStage.Empty
            degraded -> InkwashStage.Degraded
            else -> InkwashStage.Ready
        }
    }

    private fun reject(): WashState {
        lastMark = InkwashMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkwashStage.Failed
        lastMark = InkwashMark.INVALID
    }

    private fun publish(): WashState {
        state = WashState(
            spec = WashSpec(washLayers = layers, inkSeepage = seepage),
            diffusion = diffusion,
            bled = bled,
        )
        return state
    }
}
