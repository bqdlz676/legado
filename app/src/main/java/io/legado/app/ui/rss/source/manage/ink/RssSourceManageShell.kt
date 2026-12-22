package io.legado.app.ui.rss.source.manage.ink

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs
import io.legado.app.R
import io.legado.app.data.entities.RssSource
import io.legado.app.ui.components.SelectionAction
import io.legado.app.ui.components.SelectionState
import io.legado.app.ui.rss.ink.RssEmptyState
import io.legado.app.ui.rss.ink.RssErrorBanner
import io.legado.app.ui.rss.ink.RssErrorState
import io.legado.app.ui.rss.ink.RssOfflineBanner
import io.legado.app.ui.rss.ink.RssOfflineState
import io.legado.app.ui.rss.ink.formatUpdateTime
import io.legado.app.ui.rss.ink.rssCardRadius
import io.legado.app.ui.rss.ink.rssCinnabar
import io.legado.app.ui.rss.ink.rssDivider
import io.legado.app.ui.rss.ink.rssGap
import io.legado.app.ui.rss.ink.rssGold
import io.legado.app.ui.rss.ink.rssInk
import io.legado.app.ui.rss.ink.rssPaper
import io.legado.app.ui.rss.ink.rssSecondary
import io.legado.app.ui.rss.ink.rssSerifFamily
import io.legado.app.ui.rss.ink.rssSurface
import io.legado.app.ui.rss.ink.rssTertiary

/**
 * 落文 · 订阅源管理 Compose 新壳。
 *
 * 书卷式条目：书脊 + 源名 + 分组 / 更新时间；右侧动作点进入编辑，启用态以暖金小点标注。
 * 顶部动作槽：新增 / 导入（本地 / 在线 / 二维码）/ 分组管理 / 导入默认源 / 刷新。
 *
 * 批量多选承接旧 `SelectActionBar` + 适配器 `selected` 集合：选择态由桥件 [SelectionState]
 * 持有（稳定键 `sourceUrl`），行首勾选框切换选中；底部动作条出全选 / 取消全选（计数徽标沿用
 * 旧 `select_all_count` / `select_cancel_count` 字符串口径）、反选、批量删除（主按钮）与
 * 启停 / 分组 / 置顶置底 / 导出 / 分享 / 区间补齐次级动作。批量动作的落库仍交宿主
 * ViewModel / DAO，壳内不复制源数据状态。
 */
@Composable
fun RssSourceManageShell(
    sources: List<RssSource>,
    loading: Boolean,
    errorMessage: String?,
    offline: Boolean,
    selection: SelectionState<RssSource>,
    mainSelectionAction: SelectionAction,
    selectionActions: List<SelectionAction>,
    onToggleSelect: (RssSource) -> Unit,
    onAdd: () -> Unit,
    onImportLocal: () -> Unit,
    onImportOnline: () -> Unit,
    onImportQr: () -> Unit,
    onGroupManage: () -> Unit,
    onImportDefault: () -> Unit,
    onEdit: (RssSource) -> Unit,
    onToggleEnable: (RssSource) -> Unit,
    onTop: (RssSource) -> Unit,
    onBottom: (RssSource) -> Unit,
    onMove: (RssSource, Boolean) -> Unit,
    onDelete: (RssSource) -> Unit,
    onReload: () -> Unit,
    onRetry: () -> Unit,
    onQueryChange: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }

    // 横滑连选会话状态：方向由落笔行原始选中态决定（等价旧 ToggleAndReverse），
    // null 表示当前无连选会话；各行根坐标包围盒供落点命中，只存布局位置不存业务数据。
    val listState = rememberLazyListState()
    val rowBounds = remember { mutableStateMapOf<String, Rect>() }
    var slideDirection by remember { mutableStateOf<Boolean?>(null) }
    var slidePointerY by remember { mutableStateOf(0f) }

    // 滑到列表顶 / 底边缘时按 16ms 步进自动滚动；会话结束随协程取消收口，无常驻轮询。
    // 密度换算必须在 Composable 作用域读；协程体里不能再取 LocalDensity.current。
    val edgePx = with(LocalDensity.current) { 48.dp.toPx() }
    LaunchedEffect(slideDirection != null) {
        if (slideDirection == null) return@LaunchedEffect
        val viewportHeight = listState.layoutInfo.viewportSize.height.toFloat()
        while (true) {
            when {
                slidePointerY < edgePx -> listState.scrollBy(-edgePx)
                slidePointerY > viewportHeight - edgePx -> listState.scrollBy(edgePx)
            }
            delay(16)
        }
    }

    fun beginSlide(source: RssSource) {
        // 落笔行当前已选 → 滑动方向为取消选择；未选 → 滑动方向为纳入选择（等价旧 ToggleAndReverse）。
        slideDirection = !selection.isSelected(source)
    }

    fun moveSlideTo(rootPos: Offset) {
        val direction = slideDirection ?: return
        val targetKey = keyAtPoint(rowBounds, rootPos) ?: return
        val target = sources.firstOrNull { it.sourceUrl == targetKey } ?: return
        if (direction) selection.select(target) else selection.deselect(target)
    }

    fun endSlide() {
        // 连选会话收口：方向态由下次 beginSlide 重置，此处无需额外清理。
        slideDirection = null
    }

    // 滑动连选仅在多选态（已选非空）生效；非多选态横滑不注册手势，纵向滚动完全留给 LazyColumn。
    val canSlide = selection.count > 0

    Column(
        modifier = Modifier.fillMaxSize().background(rssPaper),
    ) {
        ManageTopBar(
            query = query,
            onQueryChange = { query = it; onQueryChange(it) },
            onAdd = onAdd,
            onImportLocal = onImportLocal,
            onImportOnline = onImportOnline,
            onImportQr = onImportQr,
            onGroupManage = onGroupManage,
            onImportDefault = onImportDefault,
            onReload = onReload,
        )
        Box(Modifier.weight(1f)) {
        if (sources.isNotEmpty()) {
            // 本地源流已有条目：离线 / 错误只出顶部轻提示条，源列表照常渲染滚动。
            if (offline) RssOfflineBanner(onRetry = onRetry)
            errorMessage?.let { RssErrorBanner(message = it, onRetry = onRetry) }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = rssGap, vertical = rssGap),
                verticalArrangement = Arrangement.spacedBy(rssGap),
            ) {
                items(sources, key = { it.sourceUrl }) { source ->
                    ManageRow(
                        source = source,
                        selected = selection.isSelected(source),
                        canSlide = canSlide,
                        onToggleSelect = { onToggleSelect(source) },
                        onSlideStart = { beginSlide(source) },
                        onSlideMove = { rootPos ->
                            slidePointerY = rootPos.y
                            moveSlideTo(rootPos)
                        },
                        onSlideEnd = ::endSlide,
                        rowBounds = rowBounds,
                        onEdit = { onEdit(source) },
                        onToggleEnable = { onToggleEnable(source) },
                        onTop = { onTop(source) },
                        onBottom = { onBottom(source) },
                        onMove = { up -> onMove(source, up) },
                        onDelete = { onDelete(source) },
                    )
                }
            }
        } else {
            when {
                offline -> RssOfflineState(onRetry = onRetry, modifier = Modifier.fillMaxSize())
                errorMessage != null -> RssErrorState(
                    message = errorMessage,
                    onRetry = onRetry,
                    modifier = Modifier.fillMaxSize(),
                )
                !loading -> RssEmptyState(
                    title = stringResource(R.string.rss_source_empty_title),
                    subtitle = stringResource(R.string.rss_source_empty_subtitle),
                    actionLabel = stringResource(R.string.rss_source_add),
                    onAction = onAdd,
                    modifier = Modifier.fillMaxSize(),
                )
                // 加载中且列表为空：铺与正式条目同构的骨架行占位，避免提前弹出空态、也不留空容器。
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = rssGap, vertical = rssGap),
                    verticalArrangement = Arrangement.spacedBy(rssGap),
                ) {
                    items(5) { ManageRowSkeleton() }
                }
            }
        }
        }
        ManageSelectionBar(
            selection = selection,
            items = sources,
            mainAction = mainSelectionAction,
            actions = selectionActions,
        )
    }
}

/** 批量多选动作条：全选 / 取消全选（计数徽标）+ 反选 + 主删除动作 + 横滑次级批量动作。 */
@Composable
private fun ManageSelectionBar(
    selection: SelectionState<RssSource>,
    items: List<RssSource>,
    mainAction: SelectionAction,
    actions: List<SelectionAction>,
) {
    // 退出多选：选择态非空时返回键先清空选择，不直接离开页面（与仓内多选动作条同口径）。
    BackHandler(enabled = selection.count > 0) { selection.clear() }

    val allSelected = items.isNotEmpty() && selection.count >= items.size
    // 计数徽标：沿用旧 `SelectActionBar.upCountView` 字符串口径——全选态取取消全选串，否则取全选串。
    val countLabel = stringResource(
        if (allSelected) R.string.select_cancel_count else R.string.select_all_count,
        selection.count,
        items.size,
    )
    val hasSelection = selection.count > 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rssSurface)
            .padding(horizontal = rssGap, vertical = rssGap),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ManageAction(
                label = countLabel,
                onClick = { if (allSelected) selection.clear() else selection.selectAll(items) },
            )
            ManageAction(
                label = stringResource(R.string.revert_selection),
                enabled = hasSelection,
                onClick = { selection.revert(items) },
            )
            Spacer(Modifier.weight(1f))
            ManageAction(
                label = mainAction.label,
                danger = mainAction.danger,
                enabled = mainAction.enabled && hasSelection,
                onClick = mainAction.onClick,
            )
        }
        if (actions.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                actions.forEach { action ->
                    ManageAction(
                        label = action.label,
                        danger = action.danger,
                        enabled = action.enabled,
                        onClick = action.onClick,
                    )
                }
            }
        }
    }
}

/** 管理页顶栏：搜索框 + 一行动作键。 */
@Composable
private fun ManageTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onAdd: () -> Unit,
    onImportLocal: () -> Unit,
    onImportOnline: () -> Unit,
    onImportQr: () -> Unit,
    onGroupManage: () -> Unit,
    onImportDefault: () -> Unit,
    onReload: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(rssSurface).padding(rssGap)) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(fontFamily = rssSerifFamily, fontSize = 14.sp, color = rssInk),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(rssCardRadius))
                .background(rssPaper)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    BasicText(
                        text = stringResource(R.string.rss_source_search),
                        style = TextStyle(fontFamily = rssSerifFamily, fontSize = 14.sp, color = rssTertiary),
                    )
                }
                inner()
            },
        )
        Spacer(Modifier.height(10.dp))
        // 横滑动作行走 LazyRow：带惯性甩动与子项预取，与馆藏 / 图鉴类目行同一口径。
        // 文案先在组合层求值：LazyListScope.items 的列表实参不在 @Composable 上下文，不能内联 stringResource。
        val actionItems = listOf(
            stringResource(R.string.rss_source_add) to onAdd,
            stringResource(R.string.rss_source_import_local) to onImportLocal,
            stringResource(R.string.rss_source_import_online) to onImportOnline,
            stringResource(R.string.rss_source_import_qr) to onImportQr,
            stringResource(R.string.rss_source_group) to onGroupManage,
            stringResource(R.string.rss_source_default) to onImportDefault,
            stringResource(R.string.rss_source_reload) to onReload,
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(actionItems) { (label, action) ->
                ManageAction(label, action)
            }
        }
    }
}

/** 顶栏 / 条目动作键：绢帛描边圆角，暖金字；禁用压灰，删除类走朱砂。 */
@Composable
private fun ManageAction(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    val color = when {
        !enabled -> rssTertiary
        danger -> rssCinnabar
        else -> rssGold
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(rssPaper)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                enabled = enabled,
            ) { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .semantics {
                contentDescription = label
                role = Role.Button
            },
    ) {
        BasicText(
            text = label,
            style = TextStyle(fontFamily = rssSerifFamily, fontSize = 12.sp, color = color),
        )
    }
}

/** 管理条目：勾选框 + 书脊 + 源名 + 元信息；主行动作编辑 / 启停 / 删除，次行承接置顶 / 置底 / 上移 / 下移。 */
@Composable
private fun ManageRow(
    source: RssSource,
    selected: Boolean,
    canSlide: Boolean,
    onToggleSelect: () -> Unit,
    onSlideStart: () -> Unit,
    onSlideMove: (Offset) -> Unit,
    onSlideEnd: () -> Unit,
    rowBounds: MutableMap<String, Rect>,
    onEdit: () -> Unit,
    onToggleEnable: () -> Unit,
    onTop: () -> Unit,
    onBottom: () -> Unit,
    onMove: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    // 行节点布局坐标：手势回调里把触点本地坐标折算到根坐标，再与根坐标包围盒做命中比对。
    var rowCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // 触点本地坐标 → 根坐标；布局坐标暂缺（首帧未布局）时回落本地坐标，不阻断手势。
    fun rootPositionOf(change: PointerInputChange): Offset =
        rowCoordinates?.localToRoot(change.position) ?: change.position

    val slideModifier = if (canSlide) {
        Modifier.pointerInput(source.sourceUrl, canSlide) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var claimed = false
                val slop = viewConfiguration.touchSlop
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull() ?: continue
                    // 多指介入：收口本次连选会话，不把第二指并入连选（旧助手单指口径）。
                    if (event.changes.count { it.pressed } > 1) {
                        if (claimed) onSlideEnd()
                        return@awaitEachGesture
                    }
                    if (!change.pressed) {
                        if (claimed) onSlideEnd()
                        return@awaitEachGesture
                    }
                    if (!claimed) {
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        when {
                            // 纵向先越 slop：不消费、直接退出，让位 LazyColumn 纵向滚动。
                            abs(dy) > slop && abs(dy) >= abs(dx) -> return@awaitEachGesture
                            // 横向先越 slop：认领手势，会话内不再改判方向。
                            abs(dx) > slop && abs(dx) > abs(dy) -> {
                                claimed = true
                                onSlideStart()
                                change.consume()
                            }
                            else -> continue
                        }
                    } else {
                        onSlideMove(rootPositionOf(change))
                        change.consume()
                    }
                }
            }
        }
    } else {
        Modifier
    }

    Column(
        modifier = Modifier
            .then(slideModifier)
            .onGloballyPositioned {
                rowBounds[source.sourceUrl] = it.boundsInRoot()
                rowCoordinates = it
            }
            .fillMaxWidth()
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SelectBox(selected = selected, onToggle = onToggleSelect)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.width(2.dp).height(34.dp).background(rssGold))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = source.sourceName.ifBlank { source.sourceUrl },
                    style = TextStyle(fontFamily = rssSerifFamily, fontSize = 16.sp, color = rssInk),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // 取局部快照：sourceGroup 是可变属性，isNullOrBlank 判定无法对属性做智能转换。
                val groupText = source.sourceGroup
                if (!groupText.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    BasicText(
                        text = groupText,
                        style = TextStyle(fontFamily = rssSerifFamily, fontSize = 12.sp, color = rssSecondary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(4.dp))
                BasicText(
                    text = formatUpdateTime(source.lastUpdateTime),
                    style = TextStyle(fontFamily = rssSerifFamily, fontSize = 12.sp, color = rssTertiary),
                )
            }
            if (source.enabled) RssGoldDotCompat()
            Spacer(Modifier.width(8.dp))
            ManageAction(stringResource(R.string.rss_source_edit), onEdit)
            ManageAction(
                if (source.enabled) stringResource(R.string.rss_source_disable)
                else stringResource(R.string.rss_source_enable),
                onToggleEnable,
            )
            ManageAction(stringResource(R.string.rss_source_delete), onDelete)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            ManageAction(stringResource(R.string.rss_source_top), onTop)
            ManageAction(stringResource(R.string.rss_source_bottom), onBottom)
            ManageAction(stringResource(R.string.rss_source_move_up), { onMove(true) })
            ManageAction(stringResource(R.string.rss_source_move_down), { onMove(false) })
        }
    }
}

/** 行首勾选框：选中填暖金，未选中留绢帛描边；等价旧适配器 `cbSource` 复选框。 */
@Composable
private fun SelectBox(selected: Boolean, onToggle: () -> Unit) {
    Box(
        modifier = Modifier
            .width(18.dp)
            .height(18.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) rssGold else rssPaper)
            .border(1.dp, if (selected) rssGold else rssDivider, RoundedCornerShape(4.dp))
            .semantics {
                role = Role.Checkbox
                this.selected = selected
            }
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
            ) { onToggle() },
    )
}

/** 骨架占位行：加载态与正式 [ManageRow] 同构（书脊 + 标题条 + 元信息条），墨色 8% 透分隔色画条。 */
@Composable
private fun ManageRowSkeleton() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(2.dp).height(34.dp).background(rssGold))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Box(
                Modifier
                    .fillMaxWidth(0.6f)
                    .height(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(rssDivider),
            )
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .width(80.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(rssDivider),
            )
        }
    }
}

/** 暖金小点复用：避免跨包引用 kit 内私有组件，这里按同口径画一颗。 */
@Composable
private fun RssGoldDotCompat() {
    Box(Modifier.width(7.dp).height(7.dp).clip(RoundedCornerShape(50)).background(rssGold))
}

/** 落点命中：先按根坐标包围盒找包含点的行；落空（顶 / 底外侧）按 Y 就近钳到首 / 尾行。 */
private fun keyAtPoint(bounds: Map<String, Rect>, point: Offset): String? {
    bounds.entries.firstOrNull { (_, rect) ->
        point.x >= rect.left && point.x < rect.right &&
            point.y >= rect.top && point.y < rect.bottom
    }?.key?.let { return it }
    if (bounds.isEmpty()) return null
    return if (point.y < bounds.minOf { it.value.top }) {
        bounds.minByOrNull { it.value.top }!!.key
    } else {
        bounds.maxByOrNull { it.value.bottom }!!.key
    }
}
