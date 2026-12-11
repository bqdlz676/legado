// 落文 · 书籍详情页（ink 新皮）。
// 本文件只做渲染：封面 / 书名作者来源 / 简介 / 目录与分组入口 / 底部阅读书架栏 / 溢出菜单；
// 取书、加载、换源、编辑、上传、缓存、变量、登录、跳转等业务回调全部回 [BookInfoActivity]，
// ViewModel 签名与对外契约不动。富文本简介（HTML / Markdown / WebView）仍由 Activity 侧旧容器承载，
// 通过 [introHost] 插槽挂进 Compose。
package io.legado.app.ui.book.info

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import io.legado.app.data.entities.Book
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.FrostPanel
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolTopBar
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.widget.image.CoverImageView

/**
 * 详情页渲染状态：全部为扁平值，由 Activity 从 ViewModel / LiveData 折算后传入，Screen 不直接碰 LiveData。
 * [coverBook] 仅用于封面加载器取封面 / 书名 / 作者兜底位图，不参与其它渲染。
 */
data class BookInfoInkUi(
    val name: String,
    val author: String,
    val origin: String,
    val lasted: String,
    val tocLine: String,
    val groupText: String,
    val kinds: List<String>,
    val introPresent: Boolean,
    val introCanCollapse: Boolean,
    val introExpanded: Boolean,
    val chaptersEmpty: Boolean,
    val bookMissing: Boolean,
    val loading: Boolean,
    val inShelf: Boolean,
    val isLocal: Boolean,
    val isWebFile: Boolean,
    val sourceExists: Boolean,
    val hasLogin: Boolean,
    val canUpdateTask: Boolean,
    val isLocalTxt: Boolean,
    val hasCustomBtn: Boolean,
    val canUpdateChecked: Boolean,
    val splitLongChecked: Boolean,
    val deleteAlertChecked: Boolean,
    val coverBook: Book?,
)

/** 页面文案收口：Activity 用 getString 取既有资源串后传入，Screen 不直接引用 R.string。 */
data class BookInfoInkLabels(
    val title: String,
    val author: String,
    val origin: String,
    val latest: String,
    val group: String,
    val toc: String,
    val changeSource: String,
    val changeGroup: String,
    val viewToc: String,
    val reading: String,
    val shelfAdd: String,
    val shelfRemove: String,
    val introExpand: String,
    val introCollapse: String,
    val introEmpty: String,
    val bookMissing: String,
    val bookNameFallback: String,
    val customBtn: String,
    val edit: String,
    val share: String,
    val upload: String,
    val refresh: String,
    val updateTask: String,
    val login: String,
    val toTop: String,
    val sourceVariable: String,
    val bookVariable: String,
    val copyBookUrl: String,
    val copyTocUrl: String,
    val allowUpdate: String,
    val splitLongChapter: String,
    val deleteAlert: String,
    val clearCache: String,
    val log: String,
)

/**
 * 详情页 Compose 壳。
 *
 * 〔口径〕
 * - 绢帛底 [EasternTokens.paper]；卡片 [EasternTokens.paperFrost] 半透 +
 *   [EasternTokens.inkDivider] 描边 + [ComponentTokens.cardRadius] 圆角；主操作暖金 [EasternTokens.gold]。
 * - 不引 Material ripple / elevation / colorScheme；墨触反馈走无 indication 的可点区域。
 * - 状态（书缺失 / 简介空 / 目录空 / 离线）均有可读兜底文案，不留空白态。
 */
@Composable
fun BookInfoInkScreen(
    ui: BookInfoInkUi,
    labels: BookInfoInkLabels,
    introHost: @Composable () -> Unit,
    onBack: () -> Unit,
    onCoverClick: () -> Unit,
    onCoverLongClick: () -> Unit,
    onNameClick: () -> Unit,
    onNameLongClick: () -> Unit,
    onAuthorClick: () -> Unit,
    onAuthorLongClick: () -> Unit,
    onOriginClick: () -> Unit,
    onChangeSource: () -> Unit,
    onViewToc: () -> Unit,
    onChangeGroup: () -> Unit,
    onKindClick: (String) -> Unit,
    onToggleIntro: () -> Unit,
    onRead: () -> Unit,
    onToggleShelf: () -> Unit,
    onRefresh: () -> Unit,
    onMenuCustomBtn: () -> Unit,
    onMenuEdit: () -> Unit,
    onMenuShare: () -> Unit,
    onMenuUpload: () -> Unit,
    onMenuUpdateTask: () -> Unit,
    onMenuLogin: () -> Unit,
    onMenuTop: () -> Unit,
    onMenuSourceVariable: () -> Unit,
    onMenuBookVariable: () -> Unit,
    onMenuCopyBookUrl: () -> Unit,
    onMenuCopyTocUrl: () -> Unit,
    onMenuCanUpdate: () -> Unit,
    onMenuSplitLongChapter: () -> Unit,
    onMenuDeleteAlert: () -> Unit,
    onMenuClearCache: () -> Unit,
    onMenuLog: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(ComponentTokens.cardRadius)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EasternTokens.paper),
    ) {
        Column(Modifier.fillMaxSize()) {
            ToolTopBar(
                title = labels.title,
                onBack = onBack,
                actions = listOf(
                    ToolAction("⋮", onClick = { menuOpen = true }),
                ),
            )

            when {
                // 书不存在：兜底空态，引导返回 / 刷新。
                ui.bookMissing -> InkEmptyState(
                    message = labels.bookMissing,
                    state = ComponentVisualState.EMPTY,
                    compact = false,
                    actionLabel = labels.refresh,
                    onAction = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                )

                else -> ScrollableColumn(
                    ui = ui,
                    labels = labels,
                    shape = shape,
                    introHost = introHost,
                    onCoverClick = onCoverClick,
                    onCoverLongClick = onCoverLongClick,
                    onNameClick = onNameClick,
                    onNameLongClick = onNameLongClick,
                    onAuthorClick = onAuthorClick,
                    onAuthorLongClick = onAuthorLongClick,
                    onOriginClick = onOriginClick,
                    onChangeSource = onChangeSource,
                    onViewToc = onViewToc,
                    onChangeGroup = onChangeGroup,
                    onKindClick = onKindClick,
                    onToggleIntro = onToggleIntro,
                )
            }
        }

        // 底部操作栏：加入/移出书架 + 阅读。磨砂毛玻璃（真实层模糊 + 暖金描边），不用半透明纯色冒充。
        if (!ui.bookMissing) {
            FrostPanel(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(
                    topStart = ComponentTokens.sheetRadius,
                    topEnd = ComponentTokens.sheetRadius,
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BarButton(
                        text = if (ui.inShelf) labels.shelfRemove else labels.shelfAdd,
                        onClick = onToggleShelf,
                        modifier = Modifier.weight(1f),
                    )
                    GoldButton(
                        text = labels.reading,
                        onClick = onRead,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (menuOpen) {
            OverflowDialog(
                ui = ui,
                labels = labels,
                onDismiss = { menuOpen = false },
                onRefresh = { menuOpen = false; onRefresh() },
                onMenuCustomBtn = { menuOpen = false; onMenuCustomBtn() },
                onMenuEdit = { menuOpen = false; onMenuEdit() },
                onMenuShare = { menuOpen = false; onMenuShare() },
                onMenuUpload = { menuOpen = false; onMenuUpload() },
                onMenuUpdateTask = { menuOpen = false; onMenuUpdateTask() },
                onMenuLogin = { menuOpen = false; onMenuLogin() },
                onMenuTop = { menuOpen = false; onMenuTop() },
                onMenuSourceVariable = { menuOpen = false; onMenuSourceVariable() },
                onMenuBookVariable = { menuOpen = false; onMenuBookVariable() },
                onMenuCopyBookUrl = { menuOpen = false; onMenuCopyBookUrl() },
                onMenuCopyTocUrl = { menuOpen = false; onMenuCopyTocUrl() },
                onMenuCanUpdate = { onMenuCanUpdate() },
                onMenuSplitLongChapter = { onMenuSplitLongChapter() },
                onMenuDeleteAlert = { onMenuDeleteAlert() },
                onMenuClearCache = { menuOpen = false; onMenuClearCache() },
                onMenuLog = { menuOpen = false; onMenuLog() },
            )
        }
    }
}

/** 可滚动主信息列：封面 + 信息卡片 + 标签 + 简介。 */
@Composable
private fun ScrollableColumn(
    ui: BookInfoInkUi,
    labels: BookInfoInkLabels,
    shape: RoundedCornerShape,
    introHost: @Composable () -> Unit,
    onCoverClick: () -> Unit,
    onCoverLongClick: () -> Unit,
    onNameClick: () -> Unit,
    onNameLongClick: () -> Unit,
    onAuthorClick: () -> Unit,
    onAuthorLongClick: () -> Unit,
    onOriginClick: () -> Unit,
    onChangeSource: () -> Unit,
    onViewToc: () -> Unit,
    onChangeGroup: () -> Unit,
    onKindClick: (String) -> Unit,
    onToggleIntro: () -> Unit,
) {
    androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            top = 12.dp,
            bottom = 84.dp,
        ),
    ) {
        item {
            CoverBlock(
                ui = ui,
                onCoverClick = onCoverClick,
                onCoverLongClick = onCoverLongClick,
            )
        }
        item {
            InfoCard(
                ui = ui,
                labels = labels,
                shape = shape,
                onNameClick = onNameClick,
                onNameLongClick = onNameLongClick,
                onAuthorClick = onAuthorClick,
                onAuthorLongClick = onAuthorLongClick,
                onOriginClick = onOriginClick,
                onChangeSource = onChangeSource,
                onViewToc = onViewToc,
                onChangeGroup = onChangeGroup,
            )
        }
        if (ui.kinds.isNotEmpty()) {
            item {
                KindRow(kinds = ui.kinds, onClick = onKindClick)
            }
        }
        item {
            IntroCard(
                ui = ui,
                labels = labels,
                shape = shape,
                introHost = introHost,
                onToggleIntro = onToggleIntro,
            )
        }
    }
}

/** 封面：复用旧 [CoverImageView] 加载器；无封面由其内部 token（书名作者位图 / 默认图）兜底。 */
@Composable
private fun CoverBlock(
    ui: BookInfoInkUi,
    onCoverClick: () -> Unit,
    onCoverLongClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        AndroidView(
            modifier = Modifier
                .size(width = 110.dp, height = 160.dp)
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                .border(1.dp, EasternTokens.inkDivider),
            factory = { ctx ->
                CoverImageView(ctx).apply {
                    setOnClickListener { onCoverClick() }
                    setOnLongClickListener { onCoverLongClick(); true }
                }
            },
            update = { view ->
                view.load(
                    path = ui.coverBook?.getDisplayCover(),
                    name = ui.coverBook?.name,
                    author = ui.coverBook?.author,
                    sourceOrigin = ui.coverBook?.getCoverSourceOrigin(),
                )
            },
        )
    }
}

/** 信息卡片：书名 / 作者 / 来源 / 最新章节 / 分组 / 目录入口。 */
@Composable
private fun InfoCard(
    ui: BookInfoInkUi,
    labels: BookInfoInkLabels,
    shape: RoundedCornerShape,
    onNameClick: () -> Unit,
    onNameLongClick: () -> Unit,
    onAuthorClick: () -> Unit,
    onAuthorLongClick: () -> Unit,
    onOriginClick: () -> Unit,
    onChangeSource: () -> Unit,
    onViewToc: () -> Unit,
    onChangeGroup: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(EasternTokens.paperFrost)
            .border(1.dp, EasternTokens.inkDivider, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        InkClickableText(
            text = ui.name.ifBlank { labels.bookNameFallback },
            style = TextStyle(
                color = EasternTokens.ink,
                fontSize = 18.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
            ),
            onClick = onNameClick,
            onLongClick = onNameLongClick,
        )

        InfoRow(label = labels.author, value = ui.author, onClick = onAuthorClick, onLongClick = onAuthorLongClick)
        InfoRow(
            label = labels.origin,
            value = ui.origin,
            onClick = onOriginClick,
            trailing = if (!ui.isLocal) labels.changeSource else null,
            onTrailingClick = onChangeSource,
        )
        InfoRow(label = labels.latest, value = ui.lasted)
        InfoRow(
            label = labels.group,
            value = ui.groupText,
            trailing = labels.changeGroup,
            onTrailingClick = onChangeGroup,
        )
        if (!ui.isWebFile) {
            InfoRow(
                label = labels.toc,
                value = ui.tocLine,
                trailing = labels.viewToc,
                onTrailingClick = onViewToc,
            )
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    trailing: String? = null,
    onTrailingClick: (() -> Unit)? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        InkClickableText(
            text = value.ifBlank { label },
            style = TextStyle(
                color = EasternTokens.muted,
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier.weight(1f),
            onClick = onClick ?: {},
            onLongClick = onLongClick,
        )
        if (trailing != null && onTrailingClick != null) {
            Spacer(Modifier.width(8.dp))
            TrailChip(text = trailing, onClick = onTrailingClick)
        }
    }
}

/** 标签行：题材 / 文件大小等，点击回书源搜索回调。 */
@Composable
private fun KindRow(kinds: List<String>, onClick: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        kinds.forEach { kind ->
            TrailChip(text = kind, onClick = { onClick(kind) })
        }
    }
}

/** 简介卡片：富文本容器走 [introHost] 插槽；空简介给兜底文案；溢出才显示展开/收起。 */
@Composable
private fun IntroCard(
    ui: BookInfoInkUi,
    labels: BookInfoInkLabels,
    shape: RoundedCornerShape,
    introHost: @Composable () -> Unit,
    onToggleIntro: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(EasternTokens.paperFrost)
            .border(1.dp, EasternTokens.inkDivider, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (ui.introPresent) {
            introHost()
        } else {
            BasicText(
                text = labels.introEmpty,
                style = TextStyle(
                    color = EasternTokens.mutedSoft,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
        if (ui.introCanCollapse) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                InkClickableText(
                    text = if (ui.introExpanded) labels.introCollapse else labels.introExpand,
                    style = TextStyle(
                        color = EasternTokens.gold,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                    onClick = onToggleIntro,
                )
            }
        }
    }
}

/** 溢出菜单：承接旧顶栏 R.menu.book_info 全部条目，可见性 / 选中态由 [ui] 驱动。 */
@Composable
private fun OverflowDialog(
    ui: BookInfoInkUi,
    labels: BookInfoInkLabels,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onMenuCustomBtn: () -> Unit,
    onMenuEdit: () -> Unit,
    onMenuShare: () -> Unit,
    onMenuUpload: () -> Unit,
    onMenuUpdateTask: () -> Unit,
    onMenuLogin: () -> Unit,
    onMenuTop: () -> Unit,
    onMenuSourceVariable: () -> Unit,
    onMenuBookVariable: () -> Unit,
    onMenuCopyBookUrl: () -> Unit,
    onMenuCopyTocUrl: () -> Unit,
    onMenuCanUpdate: () -> Unit,
    onMenuSplitLongChapter: () -> Unit,
    onMenuDeleteAlert: () -> Unit,
    onMenuClearCache: () -> Unit,
    onMenuLog: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(ComponentTokens.cardRadius)
        // 弹出走 spring 物理（对话框弹簧），透明度 + 微缩放 + 上浮位移由弹簧进度派生。
        val enter = rememberSpringEnter(visible = true, spec = EasternTokens.dialogSpring())
        FrostPanel(
            modifier = Modifier
                .fillMaxWidth()
                .springEnter(enter),
            shape = shape,
        ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
        ) {
            if (ui.hasCustomBtn) OverflowRow(labels.customBtn, onClick = onMenuCustomBtn)
            if (ui.inShelf) OverflowRow(labels.edit, onClick = onMenuEdit)
            OverflowRow(labels.share, onClick = onMenuShare)
            if (ui.isLocal) OverflowRow(labels.upload, onClick = onMenuUpload)
            OverflowRow(labels.refresh, onClick = onRefresh)
            if (ui.canUpdateTask) OverflowRow(labels.updateTask, onClick = onMenuUpdateTask)
            if (ui.hasLogin) OverflowRow(labels.login, onClick = onMenuLogin)
            OverflowRow(labels.toTop, onClick = onMenuTop)
            if (ui.sourceExists) OverflowRow(labels.sourceVariable, onClick = onMenuSourceVariable)
            if (ui.sourceExists) OverflowRow(labels.bookVariable, onClick = onMenuBookVariable)
            OverflowRow(labels.copyBookUrl, onClick = onMenuCopyBookUrl)
            OverflowRow(labels.copyTocUrl, onClick = onMenuCopyTocUrl)
            if (ui.sourceExists) {
                OverflowRow(labels.allowUpdate, checked = ui.canUpdateChecked, onClick = onMenuCanUpdate)
            }
            if (ui.isLocalTxt) {
                OverflowRow(labels.splitLongChapter, checked = ui.splitLongChecked, onClick = onMenuSplitLongChapter)
            }
            OverflowRow(labels.deleteAlert, checked = ui.deleteAlertChecked, onClick = onMenuDeleteAlert)
            OverflowRow(labels.clearCache, onClick = onMenuClearCache)
            OverflowRow(labels.log, onClick = onMenuLog)
        }
        }
    }
}

/** 溢出单行：右置选中勾（石青）。 */
@Composable
private fun OverflowRow(
    text: String,
    checked: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = EasternTokens.ink,
                fontSize = 15.sp,
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier.weight(1f),
        )
        if (checked) {
            BasicText(
                text = "✓",
                style = TextStyle(
                    color = EasternTokens.stone,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
    }
}

@Composable
private fun TrailChip(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(EasternTokens.goldGlow)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = EasternTokens.stone,
                fontSize = 12.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

/** 可点文字：单击 + 可选长按；不套 Material ripple。 */
@Composable
private fun InkClickableText(
    text: String,
    style: TextStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val combined = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
        )
    }
    BasicText(
        text = text,
        style = style,
        modifier = modifier.then(combined),
    )
}

/** 底部次按钮：文字形，绢帛描边。 */
@Composable
private fun BarButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .border(1.dp, EasternTokens.inkDivider, RoundedCornerShape(ComponentTokens.buttonRadius))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = EasternTokens.muted,
                fontSize = 15.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

/** 暖金主按钮：brandGold 底 + 绢帛墨字。 */
@Composable
private fun GoldButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(EasternTokens.gold)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = EasternTokens.paper,
                fontSize = 15.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}
