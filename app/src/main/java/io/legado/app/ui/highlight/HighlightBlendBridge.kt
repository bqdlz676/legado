package io.legado.app.ui.highlight

import io.legado.app.core.host.dimmask.DimmaskEvent
import io.legado.app.core.host.dimmask.DimmaskHost

/**
 * 薄桥：持有 core [DimmaskHost]；只做亮度 / 遮罩参数翻译，不复制并联合成规则。
 *
 * core 收口的两层并联暗度公式：`merged = sysDark + mask − sysDark · mask`
 *（等价于 `1 − (1 − sysDark)(1 − mask)`）。core 另带 0.85 叠加上限与 0.12 可见度保护；
 * 门面 n 层折叠与饱和判定未走桥，仍由门面保留（见接线报告 core 缺口）。
 */
class HighlightBlendBridge {

    private val host = DimmaskHost()

    /**
     * 两层并联叠合暗度。
     *
     * @param existing 既有叠合暗度，闭区间 [0, 1]。
     * @param overlay 本层遮罩不透明度，闭区间 [0, 1]。
     */
    fun union(existing: Double, overlay: Double): Double {
        val sysDark = existing.coerceIn(0.0, 1.0).toFloat()
        val mask = overlay.coerceIn(0.0, 1.0).toFloat()
        host.dispatch(DimmaskEvent.SetSystemBrightness(1f - sysDark))
        host.dispatch(DimmaskEvent.SetMaskAlpha(mask))
        return host.state.combinedAlpha.toDouble()
    }
}
