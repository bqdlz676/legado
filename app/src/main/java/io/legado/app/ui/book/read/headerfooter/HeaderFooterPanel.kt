package io.legado.app.ui.book.read.headerfooter

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.constant.EventBus
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ReadTipConfig
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.utils.postEvent

/**
 * 阅读页页眉 / 页脚面板（X113）。
 *
 * 职责口径（与既有 `typography/TypographyPanel` 同族）：
 *  - 初值自 [ReadBookConfig] / [ReadTipConfig] 现读；面板内持有草稿态，开关 / 勾选 / 步进立即回写配置字段；
 *  - 每条回写后先发既有 `UP_CONFIG` 总线通知 Chrome 快照观察器重读（旧对话框同口径），再触发
 *    [onStyleChanged]，宿主走既有 `applyStyleChange → layoutIfNeeded` 重组路径刷新正文（不要求重启）；
 *  - 面板不持 Activity / View 引用，不主动落盘（持久化由宿主关闭面板时收口 `ReadBookConfig.save()`）；
 *  - 区间 / 档位收口在 [HeaderFooterConfigRange]，越界两端夹紧。
 *
 * 字段回源：
 *  - 页眉总开关 `ReadTipConfig.headerMode`（1 显示 / 2 隐藏）；页脚总开关 `ReadTipConfig.footerMode`（0 显示 / 1 隐藏）。
 *  - 六槽类型编号：`tipHeaderLeft/Middle/Right`、`tipFooterLeft/Middle/Right`（[ReadTipConfig]）。
 *  - 正文边距：`ReadBookConfig.paddingTop/Bottom/Left/Right`（dp）。
 */
@Composable
fun HeaderFooterPanel(
    onStyleChanged: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // ── 草稿初值：自配置单例现读；坏值由区间层在步进时夹紧 ──
    var headerOn by remember {
        mutableStateOf(ReadTipConfig.headerMode != HeaderFooterConfigRange.HEADER_MODE_HIDE)
    }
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
    var paddingTop by remember { mutableIntStateOf(ReadBookConfig.paddingTop) }
    var paddingBottom by remember { mutableIntStateOf(ReadBookConfig.paddingBottom) }
    var paddingLeft by remember { mutableIntStateOf(ReadBookConfig.paddingLeft) }
    var paddingRight by remember { mutableIntStateOf(ReadBookConfig.paddingRight) }

    // 回写后：既有 UP_CONFIG 总线通知 Chrome 快照重读；正文重排走宿主既有样式变更链。
    fun notifyChanged() {
        postEvent(EventBus.UP_CONFIG, arrayListOf(5, 8))
        onStyleChanged()
    }

    fun setHeaderOn(on: Boolean) {
        headerOn = on
        ReadTipConfig.headerMode = if (on) {
            HeaderFooterConfigRange.HEADER_MODE_SHOW
        } else {
            HeaderFooterConfigRange.HEADER_MODE_HIDE
        }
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

    fun applyPaddingTop(value: Int) {
        paddingTop = value
        ReadBookConfig.paddingTop = value
        notifyChanged()
    }

    fun applyPaddingBottom(value: Int) {
        paddingBottom = value
        ReadBookConfig.paddingBottom = value
        notifyChanged()
    }

    fun applyPaddingLeft(value: Int) {
        paddingLeft = value
        ReadBookConfig.paddingLeft = value
        notifyChanged()
    }

    fun applyPaddingRight(value: Int) {
        paddingRight = value
        ReadBookConfig.paddingRight = value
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
        MasterSwitchRow(
            label = "页眉",
            checked = headerOn,
            onToggle = { setHeaderOn(!headerOn) },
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

        // ── 页边留白（正文区四边，dp）──
        PanelSectionCaption("页边留白")
        PaddingStepperRow(
            label = "上边距",
            value = paddingTop,
            min = HeaderFooterConfigRange.PADDING_TB_MIN,
            max = HeaderFooterConfigRange.PADDING_TB_MAX,
            onValue = { applyPaddingTop(it) },
        )
        PaddingStepperRow(
            label = "下边距",
            value = paddingBottom,
            min = HeaderFooterConfigRange.PADDING_TB_MIN,
            max = HeaderFooterConfigRange.PADDING_TB_MAX,
            onValue = { applyPaddingBottom(it) },
        )
        PaddingStepperRow(
            label = "左边距",
            value = paddingLeft,
            min = HeaderFooterConfigRange.PADDING_LR_MIN,
            max = HeaderFooterConfigRange.PADDING_LR_MAX,
            onValue = { applyPaddingLeft(it) },
        )
        PaddingStepperRow(
            label = "右边距",
            value = paddingRight,
            min = HeaderFooterConfigRange.PADDING_LR_MIN,
            max = HeaderFooterConfigRange.PADDING_LR_MAX,
            onValue = { applyPaddingRight(it) },
        )
    }
}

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
            fontFamily = FontFamily.Serif,
        ),
    )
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
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(width = 88.dp, height = 32.dp)
                .background(ComponentTokens.bgSurface)
                .clickable(indication = null, onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = if (checked) "显示" else "隐藏",
                style = TextStyle(
                    color = if (checked) ComponentTokens.brandGold else ComponentTokens.textPrimary,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.SansSerif,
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
                fontFamily = FontFamily.Serif,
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
                .clickable(enabled = enabled, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = if (checked) "开" else "关",
                style = TextStyle(
                    color = if (checked) ComponentTokens.brandGold else ComponentTokens.textPrimary,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.SansSerif,
                ),
            )
        }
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
                fontFamily = FontFamily.Serif,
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
                fontFamily = FontFamily.SansSerif,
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
    Box(
        modifier = Modifier
            .size(32.dp)
            .alpha(if (enabled) 1f else ComponentTokens.disabledAlpha)
            .background(ComponentTokens.bgSurface)
            .clickable(enabled = enabled, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = symbol,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 16.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
    }
}
