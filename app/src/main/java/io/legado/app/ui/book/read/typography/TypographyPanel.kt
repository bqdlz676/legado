package io.legado.app.ui.book.read.typography

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import splitties.init.appCtx
import io.legado.app.R
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.ink.InkPageAnim
import io.legado.app.ui.components.dialog.DialogRadioOption
import io.legado.app.ui.components.dialog.DialogSectionLabel
import io.legado.app.utils.FileUtils
import io.legado.app.utils.postEvent
import io.legado.app.utils.putPrefBoolean
import java.io.File

/** 系统内置字体档位数：与 `R.array.system_typefaces` 同序，0 默认 / 1 衬线 / 2 等宽。 */
private const val SYSTEM_TYPEFACE_COUNT = 3

/**
 * 阅读页内排版面板（六类主项：字号 / 行距 / 段距 / 边距 / 字体 / 翻页动画；附首行缩进 / 对齐）。
 *
 * 初值自 [ReadBookConfig] / [ReadBook] 现读；滑杆 / 循环 / 单选立即回写既有配置链，
 * 回写后触发 [onStyleChanged] 交宿主既有重组路径刷新正文；面板不持 Activity / View 引用，
 * 不主动落盘（持久化由宿主关闭面板时收口 `ReadBookConfig.save()`）。区间收口 [TypographyRange]。
 *
 * 翻页动画写本书覆盖键 `Book.config.pageAnim`（经 [ReadBook.book] `setPageAnim`，同
 * InkPageTurnSheet 链），并发 `UP_CONFIG` 序号 13 交宿主既有 `upPageAnim` 重装配委托。
 */
@Composable
fun TypographyPanel(
    onStyleChanged: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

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
    var pageAnimCode by remember { mutableIntStateOf(ReadBook.pageAnim()) }

    val systemFontLabels = remember { context.resources.getStringArray(R.array.system_typefaces).toList() }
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

    val onSelectPageAnim: (Int) -> Unit = { code ->
        ReadBook.book?.setPageAnim(code)
        pageAnimCode = code
        postEvent(EventBus.UP_CONFIG, arrayListOf(13))
        onStyleChanged()
    }

    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TypoSliderRow(
            label = context.getString(R.string.text_size), valueText = "$textSize sp",
            min = TypographyRange.TEXT_SIZE_MIN, max = TypographyRange.TEXT_SIZE_MAX, value = textSize,
            onValueChange = {
                textSize = TypographyRange.clamp(it, TypographyRange.TEXT_SIZE_MIN, TypographyRange.TEXT_SIZE_MAX)
                ReadBookConfig.textSize = textSize
                ReadBookConfig.textSizeExplicitlySet = true
                onStyleChanged()
            },
        )
        TypoSliderRow(
            label = context.getString(R.string.line_size), valueText = lineSpacing.toString(),
            min = TypographyRange.LINE_SPACING_MIN, max = TypographyRange.LINE_SPACING_MAX, value = lineSpacing,
            onValueChange = { lineSpacing = TypographyRange.clamp(it, TypographyRange.LINE_SPACING_MIN, TypographyRange.LINE_SPACING_MAX); ReadBookConfig.lineSpacingExtra = lineSpacing; onStyleChanged() },
        )
        TypoSliderRow(
            label = context.getString(R.string.paragraph_size), valueText = paragraphSpacing.toString(),
            min = TypographyRange.PARAGRAPH_SPACING_MIN, max = TypographyRange.PARAGRAPH_SPACING_MAX, value = paragraphSpacing,
            onValueChange = { paragraphSpacing = TypographyRange.clamp(it, TypographyRange.PARAGRAPH_SPACING_MIN, TypographyRange.PARAGRAPH_SPACING_MAX); ReadBookConfig.paragraphSpacing = paragraphSpacing; onStyleChanged() },
        )

        DialogSectionLabel(context.getString(R.string.padding))
        TypoSliderRow(
            label = context.getString(R.string.padding_top), valueText = "$paddingTop dp",
            min = TypographyRange.PADDING_TB_MIN, max = TypographyRange.PADDING_TB_MAX, value = paddingTop,
            onValueChange = { paddingTop = TypographyRange.clamp(it, TypographyRange.PADDING_TB_MIN, TypographyRange.PADDING_TB_MAX); ReadBookConfig.paddingTop = paddingTop; onStyleChanged() },
        )
        TypoSliderRow(
            label = context.getString(R.string.padding_bottom), valueText = "$paddingBottom dp",
            min = TypographyRange.PADDING_TB_MIN, max = TypographyRange.PADDING_TB_MAX, value = paddingBottom,
            onValueChange = { paddingBottom = TypographyRange.clamp(it, TypographyRange.PADDING_TB_MIN, TypographyRange.PADDING_TB_MAX); ReadBookConfig.paddingBottom = paddingBottom; onStyleChanged() },
        )
        TypoSliderRow(
            label = context.getString(R.string.padding_left), valueText = "$paddingLeft dp",
            min = TypographyRange.PADDING_LR_MIN, max = TypographyRange.PADDING_LR_MAX, value = paddingLeft,
            onValueChange = { paddingLeft = TypographyRange.clamp(it, TypographyRange.PADDING_LR_MIN, TypographyRange.PADDING_LR_MAX); ReadBookConfig.paddingLeft = paddingLeft; onStyleChanged() },
        )
        TypoSliderRow(
            label = context.getString(R.string.padding_right), valueText = "$paddingRight dp",
            min = TypographyRange.PADDING_LR_MIN, max = TypographyRange.PADDING_LR_MAX, value = paddingRight,
            onValueChange = { paddingRight = TypographyRange.clamp(it, TypographyRange.PADDING_LR_MIN, TypographyRange.PADDING_LR_MAX); ReadBookConfig.paddingRight = paddingRight; onStyleChanged() },
        )

        DialogSectionLabel(context.getString(R.string.select_font))
        TypoCycleRow(
            label = context.getString(R.string.select_font),
            valueText = fontEntries.getOrElse(fontIndex) { fontEntries.first() }.label,
            onPrev = { onSelectFont((fontIndex - 1 + fontEntries.size) % fontEntries.size) },
            onNext = { onSelectFont((fontIndex + 1) % fontEntries.size) },
        )

        DialogSectionLabel(context.getString(R.string.page_anim))
        InkPageAnim.entries.forEach { anim ->
            DialogRadioOption(
                label = animLabel(anim.code, context),
                selected = anim.code == pageAnimCode,
                onClick = { onSelectPageAnim(anim.code) },
            )
        }

        TypoCycleRow(
            label = context.getString(R.string.text_indent),
            valueText = indentLabels.getOrElse(indentLevel) { indentLevel.toString() },
            onPrev = {
                indentLevel = (indentLevel - 1 + TypographyRange.INDENT_LEVELS) % TypographyRange.INDENT_LEVELS
                ReadBookConfig.paragraphIndent = TypographyRange.indentForLevel(indentLevel)
                onStyleChanged()
            },
            onNext = {
                indentLevel = (indentLevel + 1) % TypographyRange.INDENT_LEVELS
                ReadBookConfig.paragraphIndent = TypographyRange.indentForLevel(indentLevel)
                onStyleChanged()
            },
        )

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

/** 动画码 → 中文文案；未收录码回落「无动画」，与 [InkPageAnim.fromCode] 兜底口径一致。 */
private fun animLabel(code: Int, context: android.content.Context): String =
    when (InkPageAnim.fromCode(code)) {
        InkPageAnim.Cover -> context.getString(R.string.page_anim_cover)
        InkPageAnim.Slide -> context.getString(R.string.page_anim_slide)
        InkPageAnim.Simulation -> context.getString(R.string.page_anim_simulation)
        InkPageAnim.Scroll -> context.getString(R.string.page_anim_scroll)
        InkPageAnim.None -> context.getString(R.string.page_anim_none)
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
