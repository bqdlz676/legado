package io.legado.app.ui.splash.contract

import io.legado.app.ui.components.ComponentPalette

/**
 * S-01 启动动画 · 参数单源（平台无关层，纯数值，不引用任何 Android / Compose 类型，
 * 普通 JVM 单测可直接断言）。
 *
 * 〔锚点原文 · 逐字可回源〕
 *  - `docs/落文-规格切片/切片-01-启动动画.md:89`：「总时长：固定 2.8s，不做任何加载等待——
 *    2.8s 结束必须进书架，哪怕后台还在初始化」。
 *  - `docs/落文-规格切片/切片-01-启动动画.md:61`：标语「12sp，云灰色（#9B9687），不加粗
 *    不加斜」。
 *  - `docs/锚点/S-01-启动动画.md` 第二节参数表：总时长 2.8s 固定；远山 1200–1600ms；
 *    整体淡出 600ms；粒子预算墨 50 + 金 80（T3）；辉光半径 / 远山浓度 / 标语色值原文未给。
 *  - `docs/立项-冲突裁决.md` 第一节 A1：方向已拍板，数值未给——辉光半径、远山浓度、标语
 *    字号色值原文未给，不代填；实现时给默认取值 + 一行理由，进 P1 观感复核由用户目测微调。
 *
 * 〔为什么参数集中在一处〕
 * 金点尺寸 / 间距、三点错峰周期、整体时长、标题 / 标语字号、远山浓度、辉光半径只在本表
 * 定义；将来启动页渲染接线时只允许引用本表，不在画面里另写尺寸、字号、浓度、半径或色值，
 * 避免渲染层、既有 token 副本、单测三处口径漂移。
 *
 * 〔颜色口径〕
 * 常规颜色只引用既有单源 [ComponentPalette]：绢帛底 BG_PAGE、暖金 BRAND_GOLD、
 * 墨色 TEXT_PRIMARY、茶褐 TEXT_SECONDARY（远山轮廓）、云灰 TEXT_TERTIARY（标语落款）；
 * 唯一例外是 [SPLASH_BG_HEX]——切片-01:16 写死的纯黑 #0A0C14，规格特批的裸 hex，除此之外
 * 本文件不写任何十六进制色值（锚点卡判据 4）。
 *
 * 〔本单边界〕
 * 本对象只管外观与时序参数；三点依次亮灭的透明度序列由 [goldDotAlpha] 纯函数收口；
 * Compose 动画接线、既有 `ui/welcome` 启动页与粒子编排不在本单改动范围。
 */
object SplashParams {

    // ── 金点序列（三点依次亮灭；规格切片未给三点序列，本单按默认编排收口） ──

    /** 金点数量：固定三点。 */
    const val DOT_COUNT: Int = 3

    /** 金点直径 dp：默认 6dp（规格未给三点尺寸；对齐既有启动页收束金点半径量级）。 */
    const val DOT_SIZE_DP: Int = 6

    /** 相邻金点间距 dp：默认 12dp（规格未给间距；三点水平排布的留白基准）。 */
    const val DOT_GAP_DP: Int = 12

    /**
     * 单点亮灭一圈周期 ms：复用全局微交互档位 [ComponentPalette.DURATION_CARD]（250ms）。
     * 一个点在自己的周期内从最亮线性衰减到 0，不另造新的时长档位（S-03：时长只取五档）。
     */
    val DOT_PERIOD_MS: Int = ComponentPalette.DURATION_CARD

    /**
     * 相邻两点错峰 step ms：第 i 个点在第 i · [DOT_STAGGER_MS] 毫秒起亮；
     * 复用全局微交互档位 [ComponentPalette.DURATION_MICRO]（120ms）。
     */
    val DOT_STAGGER_MS: Int = ComponentPalette.DURATION_MICRO

    /**
     * 三点序列一整圈的循环长度 ms = 单点周期 + 末点相对首点的错峰间隔。
     * 末点在 `2 · step` 起亮，恰好在本周期末尾衰减到 0，下一圈从首点重新起亮，天然闭环。
     */
    val SEQUENCE_LOOP_MS: Long =
        DOT_PERIOD_MS.toLong() + (DOT_COUNT - 1) * DOT_STAGGER_MS.toLong()

    // ── 整体编排时长 ──

    /** 整体动画总时长 ms：固定 2.8s，转发全局启动档 [ComponentPalette.DURATION_BOOT]（2800）。 */
    val TOTAL_MS: Int = ComponentPalette.DURATION_BOOT

    // ── 时间线分段（切片-01 逐字；段界相加必须对上 [TOTAL_MS]）──

    /** 墨滴坠落结束 ms：0–400ms 浓墨自画面外坠入（切片-01:19）。 */
    const val DROP_END_MS: Long = 400L

    /** 炸裂结束 ms：400–700ms 触底炸开墨屑（切片-01:24）。 */
    const val BURST_END_MS: Long = 700L

    /** 悬停结束 ms：700–850ms 粒子悬停半空 0.3s（切片-01:27）。 */
    const val HOVER_END_MS: Long = 850L

    /** 回聚成字结束 ms：850–1000ms 加速吸入、融合成竖排「落 / 文」（切片-01:27）。 */
    const val GATHER_END_MS: Long = 1000L

    /** 金粉散尽 ms：1000ms 炸开，空中飘 0.5s 亮度衰减到 0（切片-01:41）。 */
    const val GOLD_END_MS: Long = 1500L

    /** 远山浮现起 / 止 ms：1200–1600ms，山脊线淡入 400ms（切片-01:44）。 */
    const val HILL_START_MS: Long = 1200L
    const val HILL_END_MS: Long = 1600L

    /** 暖金线扫过起 / 止 ms：1400–1800ms，线到「文」字末捺收束成金点（切片-01:48）。 */
    const val SWEEP_START_MS: Long = 1400L
    const val SWEEP_END_MS: Long = 1800L

    /** 落款浮现 ms：1800ms 起淡入 400ms（切片-01:52）。 */
    const val SLOGAN_MS: Long = 1800L

    /** 整体淡出起 ms：2200–2800ms 淡出 600ms，山最先消失、「文」捺最后消失（切片-01:65）。 */
    const val FADE_START_MS: Long = 2200L

    // ── 粒子预算（拍板 T3：墨 50 + 金 80；两批互斥不同时压满，在场总量 ≤130）──

    /** 墨屑粒数区间 [40,50]（切片-01:24）；默认落区间中位。 */
    const val INK_PARTICLES_MIN: Int = 40
    const val INK_PARTICLES_MAX: Int = 50
    const val INK_PARTICLES_DEFAULT: Int = 46

    /** 金粉粒数区间 [60,80]（切片-01:41）；默认落区间中位。 */
    const val GOLD_PARTICLES_MIN: Int = 60
    const val GOLD_PARTICLES_MAX: Int = 80
    const val GOLD_PARTICLES_DEFAULT: Int = 72

    /** 墨屑飞散最大半径 dp：60dp（切片-01:24）。 */
    const val BURST_RADIUS_DP: Float = 60f

    /**
     * 启动页纯黑底 #0A0C14。规格切片-01:16 写死的唯二例外色值之一，
     * 不经过 12 色语义 token；其余颜色仍只取 [ComponentPalette] / 皮肤槽位。
     */
    const val SPLASH_BG_HEX: Long = 0xFF0A0C14

    // ── 字号 ──

    /**
     * 标题字号 sp：默认 52sp。
     * 规格切片未给「落文」标题字号（切片-01:37 只写从墨迹渗出、0.4s 凝成浓墨）；
     * 此处对齐既有启动页画布字面 52 的口径取默认值，接线单接入时按观感复核微调。
     */
    const val TITLE_FONT_SIZE_SP: Float = 52f

    /** 标语字号 sp：12sp（切片-01:61「12sp，云灰色，不加粗不加斜」）。 */
    const val SLOGAN_FONT_SIZE_SP: Float = 12f

    // ── 浓度 / 辉光（A1：原文未给数值，默认取值 + 理由，待观感复核） ──

    /**
     * 远山浓度（山脊 / 雾带最高不透明度 0.0~1.0）。
     * // [已拍板 2026-11-25] 原推定值 0.35（A1 默认低饱和淡墨档）；用户 2026-11-25 指令拍板
     * 以切片原文 0.25 为准，落码 0.25f。出处：用户 2026-11-25 拍板指令；此值不许再改。
     */
    const val HILL_MAX_ALPHA: Float = 0.25f

    /**
     * 扫光背后金色辉光半径 dp。
     * // [已拍板 2026-11-25] 原推定值 24dp（A1 默认局部光晕档）；用户 2026-11-25 指令拍板
     * 以切片原文 40dp 为准，落码 40。出处：用户 2026-11-25 拍板指令；此值不许再改。
     */
    const val GLOW_RADIUS_DP: Int = 40

    // ── 颜色（只转发 ComponentPalette，不写 hex） ──

    /** 绢帛底，取 [ComponentPalette.BG_PAGE]。 */
    val bgPage: Long get() = ComponentPalette.BG_PAGE

    /** 暖金（金点 / 金粉 / 辉光），取 [ComponentPalette.BRAND_GOLD]。 */
    val brandGold: Long get() = ComponentPalette.BRAND_GOLD

    /** 墨色（标题字面），取 [ComponentPalette.TEXT_PRIMARY]。 */
    val textPrimary: Long get() = ComponentPalette.TEXT_PRIMARY

    /**
     * 云灰（标语落款），取 [ComponentPalette.TEXT_TERTIARY]（#9B9687）。
     * // [已拍板 2026-11-25] 原误取茶褐 [ComponentPalette.TEXT_SECONDARY]（#5C4F3A）；
     * 用户 2026-11-25 指令拍板：标语按切片-01:61「12sp，云灰色（#9B9687）」取 12 色 token
     * 里的云灰 TEXT_TERTIARY。出处：用户 2026-11-25 拍板指令；标语色不许再改回茶褐。
     */
    val textTertiary: Long get() = ComponentPalette.TEXT_TERTIARY

    /** 茶褐（远山轮廓），取 [ComponentPalette.TEXT_SECONDARY]；仅远山轮廓用，不用于标语。 */
    val textSecondary: Long get() = ComponentPalette.TEXT_SECONDARY
}
