package io.legado.app.core.host.inkverdaccio

import io.legado.app.core.host.inkverdaccio.ColorLayer
import io.legado.app.core.host.inkverdaccio.InkverdaccioEvent
import io.legado.app.core.host.inkverdaccio.InkverdaccioMark
import io.legado.app.core.host.inkverdaccio.InkverdaccioStage
import io.legado.app.core.host.inkverdaccio.InkverdaccioState
import io.legado.app.core.host.inkverdaccio.InkverdaccioStats

/**
 * 混算迁移器（纯 JVM，可单测）：接收事件产出下一个状态与显式阶段，不读系统时钟。
 * 判据①通道越界被钳；②非有限不透明度丢弃；③通道线性插值再钳 0–255；④满不透明出叠色、零出底色；
 * ⑤结果通道恒落 0–255；⑥Ready/Degraded/Empty/Failed 四态分流。
 */
class InkverdaccioHost {

    /** 当前混算快照（不可变，外部只读）。 */
    var state: InkverdaccioState = InkverdaccioState(
        base = null,
        overlay = null,
        opacity = OPACITY_MIN,
        result = ColorLayer(0, 0, 0),
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkverdaccioStage = InkverdaccioStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkverdaccioMark = InkverdaccioMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkverdaccioStats = InkverdaccioStats.Empty
        private set

    /** 是否出现过 rejected / clamped；一旦出现持续保持 Degraded。 */
    private var degradedSeen: Boolean = false

    /** 事件入口；事件总数无条件累计。 */
    fun dispatch(event: InkverdaccioEvent): InkverdaccioState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkverdaccioEvent.SetBase -> onSetBase(event.r, event.g, event.b)
            is InkverdaccioEvent.SetOverlay -> onSetOverlay(event.r, event.g, event.b, event.opacity)
            is InkverdaccioEvent.Reset -> onReset()
        }
    }

    private fun onSetBase(rawR: Int, rawG: Int, rawB: Int): InkverdaccioState {
        val clamped = rawR < CHANNEL_MIN || rawR > CHANNEL_MAX ||
            rawG < CHANNEL_MIN || rawG > CHANNEL_MAX ||
            rawB < CHANNEL_MIN || rawB > CHANNEL_MAX
        val base = ColorLayer(
            r = rawR.coerceIn(CHANNEL_MIN, CHANNEL_MAX),
            g = rawG.coerceIn(CHANNEL_MIN, CHANNEL_MAX),
            b = rawB.coerceIn(CHANNEL_MIN, CHANNEL_MAX),
        )
        val result = blend(base = base, overlay = state.overlay, opacity = state.opacity)
        state = state.copy(base = base, result = result)
        lastMark = if (clamped) InkverdaccioMark.CLAMPED else InkverdaccioMark.PLAIN
        if (clamped) {
            degradedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        refreshStage()
        return state
    }

    private fun onSetOverlay(rawR: Int, rawG: Int, rawB: Int, rawOpacity: Float): InkverdaccioState {
        // 判据②：非有限不透明度丢弃，不动既有两层。
        if (rawOpacity.isNaN() || rawOpacity.isInfinite()) {
            lastMark = InkverdaccioMark.REJECTED
            degradedSeen = true
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }
        val channelClamped = rawR < CHANNEL_MIN || rawR > CHANNEL_MAX ||
            rawG < CHANNEL_MIN || rawG > CHANNEL_MAX ||
            rawB < CHANNEL_MIN || rawB > CHANNEL_MAX
        val opacityClamped = rawOpacity < OPACITY_MIN || rawOpacity > OPACITY_MAX
        val overlay = ColorLayer(
            r = rawR.coerceIn(CHANNEL_MIN, CHANNEL_MAX),
            g = rawG.coerceIn(CHANNEL_MIN, CHANNEL_MAX),
            b = rawB.coerceIn(CHANNEL_MIN, CHANNEL_MAX),
        )
        val opacity = rawOpacity.coerceIn(OPACITY_MIN, OPACITY_MAX)
        val result = blend(base = state.base, overlay = overlay, opacity = opacity)
        state = state.copy(overlay = overlay, opacity = opacity, result = result)
        lastMark = when {
            channelClamped || opacityClamped -> InkverdaccioMark.CLAMPED
            else -> InkverdaccioMark.PLAIN
        }
        if (channelClamped || opacityClamped) {
            degradedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        stats = stats.copy(blendedCount = stats.blendedCount + 1)
        refreshStage()
        return state
    }

    private fun onReset(): InkverdaccioState {
        state = InkverdaccioState(
            base = null,
            overlay = null,
            opacity = OPACITY_MIN,
            result = ColorLayer(0, 0, 0),
        )
        lastMark = InkverdaccioMark.CLEARED
        refreshStage()
        return state
    }

    /**
     * 判据③：按通道线性插值；底色缺失时兜底出叠色，叠色缺失时兜底出底色。
     * 两侧都缺时出黑色。结果钳 0–255。
     */
    private fun blend(base: ColorLayer?, overlay: ColorLayer?, opacity: Float): ColorLayer {
        val lower = base ?: overlay ?: return ColorLayer(0, 0, 0)
        val upper = overlay ?: return lower
        return ColorLayer(
            r = blendChannel(lower.r, upper.r, opacity),
            g = blendChannel(lower.g, upper.g, opacity),
            b = blendChannel(lower.b, upper.b, opacity),
        )
    }

    private fun blendChannel(bottom: Int, top: Int, opacity: Float): Int {
        val raw = bottom * (1f - opacity) + top * opacity
        return Math.round(raw).coerceIn(CHANNEL_MIN, CHANNEL_MAX)
    }

    /** 按打底状态与降级标记落四态；统计累计值不在复位时清零。 */
    private fun refreshStage() {
        stage = when {
            degradedSeen -> InkverdaccioStage.Degraded
            state.base == null -> InkverdaccioStage.Empty
            else -> InkverdaccioStage.Ready
        }
    }

    companion object {
        /** 判据①：颜色通道合法区间。 */
        const val CHANNEL_MIN: Int = 0
        const val CHANNEL_MAX: Int = 255

        /** 判据②：不透明度合法区间。 */
        const val OPACITY_MIN: Float = 0f
        const val OPACITY_MAX: Float = 1f
    }
}
