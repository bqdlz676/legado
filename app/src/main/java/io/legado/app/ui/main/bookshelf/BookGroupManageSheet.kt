package io.legado.app.ui.main.bookshelf

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.components.frostGlass
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.image.CoverImage
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 落文 · 书架分组管理半屏（X69）。
 *
 * 四件落点：
 *  1. 分组列表：全部分组（名称 / 书数 / 排序），支持新增、改名、删除、上下移动；
 *  2. 移书入组：组内 / 组外两栏多选，移入走既有位或 DAO，移出清该位；
 *  3. 删除分组：确认条明示组内书卷回到未分组、不连带删书；
 *  4. 入口：书架页眉「分组」 glyph 菜单进入（挂载见 [BookshelfScreen] / [InkShelfFragment]）。
 *
 * 视觉口径：绢帛底 + 磨砂毛玻璃面板，暖金描边 / 微光，墨色衬线；色值只取当前皮肤
 * [LocalSkin] 色板与 [ComponentTokens]，屏内不内联 hex、不造色值；动效走 spring 规格
 * （[rememberSpringEnter] / [InkMotion.pressSpring] / [InkMotion.pressFadeTween]），本屏不另立固定补间。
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
            // 半屏入场弹簧：与底栏 sheetSpring 同档（刚度 320 / 阻尼 0.72），透明度、微缩放、
            // 上浮位移全部由入场进度派生；不挂 Material ripple，不另写固定时长补间。
            val enter = rememberSpringEnter(visible = visible, spec = ComponentTokens.sheetSpring<Float>())

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .springEnter(enter),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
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
                        color = ComponentTokens.textPrimary,
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                BasicText(
                    text = "分组只归置书卷，不删除书籍",
                    style = TextStyle(
                        // 辅助说明走三级字色：装饰 / 占位档，不承担正文阅读。
                        color = ComponentTokens.textTertiary,
                        fontSize = 11.sp,
                        fontFamily = InkFonts.composeFamily,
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
    val palette = LocalSkin.current.palette
    // 卡片圆角取组件库 16dp 档，不另立私有半径。
    val shape = RoundedCornerShape(ComponentTokens.cardRadius)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .frostGlass(shape)
            // 卡片暖金描边走皮肤细线描边槽（strokeHairline）：随皮肤切换，不在屏内派生金边 alpha。
            .border(1.dp, Color(palette.strokeHairline), shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // 分组印信：取名称首字，墨底金边；无名回落「卷」。墨底取皮肤最墨阶 ink1，
            // 金字取描金一阶 gold1，保证暗 / 亮皮肤下印信都是深底浅字。
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(palette.ink1))
                    .border(1.dp, Color(palette.strokeHairline), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = group.groupName.trim().firstOrNull()?.toString() ?: "卷",
                    style = TextStyle(
                        color = Color(palette.gold1),
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeTitleFamily,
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
                            color = ComponentTokens.textPrimary,
                            fontSize = 15.sp,
                            fontFamily = InkFonts.composeFamily,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    if (systemGroup) {
                        BasicText(
                            text = "系统",
                            style = TextStyle(
                                color = ComponentTokens.textTertiary,
                                fontSize = 10.sp,
                                fontFamily = InkFonts.composeFamily,
                            ),
                        )
                    }
                }
                BasicText(
                    text = "$bookCount 卷 · 序 ${group.order}",
                    style = TextStyle(
                        // 元信息走二级字色，与主文拉开层级。
                        color = ComponentTokens.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = InkFonts.composeFamily,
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
    val palette = LocalSkin.current.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .border(1.dp, Color(palette.strokeHairline), RoundedCornerShape(ComponentTokens.cardRadius))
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
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            // 光标与错误提示同取朱砂强调槽：输入态可辨，错误态不另造色值。
            cursorBrush = SolidColor(ComponentTokens.textAccent),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onSubmit() }),
        )
        if (error != null) {
            BasicText(
                text = error,
                style = TextStyle(
                    color = ComponentTokens.textAccent,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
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
    val palette = LocalSkin.current.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            // 确认条浮起面取 paperRaised：与普通卡片面拉开层级，提示这是待确认的危险操作。
            .background(Color(palette.paperRaised))
            // 危险描边取 warn 橙 50%：删除是警示而非致命错误；alpha 在屏内派生，色槽不另造。
            .border(1.dp, Color(palette.warn).copy(alpha = 0.5f), RoundedCornerShape(ComponentTokens.cardRadius))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BasicText(
            text = "删除分组「${group.groupName.ifBlank { "未命名分组" }}」？",
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        BasicText(
            text = "组内 $bookCount 卷将回到未分组，书籍本体、进度与目录都会保留，不会被删除。",
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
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
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            // 空态兜底卡描边走分隔线槽（colorDivider）：弱提示，不抢主卡片金边层级。
            .border(1.dp, ComponentTokens.colorDivider, RoundedCornerShape(ComponentTokens.cardRadius))
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(
                text = "暂无分组",
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeFamily,
                    fontWeight = FontWeight.Medium,
                ),
            )
            BasicText(
                text = "点「新建分组」归置书架书卷",
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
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
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = "${inBooks.size} 卷",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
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
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
                fontWeight = FontWeight.Medium,
            ),
        )
        if (books.isEmpty()) {
            BasicText(
                text = emptyHint,
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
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
    val palette = LocalSkin.current.palette
    val shape = RoundedCornerShape(12.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // 按压微缩：近临界阻尼（InkMotion.pressSpring），松手即回正，不留可见过冲；不挂 Material ripple。
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "memberRowPress",
    )
    // 按压泛色透明度：120ms 均匀微过渡（InkMotion.pressFadeTween），透明度不走弹簧，避免泛色一闪一闪。
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "memberRowOverlay",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .frostGlass(shape)
            .border(
                1.dp,
                if (checked) Color(palette.gold1) else ComponentTokens.colorDivider,
                shape,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onToggle,
            ),
    ) {
        // 按压泛色层：matchParentSize 只能在 BoxScope 用，外层先套 Box 承载底材，本层在真 Box 作用域内铺满卡面、不挤压兄弟；朱砂 / 金 8%→16% 浸染，alpha 随 overlayAlpha 收尾。
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Color(palette.accent).copy(
                        alpha = ComponentTokens.accentOverlay(pressed = pressed, hovered = false) * overlayAlpha,
                    ),
                ),
        )
        Row(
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
                        color = ComponentTokens.textPrimary,
                        fontSize = 14.sp,
                        fontFamily = InkFonts.composeFamily,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                BasicText(
                    text = book.author.ifBlank { "佚名" },
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
            CheckboxBox(checked = checked)
        }
    }
}

@Composable
private fun CheckboxBox(checked: Boolean) {
    val palette = LocalSkin.current.palette
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(6.dp))
            // 未勾选底取浮起面 paperRaised；勾选底取描金一阶 gold1，与行描边同槽。
            .background(if (checked) Color(palette.gold1) else Color(palette.paperRaised))
            .border(
                1.dp,
                if (checked) Color(palette.gold1) else Color(palette.textTertiary),
                RoundedCornerShape(6.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            BasicText(
                text = "✓",
                style = TextStyle(
                    // 勾形取主字色：金底上暗 / 亮皮肤都保持可读，不取死纸色。
                    color = Color(palette.textPrimary),
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeTitleFamily,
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
    val palette = LocalSkin.current.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // 链接按压微缩：近临界阻尼（InkMotion.pressSpring），小行程不弹晃；不挂 Material ripple。
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "groupLinkPress",
    )
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = when {
                    !enabled -> Color(palette.textTertiary)
                    // 危险操作（删除）走 warn 橙；普通链接走二级字色；禁用态落三级灰。
                    danger -> Color(palette.warn)
                    else -> Color(palette.textSecondary)
                },
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}
