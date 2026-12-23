package io.legado.app.ui.book.read.headerfooter

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.constant.EventBus
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ReadTipConfig
import io.legado.app.ui.book.read.ink.ChromeRegion
import io.legado.app.ui.book.read.ink.ChromeSlot
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.utils.postEvent

/**
 * 阅读页页眉 / 页脚面板（X113 基线，X118 补齐未接通项）。
 *
 * 职责口径（与既有 `typography/TypographyPanel` 同族）：
 *  - 初值自 [ReadBookConfig] / [ReadTipConfig] 现读；面板内持有草稿态，模式 / 勾选 / 模板 /
 *    边距 / 分隔线开关立即回写配置字段；
 *  - 每条回写后先发既有 `UP_CONFIG` 总线通知 Chrome 快照观察器重读（旧对话框同口径），再触发
 *    [onStyleChanged]，宿主走既有 `applyStyleChange → layoutIfNeeded` 重组路径刷新正文（不要求重启）；
 *  - 面板不持 Activity / View 引用，不主动落盘（持久化由宿主关闭面板时收口 `ReadBookConfig.save()`）；
 *  - 区间 / 档位 / 占位符校验收口在 [HeaderFooterConfigRange]，越界两端夹紧。
 *
 * 字段回源：
 *  - 页眉模式 `ReadTipConfig.headerMode`（0 随状态栏 / 1 显示 / 2 隐藏）；页脚总开关
 *    `ReadTipConfig.footerMode`（0 显示 / 1 隐藏）。
 *  - 六槽类型编号：`tipHeaderLeft/Middle/Right`、`tipFooterLeft/Middle/Right`（[ReadTipConfig]）。
 *  - 六槽自定义模板：`tipHeaderLeft/Middle/RightTemplate`、`tipFooterLeft/Middle/RightTemplate`。
 *  - 头尾条带八边距：`ReadBookConfig.headerPaddingTop/Bottom/Left/Right`、
 *    `footerPaddingTop/Bottom/Left/Right`（dp）。
 *  - 分隔线开关：`ReadBookConfig.showHeaderLine` / `showFooterLine`。
 *  - 正文四边距 + 上下联动：`ReadBookConfig.paddingTop/Bottom/Left/Right`、`paddingTopBottomLinked`。
 */
@Composable
fun HeaderFooterPanel(
    onStyleChanged: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // ── 草稿初值：自配置单例现读；坏值由区间层在步进时夹紧 ──
    var headerMode by remember { mutableIntStateOf(ReadTipConfig.headerMode) }
    var footerOn by remember {
        mutableStateOf(ReadTipConfig.footerMode != HeaderFooterConfigRange.FOOTER_MODE_HIDE)
    }
    var headerChecked by remember {
        mutableStateOf(
            HeaderFooterConfigRange.headerCandidates.map { it.tip }
                .filter { it in currentHeaderSlots() }
                .toSet(),
        )
    }
    var footerChecked by remember {
        mutableStateOf(
            HeaderFooterConfigRange.footerCandidates.map { it.tip }
                .filter { it in currentFooterSlots() }
                .toSet(),
        )
    }

    // 六槽自定义模板草稿：null 配置落成空串；空串 = 显式清空槽位（与基线同口径）。
    var headerLeftTemplate by remember { mutableStateOf(ReadTipConfig.tipHeaderLeftTemplate ?: "") }
    var headerMiddleTemplate by remember { mutableStateOf(ReadTipConfig.tipHeaderMiddleTemplate ?: "") }
    var headerRightTemplate by remember { mutableStateOf(ReadTipConfig.tipHeaderRightTemplate ?: "") }
    var footerLeftTemplate by remember { mutableStateOf(ReadTipConfig.tipFooterLeftTemplate ?: "") }
    var footerMiddleTemplate by remember { mutableStateOf(ReadTipConfig.tipFooterMiddleTemplate ?: "") }
    var footerRightTemplate by remember { mutableStateOf(ReadTipConfig.tipFooterRightTemplate ?: "") }

    // 头尾条带八边距（dp）。
    var headerPadTop by remember { mutableIntStateOf(ReadBookConfig.headerPaddingTop) }
    var headerPadBottom by remember { mutableIntStateOf(ReadBookConfig.headerPaddingBottom) }
    var headerPadLeft by remember { mutableIntStateOf(ReadBookConfig.headerPaddingLeft) }
    var headerPadRight by remember { mutableIntStateOf(ReadBookConfig.headerPaddingRight) }
    var footerPadTop by remember { mutableIntStateOf(ReadBookConfig.footerPaddingTop) }
    var footerPadBottom by remember { mutableIntStateOf(ReadBookConfig.footerPaddingBottom) }
    var footerPadLeft by remember { mutableIntStateOf(ReadBookConfig.footerPaddingLeft) }
    var footerPadRight by remember { mutableIntStateOf(ReadBookConfig.footerPaddingRight) }

    // 分隔线开关。
    var showHeaderLine by remember { mutableStateOf(ReadBookConfig.showHeaderLine) }
    var showFooterLine by remember { mutableStateOf(ReadBookConfig.showFooterLine) }

    // 正文四边距 + 上下联动开关。
    var bodyPadTop by remember { mutableIntStateOf(ReadBookConfig.paddingTop) }
    var bodyPadBottom by remember { mutableIntStateOf(ReadBookConfig.paddingBottom) }
    var bodyPadLeft by remember { mutableIntStateOf(ReadBookConfig.paddingLeft) }
    var bodyPadRight by remember { mutableIntStateOf(ReadBookConfig.paddingRight) }
    var bodyLinked by remember { mutableStateOf(ReadBookConfig.paddingTopBottomLinked) }

    // 回写后：既有 UP_CONFIG 总线通知 Chrome 快照重读；正文重排走宿主既有样式变更链。
    fun notifyChanged() {
        postEvent(EventBus.UP_CONFIG, arrayListOf(5, 8))
        onStyleChanged()
    }

    fun setHeaderMode(mode: Int) {
        headerMode = mode
        ReadTipConfig.headerMode = mode
        notifyChanged()
    }

    fun setFooterOn(on: Boolean) {
        footerOn = on
        ReadTipConfig.footerMode = if (on) {
            HeaderFooterConfigRange.FOOTER_MODE_SHOW
        } else {
            HeaderFooterConfigRange.FOOTER_MODE_HIDE
        }
        notifyChanged()
    }

    fun toggleHeader(tip: Int) {
        val next = headerChecked.toMutableSet()
        if (tip in next) {
            next.remove(tip)
        } else {
            // 页眉三槽位容量边界：已填满时新勾选不回填，避免静默丢弃。
            if (next.size >= HeaderFooterConfigRange.MAX_SLOTS) return
            next.add(tip)
        }
        val ordered = HeaderFooterConfigRange.headerCandidates.map { it.tip }.filter { it in next }
        val slots = HeaderFooterConfigRange.slotsFor(ordered)
        ReadTipConfig.tipHeaderLeft = slots[0]
        ReadTipConfig.tipHeaderMiddle = slots[1]
        ReadTipConfig.tipHeaderRight = slots[2]
        headerChecked = next
        notifyChanged()
    }

    fun toggleFooter(tip: Int) {
        val next = footerChecked.toMutableSet()
        if (tip in next) {
            next.remove(tip)
        } else {
            if (next.size >= HeaderFooterConfigRange.MAX_SLOTS) return
            next.add(tip)
        }
        val ordered = HeaderFooterConfigRange.footerCandidates.map { it.tip }.filter { it in next }
        val slots = HeaderFooterConfigRange.slotsFor(ordered)
        ReadTipConfig.tipFooterLeft = slots[0]
        ReadTipConfig.tipFooterMiddle = slots[1]
        ReadTipConfig.tipFooterRight = slots[2]
        footerChecked = next
        notifyChanged()
    }

    fun applyTemplate(region: ChromeRegion, slot: ChromeSlot, value: String) {
        when (region to slot) {
            ChromeRegion.Header to ChromeSlot.Left -> {
                headerLeftTemplate = value; ReadTipConfig.tipHeaderLeftTemplate = value
            }

            ChromeRegion.Header to ChromeSlot.Middle -> {
                headerMiddleTemplate = value; ReadTipConfig.tipHeaderMiddleTemplate = value
            }

            ChromeRegion.Header to ChromeSlot.Right -> {
                headerRightTemplate = value; ReadTipConfig.tipHeaderRightTemplate = value
            }

            ChromeRegion.Footer to ChromeSlot.Left -> {
                footerLeftTemplate = value; ReadTipConfig.tipFooterLeftTemplate = value
            }

            ChromeRegion.Footer to ChromeSlot.Middle -> {
                footerMiddleTemplate = value; ReadTipConfig.tipFooterMiddleTemplate = value
            }

            ChromeRegion.Footer to ChromeSlot.Right -> {
                footerRightTemplate = value; ReadTipConfig.tipFooterRightTemplate = value
            }

            else -> return
        }
        notifyChanged()
    }

    fun applyStripPadding(side: StripSide, value: Int) {
        // 上下走 TB 量程 [0,400]，左右走 LR 量程 [0,100]，与正文边距量程同口径。
        val (min, max) = when (side) {
            StripSide.HeaderTop, StripSide.HeaderBottom,
            StripSide.FooterTop, StripSide.FooterBottom ->
                HeaderFooterConfigRange.PADDING_TB_MIN to HeaderFooterConfigRange.PADDING_TB_MAX

            StripSide.HeaderLeft, StripSide.HeaderRight,
            StripSide.FooterLeft, StripSide.FooterRight ->
                HeaderFooterConfigRange.PADDING_LR_MIN to HeaderFooterConfigRange.PADDING_LR_MAX
        }
        val clamped = value.coerceIn(min, max)
        when (side) {
            StripSide.HeaderTop -> {
                headerPadTop = clamped; ReadBookConfig.headerPaddingTop = clamped
            }

            StripSide.HeaderBottom -> {
                headerPadBottom = clamped; ReadBookConfig.headerPaddingBottom = clamped
            }

            StripSide.HeaderLeft -> {
                headerPadLeft = clamped; ReadBookConfig.headerPaddingLeft = clamped
            }

            StripSide.HeaderRight -> {
                headerPadRight = clamped; ReadBookConfig.headerPaddingRight = clamped
            }

            StripSide.FooterTop -> {
                footerPadTop = clamped; ReadBookConfig.footerPaddingTop = clamped
            }

            StripSide.FooterBottom -> {
                footerPadBottom = clamped; ReadBookConfig.footerPaddingBottom = clamped
            }

            StripSide.FooterLeft -> {
                footerPadLeft = clamped; ReadBookConfig.footerPaddingLeft = clamped
            }

            StripSide.FooterRight -> {
                footerPadRight = clamped; ReadBookConfig.footerPaddingRight = clamped
            }
        }
        notifyChanged()
    }

    fun applyHeaderLine(on: Boolean) {
        showHeaderLine = on
        ReadBookConfig.showHeaderLine = on
        notifyChanged()
    }

    fun applyFooterLine(on: Boolean) {
        showFooterLine = on
        ReadBookConfig.showFooterLine = on
        notifyChanged()
    }

    fun applyBodyLinked(on: Boolean) {
        bodyLinked = on
        ReadBookConfig.paddingTopBottomLinked = on
        // 联动打开瞬间：下边距跟随上边距收口，避免两值长期分叉。
        if (on) {
            bodyPadBottom = bodyPadTop
            ReadBookConfig.paddingBottom = bodyPadTop
        }
        notifyChanged()
    }

    fun applyBodyPadding(side: BodySide, value: Int) {
        val clamped = value.coerceIn(
            HeaderFooterConfigRange.PADDING_TB_MIN,
            HeaderFooterConfigRange.PADDING_TB_MAX,
        )
        when (side) {
            BodySide.Top -> {
                bodyPadTop = clamped
                ReadBookConfig.paddingTop = clamped
                if (bodyLinked) {
                    bodyPadBottom = clamped
                    ReadBookConfig.paddingBottom = clamped
                }
            }

            BodySide.Bottom -> {
                bodyPadBottom = clamped
                ReadBookConfig.paddingBottom = clamped
                if (bodyLinked) {
                    bodyPadTop = clamped
                    ReadBookConfig.paddingTop = clamped
                }
            }

            BodySide.Left -> {
                bodyPadLeft = clamped
                ReadBookConfig.paddingLeft = clamped
            }

            BodySide.Right -> {
                bodyPadRight = clamped
                ReadBookConfig.paddingRight = clamped
            }
        }
        notifyChanged()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // ── 页眉 ──
        PanelSectionCaption("页眉")
        HeaderModeRow(
            mode = headerMode,
            onSelect = { setHeaderMode(it) },
        )
        HeaderFooterConfigRange.headerCandidates.forEach { candidate ->
            ItemChipRow(
                label = candidate.label,
                checked = candidate.tip in headerChecked,
                enabled = candidate.tip in headerChecked ||
                    headerChecked.size < HeaderFooterConfigRange.MAX_SLOTS,
                onClick = { toggleHeader(candidate.tip) },
            )
        }
        TemplateEditorRow(
            caption = "页眉左槽模板",
            value = headerLeftTemplate,
            onValue = { applyTemplate(ChromeRegion.Header, ChromeSlot.Left, it) },
        )
        TemplateEditorRow(
            caption = "页眉中槽模板",
            value = headerMiddleTemplate,
            onValue = { applyTemplate(ChromeRegion.Header, ChromeSlot.Middle, it) },
        )
        TemplateEditorRow(
            caption = "页眉右槽模板",
            value = headerRightTemplate,
            onValue = { applyTemplate(ChromeRegion.Header, ChromeSlot.Right, it) },
        )

        // ── 页脚 ──
        PanelSectionCaption("页脚")
        MasterSwitchRow(
            label = "页脚",
            checked = footerOn,
            onToggle = { setFooterOn(!footerOn) },
        )
        HeaderFooterConfigRange.footerCandidates.forEach { candidate ->
            ItemChipRow(
                label = candidate.label,
                checked = candidate.tip in footerChecked,
                enabled = candidate.tip in footerChecked ||
                    footerChecked.size < HeaderFooterConfigRange.MAX_SLOTS,
                onClick = { toggleFooter(candidate.tip) },
            )
        }
        TemplateEditorRow(
            caption = "页脚左槽模板",
            value = footerLeftTemplate,
            onValue = { applyTemplate(ChromeRegion.Footer, ChromeSlot.Left, it) },
        )
        TemplateEditorRow(
            caption = "页脚中槽模板",
            value = footerMiddleTemplate,
            onValue = { applyTemplate(ChromeRegion.Footer, ChromeSlot.Middle, it) },
        )
        TemplateEditorRow(
            caption = "页脚右槽模板",
            value = footerRightTemplate,
            onValue = { applyTemplate(ChromeRegion.Footer, ChromeSlot.Right, it) },
        )

        // ── 头尾条带八边距（dp）──
        PanelSectionCaption("条带边距")
        PaddingStepperRow(
            label = "页眉上边距",
            value = headerPadTop,
            min = HeaderFooterConfigRange.PADDING_TB_MIN,
            max = HeaderFooterConfigRange.PADDING_TB_MAX,
            onValue = { applyStripPadding(StripSide.HeaderTop, it) },
        )
        PaddingStepperRow(
            label = "页眉下边距",
            value = headerPadBottom,
            min = HeaderFooterConfigRange.PADDING_TB_MIN,
            max = HeaderFooterConfigRange.PADDING_TB_MAX,
            onValue = { applyStripPadding(StripSide.HeaderBottom, it) },
        )
        PaddingStepperRow(
            label = "页眉左边距",
            value = headerPadLeft,
            min = HeaderFooterConfigRange.PADDING_LR_MIN,
            max = HeaderFooterConfigRange.PADDING_LR_MAX,
            onValue = { applyStripPadding(StripSide.HeaderLeft, it) },
        )
        PaddingStepperRow(
            label = "页眉右边距",
            value = headerPadRight,
            min = HeaderFooterConfigRange.PADDING_LR_MIN,
            max = HeaderFooterConfigRange.PADDING_LR_MAX,
            onValue = { applyStripPadding(StripSide.HeaderRight, it) },
        )
        PaddingStepperRow(
            label = "页脚上边距",
            value = footerPadTop,
            min = HeaderFooterConfigRange.PADDING_TB_MIN,
            max = HeaderFooterConfigRange.PADDING_TB_MAX,
            onValue = { applyStripPadding(StripSide.FooterTop, it) },
        )
        PaddingStepperRow(
            label = "页脚下边距",
            value = footerPadBottom,
            min = HeaderFooterConfigRange.PADDING_TB_MIN,
            max = HeaderFooterConfigRange.PADDING_TB_MAX,
            onValue = { applyStripPadding(StripSide.FooterBottom, it) },
        )
        PaddingStepperRow(
            label = "页脚左边距",
            value = footerPadLeft,
            min = HeaderFooterConfigRange.PADDING_LR_MIN,
            max = HeaderFooterConfigRange.PADDING_LR_MAX,
            onValue = { applyStripPadding(StripSide.FooterLeft, it) },
        )
        PaddingStepperRow(
            label = "页脚右边距",
            value = footerPadRight,
            min = HeaderFooterConfigRange.PADDING_LR_MIN,
            max = HeaderFooterConfigRange.PADDING_LR_MAX,
            onValue = { applyStripPadding(StripSide.FooterRight, it) },
        )

        // ── 分隔线开关 ──
        PanelSectionCaption("分隔线")
        SwitchRow(
            label = "页眉分隔线",
            checked = showHeaderLine,
            onToggle = { applyHeaderLine(!showHeaderLine) },
        )
        SwitchRow(
            label = "页脚分隔线",
            checked = showFooterLine,
            onToggle = { applyFooterLine(!showFooterLine) },
        )

        // ── 正文留白（正文四边距 + 上下联动）──
        PanelSectionCaption("正文留白")
        SwitchRow(
            label = "上下边距联动",
            checked = bodyLinked,
            onToggle = { applyBodyLinked(!bodyLinked) },
        )
        PaddingStepperRow(
            label = "上边距",
            value = bodyPadTop,
            min = HeaderFooterConfigRange.PADDING_TB_MIN,
            max = HeaderFooterConfigRange.PADDING_TB_MAX,
            onValue = { applyBodyPadding(BodySide.Top, it) },
        )
        PaddingStepperRow(
            label = "下边距",
            value = bodyPadBottom,
            min = HeaderFooterConfigRange.PADDING_TB_MIN,
            max = HeaderFooterConfigRange.PADDING_TB_MAX,
            onValue = { applyBodyPadding(BodySide.Bottom, it) },
        )
        PaddingStepperRow(
            label = "左边距",
            value = bodyPadLeft,
            min = HeaderFooterConfigRange.PADDING_LR_MIN,
            max = HeaderFooterConfigRange.PADDING_LR_MAX,
            onValue = { applyBodyPadding(BodySide.Left, it) },
        )
        PaddingStepperRow(
            label = "右边距",
            value = bodyPadRight,
            min = HeaderFooterConfigRange.PADDING_LR_MIN,
            max = HeaderFooterConfigRange.PADDING_LR_MAX,
            onValue = { applyBodyPadding(BodySide.Right, it) },
        )
    }
}

/** 条带八边距方向枚举（页眉 / 页脚各上下左右）。 */
private enum class StripSide { HeaderTop, HeaderBottom, HeaderLeft, HeaderRight, FooterTop, FooterBottom, FooterLeft, FooterRight }

/** 正文四边距方向枚举。 */
private enum class BodySide { Top, Bottom, Left, Right }

/** 当前页眉三槽类型编号（现读配置，不存镜像）。 */
private fun currentHeaderSlots(): List<Int> = listOf(
    ReadTipConfig.tipHeaderLeft,
    ReadTipConfig.tipHeaderMiddle,
    ReadTipConfig.tipHeaderRight,
)

/** 当前页脚三槽类型编号（现读配置，不存镜像）。 */
private fun currentFooterSlots(): List<Int> = listOf(
    ReadTipConfig.tipFooterLeft,
    ReadTipConfig.tipFooterMiddle,
    ReadTipConfig.tipFooterRight,
)

/** 小节标题（次阶文案，不参与步进）。 */
@Composable
private fun PanelSectionCaption(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            color = ComponentTokens.textTertiary,
            fontSize = 12.sp,
            fontFamily = InkFonts.composeFamily,
        ),
    )
}

/** 页眉模式三态行：随状态栏（0）/ 显示（1）/ 隐藏（2）。 */
@Composable
private fun HeaderModeRow(
    mode: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            text = "页眉模式",
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.weight(1f),
        )
        ModeChip("随状态栏", active = mode == HeaderFooterConfigRange.HEADER_MODE_FOLLOW) {
            onSelect(HeaderFooterConfigRange.HEADER_MODE_FOLLOW)
        }
        ModeChip("显示", active = mode == HeaderFooterConfigRange.HEADER_MODE_SHOW) {
            onSelect(HeaderFooterConfigRange.HEADER_MODE_SHOW)
        }
        ModeChip("隐藏", active = mode == HeaderFooterConfigRange.HEADER_MODE_HIDE) {
            onSelect(HeaderFooterConfigRange.HEADER_MODE_HIDE)
        }
    }
}

/** 模式小芯片：激活暖金描边底 / 非激活降透明度；无 ripple。 */
@Composable
private fun ModeChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 72.dp, height = 32.dp)
            .alpha(if (active) 1f else ComponentTokens.disabledAlpha)
            .background(ComponentTokens.bgSurface)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (active) ComponentTokens.brandGold else ComponentTokens.textPrimary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

/** 总开关行：标签 + 显示 / 隐藏二态开关。 */
@Composable
private fun MasterSwitchRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(width = 88.dp, height = 32.dp)
                .background(ComponentTokens.bgSurface)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggle,
                ),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = if (checked) "显示" else "隐藏",
                style = TextStyle(
                    color = if (checked) ComponentTokens.brandGold else ComponentTokens.textPrimary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }
    }
}

/** 布尔开关行（分隔线 / 联动复用）：标签 + 开 / 关芯片。 */
@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(width = 56.dp, height = 32.dp)
                .background(ComponentTokens.bgSurface)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggle,
                ),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = if (checked) "开" else "关",
                style = TextStyle(
                    color = if (checked) ComponentTokens.brandGold else ComponentTokens.textPrimary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }
    }
}

/** 多选项条目行：标签 + 开 / 关芯片；禁用时降透明度，不响应点击。 */
@Composable
private fun ItemChipRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier
                .weight(1f)
                .alpha(if (enabled) 1f else ComponentTokens.disabledAlpha),
        )
        Box(
            modifier = Modifier
                .size(width = 56.dp, height = 32.dp)
                .alpha(if (enabled) 1f else ComponentTokens.disabledAlpha)
                .background(ComponentTokens.bgSurface)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = enabled,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = if (checked) "开" else "关",
                style = TextStyle(
                    color = if (checked) ComponentTokens.brandGold else ComponentTokens.textPrimary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }
    }
}

/**
 * 单槽模板编辑行：静态文字 / 占位符可直接录入；占位符白名单见提示行。
 *
 * 非法（未在册）占位符不在此拦截；渲染层 `InkChromeSix.resolveTemplate` 对含非法占位符的
 * 自定义模板回落旧类型原始模板，未知 `{xxx}` 不上屏。规则层 [HeaderFooterConfigRange.unknownPlaceholders]
 * 只做识别，供面板标记 / 提示复用。
 */
@Composable
private fun TemplateEditorRow(
    caption: String,
    value: String,
    onValue: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        BasicText(
            text = caption,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        BasicTextField(
            value = value,
            onValueChange = onValue,
            singleLine = false,
            textStyle = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .background(ComponentTokens.bgSurface)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        )
        BasicText(
            text = "可用占位符：" + HeaderFooterConfigRange.validPlaceholders.joinToString(" "),
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = 11.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

/** 边距步进行：整数 dp，两端到限时按钮禁用。 */
@Composable
private fun PaddingStepperRow(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    onValue: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.weight(1f),
        )
        StepperButton(
            symbol = "−",
            enabled = value > min,
            onClick = {
                onValue(HeaderFooterConfigRange.stepDown(
                    value, min, max, HeaderFooterConfigRange.PADDING_STEP,
                ))
            },
        )
        BasicText(
            text = "$value dp",
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        StepperButton(
            symbol = "+",
            enabled = value < max,
            onClick = {
                onValue(HeaderFooterConfigRange.stepUp(
                    value, min, max, HeaderFooterConfigRange.PADDING_STEP,
                ))
            },
        )
    }
}

/** 圆形步进按钮：暖金描边底 / 禁用降透明度；无 ripple。 */
@Composable
private fun StepperButton(
    symbol: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    // 按符号方向取可读描述：「+」加大一档，「−」减小一档。
    val description = stringResource(
        if (symbol == "+") R.string.stepper_step_up else R.string.stepper_step_down,
    )
    Box(
        modifier = Modifier
            // 命中区与视觉分离：外层最小 48dp×48dp 触控目标，内层保留原 32dp 视觉。
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics {
                role = Role.Button
                contentDescription = description
                if (!enabled) disabled()
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .alpha(if (enabled) 1f else ComponentTokens.disabledAlpha)
                .background(ComponentTokens.bgSurface),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = symbol,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }
    }
}
