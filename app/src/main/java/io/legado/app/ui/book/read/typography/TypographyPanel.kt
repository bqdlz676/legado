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
import com.github.liuyueyi.quick.transfer.constants.TransType
import io.legado.app.R
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.constant.PunctuationCompressMode
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.ink.InkPageAnim
import io.legado.app.ui.components.dialog.DialogRadioOption
import io.legado.app.ui.components.dialog.DialogSectionLabel
import io.legado.app.utils.ChineseUtils
import io.legado.app.utils.FileUtils
import io.legado.app.utils.getPrefString
import io.legado.app.utils.postEvent
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefString
import java.io.File
import kotlin.math.roundToInt

/** 系统内置字体档位数：与 `R.array.system_typefaces` 同序，0 默认 / 1 衬线 / 2 等宽。 */
private const val SYSTEM_TYPEFACE_COUNT = 3

/** 正文字重档位数：与 `R.array.text_font_weight` 同序，0 正常 / 1 粗体 / 2 细体。 */
private const val WEIGHT_TIER_COUNT = 3

/** 繁简转换档位数：与 `R.array.chinese_mode` 同序，0 关闭 / 1 繁体转简体 / 2 简体转繁体。 */
private const val CONVERTER_TIER_COUNT = 3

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
    // F-1：字距滑杆进度 0..100，落值口径 (progress - 50) / 100f，与旧样式对话框字距条一致；
    // 共用布局开关初值自 ReadBookConfig.shareLayout 既有偏好回读。
    var letterSpacingProgress by remember {
        mutableIntStateOf((ReadBookConfig.letterSpacing * 100 + 50).roundToInt().coerceIn(0, 100))
    }
    var shareLayout by remember { mutableStateOf(ReadBookConfig.shareLayout) }
    // F-1：正文字重档位（0 正常 / 1 粗体 / 2 细体），初值自 ReadBookConfig.textBold 回读；
    // 标题字重走 TipConfigDialog 既有独立通道，本行只作用正文，不误伤封面 / 标题。
    var textBold by remember { mutableIntStateOf(ReadBookConfig.textBold.coerceIn(0, 2)) }
    // F-1：繁简转换档位（0 关闭 / 1 繁体转简体 / 2 简体转繁体），初值自 AppConfig.chineseConverterType 回读。
    var converterType by remember { mutableIntStateOf(AppConfig.chineseConverterType.coerceIn(0, 2)) }
    var paddingTop by remember { mutableIntStateOf(ReadBookConfig.paddingTop) }
    var paddingBottom by remember { mutableIntStateOf(ReadBookConfig.paddingBottom) }
    var paddingLeft by remember { mutableIntStateOf(ReadBookConfig.paddingLeft) }
    var paddingRight by remember { mutableIntStateOf(ReadBookConfig.paddingRight) }
    var indentLevel by remember {
        mutableIntStateOf(TypographyRange.indentLevelOf(ReadBookConfig.paragraphIndent))
    }
    var justify by remember { mutableStateOf(ReadBookConfig.textFullJustify) }
    var pageAnimCode by remember { mutableIntStateOf(ReadBook.pageAnim()) }

    // A-1：翻页时长档（ms），慢 / 中 / 快三档；初值自配置回读，回写交 ReadBookConfig 夹取。
    var animSpeed by remember { mutableIntStateOf(ReadBookConfig.pageAnimSpeed) }
    // A-6：避头尾（前置 / 后置标点禁首禁尾）与标点挤压档位；初值自既有偏好回读，面板补暴露。
    var hanging by remember { mutableStateOf(ReadBookConfig.hangingPunctuation) }
    val compressModes = PunctuationCompressMode.entries
    var compressIndex by remember {
        mutableIntStateOf(
            compressModes.indexOf(ReadBookConfig.punctuationCompress).coerceAtLeast(0),
        )
    }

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
    val weightLabels = remember { context.resources.getStringArray(R.array.text_font_weight).toList() }
    val converterLabels = remember { context.resources.getStringArray(R.array.chinese_mode).toList() }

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

    val onSelectConverter: (Int) -> Unit = { type ->
        val next = type.coerceIn(0, 2)
        if (AppConfig.chineseConverterType != next) {
            // 引擎生命周期与 App 启动初始化同口径：先卸载旧类型，再按目标类型预载；
            // 关闭档不预载，正文按原文展示。复用既有 ChineseUtils 通道，不另造转换引擎。
            ChineseUtils.unLoad(*TransType.entries.toTypedArray())
            when (next) {
                1 -> {
                    ChineseUtils.fixT2sDict()
                    ChineseUtils.preLoad(true, TransType.TRADITIONAL_TO_SIMPLE)
                }

                2 -> ChineseUtils.preLoad(true, TransType.SIMPLE_TO_TRADITIONAL)
            }
            AppConfig.chineseConverterType = next
        }
        converterType = next
        // 章节落盘缓存为原文（转换在渲染期施加）；重载在场章节以套用新转换口径。
        postEvent(EventBus.UP_CONFIG, arrayListOf(5))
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
        // F-1：字距滑杆（旧链 dsb_text_letter_spacing 进度 0..100 → 落值 (p - 50) / 100f），
        // 回写既有 ReadBookConfig.letterSpacing 通道，不新造存储键。
        TypoSliderRow(
            label = context.getString(R.string.text_letter_spacing),
            valueText = ((letterSpacingProgress - 50) / 100f).toString(),
            min = 0,
            max = 100,
            value = letterSpacingProgress,
            onValueChange = {
                letterSpacingProgress = it.coerceIn(0, 100)
                ReadBookConfig.letterSpacing = (letterSpacingProgress - 50) / 100f
                onStyleChanged()
            },
        )
        // F-1：共用布局开关（旧 cb_share_layout），回写 ReadBookConfig.shareLayout 既有偏好。
        TypoToggleRow(
            label = context.getString(R.string.share_layout),
            checked = shareLayout,
            checkedLabel = context.getString(R.string.toggle_on),
            uncheckedLabel = context.getString(R.string.toggle_off),
            onToggle = {
                shareLayout = !shareLayout
                ReadBookConfig.shareLayout = shareLayout
                onStyleChanged()
            },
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

        // F-1：正文字重循环档（正常 / 粗体 / 细体），回写 ReadBookConfig.textBold；
        // UP_CONFIG 8 重建正文画笔、9 失效文本页、6 刷新内容（旧字重切换事件口径）。
        TypoCycleRow(
            label = context.getString(R.string.text_font_weight_converter),
            valueText = weightLabels.getOrElse(textBold) { weightLabels.first() },
            onPrev = {
                val next = (textBold - 1 + WEIGHT_TIER_COUNT) % WEIGHT_TIER_COUNT
                textBold = next
                ReadBookConfig.textBold = next
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 9, 6))
                onStyleChanged()
            },
            onNext = {
                val next = (textBold + 1) % WEIGHT_TIER_COUNT
                textBold = next
                ReadBookConfig.textBold = next
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 9, 6))
                onStyleChanged()
            },
        )

        // F-1：繁简转换循环档（关闭 / 繁体转简体 / 简体转繁体），回写 AppConfig.chineseConverterType。
        TypoCycleRow(
            label = context.getString(R.string.chinese_converter),
            valueText = converterLabels.getOrElse(converterType) { converterLabels.first() },
            onPrev = { onSelectConverter((converterType - 1 + CONVERTER_TIER_COUNT) % CONVERTER_TIER_COUNT) },
            onNext = { onSelectConverter((converterType + 1) % CONVERTER_TIER_COUNT) },
        )

        DialogSectionLabel(context.getString(R.string.page_anim))
        InkPageAnim.entries.forEach { anim ->
            DialogRadioOption(
                label = animLabel(anim.code, context),
                selected = anim.code == pageAnimCode,
                onClick = { onSelectPageAnim(anim.code) },
            )
        }

        // A-1：翻页速度档（慢 / 中 / 快 → 400 / 300 / 220ms）；循环切换回写配置，重组刷新正文。
        val speedIndex = SPEED_TIERS.indexOf(animSpeed).let { if (it < 0) 1 else it }
        TypoCycleRow(
            label = context.getString(R.string.page_anim_speed),
            valueText = speedTierLabel(speedIndex, context),
            onPrev = {
                val next = (speedIndex - 1 + SPEED_TIERS.size) % SPEED_TIERS.size
                animSpeed = SPEED_TIERS[next]
                ReadBookConfig.pageAnimSpeed = animSpeed
                onStyleChanged()
            },
            onNext = {
                val next = (speedIndex + 1) % SPEED_TIERS.size
                animSpeed = SPEED_TIERS[next]
                ReadBookConfig.pageAnimSpeed = animSpeed
                onStyleChanged()
            },
        )

        // A-6：避头尾开关（引擎既有前置 / 后置标点禁首禁尾规则，面板原先未暴露入口）。
        TypoToggleRow(
            label = context.getString(R.string.hanging_punctuation),
            checked = hanging,
            checkedLabel = context.getString(R.string.toggle_on),
            uncheckedLabel = context.getString(R.string.toggle_off),
            onToggle = {
                val next = !hanging
                context.putPrefBoolean(PreferKey.hangingPunctuation, next)
                hanging = next
                onStyleChanged()
            },
        )

        // A-6：标点挤压档位循环（不挤压 / 行尾 / 相邻 / 相邻+行尾 / 全量）；档位键落既有偏好。
        TypoCycleRow(
            label = context.getString(R.string.punctuation_compress),
            valueText = compressLabel(compressModes[compressIndex], context),
            onPrev = {
                compressIndex = (compressIndex - 1 + compressModes.size) % compressModes.size
                context.putPrefString(PreferKey.punctuationCompress, compressModes[compressIndex].key)
                onStyleChanged()
            },
            onNext = {
                compressIndex = (compressIndex + 1) % compressModes.size
                context.putPrefString(PreferKey.punctuationCompress, compressModes[compressIndex].key)
                onStyleChanged()
            },
        )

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

/** A-1：翻页速度三档时长（ms）；顺序 慢 / 中 / 快，默认档对齐旧基线 300ms。 */
private val SPEED_TIERS: List<Int> = listOf(400, 300, 220)

/** 速度档下标 → 文案；越界回落中档，不抛异常。 */
private fun speedTierLabel(index: Int, context: android.content.Context): String =
    when (index.coerceIn(0, SPEED_TIERS.lastIndex)) {
        0 -> context.getString(R.string.anim_speed_slow)
        1 -> context.getString(R.string.anim_speed_medium)
        else -> context.getString(R.string.anim_speed_fast)
    }

/** A-6：标点挤压模式 → 中文档位文案；未收录模式回落「不挤压」。 */
private fun compressLabel(mode: PunctuationCompressMode, context: android.content.Context): String =
    when (mode) {
        PunctuationCompressMode.None -> context.getString(R.string.punctuation_compress_none)
        PunctuationCompressMode.LineEnd -> context.getString(R.string.punctuation_compress_line_end)
        PunctuationCompressMode.Adjacent -> context.getString(R.string.punctuation_compress_adjacent)
        PunctuationCompressMode.AdjacentLineEnd -> context.getString(R.string.punctuation_compress_adjacent_line_end)
        PunctuationCompressMode.All -> context.getString(R.string.punctuation_compress_all)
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
