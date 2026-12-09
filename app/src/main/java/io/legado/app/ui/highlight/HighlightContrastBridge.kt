package io.legado.app.ui.highlight

import io.legado.app.core.host.skincontrast.ContrastEntry
import io.legado.app.core.host.skincontrast.ContrastEvent
import io.legado.app.core.host.skincontrast.SkincontrastHost

/**
 * 薄桥：持有 core [SkincontrastHost]；只做打包色 / 阈值翻译与时刻适配，不复制 WCAG
 * 单通道线性化、亮度加权与对比比规则——规则单一源在 core。
 *
 * 归约口径：本桥不跨事件累计 host 状态；门面每次校验起一座新桥，与纯函数归约器一致。
 */
class HighlightContrastBridge {

    private val host = SkincontrastHost()

    /**
     * 评估一对前景 / 背景色，回执落在 core [ContrastEntry]。
     *
     * @param foreground 正文前景色（alpha 不参与对比合成，随包丢弃）。
     * @param background 高亮底色。
     * @param threshold 通过门槛对比比，合法区间 [1, 21]。
     */
    fun evaluate(foreground: HighlightColor, background: HighlightColor, threshold: Float): ContrastEntry {
        host.dispatch(
            ContrastEvent.Evaluate(
                fg = pack(foreground),
                bg = pack(background),
                threshold = threshold,
                nowMs = 0L,
            ),
        )
        return host.state.entries.last()
    }

    /** 单通道包色：丢弃 alpha，取 RRGGBB 打包整数。 */
    private fun pack(color: HighlightColor): Int =
        (color.red shl 16) or (color.green shl 8) or color.blue
}
