package io.legado.app.ui.book.read.typography

/**
 * 阅读页排版面板 · 数值区间 / 步进 / 缩进档位纯规则层。
 *
 * 为什么单独成件：区间与步进不读 Context / Resources / View，不持配置单例，
 * 便于在 JVM 层逐值对账；面板 Composable 只负责初值读取、草稿态、回写配置与显示文案。
 *
 * 区间回源（不另造量程）：
 *  - 字号 [5, 100] sp：旧样式对话框 `dsb_text_size` 进度 0..95，落值 = 进度 + 5；
 *    配置字段 [io.legado.app.help.config.ReadBookConfig.Config.textSize] 默认 20。
 *  - 行距 [-10, 40]：沿用既有 `config/ReadStyleSliders` 正文行距口径；
 *    字段 `lineSpacingExtra` 默认 12。
 *  - 段距 [0, 20]：旧样式对话框 `dsb_paragraph_spacing` 进度 0..20 直落值；
 *    字段 `paragraphSpacing` 默认 2。
 *  - 边距（正文区）左右 [0, 100] dp、上下 [0, 400] dp：旧边距对话框
 *    `dsb_left/right` max 100、`dsb_top/bottom` max 400，进度直落 dp；
 *    字段 `paddingLeft/Right` 默认 16，`paddingTop/Bottom` 默认 6。
 *  - 首行缩进 0..4 档（全角空格数）：旧样式对话框 `R.array.indent` 五档，
 *    落值 `"　".repeat(level)`；字段 `paragraphIndent` 默认 `"　　"`（2 档）。
 *
 * 越界口径：任何步进结果先 coerceIn 到区间两端；坏值 / 空值不在本层猜测，回落配置层默认值。
 */
internal object TypographyRange {

    // ── 字号（textSize，sp）──
    const val TEXT_SIZE_MIN = 5
    const val TEXT_SIZE_MAX = 100
    const val TEXT_SIZE_STEP = 1

    // ── 行距（lineSpacingExtra）──
    const val LINE_SPACING_MIN = -10
    const val LINE_SPACING_MAX = 40
    const val LINE_SPACING_STEP = 1

    // ── 段距（paragraphSpacing）──
    const val PARAGRAPH_SPACING_MIN = 0
    const val PARAGRAPH_SPACING_MAX = 20
    const val PARAGRAPH_SPACING_STEP = 1

    // ── 正文边距（dp）──
    const val PADDING_LR_MIN = 0
    const val PADDING_LR_MAX = 100
    const val PADDING_TB_MIN = 0
    const val PADDING_TB_MAX = 400
    const val PADDING_STEP = 1

    // ── 首行缩进档位 ──
    const val INDENT_LEVELS = 5
    const val INDENT_FULL_WIDTH_SPACE = "　"

    /** 步进 +1 档；越界夹紧到 [min, max]，不抛异常。 */
    internal fun stepUp(value: Int, min: Int, max: Int, step: Int): Int =
        (value + step).coerceIn(min, max)

    /** 步进 -1 档；越界夹紧到 [min, max]，不抛异常。 */
    internal fun stepDown(value: Int, min: Int, max: Int, step: Int): Int =
        (value - step).coerceIn(min, max)

    /** 缩进档位数 → 落盘字符串（N 个全角空格）；档位越界夹紧到 0..4。 */
    fun indentForLevel(level: Int): String =
        INDENT_FULL_WIDTH_SPACE.repeat(level.coerceIn(0, INDENT_LEVELS - 1))

    /** 落盘字符串 → 缩进档位数（按全角空格计数）；非有限 / 缺字符回落 0 档。 */
    fun indentLevelOf(indent: String): Int =
        indent.count { it == INDENT_FULL_WIDTH_SPACE[0] }
            .coerceIn(0, INDENT_LEVELS - 1)
}

/**
 * 字体可选项：系统内置三档（[systemTypeface] 0 默认 / 1 衬线 / 2 等宽，`path` 为空串，
 * 排版层按 `AppConfig.systemTypefaces` 回落）与用户安装字体文件（`path` 为文件路径，
 * [systemTypeface] = -1）。条目只列真实可用字体，不伪造内置名。
 */
internal data class TypoFontEntry(
    val label: String,
    val path: String,
    val systemTypeface: Int = -1,
)
