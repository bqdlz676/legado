// 落文 · 书籍详情页（ink 新皮）。
// 本文件只做渲染：封面 / 书名作者来源 / 简介 / 目录与分组入口 / 底部阅读书架栏 / 溢出菜单；
// 取书、加载、换源、编辑、上传、缓存、变量、登录、跳转等业务回调全部回 [BookInfoActivity]，
// ViewModel 签名与对外契约不动。富文本简介（HTML / Markdown / WebView）仍由 Activity 侧旧容器承载，
// 通过 [introHost] 插槽挂进 Compose。
package io.legado.app.ui.book.info

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.legado.app.data.entities.Book
import io.legado.app.help.person.ner.NerEntryRoute
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.FrostPanel
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkDivider
import io.legado.app.ui.components.InkDividerVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolTopBar
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui.components.dialog.DialogSectionLabel
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.image.CoverImage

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
    val bookMissing: Boolean,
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
    /** 本地书文件类型后缀（epub/pdf/txt），用于详情页类型徽章；联网书为空。带默认值不破坏既有构造。 */
    val fileType: String? = null,
    /** F-5：章节总数行文案（共 N 章）；字段不可用时为空串，整行不占位。带默认值不破坏既有构造。 */
    val chapterCountText: String = "",
    /** F-5：字数行文案（源给字数原文，可能含「万字」后缀）；缺失为空串。带默认值不破坏既有构造。 */
    val wordCountText: String = "",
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
    val retry: String,
    /** F-5：章节 / 字数元信息行标签。 */
    val meta: String = "",
    /** F-6：溢出菜单分组标题——书籍操作。 */
    val groupAction: String = "",
    /** F-6：溢出菜单分组标题——变量与链接。 */
    val groupVariable: String = "",
    /** F-6：溢出菜单分组标题——维护。 */
    val groupMaintain: String = "",
)

/**
 * 详情页 Compose 壳。
 *
 * 〔口径〕
 * - 页面底 [ComponentTokens.bgPage] 宣纸；分区之间只走 [InkDivider] 云灰发丝线，不每块套磨砂卡片；
 *   主操作暖金 [ComponentTokens.brandGold] 底 + 深墨前景（R78 用色修正保持不变），次操作走 [InkButton] OUTLINE（SECONDARY）变体。
 * - 不引 Material ripple / colorScheme；墨触反馈走无 indication 的可点区域，按压微缩走 [InkMotion.pressSpring]。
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
    onViewPersons: () -> Unit = {},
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
    // 页面入场 spring：走 rememberSpringEnter 既有默认档（与 R79 发现页 / 搜索页同口径）；
    // alpha 0→1、scale 0.96→1.0、上浮 14dp 由 [SpringEnterState] 派生，不另写补间曲线。
    val enter = rememberSpringEnter(visible = true)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage)
            .springEnter(enter),
    ) {
        Column(Modifier.fillMaxSize()) {
            ToolTopBar(
                title = labels.title,
                onBack = onBack,
                actions = listOf(
                    ToolAction(
                        label = stringResource(R.string.menu),
                        description = stringResource(R.string.menu),
                        onClick = { menuOpen = true },
                    ),
                ),
            )
            // 顶栏下发丝线：云灰细线静态承载，与分区分隔同一语法。
            InkDivider(variant = InkDividerVariant.CLOUD_LINE)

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
                    onViewPersons = onViewPersons,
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
                    // 次按钮：InkButton OUTLINE（SECONDARY）变体——纸面浅底 + 云灰描边 + 深墨字。
                    InkButton(
                        text = if (ui.inShelf) labels.shelfRemove else labels.shelfAdd,
                        onClick = onToggleShelf,
                        modifier = Modifier.weight(1f),
                        variant = InkButtonVariant.SECONDARY,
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

/** 可滚动主信息列：封面 → 元信息 → 题材标签 → 简介；分区之间云灰发丝线，不套磨砂卡片。 */
@Composable
private fun ScrollableColumn(
    ui: BookInfoInkUi,
    labels: BookInfoInkLabels,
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
    onViewPersons: () -> Unit = {},
    onChangeGroup: () -> Unit,
    onKindClick: (String) -> Unit,
    onToggleIntro: () -> Unit,
) {
    androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
        item { InkDivider(variant = InkDividerVariant.CLOUD_LINE) }
        item {
            MetaBlock(
                ui = ui,
                labels = labels,
                onNameClick = onNameClick,
                onNameLongClick = onNameLongClick,
                onAuthorClick = onAuthorClick,
                onAuthorLongClick = onAuthorLongClick,
                onOriginClick = onOriginClick,
                onChangeSource = onChangeSource,
                onViewToc = onViewToc,
                onViewPersons = onViewPersons,
                onChangeGroup = onChangeGroup,
            )
        }
        if (ui.kinds.isNotEmpty()) {
            item {
                KindRow(kinds = ui.kinds, onClick = onKindClick)
            }
        }
        item { InkDivider(variant = InkDividerVariant.CLOUD_LINE) }
        item {
            IntroBlock(
                ui = ui,
                labels = labels,
                introHost = introHost,
                onToggleIntro = onToggleIntro,
            )
        }
    }
}

/** 封面：统一图片件 [CoverImage] 加载；加载中 / 无图 / 失败三态走素绢占位，点击 / 长按回调原样保留。 */
@Composable
private fun CoverBlock(
    ui: BookInfoInkUi,
    onCoverClick: () -> Unit,
    onCoverLongClick: () -> Unit,
) {
    val coverShape = RoundedCornerShape(CardTokens.cardRadius)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        CoverImage(
            coverUrl = ui.coverBook?.getDisplayCover(),
            name = ui.coverBook?.name,
            author = ui.coverBook?.author,
            sourceOrigin = ui.coverBook?.getCoverSourceOrigin(),
            modifier = Modifier
                .size(width = 110.dp, height = 160.dp)
                // 封面投影：复用卡片默认档暖金微光（CardTokens.shadowDefault / shadowDefaultElevation），
                // 不新造阴影色与抬升档；圆角与封面裁剪同形。
                .shadow(
                    elevation = CardTokens.shadowDefaultElevation,
                    shape = coverShape,
                    ambientColor = CardTokens.shadowDefault,
                    spotColor = CardTokens.shadowDefault,
                )
                .clip(coverShape)
                // 封面描边取发丝分隔线 token：墨色细线只勾轮廓不抢封面；适用条件：封面 1dp 外框，金描边留给浮层卡片不在此处用。
                .border(1.dp, ComponentTokens.colorDivider, coverShape),
            onClick = onCoverClick,
            onLongClick = onCoverLongClick,
        )
    }
}

/** 元信息块：书名 / 作者 / 来源石青窄签 / 最新章节 / 分组 / 目录入口；纸面直排，发丝线与上下分区隔开。 */
@Composable
private fun MetaBlock(
    ui: BookInfoInkUi,
    labels: BookInfoInkLabels,
    onNameClick: () -> Unit,
    onNameLongClick: () -> Unit,
    onAuthorClick: () -> Unit,
    onAuthorLongClick: () -> Unit,
    onOriginClick: () -> Unit,
    onChangeSource: () -> Unit,
    onViewToc: () -> Unit,
    onViewPersons: () -> Unit = {},
    onChangeGroup: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        InkClickableText(
            text = ui.name.ifBlank { labels.bookNameFallback },
            style = TextStyle(
                // 书名正文取主字墨色 token：详情页首行主信息层级；适用条件：书名与兜底书名共用本档。
                color = ComponentTokens.textPrimary,
                // 书名正文族较作者 / 来源加大一档（20sp 衬线半粗），层级先于装饰色。
                fontSize = 20.sp,
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            onClick = onNameClick,
            onLongClick = onNameLongClick,
        )

        InfoRow(
            label = labels.author,
            value = ui.author,
            onClick = onAuthorClick,
            onLongClick = onAuthorLongClick,
        )
        // 来源：石青窄签承载， trailed 换源芯片保留；本地书不挂换源入口。
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OriginTag(text = ui.origin.ifBlank { labels.origin }, onClick = onOriginClick)
            // 文件类型徽章：本地书按后缀取 epub/pdf/txt 图标，与来源签同排；未知格式不画图标，不拿 txt 顶替。
            FileTypeIcons.iconFor(ui.fileType)?.let { typeIcon ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Image(
                        painter = painterResource(typeIcon),
                        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(ComponentTokens.textSecondary),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    BasicText(
                        text = ui.fileType?.trim()?.lowercase() ?: "",
                        style = TextStyle(
                            color = ComponentTokens.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                }
            }
            if (!ui.isLocal) {
                TrailChip(text = labels.changeSource, onClick = onChangeSource)
            }
        }
        InfoRow(label = labels.latest, value = ui.lasted)
        // F-5：章节总数 / 字数行；两字段均空时整行不占位，不画空骨架。
        val metaValue = listOfNotNull(
            ui.chapterCountText.ifBlank { null },
            ui.wordCountText.ifBlank { null },
        ).joinToString("  ·  ")
        if (metaValue.isNotBlank()) {
            InfoRow(label = labels.meta, value = metaValue)
        }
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
        // 人物入口：进既有关系图宿主（RelationActivity），按书卷主键透传；出图口径随副标题，路人不进图。
        InfoRow(
            label = NerEntryRoute.LABEL,
            value = NerEntryRoute.SUBTITLE,
            trailing = "关系图",
            onTrailingClick = onViewPersons,
        )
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
                // 元信息次级文字取二级墨色 token：作者 / 来源值 / 最新章节 / 分组等次级行；适用条件：非首行主信息，可读但弱于书名。
                color = ComponentTokens.textSecondary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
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

/** 石青窄签：来源 / 题材类次阶信息的窄幅标签，石青字 + 纸面浅底，窄圆角。 */
@Composable
private fun OriginTag(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.chipRadius))
            .background(ComponentTokens.bgSurface)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = ComponentTokens.stoneBlue,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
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

/** 简介块：富文本容器走 [introHost] 插槽；空简介给小号空态兜底；溢出才显示展开/收起。 */
@Composable
private fun IntroBlock(
    ui: BookInfoInkUi,
    labels: BookInfoInkLabels,
    introHost: @Composable () -> Unit,
    onToggleIntro: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (ui.introPresent) {
            introHost()
        } else {
            // 简介空：小号 InkEmptyState，文案空时由组件内置「暂无内容」兜底，不留空白块。
            InkEmptyState(
                message = labels.introEmpty,
                compact = true,
                modifier = Modifier.fillMaxWidth(),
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
                        // R78：浅绢帛底上的金色可点文字走加深金变体 token（brandGoldDeep，纸面 5.42），主品牌金在纸面仅 2.01 不达 3.0。
                        color = ComponentTokens.brandGoldDeep,
                        fontSize = 14.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                    modifier = Modifier.heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp),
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
        // 弹出走 rememberSpringEnter 既有默认档（浮层弹簧），透明度 + 微缩放 + 上浮位移由弹簧进度派生。
        val enter = rememberSpringEnter(visible = true)
        FrostPanel(
            modifier = Modifier
                .fillMaxWidth()
                .springEnter(enter),
            shape = shape,
        ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
        ) {
            // F-6：溢出菜单按「书籍操作 / 变量与链接 / 维护」三段分组，段间用节标题分隔，
            // 长菜单不再是无层级裸列表。
            DialogSectionLabel(labels.groupAction)
            if (ui.hasCustomBtn) OverflowRow(labels.customBtn, onClick = onMenuCustomBtn)
            if (ui.inShelf) OverflowRow(labels.edit, onClick = onMenuEdit)
            OverflowRow(labels.share, onClick = onMenuShare)
            if (ui.isLocal) OverflowRow(labels.upload, onClick = onMenuUpload)
            OverflowRow(labels.refresh, onClick = onRefresh)
            if (ui.canUpdateTask) OverflowRow(labels.updateTask, onClick = onMenuUpdateTask)
            if (ui.hasLogin) OverflowRow(labels.login, onClick = onMenuLogin)
            OverflowRow(labels.toTop, onClick = onMenuTop)
            DialogSectionLabel(labels.groupVariable)
            if (ui.sourceExists) OverflowRow(labels.sourceVariable, onClick = onMenuSourceVariable)
            if (ui.sourceExists) OverflowRow(labels.bookVariable, onClick = onMenuBookVariable)
            OverflowRow(labels.copyBookUrl, onClick = onMenuCopyBookUrl)
            OverflowRow(labels.copyTocUrl, onClick = onMenuCopyTocUrl)
            DialogSectionLabel(labels.groupMaintain)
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

/** 溢出单行：右置选中勾（石青）；按下微缩走 InkMotion.pressSpring 近临界阻尼。 */
@Composable
private fun OverflowRow(
    text: String,
    checked: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.99f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "infoMenuPress",
    )
    Row(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .fillMaxWidth()
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                // 菜单项正文取主字墨色 token：菜单行主文案层级；适用条件：可点条目名，不含右侧勾选标记。
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.weight(1f),
        )
        if (checked) {
            BasicText(
                text = "✓",
                style = TextStyle(
                    // 选中勾取石青辅助功能色 token（非 12 色主 token，多场景共用）：此处不与正文墨色混用；适用条件：仅 checked=true 的右置 ✓。
                    color = ComponentTokens.stoneBlue,
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}

/** 尾随芯片：换源 / 分组 / 目录入口 / 题材；暖金微光底 + 石青字，按下微缩。 */
@Composable
private fun TrailChip(text: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "infoChipPress",
    )
    Box(
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            // 芯片底取暖金微光 token（colorGlow）：浅金辉光底配石青字成弱对比；适用条件：换源 / 分组 / 目录 / 题材等次阶入口 chip 底，不承担主操作实心金底。
            .background(ComponentTokens.colorGlow)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                // 芯片文字取石青辅助色 token：与微光金底配套；适用条件：chip 内次阶入口文案，主操作按钮文字另走深墨档。
                color = ComponentTokens.stoneBlue,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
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
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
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
        maxLines = maxLines,
        overflow = overflow,
        modifier = modifier.then(combined),
    )
}

/** 暖金主按钮：brandGold 底 + 深墨字；按下微缩走 InkMotion.pressSpring。 */
@Composable
private fun GoldButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "infoPrimaryPress",
    )
    Box(
        modifier = modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            // 主操作实心底取品牌金 token：与 InkButton 主变体同金；适用条件：底部「开始阅读」唯一主按钮，次按钮走 SECONDARY 描边变体。
            .background(ComponentTokens.brandGold)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                // R78：金底前景改深墨（契约金底 5.80），纸白压金底仅 2.79 不达正文 4.5。本处保持 R78 修回，不回退。
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}
