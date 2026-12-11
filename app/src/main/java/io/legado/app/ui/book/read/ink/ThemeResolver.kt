package io.legado.app.ui.book.read.ink

import androidx.compose.ui.graphics.toArgb

/**
 * 四套主题 → 可直接画的一组颜色（长计划 N-017 / N-046 的落地口）。
 *
 * 为什么必须有这一层：`ReaderTheme` 里「护眼 / 暗色」的 hex 是 null（等视觉线定值），
 * 但**界面不能因为等一串 hex 就没有底色**。本层把「等值」变成「先算出一个合规值」：
 *  - 暗色 = `NightPaper.derive(日纸, 墨色, 朱砂)`：同色相只降明度，不反色；
 *  - 护眼 = 日纸明度与饱和度同档，只把色相旋到绿区（110°）——它是同一张纸换了照明，
 *    而不是另一本书，切主题不会打断「我在读这一页」的连续感；
 *  - 纯黑 = 规格明文 #000000 底 + 高对比白正文，颗粒按深色底白噪保留。
 *
 * 视觉线给值后只改本文件的常量，不改调用方；`ReaderTheme` 的 null 保留作「未定值」的事实标记。
 */
object ThemeResolver {

    /**
     * 护眼纸底色相（度）：绿区中部；不取 90° 是因为偏黄绿，久读发闷。
     * 注意 [NightPaper] 的色相是 0..1 归一值（不是度），传进去要先 /360，否则会被夹成 1f 变成红色。
     */
    const val EYE_CARE_HUE_DEGREES = 110f

    /** 护眼纸底饱和度：低于 0.12 绿意不可辨，高于 0.28 像便签纸。 */
    const val EYE_CARE_SATURATION = 0.18f

    /** 护眼纸底明度：与日纸同档，保证换主题后对比度不下降。 */
    const val EYE_CARE_LIGHTNESS = 0.93f

    /** 纯黑主题的强调色：朱砂在纯黑上偏暗，抬亮一档到 #D2544A（对黑 ≥4.5:1）。 */
    const val PURE_BLACK_ACCENT = 0xFFD2544AL

    /** 纯黑主题的次要文字：对纯黑 11:1 左右，既清晰又不刺眼。 */
    const val PURE_BLACK_SECONDARY = 0xFFB4B4B4L

    /** 一组可画颜色。[grainAlpha] 颗粒强度，夜里必须更低。 */
    data class Palette(
        val paper: Long,
        val ink: Long,
        val secondary: Long,
        val accent: Long,
        val grainAlpha: Float,
        /** 是否启用烛光 + 暗角（夜档关掉，否则暖光会把夜纸照成灰绿）。 */
        val warmLight: Boolean,
    )

    private fun argbOf(color: androidx.compose.ui.graphics.Color): Long =
        color.toArgb().toLong() and 0xFFFFFFFFL

    private val dayPaper: Long get() = argbOf(InkTokens.BG_PAGE)
    private val dayInk: Long get() = argbOf(InkTokens.TEXT_PRIMARY)
    private val daySecondary: Long get() = argbOf(InkTokens.TEXT_SECONDARY)
    private val dayAccent: Long get() = argbOf(InkTokens.TEXT_ACCENT)

    /** 主题 → 颜色。未知档位按 [ReaderTheme.DEFAULT] 处理，绝不返回空。 */
    fun resolve(theme: ReaderTheme): Palette = when (theme) {
        ReaderTheme.PAPER_WHITE -> Palette(
            paper = dayPaper,
            ink = dayInk,
            secondary = daySecondary,
            accent = dayAccent,
            grainAlpha = InkTokens.NOISE_ALPHA,
            warmLight = theme.showCandlelight,
        )

        ReaderTheme.EYE_CARE -> Palette(
            paper = NightPaper.hslToArgb(
                hue = EYE_CARE_HUE_DEGREES / 360f,
                saturation = EYE_CARE_SATURATION,
                lightness = EYE_CARE_LIGHTNESS,
            ),
            ink = dayInk,
            secondary = daySecondary,
            accent = dayAccent,
            grainAlpha = InkTokens.NOISE_ALPHA,
            warmLight = theme.showCandlelight,
        )

        ReaderTheme.DARK -> {
            val night = NightPaper.derive(dayPaper = dayPaper, dayInk = dayInk, accentHint = dayAccent)
            Palette(
                paper = night.paper,
                ink = night.ink,
                secondary = night.secondary,
                accent = night.accent,
                grainAlpha = night.grainAlpha,
                warmLight = theme.showCandlelight,
            )
        }

        ReaderTheme.PURE_BLACK -> Palette(
            paper = 0xFF000000L,
            ink = 0xFFFFFFFFL,
            secondary = PURE_BLACK_SECONDARY,
            accent = PURE_BLACK_ACCENT,
            grainAlpha = NightPaper.NIGHT_GRAIN_ALPHA,
            warmLight = theme.showCandlelight,
        )
    }
}
