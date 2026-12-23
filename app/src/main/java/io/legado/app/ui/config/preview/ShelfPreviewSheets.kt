package io.legado.app.ui.config.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.core.host.bookcardgrid.CardItem
import io.legado.app.core.host.bookcardgrid.CardSize
import io.legado.app.core.host.shelfgroup.GroupKind
import io.legado.app.core.host.shelfgroup.ShelfBook
import io.legado.app.core.host.shelfsort.SortKey
import io.legado.app.core.host.shelfsort.SortableBook
import io.legado.app.core.host.sourcehealth.HealthRecord
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.config.settings.BasicText

/**
 * 书架与书源域三个查看型面板（排序 / 分组规则、书源评分、书卡网格规格）。
 *
 * 面板内状态全部由对应桥接委托 core Host 产出；本文件只做参数收集与结果上屏，
 * 不就地复制排序、分组、评分、网格推导规则。面板不接既有书架 / 书源链路。
 */

// ────────────────────────────────────────────────────────────────────────────
// 入口 1：书架排序 / 分组规则查看器（core `shelfsort` + `shelfgroup`）
// ────────────────────────────────────────────────────────────────────────────

@Composable
fun ShelfArrangePreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { ShelfArrangePreviewBridge() }
    var sortKey by remember { mutableStateOf(SortKey.NAME) }
    var groupKind by remember { mutableStateOf(GroupKind.CATEGORY) }
    var loaded by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf(bridge.snapshot()) }
    val emptyBookState = stringResource(R.string.shelf_empty_state_books)

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = stringResource(R.string.arrange_sheet_title)) {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(
                    if (loaded) stringResource(R.string.arrange_reload_sample) else stringResource(R.string.arrange_load_sample),
                    modifier = Modifier.weight(1f),
                ) {
                    view = bridge.load(ArrangeSamples.sortable, ArrangeSamples.groupBooks)
                    loaded = true
                }
                InkButton(
                    stringResource(R.string.arrange_reset),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    view = bridge.reset()
                    loaded = false
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(
                    stringResource(R.string.arrange_sort_key_prefix, sortKey.label()),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    sortKey = nextOf(sortKey, SortKey.entries)
                    view = bridge.setSortKey(sortKey)
                }
                InkButton(
                    stringResource(R.string.arrange_flip_direction),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    view = bridge.toggleSortOrder()
                }
                InkButton(
                    stringResource(R.string.arrange_group_prefix, groupKind.label()),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    groupKind = nextOf(groupKind, GroupKind.entries)
                    view = bridge.setGroupKind(groupKind)
                }
            }
            Spacer(Modifier.height(16.dp))
            PreviewRow(stringResource(R.string.arrange_state_label), view.sortState?.toString() ?: emptyBookState)
            PreviewRow(stringResource(R.string.arrange_ordered_label), view.orderedNames.joinToString("、").ifEmpty { "—" })
            PreviewRow(stringResource(R.string.arrange_missing_clamped_label), "缺失 ${view.sortMissing} · 钳制 ${view.sortClamped}")
            PreviewRow(stringResource(R.string.arrange_group_state_label), view.groupState?.toString() ?: emptyBookState)
            PreviewRow(
                stringResource(R.string.arrange_group_result_label),
                view.groups.joinToString("；") { "${it.title}（${it.bookNames.joinToString("、").ifEmpty { "—" }}）" }
                    .ifEmpty { "—" },
            )
            view.sortReason?.let { PreviewRow(stringResource(R.string.arrange_sort_reason_label), it, accent = true) }
            view.groupReason?.let { PreviewRow(stringResource(R.string.arrange_group_reason_label), it, accent = true) }
            Spacer(Modifier.height(12.dp))
            BasicText(view.sortAppNote, TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily))
            Spacer(Modifier.height(6.dp))
            BasicText(view.groupAppNote, TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily))
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// 入口 2：书源校验 / 评分规则面板（core `sourcehealth`）
// ────────────────────────────────────────────────────────────────────────────

@Composable
fun SourceHealthScorePreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { SourceHealthScorePreviewBridge() }
    var view by remember { mutableStateOf(bridge.snapshot()) }
    val emptyRecordState = stringResource(R.string.sourcehealth_empty_state_records)

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = stringResource(R.string.sourcehealth_sheet_title)) {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(stringResource(R.string.sourcehealth_score_sample), modifier = Modifier.weight(1f)) {
                    view = bridge.submit(HealthSamples.records, HealthSamples.nowMs)
                }
                InkButton(
                    stringResource(R.string.arrange_reset),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    view = bridge.reset()
                }
            }
            Spacer(Modifier.height(16.dp))
            PreviewRow(stringResource(R.string.sourcehealth_state_label), view.state?.toString() ?: emptyRecordState)
            PreviewRow(stringResource(R.string.sourcehealth_invalid_label), view.invalid.toString())
            PreviewRow(
                stringResource(R.string.sourcehealth_rank_label),
                view.ordered.joinToString("；") {
                    "#${it.rank} ${it.id} ${it.score} 分（${it.grade}，成功率 ${it.successShare}，扣减 ${it.penalty}）"
                }.ifEmpty { "—" },
            )
            view.reason?.let { PreviewRow(stringResource(R.string.sourcehealth_reason_label), it, accent = true) }
            Spacer(Modifier.height(12.dp))
            BasicText(view.appNote, TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily))
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// 入口 3：书卡 / 网格布局规格面板（core `bookcardgrid`）
// ────────────────────────────────────────────────────────────────────────────

@Composable
fun ShelfGridSpecPreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { ShelfGridSpecPreviewBridge() }
    var size by remember { mutableStateOf(CardSize.NORMAL) }
    var widthDp by remember { mutableStateOf(360) }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = stringResource(R.string.gridspec_sheet_title)) {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(
                    stringResource(R.string.gridspec_size_prefix, size.label()),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    size = nextOf(size, CardSize.entries)
                    view = bridge.applySpec(GridSamples.items, size, widthDp)
                }
                InkButton(
                    stringResource(R.string.gridspec_width_prefix, widthDp),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    widthDp = if (widthDp >= 360) 320 else 360
                    view = bridge.applySpec(GridSamples.items, size, widthDp)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(stringResource(R.string.gridspec_derive_sample), modifier = Modifier.weight(1f)) {
                    view = bridge.applySpec(GridSamples.items, size, widthDp)
                }
                InkButton(
                    stringResource(R.string.arrange_reset),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    view = bridge.reset()
                }
            }
            Spacer(Modifier.height(16.dp))
            PreviewRow(stringResource(R.string.gridspec_stage_label), view.stage.toString())
            PreviewRow(stringResource(R.string.gridspec_row_col_label), "${view.spanCount} 列 · ${view.layoutRows} 行（${view.itemCount} 条）")
            PreviewRow(stringResource(R.string.gridspec_mark_label), view.lastMark.toString())
            PreviewRow(stringResource(R.string.gridspec_title_label), view.sampleTitles.joinToString("、").ifEmpty { "—" })
            view.reason?.let { PreviewRow(stringResource(R.string.sourcehealth_reason_label), it, accent = true) }
            Spacer(Modifier.height(12.dp))
            BasicText(view.appNote, TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily))
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// 样例数据与展示辅助（纯数据 / 纯函数，无容器依赖）
// ────────────────────────────────────────────────────────────────────────────

private object ArrangeSamples {
    val sortable: List<SortableBook> = listOf(
        SortableBook("b1", "白鹿原", 1_700_000_000_000L, 0.35f, 320_000L),
        SortableBook("b2", "尘埃落定", 1_700_000_100_000L, 0.80f, 510_000L),
        SortableBook("b3", "", null, 0.10f, null),
    )
    val groupBooks: List<ShelfBook> = listOf(
        ShelfBook("b1", "白鹿原", "小说", "陈忠实", null),
        ShelfBook("b2", "尘埃落定", "小说", "阿来", null),
        ShelfBook("b3", "荒野侦探", null, "波拉尼奥", null),
    )
}

private object HealthSamples {
    const val nowMs: Long = 1_700_000_000_000L
    val records: List<HealthRecord> = listOf(
        HealthRecord("src-a", 80, 20, nowMs - 2 * 3_600_000L),
        HealthRecord("src-b", 10, 40, nowMs - 12 * 3_600_000L),
        HealthRecord("src-c", 0, 0, 0L),
        HealthRecord("", 1, 1, 0L),
    )
}

private object GridSamples {
    val items: List<CardItem> = listOf(
        CardItem(1, "白鹿原", "陈忠实", 35),
        CardItem(2, "尘埃落定", "阿来", 80),
        CardItem(3, "荒野侦探", "波拉尼奥", 10),
        CardItem(4, "风雪夜归人", null, 55),
        CardItem(5, "", "佚名", 120),
    )
}

private fun <T> nextOf(current: T, entries: List<T>): T =
    entries[(entries.indexOf(current) + 1) % entries.size]

private fun SortKey.label(): String = when (this) {
    SortKey.NAME -> "书名"
    SortKey.RECENT_READ -> "最近阅读"
    SortKey.PROGRESS -> "进度"
    SortKey.SIZE -> "体积"
}

private fun GroupKind.label(): String = when (this) {
    GroupKind.CATEGORY -> "分类"
    GroupKind.AUTHOR -> "作者"
    GroupKind.READ_STATE -> "阅读状态"
    GroupKind.CUSTOM -> "自定义"
}

private fun CardSize.label(): String = when (this) {
    CardSize.COMPACT -> "紧凑"
    CardSize.NORMAL -> "常规"
    CardSize.LARGE -> "大卡"
}

/** 面板内一行「标签 + 值」；[accent] 用于空态 / 失败原因。 */
@Composable
private fun PreviewRow(label: String, value: String, accent: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        BasicText(label, TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily))
        BasicText(
            value,
            TextStyle(
                color = if (accent) ComponentTokens.brandCopper else ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}
