package io.legado.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts

/**
 * 落文 · 可复用多选态持有。
 *
 * 选择态以稳定键（如 bookUrl）维护，与列表数据解耦：列表刷新 / 过滤 / 翻页后已选键仍保留，
 * 按键解析回当前可见列表得到选中条目。供任意 Compose 列表屏与 [SelectionActionBar] 共用，
 * 不在业务屏内各写一套选中集合。
 *
 * 边界口径：
 * - 空列表时全选 / 反选 / 区间补齐都是空操作，不读下标边界；
 * - 列表刷新后，键不在新列表内的旧选择自然不参与选中条目解析，不崩不空。
 */
class SelectionState<T>(
    val keyOf: (T) -> String,
) {
    private val selectedKeys = mutableStateSetOf<String>()

    /** 当前选中稳定键集合（只读快照，供渲染观察）。 */
    val keys: Set<String> get() = selectedKeys

    /** 已选数量（跨过滤条件累计）。 */
    val count: Int get() = selectedKeys.size

    fun isSelected(item: T): Boolean = selectedKeys.contains(keyOf(item))

    fun toggle(item: T) {
        if (!selectedKeys.add(keyOf(item))) {
            selectedKeys.remove(keyOf(item))
        }
    }

    /** 显式纳入选择（滑动连选正向落笔用，不做翻转）。 */
    fun select(item: T) {
        selectedKeys.add(keyOf(item))
    }

    /** 显式移出选择（滑动连选反向落笔用，不做翻转）。 */
    fun deselect(item: T) {
        selectedKeys.remove(keyOf(item))
    }

    fun selectAll(items: List<T>) {
        selectedKeys.clear()
        items.forEach { selectedKeys.add(keyOf(it)) }
    }

    fun revert(items: List<T>) {
        items.forEach {
            if (!selectedKeys.add(keyOf(it))) {
                selectedKeys.remove(keyOf(it))
            }
        }
    }

    fun clear() {
        selectedKeys.clear()
    }

    fun selectedOf(items: List<T>): List<T> =
        items.filter { selectedKeys.contains(keyOf(it)) }

    /**
     * 区间补齐：选中项最小 / 最大下标之间全部纳入选择（等价旧适配器 checkSelectedInterval）。
     * 空选择直接返回，不读 min / max 边界。
     */
    fun intervalFill(items: List<T>) {
        val positions = items.indices.filter { selectedKeys.contains(keyOf(items[it])) }
        if (positions.isEmpty()) return
        (positions.min()..positions.max()).forEach { selectedKeys.add(keyOf(items[it])) }
    }

    fun isAllSelected(items: List<T>): Boolean =
        items.isNotEmpty() && items.all { selectedKeys.contains(keyOf(it)) }
}

/** 记住一份多选态；键提取器由调用方给定（书卷传 `{ it.bookUrl }`）。 */
@Composable
fun <T> rememberSelectionState(keyOf: (T) -> String): SelectionState<T> =
    remember { SelectionState(keyOf) }

/**
 * 批量动作条动作项。
 *
 * @param id 沿用旧菜单 R.id 契约，便于跟名迁移与回源对账；
 * @param danger 朱砂警示色（删除类动作）；
 * @param enabled 禁用态压 30% 透明度，不响应点击。
 */
data class SelectionAction(
    val id: Int,
    val label: String,
    val danger: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * 落文 · 可复用多选批量动作条。
 *
 * - 选择态由 [state] 持有；计数 / 全选 / 反选 / 主动作 / 次级动作接同一套选中集合；
 * - 仅在 [state.count] > 0 时接管返回键：先退出选择态，不直接离开页面；无选择态时返回键不下钻；
 * - 次级动作横滑排列，不弹长菜单；朱砂色仅用于删除类 [SelectionAction.danger]；
 * - 与滚动列表配合：条体固定在列表下方，列表滚动不带动选择态，批量结果回写后列表由宿主刷新。
 *
 * @param items 当前可见列表（全选 / 反选 / 区间补齐作用于它）。
 * @param mainAction 条体主动作（旧 SelectActionBar 主按钮）。
 * @param actions 次级批量动作（旧溢出菜单等价物）。
 * @param visible 条体是否可见；拖拽排序会话进行中由宿主置 false，避免拖拽时弹出选择栏。
 */
@Composable
fun <T> SelectionActionBar(
    state: SelectionState<T>,
    items: List<T>,
    mainAction: SelectionAction,
    actions: List<SelectionAction>,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
) {
    if (!visible) return

    BackHandler(enabled = state.count > 0) { state.clear() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ComponentTokens.bgSurface)
            .padding(
                horizontal = ComponentTokens.spaceSm,
                vertical = ComponentTokens.spaceXs,
            ),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.foundation.text.BasicText(
                text = "已选 ${state.count}",
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(ComponentTokens.spaceXs))
            androidx.compose.foundation.text.BasicText(
                text = "共 ${items.size}",
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            SelectAllChip(
                allSelected = state.isAllSelected(items),
                onToggle = {
                    if (state.isAllSelected(items)) state.clear() else state.selectAll(items)
                },
            )
            Spacer(Modifier.width(ComponentTokens.spaceXs))
            RevertChip(onClick = { state.revert(items) })
            Spacer(Modifier.width(ComponentTokens.spaceSm))
            MainActionButton(action = mainAction)
        }
        if (actions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
            ) {
                actions.forEach { action -> SelectionActionChip(action) }
            }
        }
    }
}

/** 全选 / 取消全选芯片。 */
@Composable
private fun SelectAllChip(allSelected: Boolean, onToggle: () -> Unit) {
    // J-7 通用触感：全选 / 取消全选是勾选档；手势闸恒放行。
    val hapticCue = rememberHapticCueDispatcher()
    val gesture = rememberInkGesture(
        enabled = true,
        onClick = {
            hapticCue(HapticCue.CHECK)
            onToggle()
        },
    )
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(ComponentTokens.bgOverlay)
            .then(gesture.gestureModifier)
            .padding(horizontal = ComponentTokens.spaceSm, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = if (allSelected) "取消全选" else "全选",
            style = TextStyle(
                // R78：遮罩落在绢帛浅背板上，前景改深墨（遮罩绢帛 5.20），不再压茶褐次级（2.27 不达标）。
                color = ComponentTokens.textPrimary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 反选芯片。 */
@Composable
private fun RevertChip(onClick: () -> Unit) {
    // J-7 通用触感：反选轻击档；手势闸恒放行。
    val hapticCue = rememberHapticCueDispatcher()
    val gesture = rememberInkGesture(
        enabled = true,
        onClick = {
            hapticCue(HapticCue.TAP)
            onClick()
        },
    )
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(ComponentTokens.bgOverlay)
            .then(gesture.gestureModifier)
            .padding(horizontal = ComponentTokens.spaceSm, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = "反选",
            style = TextStyle(
                // R78：遮罩绢帛背板前景改深墨（5.20），茶褐次级在遮罩浅背板上仅 2.27 不达标。
                color = ComponentTokens.textPrimary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 条体主动作按钮：暖金文字，触达区 ≥ 48dp。 */
@Composable
private fun MainActionButton(action: SelectionAction) {
    // J-7 通用触感：主动作轻击档；禁用态被手势闸拦下不触发。
    val hapticCue = rememberHapticCueDispatcher()
    val gesture = rememberInkGesture(
        enabled = action.enabled,
        onClick = {
            hapticCue(HapticCue.TAP)
            action.onClick()
        },
    )
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .then(gesture.gestureModifier)
            .padding(horizontal = ComponentTokens.spaceMd, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = action.label,
            style = TextStyle(
                // R78：浅绢帛底上的金色主动作文字走加深金变体（绢帛 4.99）；禁用态保留三级灰豁免档。
                color = if (action.enabled) ComponentTokens.brandGoldDeep else ComponentTokens.textTertiary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeSansFamily,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 次级动作芯片：R78 起遮罩绢帛浅背板上启用态前景统一深墨；禁用态压三级灰豁免档。 */
@Composable
private fun SelectionActionChip(action: SelectionAction) {
    // J-7 通用触感：次级动作轻击档；禁用态被手势闸拦下不触发。
    val hapticCue = rememberHapticCueDispatcher()
    val gesture = rememberInkGesture(
        enabled = action.enabled,
        onClick = {
            hapticCue(HapticCue.TAP)
            action.onClick()
        },
    )
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(ComponentTokens.bgOverlay)
            .then(gesture.gestureModifier)
            .padding(horizontal = ComponentTokens.spaceSm, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = action.label,
            style = TextStyle(
                // R78：遮罩绢帛浅背板上朱砂 1.51 / 茶褐 2.27 均不达 3.0；启用态前景统一改深墨（5.20）。
                // 禁用态保留三级灰豁免档。
                color = if (action.enabled) ComponentTokens.textPrimary else ComponentTokens.textTertiary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
