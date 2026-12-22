package io.legado.app.ui.book.read.config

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
import io.legado.app.R
import io.legado.app.constant.EventBus
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ReadTipConfig
import io.legado.app.ui.book.read.InkStyleSlider
import io.legado.app.ui.book.read.typography.TypoCycleRow
import io.legado.app.ui.book.read.typography.TypoFontEntry
import io.legado.app.ui.book.read.typography.TypoToggleRow
import io.legado.app.ui.book.read.typography.scanInstalledFonts
import io.legado.app.utils.postEvent
import kotlin.math.roundToInt

/**
 * 新壳阅读样式配置面板（Compose 承接件）。
 *
 * 承接旧版 ReadStyleDialog / TipConfigDialog 上的样式条目：正文行距、标题行距、标题数字
 * 间距、提示字号，以及章节标题族（标题位置 / 标题字号 / 标题字体 / 标题字重 / 编号分行 /
 * 编号字号 / 标题上下边距）。滑杆进度与配置数值之间的换算全部收口在 [ReadStyleSliders]
 * 纯函数层，本面板只负责：初值读取、滑杆草稿态、回写 [ReadBookConfig] / [ReadTipConfig]、显示文案。
 *
 * 边界：进度越界由换算函数两端夹紧；非有限 / 空值不在本面板猜测，沿用配置层默认值。
 * 面板不持 Activity / View 引用，状态随 Composition 记住；外部配置改动不主动回灌草稿进度。
 * 标题 / 提示自定义颜色选择器仍走旧 TipConfigDialog 颜色链（新皮未重建 Compose 取色器），
 * 本面板不挂出不可写的颜色行。
 */
@Composable
fun ReadStyleConfigPanel(
    // 样式变更回调：每条滑杆回写配置后触发，宿主走壳内既有样式变更/重组路径刷新正文。
    onStyleChanged: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    // 正文行距：数值 [-10, 40] ↔ 进度 [0, 50]，显示倍率文案。
    var lineSpacingProgress by remember {
        mutableIntStateOf(lineSpacingToProgress(ReadBookConfig.lineSpacingExtra))
    }
    // 标题行距：数值 [-20, 30] ↔ 进度 [0, 50]，显示倍率文案。
    var titleLineSpacingProgress by remember {
        mutableIntStateOf(titleLineSpacingToProgress(ReadBookConfig.titleLineSpacingExtra))
    }
    // 标题数字间距：数值 [-50, 100] ↔ 进度 [0, 150]，显示整数间距。
    var titleNumberSpacingProgress by remember {
        mutableIntStateOf(titleNumberSpacingToProgress(ReadBookConfig.titleNumberSpacing))
    }
    // 提示字号：数值 [5, 50] ↔ 进度 [0, 45]，显示整数 sp。
    var tipTextSizeProgress by remember {
        mutableIntStateOf(tipTextSizeToProgress(ReadTipConfig.tipTextSize))
    }

    // ── 章节标题族（旧 TipConfigDialog 标题条目）──
    // 标题位置 0 居左 / 1 居中 / 2 隐藏 / 3 居右，与 ReadBookConfig.titleMode 同序。
    var titleMode by remember { mutableIntStateOf(ReadBookConfig.titleMode.coerceIn(0, 3)) }
    // 标题字号为相对正文字号的偏移量，旧 dsb_title_size / dsb_title_number_size 上限 20。
    var titleSize by remember { mutableIntStateOf(ReadBookConfig.titleSize.coerceIn(0, 20)) }
    var titleNumberSize by remember {
        mutableIntStateOf(ReadBookConfig.titleNumberSize.coerceIn(0, 20))
    }
    // 标题上下边距（dp），旧 dsb_title_top/bottom 上限 100。
    var titleTopSpacing by remember {
        mutableIntStateOf(ReadBookConfig.titleTopSpacing.coerceIn(0, 100))
    }
    var titleBottomSpacing by remember {
        mutableIntStateOf(ReadBookConfig.titleBottomSpacing.coerceIn(0, 100))
    }
    var splitChapterTitle by remember { mutableStateOf(ReadBookConfig.splitChapterTitle) }

    // 标题字重档位：-1 跟随正文 / 0 正常 / 1 粗体 / 2 细体，与 ReadBookConfig.titleBold 同序。
    val titleWeightOptions = listOf(-1, 0, 1, 2)
    var titleBoldTier by remember {
        mutableIntStateOf(
            titleWeightOptions.indexOf(ReadBookConfig.titleBold).takeIf { it >= 0 } ?: 0,
        )
    }
    val titleWeightLabels = remember {
        listOf(context.getString(R.string.title_font_weight_follow)) +
            context.resources.getStringArray(R.array.text_font_weight).toList()
    }
    val titleModeLabels = remember {
        listOf(
            context.getString(R.string.title_left),
            context.getString(R.string.title_center),
            context.getString(R.string.title_hide),
            context.getString(R.string.right),
        )
    }

    // 标题字体循环档：首项跟随正文字体（空路径），其后为私有字体目录内真实字体文件；
    // 扫描口径与正文排版面板共用 [scanInstalledFonts]，条目集合不另造。
    val titleFontEntries = remember {
        val localFonts = scanInstalledFonts(emptyList()).filter { it.systemTypeface < 0 }
        listOf(TypoFontEntry(label = context.getString(R.string.follow_text_font), path = "")) +
            localFonts
    }
    var titleFontIndex by remember {
        mutableIntStateOf(
            titleFontEntries.indexOfFirst { it.path == ReadBookConfig.titleFont }
                .takeIf { it >= 0 } ?: 0,
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        InkStyleSlider(
            label = context.getString(R.string.line_size),
            value = lineSpacingProgress.toFloat(),
            min = 0f,
            max = 50f,
            valueText = lineSpacingDisplayValue(lineSpacingProgress),
            onValueChange = { fraction ->
                val progress = fraction.roundToInt()
                lineSpacingProgress = progress
                ReadBookConfig.lineSpacingExtra = lineSpacingFromProgress(progress)
                onStyleChanged()
            },
        )

        InkStyleSlider(
            label = context.getString(R.string.title_line_spacing),
            value = titleLineSpacingProgress.toFloat(),
            min = 0f,
            max = 50f,
            valueText = titleLineSpacingDisplayValue(titleLineSpacingProgress),
            onValueChange = { fraction ->
                val progress = fraction.roundToInt()
                titleLineSpacingProgress = progress
                ReadBookConfig.titleLineSpacingExtra = titleLineSpacingFromProgress(progress)
                onStyleChanged()
            },
        )

        InkStyleSlider(
            label = context.getString(R.string.title_number_spacing),
            value = titleNumberSpacingProgress.toFloat(),
            min = 0f,
            max = 150f,
            valueText = titleNumberSpacingFromProgress(titleNumberSpacingProgress).toString(),
            onValueChange = { fraction ->
                val progress = fraction.roundToInt()
                titleNumberSpacingProgress = progress
                ReadBookConfig.titleNumberSpacing = titleNumberSpacingFromProgress(progress)
                onStyleChanged()
            },
        )

        // F-2：本滑杆回写 ReadTipConfig.tipTextSize（页眉 / 页脚 / 页码等提示文字字号），
        // 标签必须与被控项一致；不沿用正文「字号」串，避免用户误以为在调正文字号。
        InkStyleSlider(
            label = context.getString(R.string.tip_text_size),
            value = tipTextSizeProgress.toFloat(),
            min = 0f,
            max = 45f,
            valueText = tipTextSizeFromProgress(tipTextSizeProgress).toString(),
            onValueChange = { fraction ->
                val progress = fraction.roundToInt()
                tipTextSizeProgress = progress
                ReadTipConfig.tipTextSize = tipTextSizeFromProgress(progress)
                onStyleChanged()
            },
        )

        // ── 章节标题族：旧 TipConfigDialog 标题条目逐项挂回新皮面板 ──
        TypoCycleRow(
            label = context.getString(R.string.title_mode),
            valueText = titleModeLabels.getOrElse(titleMode) { titleModeLabels.first() },
            onPrev = {
                titleMode = (titleMode - 1 + titleModeLabels.size) % titleModeLabels.size
                ReadBookConfig.titleMode = titleMode
                postEvent(EventBus.UP_CONFIG, arrayListOf(5))
                onStyleChanged()
            },
            onNext = {
                titleMode = (titleMode + 1) % titleModeLabels.size
                ReadBookConfig.titleMode = titleMode
                postEvent(EventBus.UP_CONFIG, arrayListOf(5))
                onStyleChanged()
            },
        )

        InkStyleSlider(
            label = context.getString(R.string.title_size),
            value = titleSize.toFloat(),
            min = 0f,
            max = 20f,
            valueText = titleSize.toString(),
            onValueChange = { fraction ->
                titleSize = fraction.roundToInt().coerceIn(0, 20)
                ReadBookConfig.titleSize = titleSize
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
                onStyleChanged()
            },
        )

        TypoCycleRow(
            label = context.getString(R.string.title_font),
            valueText = titleFontEntries.getOrElse(titleFontIndex) { titleFontEntries.first() }.label,
            onPrev = {
                titleFontIndex = (titleFontIndex - 1 + titleFontEntries.size) % titleFontEntries.size
                ReadBookConfig.titleFont = titleFontEntries[titleFontIndex].path
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
                onStyleChanged()
            },
            onNext = {
                titleFontIndex = (titleFontIndex + 1) % titleFontEntries.size
                ReadBookConfig.titleFont = titleFontEntries[titleFontIndex].path
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
                onStyleChanged()
            },
        )

        TypoCycleRow(
            label = context.getString(R.string.title_font_weight),
            valueText = titleWeightLabels.getOrElse(titleBoldTier) { titleWeightLabels.first() },
            onPrev = {
                titleBoldTier = (titleBoldTier - 1 + titleWeightOptions.size) % titleWeightOptions.size
                ReadBookConfig.titleBold = titleWeightOptions[titleBoldTier]
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
                onStyleChanged()
            },
            onNext = {
                titleBoldTier = (titleBoldTier + 1) % titleWeightOptions.size
                ReadBookConfig.titleBold = titleWeightOptions[titleBoldTier]
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
                onStyleChanged()
            },
        )

        TypoToggleRow(
            label = context.getString(R.string.split_chapter_title),
            checked = splitChapterTitle,
            checkedLabel = context.getString(R.string.toggle_on),
            uncheckedLabel = context.getString(R.string.toggle_off),
            onToggle = {
                splitChapterTitle = !splitChapterTitle
                ReadBookConfig.splitChapterTitle = splitChapterTitle
                postEvent(EventBus.UP_CONFIG, arrayListOf(5))
                onStyleChanged()
            },
        )

        InkStyleSlider(
            label = context.getString(R.string.title_number_size),
            value = titleNumberSize.toFloat(),
            min = 0f,
            max = 20f,
            valueText = titleNumberSize.toString(),
            onValueChange = { fraction ->
                titleNumberSize = fraction.roundToInt().coerceIn(0, 20)
                ReadBookConfig.titleNumberSize = titleNumberSize
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
                onStyleChanged()
            },
        )

        InkStyleSlider(
            label = context.getString(R.string.title_top_spacing),
            value = titleTopSpacing.toFloat(),
            min = 0f,
            max = 100f,
            valueText = "$titleTopSpacing dp",
            onValueChange = { fraction ->
                titleTopSpacing = fraction.roundToInt().coerceIn(0, 100)
                ReadBookConfig.titleTopSpacing = titleTopSpacing
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
                onStyleChanged()
            },
        )

        InkStyleSlider(
            label = context.getString(R.string.title_bottom_spacing),
            value = titleBottomSpacing.toFloat(),
            min = 0f,
            max = 100f,
            valueText = "$titleBottomSpacing dp",
            onValueChange = { fraction ->
                titleBottomSpacing = fraction.roundToInt().coerceIn(0, 100)
                ReadBookConfig.titleBottomSpacing = titleBottomSpacing
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
                onStyleChanged()
            },
        )
    }
}
