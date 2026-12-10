package io.legado.app.ui.book.read.ink

import io.legado.app.ui.book.read.vertical.VerticalTokens

/**
 * 落文 · 正文排版参数快照（纯 JVM，可离线单测）。
 *
 * 职责边界：
 *  - 只收纳旧 `read/config/*.kt` 对话框最终写回、并被保留件分页 / 绘制消费的排版参数；
 *  - 数值口径全部对齐保留件 [io.legado.app.help.config.ReadBookConfig.Config] 的既有默认值与
 *    旧对话框滑杆换算，ink 面不另立一套默认字号 / 行距 / 边距；
 *  - 本类不持有 Context / View / SharedPreferences，不读 appCtx；宿主装配时把保留件现值
 *    灌入 [InkTypesetParams]，绘制 / 分页仍走 PageDelegate / TextPage / ContentTextView 既有通道。
 *
 * 保留件消费点（基线 a9cae579d，只读参照）：
 *  - 字号 [textSizeSp] → ChapterProvider.kt:709 `cPaint.textSize = textSize.spToPx()`；
 *  - 字距 [letterSpacing] → ChapterProvider.kt:697/707 `cPaint.letterSpacing`；
 *  - 行距 [lineSpacingExtra] → ChapterProvider.kt:308 `lineSpacingExtra = lineSpacingExtra / 10f`；
 *  - 段距 [paragraphSpacing] → ChapterProvider.kt:311；
 *  - 首行缩进 [paragraphIndent] → ChapterProvider.kt:314；
 *  - 四边边距 [paddingLeft] 等 → ChapterProvider.kt:768-771（dpToPx）；
 *  - 字体 [textFontPath] / [titleFontPath] → ChapterProvider.kt:281-282。
 */
data class InkTypesetParams(
    /** 正文字号 sp（保留件口径 Int，单位 sp）。 */
    val textSizeSp: Int,
    /** 字距（字符间距，em 倍数，可负）。 */
    val letterSpacing: Float,
    /** 行距额外偏移（保留件口径：0.1 单位，ChapterProvider 内再 /10f）。 */
    val lineSpacingExtra: Int,
    /** 段距（保留件口径 Int，0.1 单位展示）。 */
    val paragraphSpacing: Int,
    /** 首行缩进字数；0 = 无缩进。 */
    val paragraphIndentChars: Int,
    /** 正文字体文件路径；空串 = 系统默认字体。 */
    val textFontPath: String,
    /** 标题字体文件路径；空串 = 跟随正文字体（对齐 ReadBookConfig.resolvedTitleFont）。 */
    val titleFontPath: String,
    /** 字重 0 正常 / 1 粗体 / 2 细体（对齐 ReadBookConfig.textBold）。 */
    val textBold: Int,
    /** 左边距 dp（保留件 paddingLeft）。 */
    val paddingLeftDp: Int,
    /** 右边距 dp（保留件 paddingRight）。 */
    val paddingRightDp: Int,
    /** 上边距 dp（保留件 paddingTop）。 */
    val paddingTopDp: Int,
    /** 下边距 dp（保留件 paddingBottom）。 */
    val paddingBottomDp: Int,
    /** 背景透明度 0..100（保留件 bgAlpha）。 */
    val bgAlpha: Int,
    /** 背景类型 0 纯色 / 1 assets 图 / 2 其它图片（保留件 bgType）。 */
    val bgType: Int,
    /** 背景描述：颜色 hex 串或图片路径（保留件 bgStr）。 */
    val bgStr: String,
    /** 两端对齐（保留件 PreferKey.textFullJustify，默认 true）。 */
    val fullJustify: Boolean,
    /** 底部对齐（保留件 PreferKey.textBottomJustify，默认 true）。 */
    val bottomJustify: Boolean,
    /** 双栏 / 单栏：true = 双栏（保留件 PreferKey.doublePageHorizontal 非空口径）。 */
    val twoColumn: Boolean,
) {
    /** 首行缩进文本：全角空格重复 indent 字数；0 字返回空串。 */
    val paragraphIndentText: String
        get() = FULL_WIDTH_SPACE.repeat(paragraphIndentChars.coerceAtLeast(0))

    companion object {
        /** 全角空格字符（旧 paragraphIndent 以全角空格串存储）。 */
        const val FULL_WIDTH_SPACE = "　"

        /**
         * 默认快照：逐字段取 [io.legado.app.help.config.ReadBookConfig.Config] 数据类默认值
         * （基线 ReadBookConfig.kt:907-989），不在 ink 侧自拟数值；字体路径 / 背景串留空走保留件兜底。
         */
        val DEFAULT: InkTypesetParams = InkTypesetParams(
            textSizeSp = 20,
            letterSpacing = 0.1f,
            lineSpacingExtra = 12,
            paragraphSpacing = 2,
            paragraphIndentChars = 2,
            textFontPath = "",
            titleFontPath = "",
            textBold = 0,
            paddingLeftDp = 16,
            paddingRightDp = 16,
            paddingTopDp = 6,
            paddingBottomDp = 6,
            bgAlpha = 100,
            bgType = 0,
            bgStr = "#EEEEEE",
            fullJustify = true,
            bottomJustify = true,
            twoColumn = false,
        )
    }
}

/**
 * 排版滑杆 → 保留件参数换算与钳制（纯函数，对齐旧 ReadStyleDialog / PaddingConfigDialog）。
 *
 * 换算口径逐条对齐旧对话框（基线 a9cae579d）：
 *  - 字号：旧 `dsbTextSize.valueFormat = { it + 5 }`（ReadStyleDialog.kt:79-81,151-153），
 *    滑杆 0..95 → 字号 5..100；
 *  - 字距：旧 `(it - 50) / 100f`（ReadStyleDialog.kt:82-84,155-157），滑杆 0..100 → -0.50..0.50；
 *  - 行距：旧 lineSpacingFromProgress 钳制 -10..40（ReadStyleDialog.kt:269-281）；
 *  - 段距：旧 `paragraphSpacing = it`，滑杆 max=20（dialog_read_book_style.xml dsb_paragraph_spacing）；
 *  - 背景透明度：旧 sbBgAlpha 进度直写 bgAlpha（BgTextConfigDialog.kt:398-401），0..100；
 *  - 边距：PaddingConfigDialog 四边进度直写，左右滑杆 max=100、上下 max=400（dialog_read_padding.xml）。
 */
object InkTypesetClamp {

    // ── 字号（滑杆 0..95 → sp 5..100） ──
    private const val TEXT_SIZE_MIN = 5
    private const val TEXT_SIZE_MAX = 100
    private const val TEXT_SIZE_PROGRESS_OFFSET = 5

    /** 滑杆进度 → 字号 sp；越界进度钳到档位端点。 */
    fun textSizeFromProgress(progress: Int): Int =
        (progress + TEXT_SIZE_PROGRESS_OFFSET).coerceIn(TEXT_SIZE_MIN, TEXT_SIZE_MAX)

    /** 字号 sp → 滑杆进度（回填对话框用）。 */
    fun textSizeToProgress(textSize: Int): Int =
        (textSize - TEXT_SIZE_PROGRESS_OFFSET).coerceIn(0, TEXT_SIZE_MAX - TEXT_SIZE_MIN)

    // ── 字距（滑杆 0..100 → -0.50..0.50 em） ──
    private const val LETTER_SPACING_CENTER = 50
    private const val LETTER_SPACING_SCALE = 100f

    /** 滑杆进度 → 字距倍数。 */
    fun letterSpacingFromProgress(progress: Int): Float =
        ((progress - LETTER_SPACING_CENTER) / LETTER_SPACING_SCALE)
            .coerceIn(LETTER_SPACING_MIN, LETTER_SPACING_MAX)

    /** 字距倍数 → 滑杆进度。 */
    fun letterSpacingToProgress(letterSpacing: Float): Int =
        (letterSpacing * LETTER_SPACING_SCALE).toInt() + LETTER_SPACING_CENTER

    const val LETTER_SPACING_MIN = -0.5f
    const val LETTER_SPACING_MAX = 0.5f

    // ── 行距额外偏移（-10..40，对齐 ReadStyleDialog 内部常量） ──
    private const val LINE_SPACING_MIN = -10
    private const val LINE_SPACING_MAX = 40
    private const val LINE_SPACING_OFFSET = 10

    /** 滑杆进度 → 行距额外偏移。 */
    fun lineSpacingFromProgress(progress: Int): Int =
        (progress - LINE_SPACING_OFFSET).coerceIn(LINE_SPACING_MIN, LINE_SPACING_MAX)

    /** 行距额外偏移 → 滑杆进度。 */
    fun lineSpacingToProgress(lineSpacingExtra: Int): Int =
        (lineSpacingExtra + LINE_SPACING_OFFSET).coerceIn(
            0,
            LINE_SPACING_MAX - LINE_SPACING_MIN,
        )

    // ── 段距（0..20） ──
    private const val PARAGRAPH_SPACING_MIN = 0
    private const val PARAGRAPH_SPACING_MAX = 20

    /** 段距钳制到 0..20。 */
    fun paragraphSpacing(value: Int): Int =
        value.coerceIn(PARAGRAPH_SPACING_MIN, PARAGRAPH_SPACING_MAX)

    // ── 背景透明度（0..100） ──
    private const val BG_ALPHA_MIN = 0
    private const val BG_ALPHA_MAX = 100

    /** 背景透明度钳制。 */
    fun bgAlpha(value: Int): Int = value.coerceIn(BG_ALPHA_MIN, BG_ALPHA_MAX)

    // ── 边距（dp；左右 0..100，上下 0..400，对齐 PaddingConfigDialog 滑杆上限） ──
    private const val PADDING_HORIZONTAL_MIN = 0
    private const val PADDING_HORIZONTAL_MAX = 100
    private const val PADDING_VERTICAL_MIN = 0
    private const val PADDING_VERTICAL_MAX = 400

    /** 左右边距钳制。 */
    fun paddingHorizontal(value: Int): Int =
        value.coerceIn(PADDING_HORIZONTAL_MIN, PADDING_HORIZONTAL_MAX)

    /** 上下边距钳制。 */
    fun paddingVertical(value: Int): Int =
        value.coerceIn(PADDING_VERTICAL_MIN, PADDING_VERTICAL_MAX)

    /**
     * 首行缩进：字数 → 全角空格串；负数回落 0 字。
     * 旧实现 `ReadBookConfig.paragraphIndent = "　".repeat(index)`（ReadStyleDialog.kt:126）。
     */
    fun indentText(chars: Int): String =
        InkTypesetParams.FULL_WIDTH_SPACE.repeat(chars.coerceAtLeast(0))

    /**
     * 列间距系数：竖排列距 / 横排段距系数继续委托冻结单源 [VerticalTokens]，
     * ink 侧不另立列距数值（对齐 InkSpec 既有口径）。
     */
    val columnGapRatio: Float get() = VerticalTokens.COLUMN_GAP_RATIO
}
