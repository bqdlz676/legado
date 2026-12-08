package io.legado.app.core.quotecanvas.canvas

/**
 * 引文画布三种画幅：方形 / 竖版 / 高竖版。
 * 比例定义为「宽/高」，仅作纯数值规划，不绑定任何系统视图尺寸。
 */
enum class CanvasStyle {
    SQUARE, PORTRAIT, TALL;

    companion object {
        /**
         * 返回各画幅宽高比：1.0 / 0.8 / 0.5625。
         * 适用条件：规划器按给定宽度与比例反推基准高度，再叠加字数档位倍数。
         */
        fun toAspect(s: CanvasStyle): Float = when (s) {
            SQUARE -> 1.0f
            PORTRAIT -> 0.8f
            TALL -> 0.5625f
        }
    }
}
