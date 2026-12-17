package io.legado.app.ui.book.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.help.book.contains
import io.legado.app.help.book.isLocal
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.SelectionAction
import io.legado.app.ui.components.SelectionActionBar
import io.legado.app.ui.components.SelectionState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.components.ToolRow
import io.legado.app.ui.book.read.ink.InkFonts
import kotlinx.coroutines.delay

/**
 * 落文 · 书架批量管理（Compose 自绘壳）。
 *
 * 承接书架批量管理宿主：书卷多选清单 + 批量动作条；
 * 批量换源 / 分组 / 删除 / 启停更新 / 清缓存 / 封面持久化与恢复 / 区间全选 / 目录更新 /
 * 更新任务创建的业务行为原样保留，数据流仍走 [BookshelfManageViewModel]。
 * 画面层由本屏自绘，旧 RecyclerView 适配器已随 Compose 壳拆除。
 *
 * 本屏补回两件在 RecyclerView 迁移中丢掉的手势：
 * - 手动排序模式（`sort=3`）下长按拖拽调整顺序，松手经宿主落库（既有 `updateBookOrder` /
 *   `BookDao.order` 字段），重进 App 顺序保持；自动排序模式不开放拖拽；
 * - 多选态下手指横 / 纵划过连续勾选（滑动连选），落笔直接写 [SelectionState]，与
 *   [SelectionState.intervalFill] 的区间补齐互不替代；连选不做逐项重组整表。
 *
 * 互斥口径：拖拽会话进行中不弹选择栏；选择态非空时不触发拖拽。
 *
 * 兜底：无书、搜索无命中均有空态文案；选择态与列表过滤解耦，刷新后已选键不丢。
 */
@Composable
fun BookshelfManageScreen(
    title: String,
    books: List<Book>,
    groups: List<BookGroup>,
    currentGroupId: Long,
    selection: SelectionState<Book>,
    query: String,
    onQueryChange: (String) -> Unit,
    clickTitleOpensInfo: Boolean,
    topActions: List<ToolAction>,
    onBack: () -> Unit,
    onToggleSelect: (Book) -> Unit,
    onOpenBook: (Book) -> Unit,
    onDeleteBook: (Book) -> Unit,
    onEditGroup: (Book) -> Unit,
    onSwitchGroup: (BookGroup) -> Unit,
    mainSelectionAction: SelectionAction,
    selectionActions: List<SelectionAction>,
    /** 当前分组是否为手动排序（sort=3）；非手动排序不开放拖拽。 */
    manualSort: Boolean = false,
    /** 拖拽松手落库回调：参数为拖拽后的当前可见顺序，宿主转 ViewModel 持久化。 */
    onReorder: (List<Book>) -> Unit = {},
) {
    val listState = rememberLazyListState()
    // 工作副本：拖拽 / 连选在这份本地顺序表上原地变更，数据源 [books] 变化后按稳定键归并。
    val workingList = remember { mutableStateListOf<Book>() }
    // 各行在根坐标下的包围盒，拖拽 / 连选落点命中用；只存布局位置，不存业务数据。
    val rowBounds = remember { mutableStateMapOf<String, Rect>() }

    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragPointerY by remember { mutableStateOf(0f) }
    var preDragOrder by remember { mutableStateOf<List<Book>>(emptyList()) }

    var slideModeSelect by remember { mutableStateOf(true) }

    // 数据源 / 搜索词变化：按稳定键保留既有工作顺序，新出现的条目追加在末尾；
    // 拖拽中被拖条目被刷新摘掉时，收口本次拖拽且不落库（边界兜底，不错序不崩）。
    LaunchedEffect(books, query) {
        val filtered = books.filter { query.isBlank() || it.contains(query) }
        val byKey = filtered.associateBy { shelfKey(it) }
        val kept = workingList.mapNotNull { byKey[shelfKey(it)] }
        val fresh = filtered.filterNot { byKey.containsKey(shelfKey(it)) }
        workingList.clear()
        workingList.addAll(kept + fresh)
        if (draggingKey != null && draggingKey !in byKey) {
            draggingKey = null
        }
    }

    // 拖到列表顶 / 底边缘时按 16ms 步进自动滚动；会话结束随协程取消收口，无常驻轮询。
    // 密度换算必须在 Composable 作用域读；协程体里不能再取 LocalDensity.current。
    val edgePx = with(LocalDensity.current) { 48.dp.toPx() }
    LaunchedEffect(draggingKey) {
        if (draggingKey == null) return@LaunchedEffect
        val viewportHeight = listState.layoutInfo.viewportSize.height.toFloat()
        while (true) {
            when {
                dragPointerY < edgePx -> listState.scrollBy(-edgePx)
                dragPointerY > viewportHeight - edgePx -> listState.scrollBy(edgePx)
            }
            delay(16)
        }
    }

    fun startDrag(book: Book) {
        preDragOrder = workingList.toList()
        draggingKey = shelfKey(book)
    }

    fun moveDragTo(rootPos: Offset) {
        val key = draggingKey ?: return
        dragPointerY = rootPos.y
        val target = keyAtPoint(rowBounds, rootPos) ?: return
        if (target == key) return
        moveItemByKey(workingList, key, target)
    }

    fun endDrag() {
        draggingKey = null
        onReorder(workingList.toList())
    }

    fun cancelDrag() {
        workingList.clear()
        workingList.addAll(preDragOrder)
        draggingKey = null
    }

    fun beginSlide(book: Book) {
        // 落笔行当前已选 → 滑动方向为取消选择；未选 → 滑动方向为纳入选择（等价旧 ToggleAndReverse）。
        slideModeSelect = !selection.isSelected(book)
    }

    fun moveSlideTo(rootPos: Offset) {
        val targetKey = keyAtPoint(rowBounds, rootPos) ?: return
        val target = workingList.firstOrNull { shelfKey(it) == targetKey } ?: return
        if (slideModeSelect) selection.select(target) else selection.deselect(target)
    }

    fun endSlide() {
        // 连选会话收口：方向态由下次 beginSlide 重置，此处无需额外清理。
    }

    // 互斥闸：拖拽仅在手动排序且无选择态时成立；滑动连选仅在选择态非空时成立；拖拽会话中连选让位。
    val canDrag = manualSort && selection.count == 0 && draggingKey == null
    val canSlide = selection.count > 0 && draggingKey == null

    ToolPageScaffold(title = title, onBack = onBack, actions = topActions) {
        Column(Modifier.fillMaxSize()) {
            if (groups.isNotEmpty()) {
                GroupChips(
                    groups = groups,
                    currentGroupId = currentGroupId,
                    onSwitchGroup = onSwitchGroup,
                )
                Spacer(Modifier.height(ComponentTokens.spaceXs))
            }
            SearchField(query = query, onQueryChange = onQueryChange)
            Box(Modifier.weight(1f)) {
                if (workingList.isEmpty()) {
                    InkEmptyState(
                        message = if (query.isBlank()) {
                            "书架暂无书籍"
                        } else {
                            "未找到匹配书籍"
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
                    ) {
                        items(workingList, key = { shelfKey(it) }) { book ->
                            BookRow(
                                book = book,
                                groups = groups,
                                selected = selection.isSelected(book),
                                clickTitleOpensInfo = clickTitleOpensInfo,
                                onClick = { onToggleSelect(book) },
                                onOpenBook = { onOpenBook(book) },
                                onDelete = { onDeleteBook(book) },
                                onEditGroup = { onEditGroup(book) },
                                canDrag = canDrag,
                                canSlide = canSlide,
                                onDragStart = { startDrag(book) },
                                onDragMove = ::moveDragTo,
                                onDragEnd = ::endDrag,
                                onDragCancel = ::cancelDrag,
                                onSlideStart = { beginSlide(book) },
                                onSlideMove = ::moveSlideTo,
                                onSlideEnd = ::endSlide,
                                rowBounds = rowBounds,
                            )
                        }
                    }
                }
            }
            SelectionActionBar(
                state = selection,
                items = workingList,
                mainAction = mainSelectionAction,
                actions = selectionActions,
                // 拖拽会话进行中不接管选择栏，避免拖拽时弹出选择条。
                visible = draggingKey == null,
            )
        }
    }
}

/** 分组横滑 chips：等价旧顶栏分组子菜单，点按切换当前分组。 */
@Composable
private fun GroupChips(
    groups: List<BookGroup>,
    currentGroupId: Long,
    onSwitchGroup: (BookGroup) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
    ) {
        groups.forEach { group ->
            val selected = group.groupId == currentGroupId
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(ComponentTokens.chipRadius))
                    .background(if (selected) ComponentTokens.colorGlow else ComponentTokens.bgSurface)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSwitchGroup(group) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = group.groupName,
                    style = TextStyle(
                        color = if (selected) ComponentTokens.textPrimary else ComponentTokens.textSecondary,
                        fontSize = 13.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
        }
    }
}

/** 搜索输入框：按书名 / 作者过滤当前列表。 */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
    ) {
        androidx.compose.foundation.text.BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(ComponentTokens.textAccent),
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                        .background(ComponentTokens.bgSurface)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    if (query.isBlank()) {
                        androidx.compose.foundation.text.BasicText(
                            text = "搜索书名 / 作者",
                            style = TextStyle(
                                color = ComponentTokens.textTertiary,
                                fontSize = 14.sp,
                                fontFamily = InkFonts.composeFamily,
                            ),
                        )
                    }
                    inner()
                }
            },
        )
    }
}

/** 书卷行：选择框 + 书名 / 作者 + 分组 / 来源 + 分组 / 删除尾钮；拖拽与连选手势挂在行容器上。 */
@Composable
private fun BookRow(
    book: Book,
    groups: List<BookGroup>,
    selected: Boolean,
    clickTitleOpensInfo: Boolean,
    onClick: () -> Unit,
    onOpenBook: () -> Unit,
    onDelete: () -> Unit,
    onEditGroup: () -> Unit,
    canDrag: Boolean,
    canSlide: Boolean,
    onDragStart: () -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    onSlideStart: () -> Unit,
    onSlideMove: (Offset) -> Unit,
    onSlideEnd: () -> Unit,
    rowBounds: MutableMap<String, Rect>,
) {
    // 行节点布局坐标：手势回调里把触点本地坐标折算到根坐标，再与根坐标包围盒做命中比对。
    var rowCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // 触点本地坐标 → 根坐标；布局坐标暂缺（首帧未布局）时回落本地坐标，不阻断手势。
    fun rootPositionOf(change: PointerInputChange): Offset =
        rowCoordinates?.localToRoot(change.position) ?: change.position
    val dragModifier = if (canDrag) {
        Modifier.pointerInput(book, canDrag) {
            detectDragGesturesAfterLongPress(
                onDragStart = { onDragStart() },
                onDragEnd = onDragEnd,
                onDragCancel = onDragCancel,
                onDrag = { change, _ ->
                    onDragMove(rootPositionOf(change))
                },
            )
        }
    } else {
        Modifier
    }
    val slideModifier = if (canSlide) {
        Modifier.pointerInput(book, canSlide) {
            detectDragGestures(
                onDragStart = { onSlideStart() },
                onDragEnd = onSlideEnd,
                onDragCancel = onSlideEnd,
                onDrag = { change, _ ->
                    onSlideMove(rootPositionOf(change))
                },
            )
        }
    } else {
        Modifier
    }
    ToolRow(
        onClick = onClick,
        modifier = Modifier
            .then(dragModifier)
            .then(slideModifier)
            .onGloballyPositioned {
                rowBounds[shelfKey(book)] = it.boundsInRoot()
                rowCoordinates = it
            },
        selected = selected,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SelectionCheck(checked = selected)
            Spacer(Modifier.width(ComponentTokens.spaceSm))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = book.name,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = clickTitleOpensInfo,
                        onClick = onOpenBook,
                    ),
                )
                val authorLine = book.author.ifBlank { "" }
                if (authorLine.isNotBlank()) {
                    androidx.compose.foundation.text.BasicText(
                        text = authorLine,
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 12.sp,
                            fontFamily = InkFonts.composeSansFamily,
                        ),
                    )
                }
                val groupNames = groupNames(groups, book.group)
                val originLine = buildOriginLine(
                    book = book,
                    groupNames = groupNames,
                    localLabel = stringResource(R.string.local_book),
                )
                if (originLine.isNotBlank()) {
                    androidx.compose.foundation.text.BasicText(
                        text = originLine,
                        style = TextStyle(
                            color = ComponentTokens.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = InkFonts.composeSansFamily,
                        ),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs)) {
                RowGlyphButton(label = "#", contentDescription = "分组", onClick = onEditGroup)
                RowGlyphButton(label = "✕", contentDescription = "删除", danger = true, onClick = onDelete)
            }
        }
    }
}

/** 自绘选择框：暖金底 + 朱砂勾；未选云灰描边。 */
@Composable
private fun SelectionCheck(checked: Boolean) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (checked) ComponentTokens.brandGold else ComponentTokens.bgPage),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            androidx.compose.foundation.text.BasicText(
                text = "✓",
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeSansFamily,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}

/** 行内尾钮：40dp 触达区，朱砂色用于删除。 */
@Composable
private fun RowGlyphButton(
    label: String,
    contentDescription: String,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val gestureModifier = Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onClick,
    )
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .then(gestureModifier)
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = label,
            style = TextStyle(
                color = if (danger) ComponentTokens.textAccent else ComponentTokens.stoneBlue,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

private fun groupNames(groups: List<BookGroup>, groupId: Long): String =
    groups.filter { it.groupId > 0 && it.groupId and groupId > 0 }
        .joinToString(",") { it.groupName }

private fun buildOriginLine(book: Book, groupNames: String, localLabel: String): String {
    val origin = if (book.isLocal) localLabel else book.originName
    return listOf(groupNames, origin).filter { it.isNotBlank() }.joinToString(" · ")
}

/** 书卷稳定键：与 LazyColumn key 同口径，bookUrl 为空时回落 书名+作者。 */
internal fun shelfKey(book: Book): String =
    book.bookUrl.ifBlank { book.name + book.author }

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

/** 在可变列表内按稳定键把 [fromKey] 条目移动到 [toKey] 条目处；键缺失 / 同位均空操作。 */
private fun moveItemByKey(list: MutableList<Book>, fromKey: String, toKey: String) {
    val from = list.indexOfFirst { shelfKey(it) == fromKey }
    val to = list.indexOfFirst { shelfKey(it) == toKey }
    if (from < 0 || to < 0 || from == to) return
    val item = list.removeAt(from)
    list.add(to, item)
}
