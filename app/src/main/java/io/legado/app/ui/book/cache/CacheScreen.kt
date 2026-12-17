package io.legado.app.ui.book.cache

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.help.book.isLocal
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.components.list.InfoAction
import io.legado.app.ui.components.list.InfoLeading
import io.legado.app.ui.components.list.InfoRow

/**
 * 落文 · 离线缓存管理页（旧 View 九页 Compose 装配样板）。
 *
 * 业务数据流仍归 [CacheActivity] / [CacheViewModel] / `CacheBook` / `ExportBookService`；
 * 本屏只承接画面装配：顶栏（返回 + 标题 + 分组副标题）、书目列表（起停 / 导出动作、行内进度、
 * 缓存章数状态行）、空列表兜底、批量缓存确认档，以及溢出菜单（分组选择 / 导出配置 / 日志）。
 *
 * 颜色只取 [ComponentTokens] 与 Ink* 组件槽位，本子域不内联 hex，不引 MaterialTheme / M3 默认样式。
 */

/** 页面档位：加载中 / 无缓存书 / 就绪（列表）/ 批量缓存确认。 */
enum class CacheStage { LOADING, EMPTY, READY, CONFIRM }

/**
 * 纯函数：由宿主观察到的真值解析页面档位。供 JVM 测试直调，不依赖 Compose UI test。
 *
 * 口径（与旧 Activity 视图分支一致）：
 * - 待确认优先出 CONFIRM（确认框浮在当前档之上）；
 * - 尚未流出数据且在加载出 LOADING；
 * - 列表为空出 EMPTY；
 * - 其余出 READY。
 */
fun resolveCacheStage(
    books: List<Book>,
    loading: Boolean,
    confirmPending: Boolean,
): CacheStage = when {
    confirmPending -> CacheStage.CONFIRM
    loading && books.isEmpty() -> CacheStage.LOADING
    books.isEmpty() -> CacheStage.EMPTY
    else -> CacheStage.READY
}

/** 旧 View 控件清点条目：[legacyId] 对齐旧布局 / 旧菜单 id，[slot] 为本屏装配槽位。 */
data class CacheControl(
    val legacyId: String,
    val slot: String,
    val label: String,
)

/**
 * 旧 View 控件清点清单（2 个布局控件 + 16 个菜单 / 行动作）。
 *
 * 清单是迁移对账的唯一口径：旧布局每一个控件 / 菜单项都必须在本屏有对应槽位，测试按此核对不漏控件。
 * 注：旧页未呈现「清除缓存」「缓存大小」控件，本次不新增；确认档对应旧 `sureCacheBook` 批量缓存确认框。
 */
object CacheControls {

    val inventory: List<CacheControl> = listOf(
        CacheControl("title_bar", "顶栏（标题 + 分组副标题）", "标题栏"),
        CacheControl("recycler_view", "书目列表（InfoRow 行）", "缓存书列表"),
        CacheControl("menu_download", "缓存 / 停止主动作（长按展开后两条）", "顶栏主动作"),
        CacheControl("menu_download_after", "从当前章之后缓存", "溢出菜单"),
        CacheControl("menu_download_all", "全本缓存", "溢出菜单"),
        CacheControl("menu_book_group", "分组筛选（缓存范围）", "溢出菜单 · 分组"),
        CacheControl("menu_export_all", "导出所有", "溢出菜单"),
        CacheControl("menu_enable_replace", "净化替换开关", "溢出菜单"),
        CacheControl("menu_enable_custom_export", "自定义导出章节开关", "溢出菜单"),
        CacheControl("menu_export_web_dav", "导出到 WebDav", "溢出菜单"),
        CacheControl("menu_export_no_chapter_name", "导出不含章节名", "溢出菜单"),
        CacheControl("menu_export_pics_file", "导出图片文件", "溢出菜单"),
        CacheControl("menu_parallel_export", "并行导出", "溢出菜单"),
        CacheControl("menu_export_folder", "导出目录", "溢出菜单"),
        CacheControl("menu_export_file_name", "导出文件名", "溢出菜单"),
        CacheControl("menu_export_type", "导出格式", "溢出菜单"),
        CacheControl("menu_export_charset", "导出编码", "溢出菜单"),
        CacheControl("menu_log", "应用日志", "溢出菜单"),
        CacheControl("iv_download", "行内起停缓存", "书目行动作"),
        CacheControl("tv_export", "行内导出", "书目行动作"),
    )
}

/** 缓存页只读快照：字段全部取自宿主观察到的 Activity / ViewModel / Service 真值，本屏不另立可变状态。 */
data class CacheUiState(
    val title: String,
    val subtitle: String,
    val books: List<Book>,
    val groups: List<BookGroup>,
    val selectedGroupId: Long,
    val cacheRunning: Boolean,
    val loading: Boolean,
    val confirmPending: Boolean,
    val revision: Long,
    val cacheChapters: Map<String, HashSet<String>>,
    val exportProgress: (String) -> Int? = { null },
    val exportMsg: (String) -> String? = { null },
)

/** 页面文案（宿主按既有 string 资源解析后透传，本屏不直写文案字面量）。 */
data class CacheLabels(
    val emptyMessage: String,
    val export: String,
    val authorShow: String,
    val localBook: String,
    val downloadCount: String,
    val loading: String,
    val confirmTitle: String,
    val confirmMessage: String,
    val confirmYes: String,
    val confirmNo: String,
    val startLabel: String,
    val stopLabel: String,
    val group: String,
    val overflow: String,
)

/** 缓存页动作回调：实现归宿主 Activity，本屏只做触发。 */
data class CacheActions(
    val onBack: () -> Unit,
    val onToggleAfterCurrent: () -> Unit,
    val onToggleAll: () -> Unit,
    val onExportAll: () -> Unit,
    val onRowToggle: (Book) -> Unit,
    val onRowExport: (Int) -> Unit,
    val onGroupSelect: (Long) -> Unit,
    val onExportFolder: () -> Unit,
    val onExportFileName: () -> Unit,
    val onExportType: () -> Unit,
    val onExportCharset: () -> Unit,
    val onToggleReplace: () -> Unit,
    val onToggleCustomExport: () -> Unit,
    val onToggleWebDav: () -> Unit,
    val onToggleNoChapterName: () -> Unit,
    val onTogglePicsFile: () -> Unit,
    val onToggleParallel: () -> Unit,
    val onOpenLog: () -> Unit,
    val onConfirmYes: () -> Unit,
    val onConfirmDismiss: () -> Unit,
)

/**
 * 缓存管理屏装配。
 *
 * @param state 只读页面快照
 * @param labels 既有 string 资源解析出的文案
 * @param actions 控制动作回调
 * @param menuActions 溢出菜单条目（旧 options menu 配置项逐条承接）
 */
@Composable
fun CacheScreen(
    state: CacheUiState,
    labels: CacheLabels,
    actions: CacheActions,
    menuActions: List<ToolAction>,
    modifier: Modifier = Modifier,
) {
    val stage = resolveCacheStage(state.books, state.loading, state.confirmPending)
    var overflowOpen by remember { mutableStateOf(false) }

    ToolPageScaffold(
        title = state.title,
        onBack = actions.onBack,
        modifier = modifier,
        actions = listOf(
            ToolAction(
                label = if (state.cacheRunning) labels.stopLabel else labels.startLabel,
                // 主动作沿用旧 `menu_download`：运行中再点即停止；文案口径在宿主解析。
                onClick = actions.onToggleAfterCurrent,
            ),
            ToolAction(label = labels.overflow, onClick = { overflowOpen = true }),
        ),
    ) {
        when (stage) {
            CacheStage.LOADING -> LoadingStage(labels.loading)
            CacheStage.EMPTY -> InkEmptyState(
                message = labels.emptyMessage,
                modifier = Modifier.fillMaxWidth(),
            )

            CacheStage.READY -> BookListStage(state = state, labels = labels, actions = actions)
            CacheStage.CONFIRM -> BookListStage(state = state, labels = labels, actions = actions)
        }

        if (overflowOpen) {
            OverflowPanel(
                state = state,
                labels = labels,
                menuActions = menuActions,
                onGroupSelect = { groupId ->
                    overflowOpen = false
                    actions.onGroupSelect(groupId)
                },
                onDismiss = { overflowOpen = false },
            )
        }

        if (stage == CacheStage.CONFIRM) {
            ConfirmDialog(
                labels = labels,
                onYes = actions.onConfirmYes,
                onDismiss = actions.onConfirmDismiss,
            )
        }
    }
}

/** 就绪档：缓存书目列表。 */
@Composable
private fun BookListStage(
    state: CacheUiState,
    labels: CacheLabels,
    actions: CacheActions,
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(state.books, key = { _, item -> item.bookUrl }) { index, book ->
            CacheBookRow(
                book = book,
                index = index,
                labels = labels,
                cacheChapters = state.cacheChapters,
                exportProgress = state.exportProgress,
                exportMsg = state.exportMsg,
                onToggle = actions.onRowToggle,
                onExport = actions.onRowExport,
            )
        }
    }
}

/** 书目行：标题 / 作者 / 缓存章数状态行 + 导出消息行 + 起停 / 导出动作 + 进度条。 */
@Composable
private fun CacheBookRow(
    book: Book,
    index: Int,
    labels: CacheLabels,
    cacheChapters: Map<String, HashSet<String>>,
    exportProgress: (String) -> Int?,
    exportMsg: (String) -> String?,
    onToggle: (Book) -> Unit,
    onExport: (Int) -> Unit,
) {
    val msg = exportMsg(book.bookUrl)
    val progress = exportProgress(book.bookUrl)?.let {
        it.toFloat() / book.totalChapterNum.coerceAtLeast(1)
    }
    InfoRow(
        title = book.name,
        subtitle = labels.authorShow.format(book.getRealAuthor()),
        lines = listOfNotNull(cacheBookStatus(cacheChapters, book, labels), msg),
        leading = InfoLeading.NONE,
        actions = setOf(InfoAction.PLAY, InfoAction.EXPORT),
        actionLabel = labels.export,
        progress = progress,
        modifier = Modifier.fillMaxWidth(),
        onRow = {},
        onAction = { action ->
            when (action) {
                InfoAction.PLAY -> onToggle(book)
                InfoAction.EXPORT -> onExport(index)
                else -> Unit
            }
        },
    )
}

/** 加载态：暖金按钮形加载文案，不允许空白。 */
@Composable
private fun LoadingStage(label: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        InkButton(
            text = label,
            variant = InkButtonVariant.SECONDARY,
            loading = true,
            enabled = false,
            onClick = {},
        )
    }
}

/** 溢出面板：分组选择 + 旧 options menu 配置项。 */
@Composable
private fun OverflowPanel(
    state: CacheUiState,
    labels: CacheLabels,
    menuActions: List<ToolAction>,
    onGroupSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgOverlay.copy(alpha = 0.32f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
    Column(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(top = 56.dp, end = 8.dp)
            .width(220.dp)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface),
    ) {
        if (state.groups.isNotEmpty()) {
            BasicText(
                text = labels.group,
                style = TextStyle(
                    color = ComponentTokens.stoneBlue,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeSansFamily,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
            state.groups.forEach { group ->
                OverflowRow(
                    label = buildString {
                        if (group.groupId == state.selectedGroupId) append("✓ ")
                        append(group.groupName)
                    },
                    onClick = { onGroupSelect(group.groupId) },
                )
            }
        }
        menuActions.forEach { action ->
            OverflowRow(
                label = action.label,
                enabled = action.enabled,
                danger = action.danger,
                onClick = {
                    onDismiss()
                    action.onClick()
                },
            )
        }
    }
    }
}

/** 溢出条目行：≥48dp 触达，文字槽位走 token 色。 */
@Composable
private fun OverflowRow(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = when {
                    !enabled -> ComponentTokens.textTertiary
                    danger -> ComponentTokens.textAccent
                    else -> ComponentTokens.textSecondary
                },
                fontSize = 14.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

/** 批量缓存确认档：旧 `sureCacheBook` 确认框的 Compose 承接。 */
@Composable
private fun ConfirmDialog(
    labels: CacheLabels,
    onYes: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgOverlay.copy(alpha = 0.40f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                .background(ComponentTokens.bgSurface)
                .padding(20.dp),
        ) {
            BasicText(
                text = labels.confirmTitle,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 17.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Spacer(Modifier.height(8.dp))
            BasicText(
                text = labels.confirmMessage,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.End) {
                InkButton(
                    text = labels.confirmNo,
                    variant = InkButtonVariant.GHOST,
                    onClick = onDismiss,
                )
                Spacer(Modifier.width(10.dp))
                InkButton(
                    text = labels.confirmYes,
                    variant = InkButtonVariant.PRIMARY,
                    onClick = onYes,
                )
            }
        }
    }
}

/**
 * 行状态文案：本地书 / 已缓存章数 / 加载中兜底；纯函数，不依赖适配器可变状态。
 * 口径与旧 `CacheAdapter.cacheStatus` 一致。
 */
fun cacheBookStatus(
    cacheChapters: Map<String, HashSet<String>>,
    book: Book,
    labels: CacheLabels,
): String = when {
    book.isLocal -> labels.localBook
    else -> cacheChapters[book.bookUrl]?.let {
        labels.downloadCount.format(it.size, book.totalChapterNum)
    } ?: labels.loading
}
