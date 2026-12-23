package io.legado.app.core.skin.palette

/**
 * 派生失败时的兜底色板：绢白暖金档一整套常量。
 *
 * 为什么备一套完整常量：基色缺槽 / 透明 / 派生异常时，色板七槽都不能落空——渲染层拿到空槽
 * 才会出现空白态。本件只存亮档绢白暖金（对齐内置宣纸素白取向），任何槽位都能直接回取，
 * 不依赖 SkinSpec、不读存储、不碰 IO。
 */
object PaletteFallback {

    /** 兜底底：绢白偏暖。 */
    val BACKGROUND: Long = 0xFFF6F1E6L

    /** 兜底面：比底再浅一档的浮纸面。 */
    val SURFACE: Long = 0xFFFCF8EFL

    /** 兜底主文：近黑暖墨。 */
    val TEXT_PRIMARY: Long = 0xFF221D15L

    /** 兜底次文：暖灰墨。 */
    val TEXT_SECONDARY: Long = 0xFF554C3DL

    /** 兜底描线：暗金细线。 */
    val STROKE: Long = 0xFF8A6A2EL

    /** 兜底强调：暖金点题。 */
    val ACCENT: Long = 0xFFA8823CL

    /** 兜底警示：赭橙。 */
    val WARN: Long = 0xFFB86432L

    /** 按槽位取兜底色；枚举新增槽位时本件必须同步补色，否则编译期漏配。 */
    fun color(slot: PaletteSlot): Long = when (slot) {
        PaletteSlot.BACKGROUND -> BACKGROUND
        PaletteSlot.SURFACE -> SURFACE
        PaletteSlot.TEXT_PRIMARY -> TEXT_PRIMARY
        PaletteSlot.TEXT_SECONDARY -> TEXT_SECONDARY
        PaletteSlot.STROKE -> STROKE
        PaletteSlot.ACCENT -> ACCENT
        PaletteSlot.WARN -> WARN
    }

    /** 七槽全量兜底表，顺序与 [PaletteSlot.ALL] 一致。 */
    fun slots(): Map<PaletteSlot, Long> = PaletteSlot.ALL.associateWith { color(it) }
}
