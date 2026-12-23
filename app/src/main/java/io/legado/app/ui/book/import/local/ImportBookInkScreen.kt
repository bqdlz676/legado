// 落文 · 导入本地书籍页（ink 新皮）。
// 本文件只做渲染：条目列表 / 路径面包屑 / 搜索 / 选择栏 / 溢出菜单；
// 目录跳转、选择、导入、删除、阅读等业务回调全部回 [ImportBookActivity]，ViewModel 签名不动。
package io.legado.app.ui.book.import.local

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolTopBar
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.utils.ConvertUtils

/**
 * 页面文案收口：Activity 侧用 getString 取既有资源串，Compose 侧只负责展示，不直接碰 R.string。
 */
data class ImportBookInkLabels(
    val title: String,
    val searchHint: String,
    val emptyMessage: String,
    val emptyDir: String,
    val scanningText: String,
    val addToBookshelf: String,
    val goBack: String,
    val selectFolder: String,
    val scanFolder: String,
    val sortName: String,
    val sortSize: String,
    val sortTime: String,
    val fileNameRule: String,
    val savePath: String,
    val delete: String,
    val revert: String,
    val selectAll: String,
    val shelfBadge: String,
)

/**
 * 导入本地书籍 Compose 壳。
 *
 * 〔口径〕
 *  - 绢帛底 [ComponentTokens.bgPage]；毛玻璃卡片 [ComponentTokens.bgSurface] 半透明 +
 *    [ComponentTokens.colorDivider] 描边 + 圆角；选中态 [ComponentTokens.stoneBlue] 描边。
 *  - 列表逐行弹簧淡入（[ComponentTokens.revealSpring]），不引 Material ripple /  elevation。
 *  - 状态刻度 [selectionTick] / [docsTick] / [sortTick] 仅用于订阅重组，值本身不参与计算；
 *    选择集与列表仍归 Activity 持有。
 */
@Composable
fun ImportBookInkScreen(
    docs: List<ImportBook>,
    selected: Set<ImportBook>,
    selectionTick: Int,
    docsTick: Int,
    sortTick: Int,
    pathText: String,
    canPop: Boolean,
    scanning: Boolean,
    rootMissing: Boolean,
    sort: Int,
    query: String,
    labels: ImportBookInkLabels,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onPopDir: () -> Unit,
    onPickFolder: () -> Unit,
    onScanFolder: () -> Unit,
    onSort: (Int) -> Unit,
    onFileNameRule: () -> Unit,
    onSavePath: () -> Unit,
    onRowClick: (ImportBook) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onRevertSelection: () -> Unit,
    onDeleteSelection: () -> Unit,
    onAddToBookshelf: () -> Unit,
) {
    // 订阅三份状态刻度：选中集 / 列表内容 / 排序变化时触发本壳重组。
    remember(selectionTick, docsTick, sortTick) { Unit }
    var menuOpen by remember { mutableStateOf(false) }

    val checkableCount = remember(docsTick, docs) {
        docs.count { !it.isDir && !it.isOnBookShelf }
    }
    val allSelected = checkableCount > 0 && selected.size >= checkableCount

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage),
    ) {
        Column(Modifier.fillMaxSize()) {
            ToolTopBar(
                title = labels.title,
                onBack = onBack,
                actions = listOf(
                    ToolAction(labels.selectFolder, onClick = onPickFolder),
                    ToolAction(
                        label = stringResource(R.string.menu),
                        description = stringResource(R.string.menu),
                        onClick = { menuOpen = true },
                    ),
                ),
            )

            // 路径面包屑行：当前目录路径 + 返回上级。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = pathText.ifBlank { "/" },
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 13.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                    modifier = Modifier.weight(1f),
                )
                val backAlpha = if (canPop) 1f else ComponentTokens.disabledAlpha
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = canPop,
                            onClick = onPopDir,
                        )
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = labels.goBack,
                        style = TextStyle(
                            color = ComponentTokens.textSecondary.copy(alpha = backAlpha),
                            fontSize = 13.sp,
                            fontFamily = InkFonts.composeTitleFamily,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }

            SearchBox(
                query = query,
                hint = labels.searchHint,
                onQueryChange = onQueryChange,
            )

            if (scanning) {
                ScanningRow(text = labels.scanningText)
            }

            when {
                // 权限被拒 / 未选目录：引导重新选目录，不空白、不崩。
                rootMissing -> InkEmptyState(
                    message = labels.emptyMessage,
                    offline = true,
                    state = ComponentVisualState.OFFLINE,
                    compact = true,
                    actionLabel = labels.selectFolder,
                    onAction = onPickFolder,
                    modifier = Modifier.fillMaxSize(),
                )

                // 目录为空（含搜索无命中）。
                docs.isEmpty() && !scanning -> InkEmptyState(
                    message = labels.emptyDir,
                    state = ComponentVisualState.EMPTY,
                    compact = true,
                    modifier = Modifier.fillMaxSize(),
                )

                // 递归扫描中且首屏尚未回流条目。
                docs.isEmpty() && scanning -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = labels.scanningText,
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 14.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                }

                else -> LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
                ) {
                    items(items = docs, key = { it.file.uri.toString() }) { item ->
                        ImportRow(
                            item = item,
                            selected = selected.contains(item),
                            labels = labels,
                            onClick = { onRowClick(item) },
                        )
                    }
                }
            }
        }

        // 底部选择栏：有选中条目才出现。
        if (selected.isNotEmpty()) {
            SelectionBar(
                modifier = Modifier.align(Alignment.BottomCenter),
                selectedCount = selected.size,
                labels = labels,
                onSelectAll = { onSelectAll(!allSelected) },
                onRevert = onRevertSelection,
                onDelete = onDeleteSelection,
                onAddToBookshelf = onAddToBookshelf,
            )
        }

        if (menuOpen) {
            OverflowDialog(
                sort = sort,
                labels = labels,
                onDismiss = { menuOpen = false },
                onPickFolder = onPickFolder,
                onScanFolder = onScanFolder,
                onSort = onSort,
                onFileNameRule = onFileNameRule,
                onSavePath = onSavePath,
            )
        }
    }
}

/** 搜索输入框：绢帛茶玻面 + 云灰描边；输入变更回 Activity 走既有搜索回调。 */
@Composable
private fun SearchBox(
    query: String,
    hint: String,
    onQueryChange: (String) -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface.copy(alpha = 0.72f))
            .border(1.dp, ComponentTokens.colorDivider, RoundedCornerShape(ComponentTokens.cardRadius))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            cursorBrush = SolidColor(ComponentTokens.textAccent),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    BasicText(
                        text = hint,
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 14.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                }
                inner()
            },
        )
    }
}

/** 递归扫描进度行：云灰轨道 + 暖金细进度线 + 文案。F-11：扫描时长未知，进度线走不定态漂移，不写死 35% 实程。 */
@Composable
private fun ScanningRow(text: String) {
    // F-11：不定态进度——暖金块沿轨道无限往复漂移，不表达确定百分比。
    val scanTransition = rememberInfiniteTransition(label = "scanProgress")
    val scanDrift by scanTransition.animateFloat(
        initialValue = -0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "scanDrift",
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(2.dp))
                .background(ComponentTokens.colorDivider)
                .heightIn(min = 2.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(0.35f)
                    .offset(x = (scanDrift * 120).dp)
                    .heightIn(min = 2.dp)
                    .background(ComponentTokens.brandGold),
            )
        }
    }
}

/** 单行条目：弹簧淡入；目录 / 未入架文件 / 已在书架三态字形；选中石青描边。 */
@Composable
private fun ImportRow(
    item: ImportBook,
    selected: Boolean,
    labels: ImportBookInkLabels,
    onClick: () -> Unit,
) {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(item.file.uri) {
        alpha.animateTo(1f, animationSpec = ComponentTokens.revealSpring<Float>())
    }
    val shape = RoundedCornerShape(ComponentTokens.cardRadius)
    val title = item.preview?.let { book ->
        if (book.author.isBlank()) book.name else "${book.name} / ${book.author}"
    } ?: item.name
    val brief = when {
        item.isDir -> ""
        else -> buildString {
            append(item.name.substringAfterLast("."))
            append(" · ")
            append(ConvertUtils.formatFileSize(item.size))
            append(" · ")
            append(AppConst.dateFormat.format(item.lastModified))
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .alpha(alpha.value)
            .background(ComponentTokens.bgSurface.copy(alpha = 0.72f))
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) ComponentTokens.stoneBlue else ComponentTokens.colorDivider,
                shape = shape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // F-13：三态字形（目录 / 已在书架 / 未入架文件）改走本地线框图标，不再用 ▸/▤/□ 字符拼形；
        // 色档随三态保留：目录暖金、已在书架石青、未入架文件三级弱化灰。
        val rowIconRes = when {
            item.isDir -> R.drawable.ic_folder
            item.isOnBookShelf -> R.drawable.ic_check
            else -> R.drawable.ic_description
        }
        val rowIconTint = when {
            item.isDir -> ComponentTokens.brandGold
            item.isOnBookShelf -> ComponentTokens.stoneBlue
            else -> ComponentTokens.textTertiary
        }
        Image(
            painter = painterResource(rowIconRes),
            contentDescription = null,
            colorFilter = ColorFilter.tint(rowIconTint),
            modifier = Modifier
                .width(26.dp)
                .height(22.dp),
        )
        Column(Modifier.weight(1f)) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            if (brief.isNotBlank()) {
                BasicText(
                    text = brief,
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
        }
        if (item.isOnBookShelf) {
            BasicText(
                text = labels.shelfBadge,
                style = TextStyle(
                    color = ComponentTokens.stoneBlue,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}

/** 底部选择栏：计数 + 全选 / 反选 / 删除 + 暖金主按钮加入书架。 */
@Composable
private fun SelectionBar(
    // 定位由调用处给：本函数根容器是 Column，ColumnScope 只有 align(Horizontal)，
    // 用 Alignment.BottomCenter 会编译不过（CI 报 :456:14 Unresolved reference 'align'）。
    // 把 align 交给调用处的 BoxScope 传下来，既修编译又不改落位。
    modifier: Modifier = Modifier,
    selectedCount: Int,
    labels: ImportBookInkLabels,
    onSelectAll: () -> Unit,
    onRevert: () -> Unit,
    onDelete: () -> Unit,
    onAddToBookshelf: () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ComponentTokens.bgSurface.copy(alpha = 0.94f))
            .border(1.dp, ComponentTokens.colorDivider),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(
                text = stringResource(R.string.import_selected_count, selectedCount),
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            Spacer(Modifier.weight(1f))
            BarTextButton(labels.selectAll, onClick = onSelectAll)
            BarTextButton(labels.revert, onClick = onRevert)
            BarTextButton(labels.delete, danger = true, onClick = onDelete)
            GoldActionButton(labels.addToBookshelf, onClick = onAddToBookshelf)
        }
    }
}

/** 选择栏次按钮：文字形，朱砂警示色留给删除。 */
@Composable
private fun BarTextButton(
    text: String,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = if (danger) ComponentTokens.textAccent else ComponentTokens.textSecondary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/** 暖金主按钮：brandGold 底 + 绢帛墨字；不套 Material 按钮。 */
@Composable
private fun GoldActionButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(ComponentTokens.brandGold)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                // R78：金底前景改深墨（金底 8.06），去掉纸白压金底（2.01 不达标）。
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

/** 溢出菜单：承接旧顶栏 menu（选目录 / 递归扫描 / 排序 / 文件名规则 / 保存位置）。 */
@Composable
private fun OverflowDialog(
    sort: Int,
    labels: ImportBookInkLabels,
    onDismiss: () -> Unit,
    onPickFolder: () -> Unit,
    onScanFolder: () -> Unit,
    onSort: (Int) -> Unit,
    onFileNameRule: () -> Unit,
    onSavePath: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(ComponentTokens.cardRadius)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(ComponentTokens.bgSurface)
                .border(1.dp, ComponentTokens.colorDivider, shape)
                .padding(vertical = 8.dp),
        ) {
            OverflowRow(labels.selectFolder, onClick = { onDismiss(); onPickFolder() })
            OverflowRow(labels.scanFolder, onClick = { onDismiss(); onScanFolder() })
            OverflowRow(labels.sortName, checked = sort == 0, onClick = { onDismiss(); onSort(0) })
            OverflowRow(labels.sortSize, checked = sort == 1, onClick = { onDismiss(); onSort(1) })
            OverflowRow(labels.sortTime, checked = sort == 2, onClick = { onDismiss(); onSort(2) })
            OverflowRow(labels.fileNameRule, onClick = { onDismiss(); onFileNameRule() })
            OverflowRow(labels.savePath, onClick = { onDismiss(); onSavePath() })
        }
    }
}

/** 溢出菜单单行：右置选中勾（石青）。 */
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
                    color = ComponentTokens.stoneBlue,
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}
