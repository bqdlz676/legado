package io.legado.app.core.quotecanvas.palette

/**
 * 四套内置预设：纸本 / 墨色 / 鎏金 / 夜读。
 * 色值为固定 ARGB 纯数值，不随系统主题变化；预设优先于种子派生，供模板直接选用。
 */
enum class PalettePreset {
    PAPER, INK, GOLD, NIGHT;

    companion object {
        /**
         * 取预设对应配色。
         * 适用条件：模板封面/引文卡片直接选用；对比度由 ContrastGuard 另行兜底校验。
         */
        fun toPalette(p: PalettePreset): Palette = when (p) {
            // 纸本：暖米底、深褐字、暗金点缀。
            PAPER -> Palette(
                bg = 0xFFF7F1E3.toInt(),
                fg = 0xFF2B2620.toInt(),
                accent = 0xFFB8860B.toInt()
            )
            // 墨色：近黑底、米白字、铜金点缀。
            INK -> Palette(
                bg = 0xFF1A1A1A.toInt(),
                fg = 0xFFF2EDE4.toInt(),
                accent = 0xFFC9A227.toInt()
            )
            // 鎏金：深棕底、浅金米字、亮金点缀。
            GOLD -> Palette(
                bg = 0xFF2A1F0E.toInt(),
                fg = 0xFFF5E9CF.toInt(),
                accent = 0xFFD4AF37.toInt()
            )
            // 夜读：深蓝灰底、浅灰蓝字、雾蓝点缀。
            NIGHT -> Palette(
                bg = 0xFF0E1420.toInt(),
                fg = 0xFFD8E2EE.toInt(),
                accent = 0xFF7FA8D9.toInt()
            )
        }
    }
}
