package io.legado.app.ui.book.read.ink

import io.legado.app.ui.components.ComponentPalette

/**
 * 夜纸 / 夜墨的顶层派生单例。
 *
 * 为什么放顶层：枚举常量初值在 enum 类初始化阶段求值，而 companion object 要等常量全部建好才初始化，
 * 因此 DARK 常量不能直接读 companion 里的 nightPalette（K2 报 "Companion object ... is uninitialized here"）。
 * 放顶层后文件类初始化先于枚举常量求值，语义与原先完全一致（同一 derive 入参）。
 */
private val nightPaletteTop = NightPaper.derive(
    ComponentPalette.BG_PAGE,
    ComponentPalette.TEXT_PRIMARY,
    ComponentPalette.BRAND_GOLD,
)

/**
 * D20 ② 五套阅读主题（古 / 今通用；问题清单.md:154 第二项，P-13 规矩总纲:264，路线-D20 §3.2）。
 *
 * 烛光圈开关映射：
 *  - 纸白 / 护眼 → 烛光 + 暗角 ON；
 *  - 暗色 / 纯黑 → 烛光 + 暗角 OFF；
 *  - 烛光档 → 暖金纸面基调，左上暖光 / 右下暗角 ON，颗粒保留。
 *
 * 不变式（归位口径，B4-05）：
 *  - 本枚举只写布尔开关与色板引用，不改四层纸面（InkPaperDrawable）与烛光 / 暗角 token 绘制算法；
 *  - 色值走颜色 token 单源，组件内禁复制色值；规格未给 hex 的色板留 null，待 D23 颜色单源回填，
 *    不自拟护眼 / 暗色底色；纯黑底 #000000、正文高对比白为路线-D20 §3.2 明文口径；
 *  - 五套主题古今通用，古籍不锁纸白。
 *
 * 〔边界 · 夜纸真源〕本枚举是旧壳五档开关（烛光 / 暗角 / 分享卡背景映射），不持有阅读纸色：
 * 阅读页纸面 / 墨色唯一真源是 [NightPaper.derive] 经 D20 预设注册表（D20ThemePresets /
 * ReaderColorPresets）下发。本枚举 DARK 档的纸 / 墨只转发 derive 结果作面板预览，
 * 不再手挑第二套夜纸 / 夜墨；阅读渲染不读本枚举的 backgroundArgb / foregroundArgb。
 */
enum class ReaderTheme(
    /** 工具栏圆形色块上的主题名（与清单行同名）。 */
    val label: String,
    /** 背景 ARGB；null = 待颜色 token 单源回填，不代表透明背景。 */
    val backgroundArgb: Long?,
    /** 正文墨色 ARGB；null = 待颜色 token 单源回填。 */
    val foregroundArgb: Long?,
    /** 烛光暖光是否开启。 */
    val showCandlelight: Boolean,
    /** 右下角暗角薄纱是否开启。 */
    val showVignette: Boolean,
    /** 纸面颗粒是否保留：暗色保留颗粒；纯黑颗粒按既有深色底白噪翻法（保留、反相）。 */
    val paperGrain: Boolean,
) {

    /** 纸白：宣纸底 + 墨色，烛光 / 暗角 ON。 */
    PAPER_WHITE("纸白", ComponentPalette.BG_PAGE, ComponentPalette.TEXT_PRIMARY, true, true, true),

    /** 护眼：绿调纸面，烛光 / 暗角 ON。底色 / 墨色为 D23 回填值（提案见 patch2xx-烛光观感 §2-G）。 */
    EYE_CARE("护眼", 0xFFEBE6D0L, ComponentPalette.TEXT_PRIMARY, true, true, true),

    /** 暗色：夜纸 / 夜墨转发 derive 真源（companion [nightPalette]），烛光 / 暗角 OFF；仅面板预览取色，阅读纸色不读本档。 */
    DARK("暗色", nightPaletteTop.paper, nightPaletteTop.ink, false, false, true),

    /** 纯黑：#000000 底 + 高对比白正文，烛光 / 暗角 OFF，颗粒反相为深色底白噪。 */
    PURE_BLACK("纯黑", 0xFF000000L, 0xFFFFFFFFL, false, false, true),

    /** 烛光：暖金基调纸面 + 左上暖光 / 右下暗角 ON，保留颗粒；色点取暖金 token。 */
    CANDLELIGHT("烛光", ComponentPalette.BRAND_GOLD, ComponentPalette.TEXT_PRIMARY, true, true, true);

    val candlelightEnabled: Boolean get() = showCandlelight

    val vignetteEnabled: Boolean get() = showVignette

    companion object {
        /**
         * 派生夜纸：DARK 档纸 / 墨转发此结果。入参同日纸主 token（纸底 / 正文墨 / 暖金），
         * 与 D20 预设夜档、组件层夜档同一 derive 算式同一组入参，三处输出逐值一致。
         */
        /** 对外沿用旧名，转发顶层单例，保证全仓只有一份夜纸 derive。 */
        internal val nightPalette: NightPalette get() = nightPaletteTop

        /** 默认主题：纸白（既有宣纸基线）。 */
        val DEFAULT: ReaderTheme = PAPER_WHITE

        /** 按主题名取档位；未知名回落 [DEFAULT]，不在此抛异常。 */
        fun byLabel(label: String): ReaderTheme =
            entries.firstOrNull { it.label == label } ?: DEFAULT
    }
}
