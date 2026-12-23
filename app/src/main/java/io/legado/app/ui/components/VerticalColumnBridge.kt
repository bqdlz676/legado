package io.legado.app.ui.components

import io.legado.app.core.host.fontsize.FontsizeEvent
import io.legado.app.core.host.fontsize.FontsizeHost
import kotlin.math.roundToInt

/**
 * 薄桥：持有 core [FontsizeHost]；只做 dp/sp ↔ x10 口径换算，不复制每行字数 / 档位钳位规则。
 *
 * 口径对齐：core `charsPerLine = widthPx·10 / sizeX10`（单字宽约等于字号 sp），
 * 桥内把栏宽 dp 与字号 sp 折算成 core 的屏宽 px / x10 字号，再回读每行字数。
 */
class VerticalColumnBridge {

    private val host = FontsizeHost()

    /**
     * 每列可容字数：栏宽 ÷ 字号（em 宽），整数截断；非法输入回 0。
     *
     * @param columnWidthDp 栏宽 dp。
     * @param fontSizeSp 正文字号 sp。
     */
    fun charsPerColumn(columnWidthDp: Double, fontSizeSp: Double): Int {
        if (columnWidthDp <= 0.0 || fontSizeSp <= 0.0) return 0
        host.dispatch(FontsizeEvent.Resize(columnWidthDp.roundToInt()))
        host.dispatch(FontsizeEvent.SetSize((fontSizeSp * 10).roundToInt()))
        return host.state.charsPerLine
    }
}
