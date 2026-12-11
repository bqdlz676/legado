package io.legado.app.ui.book.read.ink

import io.legado.app.ui.components.ComponentPalette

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

    /** 暗色：低对比墨色，烛光 / 暗角 OFF。底色 / 亮墨为 D23 回填值。 */
    DARK("暗色", 0xFF1A1814L, 0xFFD9D3C6L, false, false, true),

    /** 纯黑：#000000 底 + 高对比白正文，烛光 / 暗角 OFF，颗粒反相为深色底白噪。 */
    PURE_BLACK("纯黑", 0xFF000000L, 0xFFFFFFFFL, false, false, true),

    /** 烛光：暖金基调纸面 + 左上暖光 / 右下暗角 ON，保留颗粒；色点取暖金 token。 */
    CANDLELIGHT("烛光", ComponentPalette.BRAND_GOLD, ComponentPalette.TEXT_PRIMARY, true, true, true);

    val candlelightEnabled: Boolean get() = showCandlelight

    val vignetteEnabled: Boolean get() = showVignette

    companion object {
        /** 默认主题：纸白（既有宣纸基线）。 */
        val DEFAULT: ReaderTheme = PAPER_WHITE

        /** 按主题名取档位；未知名回落 [DEFAULT]，不在此抛异常。 */
        fun byLabel(label: String): ReaderTheme =
            entries.firstOrNull { it.label == label } ?: DEFAULT
    }
}
