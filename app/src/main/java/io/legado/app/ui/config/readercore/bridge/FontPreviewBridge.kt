package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.fontpreview.FontpreviewEvent
import io.legado.app.core.host.fontpreview.FontpreviewHost
import io.legado.app.core.host.fontpreview.FontpreviewMark
import io.legado.app.core.host.fontpreview.FontpreviewStage
import io.legado.app.core.host.fontpreview.FontpreviewState
import io.legado.app.core.host.fontpreview.FontpreviewStats

/**
 * 字号预览 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把字号 / 行距 / 版心尺寸 / 示例文本翻译成 core [FontpreviewHost] 事件；
 * 每行字数、一屏行数、容量截断规则收口在 core，本桥只回读预览快照。
 */
class FontPreviewBridge(
    private val host: FontpreviewHost = FontpreviewHost(),
) {

    /** 按字号 / 行距 / 版心尺寸装配一版预览；容量与文本长度取小截断。 */
    fun assemble(
        sizeX10: Int,
        ratioX100: Int,
        pageWidthPx: Int,
        pageHeightPx: Int,
        text: String,
    ): FontpreviewState = host.dispatch(
        FontpreviewEvent.Assemble(
            sizeX10 = sizeX10,
            ratioX100 = ratioX100,
            pageWidthPx = pageWidthPx,
            pageHeightPx = pageHeightPx,
            text = text,
        ),
    )

    /** 清空预览。 */
    fun reset(): FontpreviewState = host.dispatch(FontpreviewEvent.Reset)

    /** 当前预览快照只读视图。 */
    fun state(): FontpreviewState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): FontpreviewStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): FontpreviewMark = host.lastMark

    /** 最近一次可读提示码；无则 null。 */
    fun lastHint(): String? = host.lastHint

    /** 累计统计只读快照。 */
    fun stats(): FontpreviewStats = host.stats
}
