package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.constant.AppConst
import io.legado.app.help.config.ReadTipConfig
import io.legado.app.help.config.ReaderInfoPart
import io.legado.app.help.config.ReaderInfoTemplate
import io.legado.app.help.config.ReaderInfoValues
import io.legado.app.model.ReadBook
import io.legado.app.utils.sysBattery
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import java.util.Date

/**
 * 新壳阅读提示条（旧 PageView 头 / 尾 [ReaderInfoView] 的 Compose 等价物）。
 *
 * 〔为什么需要本件〕旧壳提示字号 [ReadTipConfig.tipTextSize] 一直有头 / 尾信息栏消费；
 * 新壳初版只挂了顶栏章节名与底栏按钮，提示模板（书名 / 章节 / 时间 / 电量 / 页码 / 进度）
 * 没有任何上屏出口，拖「提示字号」滑杆只改配置、可见度量不变（半假功能）。本件把六个槽位
 * （头左 / 中 / 右、尾左 / 中 / 右）按既有模板解析后渲染成两条轻提示行，字号现读
 * [ReadTipConfig.tipTextSize]，配色 / 字体沿用 [InkTokens] 与 [InkFonts] 既有令牌。
 *
 * 数据口径（R5）：书名 / 章节 / 页码 / 进度全部从 [ReadBook] 现读，本件不存第二份镜像；
 * 电量读 [Context.sysBattery]，时间按半分钟节拍刷新到 HH:mm，不落全局时钟状态。
 *
 * 边界：模板里的电量图标（无位数）在 Compose 文字面本批不画电池轮廓，槽位留空，不伪造图标；
 * 带数值的电量位渲染为「nn%」。空模板 / 空值不产出占位文案。
 */

/** 头部提示行：对应旧壳头栏左 / 中 / 右三个信息槽位。 */
@Composable
fun InkHeaderTipBar(progress: Float, modifier: Modifier = Modifier) {
    val values = rememberTipValues(progress)
    TipRow(
        left = resolveSlot(ReadTipConfig.tipHeaderLeftTemplate, ReadTipConfig.tipHeaderLeft, values),
        middle = resolveSlot(ReadTipConfig.tipHeaderMiddleTemplate, ReadTipConfig.tipHeaderMiddle, values),
        right = resolveSlot(ReadTipConfig.tipHeaderRightTemplate, ReadTipConfig.tipHeaderRight, values),
        modifier = modifier,
    )
}

/** 尾部提示行：对应旧壳尾栏左 / 中 / 右三个信息槽位。 */
@Composable
fun InkFooterTipBar(progress: Float, modifier: Modifier = Modifier) {
    val values = rememberTipValues(progress)
    TipRow(
        left = resolveSlot(ReadTipConfig.tipFooterLeftTemplate, ReadTipConfig.tipFooterLeft, values),
        middle = resolveSlot(ReadTipConfig.tipFooterMiddleTemplate, ReadTipConfig.tipFooterMiddle, values),
        right = resolveSlot(ReadTipConfig.tipFooterRightTemplate, ReadTipConfig.tipFooterRight, values),
        modifier = modifier,
    )
}

/**
 * 单条提示行：左 / 中 / 右三段 BasicText，字号统一取提示字号配置；
 * 文案超单行省略，不顶破版心。
 */
@Composable
private fun TipRow(left: String, middle: String, right: String, modifier: Modifier = Modifier) {
    // 提示字号是本滑杆的唯一可见度量落点：拖滑杆改 ReadTipConfig.tipTextSize，本行字号随之变化。
    val tipSize: TextUnit = ReadTipConfig.tipTextSize.sp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            text = left,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = tipStyle(tipSize),
        )
        BasicText(
            text = middle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = tipStyle(tipSize),
        )
        BasicText(
            text = right,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = tipStyle(tipSize),
        )
    }
}

/** 提示文字样式：次阶色随当前预设色板 + 正文宋体族，字号由调用方传入；不另立色值 / 字体。 */
@Composable
private fun tipStyle(fontSize: TextUnit): TextStyle {
    val palette = LocalD20Palette.current
    return TextStyle(
        fontFamily = InkFonts.composeFamily,
        fontSize = fontSize,
        color = palette.muted,
    )
}

/**
 * 组装模板解析所需的信息值；时间随半分钟节拍刷新，电量每次重组现读。
 * 章节未加载 / 页数为 0 时页码回落「-」，不出空白态或崩溃。
 */
@Composable
private fun rememberTipValues(progress: Float): ReaderInfoValues {
    val context = LocalContext.current
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            tick = System.currentTimeMillis()
            delay(30_000)
        }
    }
    return remember(tick, progress) {
        val book = ReadBook.book
        val chapter = ReadBook.curTextChapter
        val totalPages = chapter?.pageSize?.takeIf { it > 0 }?.toString() ?: "-"
        ReaderInfoValues(
            bookName = book?.name.orEmpty(),
            chapterTitle = chapter?.title.orEmpty(),
            time = AppConst.timeFormat.format(Date(tick)),
            battery = context.sysBattery,
            page = (ReadBook.durPageIndex + 1).toString(),
            totalPages = totalPages,
            readProgress = "${(progress * 100).roundToInt()}%",
            chapter = (ReadBook.durChapterIndex + 1).toString(),
            totalChapters = ReadBook.chapterSize.coerceAtLeast(1).toString(),
        )
    }
}

/** 解析单个槽位：模板优先，空模板回落旧 legacy 槽位映射；图标位压平为纯文本。 */
private fun resolveSlot(
    template: String?,
    legacy: Int,
    values: ReaderInfoValues,
): String {
    val resolved = ReadTipConfig.effectiveTemplate(template, legacy)
    if (resolved.isBlank()) return ""
    return ReaderInfoTemplate.parse(resolved, values).joinToString("") { part ->
        when (part) {
            is ReaderInfoPart.Text -> part.value
            // 无位数电量图标：本批 Compose 文字面不画轮廓图标；带位数位给「nn%」。
            is ReaderInfoPart.BatteryIcon ->
                if (part.showLevel) "${part.level.coerceIn(0, 100)}%" else ""
        }
    }
}
