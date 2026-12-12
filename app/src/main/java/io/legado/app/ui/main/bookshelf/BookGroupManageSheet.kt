package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.frostGlass
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.image.CoverImage

/**
 * 落文 · 书架分组管理半屏（X69）。
 *
 * 四件落点：
 *  1. 分组列表：全部分组（名称 / 书数 / 排序），支持新增、改名、删除、上下移动；
 *  2. 移书入组：组内 / 组外两栏多选，移入走既有位或 DAO，移出清该位；
 *  3. 删除分组：确认条明示组内书卷回到未分组、不连带删书；
 *  4. 入口：书架页眉「分组」 glyph 菜单进入（挂载见 [BookshelfScreen] / [InkShelfFragment]）。
 *
 * 视觉口径：绢帛底 + 磨砂毛玻璃面板，暖金描边 / 微光，墨色衬线；色值只取 [EasternTokens] /
 * [ShelfTokens]，不裸写 hex；动效走 spring 口径，本屏不另立固定补间。
 */

/** 编辑器占位：代表「新建分组」，与具体 groupId 区分。 */
private const val EDIT_ADD: Long = Long.MIN_VALUE

@Composable
fun BookGroupManageSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberBookGroupManageState()

    // 二级视图：null = 分组列表；否则进入该组的移书面板。
    var openGroupId by remember { mutableStateOf<Long?>(null) }
    // 行内编辑器：null 无编辑；[EDIT_ADD] 新建；否则为改名目标分组。
    var editorId by remember { mutableStateOf<Long?>(null) }
    var draft by remember { mutableStateOf(TextFieldValue("")) }
    var error by remember { mutableStateOf<String?>(null) }
    // 删除确认条：待删分组 id；null 即未确认。
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }
    // 多选：本组已选 / 组外已选（bookUrl 集合）。
    var selectedIn by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedOut by remember { mutableStateOf<Set<String>>(emptySet()) }

    InkHalfSheet(
        visible = visible,
        onDismiss = {
            openGroupId = null
            editorId = null
            pendingDeleteId = null
            onDismiss()
        },
        title = "书架分组",
        modifier = modifier,
        content = {

        val openGroup = openGroupId?.let { id -> state.groups.firstOrNull { it.groupId == id } }
        if (openGroup == null) {
            GroupListBody(
                state = state,
                editorId = editorId,
                draft = draft,
                error = error,
                pendingDeleteId = pendingDeleteId,
                onDraftChange = { draft = it },
                onStartAdd = {
                    draft = TextFieldValue("")
                    error = null
                    editorId = EDIT_ADD
                },
                onStartRename = { group ->
                    draft = TextFieldValue(group.groupName, TextRange(group.groupName.length))
                    error = null
                    editorId = group.groupId
                },
                onSubmitEditor = {
                    val result = if (editorId == EDIT_ADD) {
                        state.addGroup(draft.text)
                    } else {
                        state.renameGroup(editorId ?: return@GroupListBody, draft.text)
                    }
                    if (result == null) {
                        editorId = null
                        draft = TextFieldValue("")
                        error = null
                    } else {
                        error = result
                    }
                },
                onCancelEditor = {
                    editorId = null
                    draft = TextFieldValue("")
                    error = null
                },
                onRequestDelete = { group -> pendingDeleteId = group.groupId },
                onCancelDelete = { pendingDeleteId = null },
                onConfirmDelete = {
                    pendingDeleteId?.let(state::deleteGroup)
                    pendingDeleteId = null
                },
                onOpenMembership = { group ->
                    selectedIn = emptySet()
                    selectedOut = emptySet()
                    openGroupId = group.groupId
                },
            )
        } else {
            MembershipBody(
                group = openGroup,
                state = state,
                selectedIn = selectedIn,
                selectedOut = selectedOut,
                onToggleIn = { url ->
                    selectedIn = if (url in selectedIn) selectedIn - url else selectedIn + url
                },
                onToggleOut = { url ->
                    selectedOut = if (url in selectedOut) selectedOut - url else selectedOut + url
                },
                onAssign = {
                    state.assignBooks(openGroup.groupId, selectedOut.toList())
                    selectedOut = emptySet()
                },
                onUnassign = {
                    state.unassignBooks(openGroup.groupId, selectedIn.toList())
                    selectedIn = emptySet()
                },
                onBack = { openGroupId = null },
            )
        }
    }
    )
}

// ─────────────────────────── 分组列表 ───────────────────────────

@Composable
private fun GroupListBody(
    state: BookGroupManageState,
    editorId: Long?,
    draft: TextFieldValue,
    error: String?,
    pendingDeleteId: Long?,
    onDraftChange: (TextFieldValue) -> Unit,
    onStartAdd: () -> Unit,
    onStartRename: (BookGroup) -> Unit,
    onSubmitEditor: () -> Unit,
    onCancelEditor: () -> Unit,
    onRequestDelete: (BookGroup) -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onOpenMembership: (BookGroup) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                BasicText(
                    text = "共 ${state.groups.size} 组 · ${state.pool.size} 卷",
                    style = TextStyle(
                        color = ShelfTokens.textPrimary,
                        fontSize = 15.sp,
                        fontFamily = ShelfTokens.serifTitle,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                BasicText(
                    text = "分组只归置书卷，不删除书籍",
                    style = TextStyle(
                        color = ShelfTokens.textTertiary,
                        fontSize = 11.sp,
                        fontFamily = ShelfTokens.serifBody,
                    ),
                )
            }
            InkButton(
                text = "新建分组",
                onClick = onStartAdd,
                variant = InkButtonVariant.SECONDARY,
                enabled = editorId == null,
            )
        }

        if (editorId == EDIT_ADD) {
            GroupEditorRow(
                draft = draft,
                error = error,
                confirmLabel = "创建",
                onDraftChange = onDraftChange,
                onSubmit = onSubmitEditor,
                onCancel = onCancelEditor,
            )
        }

        if (state.groups.isEmpty()) {
            EmptyGroupHint(Modifier.fillMaxWidth())
        } else {
            state.groups.forEach { group ->
                val count = state.counts[group.groupId] ?: 0
                val systemGroup = group.groupId <= 0
                when {
                    pendingDeleteId == group.groupId -> DeleteConfirmRow(
                        group = group,
                        bookCount = count,
                        onCancel = onCancelDelete,
                        onConfirm = onConfirmDelete,
                    )

                    editorId == group.groupId -> GroupEditorRow(
                        draft = draft,
                        error = error,
                        confirmLabel = "保存",
                        onDraftChange = onDraftChange,
                        onSubmit = onSubmitEditor,
                        onCancel = onCancelEditor,
                    )

                    else -> GroupRow(
                        group = group,
                        bookCount = count,
                        systemGroup = systemGroup,
                        onRename = { onStartRename(group) },
                        onOpenMembership = { onOpenMembership(group) },
                        onDelete = { onRequestDelete(group) },
                        onMoveUp = { state.moveUp(group.groupId) },
                        onMoveDown = { state.moveDown(group.groupId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupRow(
    group: BookGroup,
    bookCount: Int,
    systemGroup: Boolean,
    onRename: () -> Unit,
    onOpenMembership: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val shape = RoundedCornerShape(ShelfTokens.CARD_RADIUS_DP.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .frostGlass(shape)
            .border(1.dp, EasternTokens.goldStroke, shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // 分组印信：取名称首字，墨底金边；无名回落「卷」。
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(EasternTokens.ink)
                    .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = group.groupName.trim().firstOrNull()?.toString() ?: "卷",
                    style = TextStyle(
                        color = EasternTokens.gold,
                        fontSize = 15.sp,
                        fontFamily = ShelfTokens.serifTitle,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BasicText(
                        text = group.groupName.ifBlank { "未命名分组" },
                        style = TextStyle(
                            color = ShelfTokens.textPrimary,
                            fontSize = 15.sp,
                            fontFamily = ShelfTokens.serifTitle,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    if (systemGroup) {
                        BasicText(
                            text = "系统",
                            style = TextStyle(
                                color = ShelfTokens.textTertiary,
                                fontSize = 10.sp,
                                fontFamily = ShelfTokens.serifBody,
                            ),
                        )
                    }
                }
                BasicText(
                    text = "$bookCount 卷 · 序 ${group.order}",
                    style = TextStyle(
                        color = ShelfTokens.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = ShelfTokens.serifBody,
                    ),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!systemGroup) {
                RowActionLink("上移", enabled = true, onClick = onMoveUp)
                RowActionLink("下移", enabled = true, onClick = onMoveDown)
                RowActionLink("改名", enabled = true, onClick = onRename)
                RowActionLink("移书", enabled = true, onClick = onOpenMembership)
                RowActionLink("删除", danger = true, enabled = true, onClick = onDelete)
            } else {
                RowActionLink("查看", enabled = true, onClick = onOpenMembership)
            }
        }
    }
}

@Composable
private fun GroupEditorRow(
    draft: TextFieldValue,
    error: String?,
    confirmLabel: String,
    onDraftChange: (TextFieldValue) -> Unit,
    onSubmit: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ShelfTokens.CARD_RADIUS_DP.dp))
            .background(ShelfTokens.bgSurface)
            .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(ShelfTokens.CARD_RADIUS_DP.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BasicTextField(
            value = draft,
            onValueChange = { next ->
                // 超长确定行为：输入层硬截 20 字，落库名不超 [BookGroupNameRules.MAX_LEN]。
                val capped = if (next.text.length > BookGroupNameRules.MAX_LEN) {
                    next.copy(text = next.text.take(BookGroupNameRules.MAX_LEN))
                } else {
                    next
                }
                onDraftChange(capped)
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            textStyle = TextStyle(
                color = ShelfTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = ShelfTokens.serifBody,
            ),
            cursorBrush = SolidColor(ShelfTokens.textAccent),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onSubmit() }),
        )
        if (error != null) {
            BasicText(
                text = error,
                style = TextStyle(
                    color = ShelfTokens.textAccent,
                    fontSize = 12.sp,
                    fontFamily = ShelfTokens.serifBody,
                ),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InkButton(
                text = confirmLabel,
                onClick = onSubmit,
                variant = InkButtonVariant.PRIMARY,
            )
            InkButton(
                text = "取消",
                onClick = onCancel,
                variant = InkButtonVariant.GHOST,
            )
        }
    }
}

@Composable
private fun DeleteConfirmRow(
    group: BookGroup,
    bookCount: Int,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ShelfTokens.CARD_RADIUS_DP.dp))
            .background(EasternTokens.paperFrost)
            .border(1.dp, EasternTokens.accent.copy(alpha = 0.5f), RoundedCornerShape(ShelfTokens.CARD_RADIUS_DP.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BasicText(
            text = "删除分组「${group.groupName.ifBlank { "未命名分组" }}」？",
            style = TextStyle(
                color = EasternTokens.ink,
                fontSize = 15.sp,
                fontFamily = ShelfTokens.serifTitle,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        BasicText(
            text = "组内 $bookCount 卷将回到未分组，书籍本体、进度与目录都会保留，不会被删除。",
            style = TextStyle(
                color = EasternTokens.inkSoft,
                fontSize = 12.sp,
                fontFamily = ShelfTokens.serifBody,
            ),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InkButton(
                text = "取消",
                onClick = onCancel,
                variant = InkButtonVariant.SECONDARY,
            )
            InkButton(
                text = "删除分组",
                onClick = onConfirm,
                variant = InkButtonVariant.PRIMARY,
            )
        }
    }
}

@Composable
private fun EmptyGroupHint(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(ShelfTokens.CARD_RADIUS_DP.dp))
            .background(ShelfTokens.bgSurface)
            .border(1.dp, EasternTokens.inkDivider, RoundedCornerShape(ShelfTokens.CARD_RADIUS_DP.dp))
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(
                text = "暂无分组",
                style = TextStyle(
                    color = ShelfTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = ShelfTokens.serifTitle,
                    fontWeight = FontWeight.Medium,
                ),
            )
            BasicText(
                text = "点「新建分组」归置书架书卷",
                style = TextStyle(
                    color = ShelfTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = ShelfTokens.serifBody,
                ),
            )
        }
    }
}

// ─────────────────────────── 移书面板 ───────────────────────────

@Composable
private fun MembershipBody(
    group: BookGroup,
    state: BookGroupManageState,
    selectedIn: Set<String>,
    selectedOut: Set<String>,
    onToggleIn: (String) -> Unit,
    onToggleOut: (String) -> Unit,
    onAssign: () -> Unit,
    onUnassign: () -> Unit,
    onBack: () -> Unit,
) {
    val inBooks = state.booksInGroup(group.groupId)
    val outBooks = state.booksOutside(group.groupId)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RowActionLink("‹ 返回", enabled = true, onClick = onBack)
            BasicText(
                text = group.groupName.ifBlank { "未命名分组" },
                style = TextStyle(
                    color = ShelfTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = ShelfTokens.serifTitle,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = "${inBooks.size} 卷",
                style = TextStyle(
                    color = ShelfTokens.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = ShelfTokens.serifBody,
                ),
            )
        }

        MembershipSection(
            title = "本组书卷",
            books = inBooks,
            selected = selectedIn,
            onToggle = onToggleIn,
            emptyHint = "本组暂无书卷，可从下方书架选书移入",
            actionText = "移出所选 (${selectedIn.size})",
            actionEnabled = selectedIn.isNotEmpty(),
            onAction = onUnassign,
        )

        MembershipSection(
            title = "书架其他书卷",
            books = outBooks,
            selected = selectedOut,
            onToggle = onToggleOut,
            emptyHint = "书架其他书卷已全在本组",
            actionText = "移入所选 (${selectedOut.size})",
            actionEnabled = selectedOut.isNotEmpty(),
            onAction = onAssign,
        )
    }
}

@Composable
private fun MembershipSection(
    title: String,
    books: List<Book>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    emptyHint: String,
    actionText: String,
    actionEnabled: Boolean,
    onAction: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText(
            text = "$title · ${books.size}",
            style = TextStyle(
                color = ShelfTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = ShelfTokens.serifTitle,
                fontWeight = FontWeight.Medium,
            ),
        )
        if (books.isEmpty()) {
            BasicText(
                text = emptyHint,
                style = TextStyle(
                    color = ShelfTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = ShelfTokens.serifBody,
                ),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                books.forEach { book ->
                    MembershipBookRow(
                        book = book,
                        checked = book.bookUrl in selected,
                        onToggle = { onToggle(book.bookUrl) },
                    )
                }
            }
        }
        InkButton(
            text = actionText,
            onClick = onAction,
            variant = InkButtonVariant.SECONDARY,
            enabled = actionEnabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MembershipBookRow(
    book: Book,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .frostGlass(shape)
            .border(
                1.dp,
                if (checked) EasternTokens.gold else EasternTokens.inkDivider,
                shape,
            )
            .pointerInput(book.bookUrl) {
                detectTapGestures(onTap = { onToggle() })
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CoverImage(
            coverUrl = book.getDisplayCover(),
            name = book.name,
            author = book.author,
            sourceOrigin = book.origin,
            modifier = Modifier
                .width(40.dp)
                .aspectRatio(2f / 3f),
            shape = RoundedCornerShape(6.dp),
            noImageLabel = "无封面",
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = book.name.ifBlank { "无名卷" },
                style = TextStyle(
                    color = ShelfTokens.textPrimary,
                    fontSize = 14.sp,
                    fontFamily = ShelfTokens.serifTitle,
                    fontWeight = FontWeight.Medium,
                ),
            )
            BasicText(
                text = book.author.ifBlank { "佚名" },
                style = TextStyle(
                    color = ShelfTokens.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = ShelfTokens.serifBody,
                ),
            )
        }
        CheckboxBox(checked = checked)
    }
}

@Composable
private fun CheckboxBox(checked: Boolean) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (checked) EasternTokens.gold else EasternTokens.paperFrost)
            .border(1.dp, if (checked) EasternTokens.gold else EasternTokens.mutedSoft, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            BasicText(
                text = "✓",
                style = TextStyle(
                    color = EasternTokens.paper,
                    fontSize = 13.sp,
                    fontFamily = ShelfTokens.serifTitle,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}

@Composable
private fun RowActionLink(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .pointerInput(text) {
                detectTapGestures(onTap = { if (enabled) onClick() })
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = when {
                    !enabled -> ShelfTokens.textTertiary
                    danger -> ShelfTokens.textAccent
                    else -> ShelfTokens.textSecondary
                },
                fontSize = 12.sp,
                fontFamily = ShelfTokens.serifBody,
            ),
        )
    }
}
