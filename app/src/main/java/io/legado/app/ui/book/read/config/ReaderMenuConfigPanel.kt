package io.legado.app.ui.book.read.config

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.components.dialog.DialogCheckRow
import io.legado.app.ui.components.dialog.DialogGhostButton
import io.legado.app.ui.components.dialog.DialogHeader
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogPrimaryButton
import io.legado.app.ui.components.dialog.DialogSectionLabel

/**
 * 阅读菜单自定义面板（Compose 承接件，对应旧 `ReaderMenuConfigDialog.kt`）。
 *
 * 旧链路口径：一级菜单（primary）与更多菜单（more）两组条目勾选；勾掉一级条目即移入更多，
 * 勾回更多条目即回到一级；全选 / 清空 / 重置；落盘 `ReaderMenuConfig(primary, more)` 后
 * 回调宿主刷新菜单。分组顺序、条目键位与旧持久化格式一致，不另造键位表。
 *
 * R44 承接两样旧手势：
 *  - 拖拽排序：长按条目拖到同组另一条目上松手换位（旧 ItemTouchHelper + 拖拽柄口径）；
 *  - 滑动框选：手指划过连续条目，按落笔行状态同向连续勾选 / 取消（旧 DragSelectTouchHelper
 *    ToggleAndReverse 口径）。
 *
 * 面板不持 Context / VM / SP / DAO；条目快照与落盘回调归壳层 `ReaderMenuConfigDialog`。
 */

/** 阅读菜单条目快照。[inPrimary] true 表示落在一级菜单，false 落在更多菜单。 */
data class ReaderMenuEntryUi(
    val key: String,
    val label: String,
    val inPrimary: Boolean,
)

@Composable
fun ReaderMenuConfigPanel(
    title: String,
    primary: List<ReaderMenuEntryUi>,
    more: List<ReaderMenuEntryUi>,
    onToggle: (ReaderMenuEntryUi) -> Unit,
    onSelectAll: () -> Unit,
    onClearAll: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    // ── 拖拽排序回调（旧 ItemTouchHelper.onMove / clearView 承接） ──
    onReorderBegin: (ReaderMenuEntryUi) -> Unit,
    onReorderMove: (Offset) -> Unit,
    onReorderEnd: () -> Unit,
    onReorderCancel: () -> Unit,
    // ── 滑动框选回调（旧 DragSelectTouchHelper.AdvanceCallback 承接） ──
    onSlideBegin: (ReaderMenuEntryUi) -> Unit,
    onSlideOver: (Offset) -> Unit,
    onSlideEnd: () -> Unit,
    // 会话互斥闸：拖拽会话进行中滑动让位，反之亦然（宿主状态给出）。
    canReorder: Boolean,
    canSlide: Boolean,
    // 各行根坐标包围盒（宿主持有）：拖拽 / 滑动落点命中用，只存布局位置不存业务数据。
    rowBounds: MutableMap<String, Rect>,
    modifier: Modifier = Modifier,
) {
    // 菜单列表自带纵向滚动：关闭面板外壳滚动，避免同轴嵌套滚动在测量期抛无限高约束异常。
    DialogPanel(modifier = modifier, scrollable = false) {
        DialogHeader(title = title, onClose = onDismiss)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DialogGhostButton(text = stringResource(R.string.select_all), onClick = onSelectAll)
            DialogGhostButton(text = stringResource(R.string.menu_clear), onClick = onClearAll)
            DialogGhostButton(text = stringResource(R.string.reset), onClick = onReset)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DialogSectionLabel(stringResource(R.string.menu_first_group))
            primary.forEach { entry ->
                MenuConfigRow(
                    entry = entry,
                    rowBounds = rowBounds,
                    canReorder = canReorder,
                    canSlide = canSlide,
                    onToggle = { onToggle(entry) },
                    onReorderBegin = { onReorderBegin(entry) },
                    onReorderMove = onReorderMove,
                    onReorderEnd = onReorderEnd,
                    onReorderCancel = onReorderCancel,
                    onSlideBegin = { onSlideBegin(entry) },
                    onSlideOver = onSlideOver,
                    onSlideEnd = onSlideEnd,
                )
            }
            DialogSectionLabel(stringResource(R.string.more_menu))
            more.forEach { entry ->
                MenuConfigRow(
                    entry = entry,
                    rowBounds = rowBounds,
                    canReorder = canReorder,
                    canSlide = canSlide,
                    onToggle = { onToggle(entry) },
                    onReorderBegin = { onReorderBegin(entry) },
                    onReorderMove = onReorderMove,
                    onReorderEnd = onReorderEnd,
                    onReorderCancel = onReorderCancel,
                    onSlideBegin = { onSlideBegin(entry) },
                    onSlideOver = onSlideOver,
                    onSlideEnd = onSlideEnd,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            DialogPrimaryButton(text = stringResource(R.string.close), onClick = onDismiss)
        }
    }
}

/**
 * 单行条目：复选框 + 标签，行上挂两套手势。
 *
 * 手势共存判据（与仓内 `BookshelfManageScreen` / `RssSubscribeScreen` 同笔法）：
 *  - 单击：`DialogCheckRow` 内部 `clickable`，短按抬起且未移动 → 走既有 onToggle 链；
 *  - 拖拽排序：`detectDragGesturesAfterLongPress`，长按超时后再移动才认领指针；
 *  - 滑动框选：`detectDragGestures`，不等待长按、落笔移动即沿触点命中的条目逐个触发；
 *  - 两套手势分属独立 `pointerInput` 块；会话互斥闸由壳层状态给出（拖拽会话中滑动让位，
 *    反之亦然），不在行内另开旁路持久化逻辑。
 */
@Composable
private fun MenuConfigRow(
    entry: ReaderMenuEntryUi,
    rowBounds: MutableMap<String, Rect>,
    canReorder: Boolean,
    canSlide: Boolean,
    onToggle: () -> Unit,
    onReorderBegin: () -> Unit,
    onReorderMove: (Offset) -> Unit,
    onReorderEnd: () -> Unit,
    onReorderCancel: () -> Unit,
    onSlideBegin: () -> Unit,
    onSlideOver: (Offset) -> Unit,
    onSlideEnd: () -> Unit,
) {
    // 行节点布局坐标：手势回调里把触点本地坐标折算到根坐标，再与根坐标包围盒做命中比对。
    var rowCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // 触点本地坐标 → 根坐标；布局坐标暂缺（首帧未布局）时回落本地坐标，不阻断手势。
    fun rootPositionOf(change: PointerInputChange): Offset =
        rowCoordinates?.localToRoot(change.position) ?: change.position

    val reorderModifier = if (canReorder) {
        Modifier.pointerInput(entry.key) {
            detectDragGesturesAfterLongPress(
                onDragStart = { onReorderBegin() },
                onDrag = { change, _ -> onReorderMove(rootPositionOf(change)) },
                onDragEnd = onReorderEnd,
                onDragCancel = onReorderCancel,
            )
        }
    } else {
        Modifier
    }
    val slideModifier = if (canSlide) {
        Modifier.pointerInput(entry.key) {
            detectDragGestures(
                onDragStart = { onSlideBegin() },
                onDrag = { change, _ -> onSlideOver(rootPositionOf(change)) },
                onDragEnd = onSlideEnd,
                onDragCancel = onSlideEnd,
            )
        }
    } else {
        Modifier
    }

    DialogCheckRow(
        label = entry.label,
        checked = entry.inPrimary,
        onCheckedChange = { onToggle() },
        modifier = Modifier
            .onGloballyPositioned {
                rowCoordinates = it
                rowBounds[entry.key] = it.boundsInRoot()
            }
            .then(reorderModifier)
            .then(slideModifier),
    )
}
