package io.legado.app.ui.book.read.typography

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import splitties.init.appCtx
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.utils.FileUtils
import io.legado.app.utils.putPrefBoolean
import java.io.File

/** 系统内置字体档位数：与 `R.array.system_typefaces` 同序，0 默认 / 1 衬线 / 2 等宽。 */
private const val SYSTEM_TYPEFACE_COUNT = 3

/**
 * 阅读页内排版面板（七项：字号 / 行距 / 段距 / 边距 / 首行缩进 / 字体 / 对齐）。
 *
 * 职责口径（与既有 `config/ReadStyleConfigPanel` 同族）：
 *  - 初值自 [ReadBookConfig] 现读；面板内持有草稿态，步进 / 循环 / 开关立即回写配置字段；
 *  - 每条回写后触发 [onStyleChanged]，宿主走既有样式变更 / 重组路径刷新正文（不要求重启）；
 *  - 面板不持 Activity / View 引用，不主动落盘（持久化由宿主关闭面板时收口 `ReadBookConfig.save()`）；
 *  - 区间 / 档位收口在 [TypographyRange]，越界两端夹紧；外部配置改动不主动回灌草稿进度。
 *
 * 字段回源（主树 `help/config/ReadBookConfig.kt`）：
 *  - 字号 `textSize`、行距 `lineSpacingExtra`、段距 `paragraphSpacing`、四边 `padding*`、
 *    缩进 `paragraphIndent`、正文字体 `textFont`；对齐为偏好键 `textFullJustify`（两端对齐开关）。
 */
@Composable
fun TypographyPanel(
    onStyleChanged: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    // ── 草稿初值：自配置单例现读；坏值由区间层在步进时夹紧 ──
    var textSize by remember { mutableIntStateOf(ReadBookConfig.textSize) }
    var lineSpacing by remember { mutableIntStateOf(ReadBookConfig.lineSpacingExtra) }
    var paragraphSpacing by remember { mutableIntStateOf(ReadBookConfig.paragraphSpacing) }
    var paddingTop by remember { mutableIntStateOf(ReadBookConfig.paddingTop) }
    var paddingBottom by remember { mutableIntStateOf(ReadBookConfig.paddingBottom) }
    var paddingLeft by remember { mutableIntStateOf(ReadBookConfig.paddingLeft) }
    var paddingRight by remember { mutableIntStateOf(ReadBookConfig.paddingRight) }
    var indentLevel by remember {
        mutableIntStateOf(TypographyRange.indentLevelOf(ReadBookConfig.paragraphIndent))
    }
    var justify by remember { mutableStateOf(ReadBookConfig.textFullJustify) }

    val systemFontLabels = remember {
        context.resources.getStringArray(R.array.system_typefaces).toList()
    }
    val fontEntries = remember(systemFontLabels) { scanInstalledFonts(systemFontLabels) }
    var fontIndex by remember {
        mutableIntStateOf(
            when {
                ReadBookConfig.textFont.isNotEmpty() ->
                    fontEntries.indexOfFirst { it.path == ReadBookConfig.textFont }
                        .takeIf { it >= 0 } ?: 0
                else -> fontEntries.indexOfFirst { it.systemTypeface == AppConfig.systemTypefaces }
                    .takeIf { it >= 0 } ?: 0
            },
        )
    }

    val indentLabels = remember { context.resources.getStringArray(R.array.indent).toList() }

    val onSelectFont: (Int) -> Unit = { index ->
        val entry = fontEntries[index]
        if (entry.systemTypeface >= 0) {
            ReadBookConfig.textFont = ""
            AppConfig.systemTypefaces = entry.systemTypeface
        } else {
            ReadBookConfig.textFont = entry.path
        }
        fontIndex = index
        onStyleChanged()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 字号（sp）：[5, 100]，步进 1
        TypoStepperRow(
            label = context.getString(R.string.text_size),
            valueText = "$textSize sp",
            canDecrease = textSize > TypographyRange.TEXT_SIZE_MIN,
            canIncrease = textSize < TypographyRange.TEXT_SIZE_MAX,
            onDecrement = {
                textSize = TypographyRange.stepDown(
                    textSize, TypographyRange.TEXT_SIZE_MIN,
                    TypographyRange.TEXT_SIZE_MAX, TypographyRange.TEXT_SIZE_STEP,
                )
                ReadBookConfig.textSize = textSize
                onStyleChanged()
            },
            onIncrement = {
                textSize = TypographyRange.stepUp(
                    textSize, TypographyRange.TEXT_SIZE_MIN,
                    TypographyRange.TEXT_SIZE_MAX, TypographyRange.TEXT_SIZE_STEP,
                )
                ReadBookConfig.textSize = textSize
                onStyleChanged()
            },
        )

        // 行距：[-10, 40]，步进 1
        TypoStepperRow(
            label = context.getString(R.string.line_size),
            valueText = lineSpacing.toString(),
            canDecrease = lineSpacing > TypographyRange.LINE_SPACING_MIN,
            canIncrease = lineSpacing < TypographyRange.LINE_SPACING_MAX,
            onDecrement = {
                lineSpacing = TypographyRange.stepDown(
                    lineSpacing, TypographyRange.LINE_SPACING_MIN,
                    TypographyRange.LINE_SPACING_MAX, TypographyRange.LINE_SPACING_STEP,
                )
                ReadBookConfig.lineSpacingExtra = lineSpacing
                onStyleChanged()
            },
            onIncrement = {
                lineSpacing = TypographyRange.stepUp(
                    lineSpacing, TypographyRange.LINE_SPACING_MIN,
                    TypographyRange.LINE_SPACING_MAX, TypographyRange.LINE_SPACING_STEP,
                )
                ReadBookConfig.lineSpacingExtra = lineSpacing
                onStyleChanged()
            },
        )

        // 段距：[0, 20]，步进 1
        TypoStepperRow(
            label = context.getString(R.string.paragraph_size),
            valueText = paragraphSpacing.toString(),
            canDecrease = paragraphSpacing > TypographyRange.PARAGRAPH_SPACING_MIN,
            canIncrease = paragraphSpacing < TypographyRange.PARAGRAPH_SPACING_MAX,
            onDecrement = {
                paragraphSpacing = TypographyRange.stepDown(
                    paragraphSpacing, TypographyRange.PARAGRAPH_SPACING_MIN,
                    TypographyRange.PARAGRAPH_SPACING_MAX,
                    TypographyRange.PARAGRAPH_SPACING_STEP,
                )
                ReadBookConfig.paragraphSpacing = paragraphSpacing
                onStyleChanged()
            },
            onIncrement = {
                paragraphSpacing = TypographyRange.stepUp(
                    paragraphSpacing, TypographyRange.PARAGRAPH_SPACING_MIN,
                    TypographyRange.PARAGRAPH_SPACING_MAX,
                    TypographyRange.PARAGRAPH_SPACING_STEP,
                )
                ReadBookConfig.paragraphSpacing = paragraphSpacing
                onStyleChanged()
            },
        )

        // 边距（正文区四边，dp）：上下 [0, 400]、左右 [0, 100]，步进 1
        PanelSectionCaption(context.getString(R.string.padding))
        TypoStepperRow(
            label = context.getString(R.string.padding_top),
            valueText = "$paddingTop dp",
            canDecrease = paddingTop > TypographyRange.PADDING_TB_MIN,
            canIncrease = paddingTop < TypographyRange.PADDING_TB_MAX,
            onDecrement = {
                paddingTop = TypographyRange.stepDown(
                    paddingTop, TypographyRange.PADDING_TB_MIN,
                    TypographyRange.PADDING_TB_MAX, TypographyRange.PADDING_STEP,
                )
                ReadBookConfig.paddingTop = paddingTop
                onStyleChanged()
            },
            onIncrement = {
                paddingTop = TypographyRange.stepUp(
                    paddingTop, TypographyRange.PADDING_TB_MIN,
                    TypographyRange.PADDING_TB_MAX, TypographyRange.PADDING_STEP,
                )
                ReadBookConfig.paddingTop = paddingTop
                onStyleChanged()
            },
        )
        TypoStepperRow(
            label = context.getString(R.string.padding_bottom),
            valueText = "$paddingBottom dp",
            canDecrease = paddingBottom > TypographyRange.PADDING_TB_MIN,
            canIncrease = paddingBottom < TypographyRange.PADDING_TB_MAX,
            onDecrement = {
                paddingBottom = TypographyRange.stepDown(
                    paddingBottom, TypographyRange.PADDING_TB_MIN,
                    TypographyRange.PADDING_TB_MAX, TypographyRange.PADDING_STEP,
                )
                ReadBookConfig.paddingBottom = paddingBottom
                onStyleChanged()
            },
            onIncrement = {
                paddingBottom = TypographyRange.stepUp(
                    paddingBottom, TypographyRange.PADDING_TB_MIN,
                    TypographyRange.PADDING_TB_MAX, TypographyRange.PADDING_STEP,
                )
                ReadBookConfig.paddingBottom = paddingBottom
                onStyleChanged()
            },
        )
        TypoStepperRow(
            label = context.getString(R.string.padding_left),
            valueText = "$paddingLeft dp",
            canDecrease = paddingLeft > TypographyRange.PADDING_LR_MIN,
            canIncrease = paddingLeft < TypographyRange.PADDING_LR_MAX,
            onDecrement = {
                paddingLeft = TypographyRange.stepDown(
                    paddingLeft, TypographyRange.PADDING_LR_MIN,
                    TypographyRange.PADDING_LR_MAX, TypographyRange.PADDING_STEP,
                )
                ReadBookConfig.paddingLeft = paddingLeft
                onStyleChanged()
            },
            onIncrement = {
                paddingLeft = TypographyRange.stepUp(
                    paddingLeft, TypographyRange.PADDING_LR_MIN,
                    TypographyRange.PADDING_LR_MAX, TypographyRange.PADDING_STEP,
                )
                ReadBookConfig.paddingLeft = paddingLeft
                onStyleChanged()
            },
        )
        TypoStepperRow(
            label = context.getString(R.string.padding_right),
            valueText = "$paddingRight dp",
            canDecrease = paddingRight > TypographyRange.PADDING_LR_MIN,
            canIncrease = paddingRight < TypographyRange.PADDING_LR_MAX,
            onDecrement = {
                paddingRight = TypographyRange.stepDown(
                    paddingRight, TypographyRange.PADDING_LR_MIN,
                    TypographyRange.PADDING_LR_MAX, TypographyRange.PADDING_STEP,
                )
                ReadBookConfig.paddingRight = paddingRight
                onStyleChanged()
            },
            onIncrement = {
                paddingRight = TypographyRange.stepUp(
                    paddingRight, TypographyRange.PADDING_LR_MIN,
                    TypographyRange.PADDING_LR_MAX, TypographyRange.PADDING_STEP,
                )
                ReadBookConfig.paddingRight = paddingRight
                onStyleChanged()
            },
        )

        // 首行缩进：0..4 档全角空格，循环切换
        TypoCycleRow(
            label = context.getString(R.string.text_indent),
            valueText = indentLabels.getOrElse(indentLevel) { indentLevel.toString() },
            onPrev = {
                indentLevel = (indentLevel - 1 + TypographyRange.INDENT_LEVELS) %
                    TypographyRange.INDENT_LEVELS
                ReadBookConfig.paragraphIndent = TypographyRange.indentForLevel(indentLevel)
                onStyleChanged()
            },
            onNext = {
                indentLevel = (indentLevel + 1) % TypographyRange.INDENT_LEVELS
                ReadBookConfig.paragraphIndent = TypographyRange.indentForLevel(indentLevel)
                onStyleChanged()
            },
        )

        // 字体：系统三档 + 已安装私有目录字体文件，循环切换
        TypoCycleRow(
            label = context.getString(R.string.select_font),
            valueText = fontEntries.getOrElse(fontIndex) { fontEntries.first() }.label,
            onPrev = {
                val next = (fontIndex - 1 + fontEntries.size) % fontEntries.size
                onSelectFont(next)
            },
            onNext = {
                val next = (fontIndex + 1) % fontEntries.size
                onSelectFont(next)
            },
        )

        // 对齐：两端对齐 / 左对齐（偏好键 textFullJustify）
        TypoToggleRow(
            label = context.getString(R.string.text_full_justify),
            checked = justify,
            checkedLabel = "两端对齐",
            uncheckedLabel = "左对齐",
            onToggle = {
                val next = !justify
                context.putPrefBoolean(PreferKey.textFullJustify, next)
                justify = next
                onStyleChanged()
            },
        )
    }
}

/** 边距小节标题（次阶文案，不参与步进）。 */
@Composable
private fun PanelSectionCaption(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            color = ComponentTokens.textTertiary,
            fontSize = 12.sp,
            fontFamily = FontFamily.Serif,
        ),
    )
}

/**
 * 扫描真实可选字体：系统内置三档先行；私有字体目录（`externalFiles/font`）内
 * `.ttf/.otf` 文件按文件名排序追加。目录缺失 / 读取异常回落仅系统三档，不抛空白态。
 */
private fun scanInstalledFonts(systemLabels: List<String>): List<TypoFontEntry> {
    val system = List(SYSTEM_TYPEFACE_COUNT) { index ->
        TypoFontEntry(
            label = systemLabels.getOrElse(index) { "系统字体 $index" },
            path = "",
            systemTypeface = index,
        )
    }
    val fontRegex = Regex("(?i).*\\.[ot]tf")
    val files = runCatching {
        File(FileUtils.getPath(appCtx.getExternalFilesDir(null) ?: return@runCatching emptyList(), "font"))
            .listFiles { file -> file.name.matches(fontRegex) }
            ?.sortedBy { it.name }
            ?.map { TypoFontEntry(label = it.name, path = it.absolutePath) }
            .orEmpty()
    }.getOrDefault(emptyList())
    return system + files
}
