package io.legado.app.core.typeset

/**
 * ENG-PAGE-01 横排排版参数单源（平台无关层，纯数值 / 常量）。
 *
 * 规格落点（§6.2 ENG-PAGE-01）：横排参数 16sp / 1.5x / 1.0x / 首行缩进 2 字；宣纸底
 * `#F7F1E6` + 2px noise + 烛光左上暖光 + 页边朱砂进度线 + 翻页掀角 400ms。
 * 竖排参数单源见 `VerticalReaderParams`（0.82 / 18sp / 1.8x / 2.5x / Noto Serif SC）。
 *
 * 〔为什么集中在一处〕
 * 基线 `InkTypesetParams` 默认走保留件 20sp 旧口径，横排 16sp / 1.5x / 1.0x / 缩进 2 字
 * 未在配置单源锁定。本件把横排数值与纸面/动效常量收口为单点定义：渲染层只允许引用本表，
 * 不在页面里另写系数、尺寸或色值；单测对确定常量断言，防止排版层 / UI / 测试三处口径漂移。
 *
 * 〔纯数值口径〕
 * 本件不调任何 Android API（dp/sp 换算、Paint、Canvas、Resources），不依赖 Compose 运行时，
 * 可在普通 JVM 单测直接运行；sp/dp ↔ px 换算留给渲染层接入时完成。
 */
object HorizontalTypeTokens {

    // ── 横排正文参数（规格冻结值，单位不自创） ──

    /** 正文字号 sp（横排规格 16sp）。 */
    const val BODY_TEXT_SIZE_SP: Double = 16.0

    /** 行距系数：行距 = 字号 × 1.5（横排规格 1.5x）。 */
    const val LINE_HEIGHT_RATIO: Double = 1.5

    /** 字距系数：字距 = 字号 × 1.0（横排规格 1.0x）。 */
    const val LETTER_SPACING_RATIO: Double = 1.0

    /** 首行缩进字数：首行缩进 2 个汉字宽（横排规格「缩进 2 字」）。 */
    const val FIRST_LINE_INDENT_CHARS: Int = 2

    // ── 纸面 / 暖色 / 进度线 ──

    /** 宣纸底色（规格冻结 `#F7F1E6`）。 */
    const val PAPER_COLOR_HEX: String = "#F7F1E6"

    /** 纸面噪点纹理粒度 px（规格 2px noise）。 */
    const val NOISE_TEXTURE_PX: Int = 2

    /** 烛光暖光位置：左上角覆盖件（规格「烛光左上暖光」）。 */
    const val CANDLELIGHT_GRAVITY = "top-start"

    /** 页边朱砂进度线宽 dp（沿用竖排 1dp 口径）。 */
    const val PROGRESS_LINE_WIDTH_DP: Double = 1.0

    /** 进度线颜色：朱砂（引用既有调色板单源，不内联 hex 到排版层）。 */
    const val PROGRESS_LINE_COLOR_TOKEN = "vermilion"

    // ── 翻页动效 ──

    /** 翻页掀角动画时长 ms（规格 400ms）。 */
    const val PAGE_FLIP_MS: Int = 400

    /**
     * 首行缩进 px 估算：字数 × 字号 sp（sp→px 换算由渲染层完成；本件只给算式系数）。
     */
    fun indentPx(chars: Int, fontSizeSp: Double, density: Double): Double =
        chars * fontSizeSp * density

    /** 横排正文行高 px 估算：字号 × 行距系数 × 密度。 */
    fun lineHeightPx(fontSizeSp: Double, density: Double): Double =
        fontSizeSp * LINE_HEIGHT_RATIO * density
}
