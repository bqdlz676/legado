package io.legado.app.ui.autoTask.ink

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.card.SettingRowCard
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.components.ToolSectionLabel
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.config.settings.ListPickSheet
import io.legado.app.ui.config.settings.TextEditSheet

/**
 * 落文 · 零操作自动找书壳主页。
 *
 * 版面（N-021）：状态一行 + 朱砂主开关 → 最近找到的书卷横向列表（空态给引导）→
 * 找书设置（频率 / 书源范围 / 仅 Wi-Fi / 自动入架 / 关键词）→ 高级手动任务折叠入口。
 *
 * 视觉：绢帛底、墨色层次、暖金细线、宋体标题；不引 Material 水波纹 / 大圆角 / 彩色实心块 /
 * 进度百分比。色值只取 [CardTokens] / [ComponentTokens]，本页不内联 hex。
 */
// 仅同模块宿主 AutoTaskActivity 调用；internal 签名仍可跨包访问，同时不暴露 internal 的 InkFindState / FoundBook。
@Composable
internal fun InkFindShell(
    state: InkFindState,
    onBack: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onRunNow: () -> Unit,
    onOpenBook: (FoundBook) -> Unit,
    onSetFrequency: (String) -> Unit,
    onSetSourceGroup: (String) -> Unit,
    onSetWifiOnly: (Boolean) -> Unit,
    onSetAutoShelf: (Boolean) -> Unit,
    onSetShelfLimit: (Int) -> Unit,
    onSetKeyword: (String) -> Unit,
    onOpenAdvanced: () -> Unit,
) {
    var frequencyOpen by remember { mutableStateOf(false) }
    var groupOpen by remember { mutableStateOf(false) }
    var keywordOpen by remember { mutableStateOf(false) }
    var shelfLimitOpen by remember { mutableStateOf(false) }

    ToolPageScaffold(title = "自动找书", onBack = onBack) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
        ) {
            HeroBlock(
                state = state,
                onToggleMaster = onToggleMaster,
                onRunNow = onRunNow,
            )

            FoundBooksSection(
                state = state,
                onOpenBook = onOpenBook,
                onRunNow = onRunNow,
            )

            ToolSectionLabel("找书设置")
            SettingRowCard(
                title = "频率",
                value = state.frequencyLabel,
                showArrow = true,
                onClick = { frequencyOpen = true },
            )
            SettingRowCard(
                title = "书源范围",
                value = state.sourceGroupLabel,
                showArrow = true,
                onClick = { groupOpen = true },
            )
            SettingRowCard(
                title = "仅 Wi-Fi",
                checked = state.wifiOnly,
                onCheckedChange = onSetWifiOnly,
            )
            SettingRowCard(
                title = "自动入架",
                checked = state.autoShelf,
                onCheckedChange = onSetAutoShelf,
            )
            SettingRowCard(
                title = "每轮入架上限",
                value = state.shelfLimitLabel,
                showArrow = true,
                onClick = { shelfLimitOpen = true },
            )
            SettingRowCard(
                title = "关键词",
                value = state.keyword.ifBlank { "未设置" },
                showArrow = true,
                onClick = { keywordOpen = true },
                showDivider = false,
            )

            // 高级入口：原手动建 / 编辑 / 调试 / 导入任务能力收在此处，点进既有管理页。
            SettingRowCard(
                title = "高级 · 手动任务",
                value = "规则 · 脚本 · 调试",
                showArrow = true,
                onClick = onOpenAdvanced,
                showDivider = false,
            )
        }
    }

    if (frequencyOpen) {
        ListPickSheet(
            visible = true,
            title = "找书频率",
            entries = frequencyPresets.map { it.label },
            values = frequencyPresets.map { it.cron },
            current = state.frequencyCron,
            onPick = onSetFrequency,
            onDismiss = { frequencyOpen = false },
        )
    }

    if (groupOpen) {
        val groups = listOf("") + state.sourceGroups
        ListPickSheet(
            visible = true,
            title = "书源范围",
            entries = groups.map { it.ifBlank { "全部书源" } },
            values = groups,
            current = state.sourceGroup,
            onPick = onSetSourceGroup,
            onDismiss = { groupOpen = false },
        )
    }

    if (keywordOpen) {
        TextEditSheet(
            visible = true,
            title = "找书关键词",
            initial = state.keyword,
            hint = "如：史记、诗经",
            onConfirm = onSetKeyword,
            onDismiss = { keywordOpen = false },
        )
    }

    if (shelfLimitOpen) {
        ListPickSheet(
            visible = true,
            title = "每轮入架上限",
            entries = shelfLimitPresets.map { it.first },
            values = shelfLimitPresets.map { it.second.toString() },
            current = state.shelfLimit.toString(),
            onPick = { onSetShelfLimit(it.toIntOrNull() ?: 0) },
            onDismiss = { shelfLimitOpen = false },
        )
    }
}

/** 主页状态卡：左状态文案，右朱砂主开关；下方给一轮手动找书入口。 */
@Composable
private fun HeroBlock(
    state: InkFindState,
    onToggleMaster: (Boolean) -> Unit,
    onRunNow: () -> Unit,
) {
    val statusText = when {
        state.running -> "正在找书…"
        state.offline -> "离线 · 已保留缓存"
        !state.masterOn -> "未开启"
        state.lastFoundCount > 0 -> "上次找到 ${state.lastFoundCount} 本"
        else -> "待命"
    }
    val subtitle = state.message ?: if (state.lastRunAt > 0L) "上次找书见下方书卷" else "开启后自动发现新书"

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CardTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(
                    text = statusText,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = CardTokens.text16,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                BasicText(
                    text = subtitle,
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = CardTokens.text12,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                Spacer(Modifier.height(4.dp))
                InkButton(
                    text = if (state.running) "找书中…" else "现在找一轮",
                    onClick = onRunNow,
                    variant = InkButtonVariant.SECONDARY,
                    enabled = !state.running,
                )
            }
            Spacer(Modifier.width(12.dp))
            CinnabarSwitch(checked = state.masterOn, onToggle = onToggleMaster)
        }
    }
}

/** 最近找到书卷横向列表；无结果时回落引导空态，不留白。 */
@Composable
private fun FoundBooksSection(
    state: InkFindState,
    onOpenBook: (FoundBook) -> Unit,
    onRunNow: () -> Unit,
) {
    if (state.found.isEmpty()) {
        InkEmptyState(
            message = if (state.offline) "离线中，暂无可展示的缓存" else "还没找到，点这里现在找一轮",
            offline = state.offline,
            state = if (state.offline) ComponentVisualState.OFFLINE else ComponentVisualState.EMPTY,
            actionLabel = "现在找一轮",
            onAction = onRunNow,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }

    val configuration = LocalConfiguration.current
    // 书脊卡高沿用 BookCard 自身 0.42 屏高口径；横向列表只给同高槽位，避免裁切。
    val rowHeight = configuration.screenHeightDp * 0.42f
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText(
            text = "最近找到",
            style = TextStyle(
                color = ComponentTokens.stoneBlue,
                fontSize = CardTokens.text14,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
            ),
        )
        LazyRow(
            Modifier
                .fillMaxWidth()
                .height(rowHeight.dp),
            horizontalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
        ) {
            items(state.found, key = { it.bookUrl }) { book ->
                InkFindBookCard(book = book, onClick = { onOpenBook(book) })
            }
        }
    }
}

/** 朱砂主开关：开启走朱砂 accent，关闭云灰；不引 Material Switch，滑块弹簧 200ms 回落。 */
@Composable
private fun CinnabarSwitch(checked: Boolean, onToggle: (Boolean) -> Unit) {
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = tween(durationMillis = 200),
        label = "cinnabarSwitchKnob",
    )
    Box(
        Modifier
            .size(width = 48.dp, height = 30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(if (checked) CardTokens.cinnabar else CardTokens.cloudGray)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onToggle(!checked) }
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .padding(start = knobOffset)
                .size(26.dp)
                .clip(CircleShape)
                .background(CardTokens.cardPaper),
        )
    }
}
