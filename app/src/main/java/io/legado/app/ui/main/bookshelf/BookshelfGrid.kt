// 书架网格与书架内各空态变体：从 BookshelfScreen.kt 机械拆出；
// 含常态网格、离线架、新书横幅、空架 / 筛选零命中块，纯搬移未改行为。
package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.shelfColumnCount
import io.legado.app.ui.card.EmptyKind
import io.legado.app.ui.card.EmptyStateCard
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt

@Composable
internal fun ShelfGrid(
    listState: LazyGridState,
    books: List<ShelfBookUi>,
    /** 当日月相槽位：透传书封徽记与隔板刻度；缺件 null 由两处组件自隐。 */
    moonPhase: ShelfMoonPhase? = null,
    parallax: Float,
    parallaxState: ShelfParallaxState,
    parallaxOn: Boolean,
    onToggleParallax: () -> Unit,
    scrollTilt: ShelfScrollTiltState,
    reduceMotion: Boolean,
    bannerDismissed: Boolean,
    newBookCount: Int,
    onBannerDismiss: () -> Unit,
    onImport: () -> Unit,
    onOpenBook: (ShelfBookUi) -> Unit,
    onDeleteBook: (ShelfBookUi) -> Unit,
    onActionMenu: (ShelfBookUi) -> Unit,
    onSearch: () -> Unit,
    onRetry: () -> Unit = {},
    onOpenStats: () -> Unit = {},
    onOpenGallery: () -> Unit = {},
    onOpenGroups: () -> Unit = {},
    onOpenSeal: () -> Unit = {},
    onSync: () -> Unit = {},
    modifier: Modifier = Modifier,
    networkAvailable: Boolean = true,
    // R41 本地筛选：开合态 + 筛选态 + 三类 facet + 条件回调，由主屏透传。
    filterPanelOpen: Boolean = false,
    onToggleFilterPanel: () -> Unit = {},
    filterState: ShelfFilterState = ShelfFilterState(),
    statusFacets: List<ShelfStatusFacet> = emptyList(),
    groupFacets: List<ShelfGroupFacet> = emptyList(),
    sourceFacets: List<ShelfSourceFacet> = emptyList(),
    rawBookCount: Int = 0,
    onShelfQueryChange: (String) -> Unit = {},
    onToggleShelfStatus: (ShelfReadStatus) -> Unit = {},
    onToggleShelfGroup: (Long) -> Unit = {},
    onToggleShelfSource: (String) -> Unit = {},
    onClearShelfFilter: () -> Unit = {},
) {
    // 列数双因子：R-V-1386 屏宽档（≥360dp 三列 / 否则两列）；R-V-239/240/243 字号缩放档
    // （1.3x 两列、2.0x 单列并折叠作者名）。纯函数档位在 ShelfParams，NaN 兜底回落屏宽档。
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val fontScale = LocalDensity.current.fontScale
    val shelfColumns = shelfColumnCount(fontScale, screenWidthDp)

    // 书架隔板状态机接线：分组 facet 经桥翻译成隔板提案推给 core ShelfdividerHost；
    // 越界丢弃 / 厚度钳制 / 去重 / 折叠减薄规则全在 core，本层只转译、不就地改状态。
    val dividerBridge = remember { ShelfdividerBridge() }
    LaunchedEffect(groupFacets) {
        dividerBridge.dataReady(dividerBridge.specsOf(groupFacets))
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(shelfColumns),
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = ComponentTokens.spaceXl,
            end = ComponentTokens.spaceXl,
            top = ComponentTokens.spaceXl,
            bottom = ComponentTokens.space28,
        ),
        // R-V-1398 / R-S-932：卡片间距 cardGap 12dp，横纵同值（sp_24 是区块间距，不是卡片行距）。
        horizontalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
        verticalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
    ) {
        // 页眉：印信 + 书名 + 搜索入口 + 册数
        item(span = { GridItemSpan(maxLineSpan) }) {
            ShelfHeader(
                bookCount = books.size,
                onSearch = onSearch,
                parallaxOn = parallaxOn,
                parallaxAvailable = parallaxState.available,
                onToggleParallax = onToggleParallax,
                onOpenStats = onOpenStats,
                onOpenGallery = onOpenGallery,
                onOpenGroups = onOpenGroups,
                onOpenSeal = onOpenSeal,
                onSync = onSync,
                filterActive = filterState.active,
                onToggleFilter = onToggleFilterPanel,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }

        // 书架隔板月相刻度：页眉之下的通栏窄条，挂当日相位 + 最近节气；缺件整条自隐，不留空行。
        item(span = { GridItemSpan(maxLineSpan) }) {
            ShelfDividerMoonStrip(phase = moonPhase)
        }

        // R41：本地搜索 / 筛选面板（页眉展开条）；开合态在主屏持有，查询词与选中位归宿主 filterState。
        if (filterPanelOpen) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ShelfFilterPanel(
                    query = filterState.query,
                    statusFacets = statusFacets,
                    groupFacets = groupFacets,
                    sourceFacets = sourceFacets,
                    rawCount = rawBookCount,
                    resultCount = books.size,
                    onQueryChange = onShelfQueryChange,
                    onToggleStatus = onToggleShelfStatus,
                    onToggleGroup = onToggleShelfGroup,
                    onToggleSource = onToggleShelfSource,
                    onClearFilter = onClearShelfFilter,
                )
            }
        }

        // Y-04 每日一诗：挂书架页眉之下；语料缺件 / 解析失败由卡片内兜底诗占位，不留空白卡。
        item(span = { GridItemSpan(maxLineSpan) }) {
            DailyPoemCard(modifier = Modifier.padding(bottom = 4.dp))
        }

        // 顶部横幅：发现 N 本新书 · 导入（可右滑关闭）
        if (!bannerDismissed) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                NewBookBanner(
                    newBookCount = newBookCount,
                    onImport = onImport,
                    onDismiss = onBannerDismiss,
                )
            }
        }

        if (books.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                // R41 空态分支：全架为空 → 既有空架导入出口；架上有书但筛选零命中 → 说明 + 清除筛选。
                // 两类空态分开呈现，不把「搜不到」混成「没书」；空架时即便有查询词也不落筛选空态。
                if (rawBookCount == 0) {
                    // 空架变体跟网络态走：断网时给 Offline 断环 + 本地册数（0 本也如实说），
                    // 但状态机仍为 EMPTY，导入出口可用。
                    EmptyShelf(
                        onImport = onImport,
                        onRetry = onRetry,
                        offline = !networkAvailable,
                        bookCount = books.size,
                    )
                } else if (filterState.active) {
                    ShelfFilterEmpty(
                        rawCount = rawBookCount,
                        onClear = onClearShelfFilter,
                    )
                } else {
                    EmptyShelf(
                        onImport = onImport,
                        onRetry = onRetry,
                        offline = !networkAvailable,
                        bookCount = books.size,
                    )
                }
            }
            return@LazyVerticalGrid
        }

        itemsIndexed(items = books, key = { _, b -> b.id }) { index, book ->
            ShelfBookCard(
                book = book,
                index = index,
                columns = shelfColumns,
                moonPhase = moonPhase,
                parallax = parallax,
                parallaxState = parallaxState,
                scrollTiltX = scrollTilt.tiltX,
                scrollTiltY = scrollTilt.tiltY,
                reduceMotion = reduceMotion,
                onOpen = onOpenBook,
                onDelete = onDeleteBook,
                onActionMenu = onActionMenu,
            )
        }
    }
}

/** 顶部横幅：发现 N 本新书 · 导入；右滑超过阈值即关闭。 */
@Composable
private fun NewBookBanner(
    newBookCount: Int,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var offsetX by remember { mutableStateOf(0f) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .offset { IntOffset(offsetX.roundToInt(), 0) }
            .clip(RoundedCornerShape(12.dp))
            .background(ShelfTokens.bgSurface)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (offsetX > 120.dp.toPx()) onDismiss() else offsetX = 0f
                    },
                    onDragCancel = { offsetX = 0f },
                    onHorizontalDrag = { _, drag ->
                        offsetX = (offsetX + drag).coerceIn(0f, size.width.toFloat())
                    },
                )
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(ShelfTokens.brandGold, RoundedCornerShape(50)),
                )
                BasicText(
                    text = "发现 ${newBookCount} 本新书",
                    style = TextStyle(
                        color = ShelfTokens.textPrimary,
                        fontSize = 14.sp,
                        fontFamily = ShelfTokens.serifBody,
                    ),
                )
            }
            ShelfInkButton(text = "导入", accent = true, onClick = onImport)
        }
    }
}

/**
 * 空书架：D29 空态三变体卡（`ui/card/EmptyStateCard`）在本宿主的第一处真实接线。
 *
 * 为什么从自绘墨滴改成卡片：B28 判定给 `EmptyStateCard` 的退出信号就是「S-10 书架空 / 离线空架
 * 在 main 侧真实接线 → 转现役撤预留」；书架自己再画一套，等于把空态视觉留成第二源。
 * 册数 / 文案由宿主注入，卡里不写死。
 *
 * @param offline 断网下的空架：走 Offline 变体（朱砂断环 + 本地册数），仍有导入出口
 */
@Composable
private fun EmptyShelf(
    onImport: () -> Unit,
    onRetry: () -> Unit = {},
    offline: Boolean = false,
    bookCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = ComponentTokens.spaceBlock24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceLg),
    ) {
        EmptyStateCard(
            kind = if (offline) EmptyKind.Offline else EmptyKind.EmptyShelf,
            // R-V-1329：离线空架主按钮降级为次按钮（重试为文字按钮）；在线空架保留导入主按钮。
            // B17 分闸：离线重试作为独立恢复入口在卡内经 standaloneInteractive 墨触闸放行自身点击，
            // 宿主层不再挂绕开 OFFLINE 契约闸的重复次按钮；回调即 onRetry（刷新书架）。
            onAction = if (offline) onRetry else onImport,
            actionLabel = if (offline) "重试" else "导入书卷",
            detailText = if (offline) "本地已有 $bookCount 本书可离线阅读" else null,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/**
 * R41 筛选零命中空态：架上有书但当前查询 / 条件无命中。复用既有 EmptyStateCard（NotFound 变体）
 * 承担「无结果」主视觉，卡内出口键即「清除筛选」一键复位；不新造空态视觉件。
 */
@Composable
private fun ShelfFilterEmpty(
    rawCount: Int,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = ComponentTokens.spaceBlock24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceLg),
    ) {
        EmptyStateCard(
            kind = EmptyKind.NotFound,
            detailText = "全架 $rawCount 卷中，没有符合当前搜索 / 筛选条件的书卷",
            // 卡内出口键接既有 onClear（复位链 onClearShelfFilter，与过滤器清除同一动作）；
            // 回调非空才落键，onAction 为空时卡片自隐藏不吞槽位。
            onAction = onClear,
            actionLabel = "清除筛选",
        )
    }
}

@Composable
internal fun OfflineShelf(
    listState: LazyGridState,
    books: List<ShelfBookUi>,
    /** 当日月相槽位：与主屏同一槽位透传，离线架同样挂书封徽记与隔板刻度。 */
    moonPhase: ShelfMoonPhase? = null,
    parallax: Float,
    parallaxState: ShelfParallaxState,
    parallaxOn: Boolean,
    onToggleParallax: () -> Unit,
    scrollTilt: ShelfScrollTiltState,
    reduceMotion: Boolean,
    onOpenBook: (ShelfBookUi) -> Unit,
    onDeleteBook: (ShelfBookUi) -> Unit,
    onImport: () -> Unit,
    onActionMenu: (ShelfBookUi) -> Unit,
    onSearch: () -> Unit,
    onRetry: () -> Unit = {},
    onOpenStats: () -> Unit = {},
    onOpenGallery: () -> Unit = {},
    onOpenGroups: () -> Unit = {},
    onOpenSeal: () -> Unit = {},
    onSync: () -> Unit = {},
    // R41 本地筛选：与主屏 / ShelfGrid 同一套透传参数；离线缓存书卷同样可按条件收窄。
    filterPanelOpen: Boolean = false,
    onToggleFilterPanel: () -> Unit = {},
    filterState: ShelfFilterState = ShelfFilterState(),
    statusFacets: List<ShelfStatusFacet> = emptyList(),
    groupFacets: List<ShelfGroupFacet> = emptyList(),
    sourceFacets: List<ShelfSourceFacet> = emptyList(),
    rawBookCount: Int = 0,
    onShelfQueryChange: (String) -> Unit = {},
    onToggleShelfStatus: (ShelfReadStatus) -> Unit = {},
    onToggleShelfGroup: (Long) -> Unit = {},
    onToggleShelfSource: (String) -> Unit = {},
    onClearShelfFilter: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        // 离线提示条
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp, 16.dp, 16.dp, 0.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ShelfTokens.bgOverlay)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(ShelfTokens.brandGold, RoundedCornerShape(50)),
            )
            BasicText(
                text = "离线中 · 仅显示本地缓存，暂不可联网更新",
                style = TextStyle(
                    // R78：遮罩落在浅纸背板上，前景改深墨（遮罩浅纸 5.55），不再压纸白（2.92 不达标）。
                    color = ShelfTokens.textPrimary,
                    fontSize = 12.sp,
                    fontFamily = ShelfTokens.serifBody,
                ),
            )
        }
        if (books.isEmpty()) {
            // 离线且本地零缓存：Offline 变体如实报册数，同时保留导入出口（不允许空白态）。
            EmptyShelf(
                onImport = onImport,
                onRetry = onRetry,
                offline = true,
                bookCount = books.size,
                modifier = Modifier.padding(top = ComponentTokens.spaceBlock24),
            )
        } else {
            ShelfGrid(
                listState = listState,
                books = books,
                moonPhase = moonPhase,
                parallax = parallax,
                parallaxState = parallaxState,
                parallaxOn = parallaxOn,
                onToggleParallax = onToggleParallax,
                scrollTilt = scrollTilt,
                reduceMotion = reduceMotion,
                bannerDismissed = true,
                newBookCount = 0,
                onBannerDismiss = {},
                onImport = onImport,
                onOpenBook = onOpenBook,
                onDeleteBook = onDeleteBook,
                onActionMenu = onActionMenu,
                onSearch = onSearch,
                onRetry = onRetry,
                onOpenStats = onOpenStats,
                onOpenGallery = onOpenGallery,
                onOpenGroups = onOpenGroups,
                onOpenSeal = onOpenSeal,
                onSync = onSync,
                filterPanelOpen = filterPanelOpen,
                onToggleFilterPanel = onToggleFilterPanel,
                filterState = filterState,
                statusFacets = statusFacets,
                groupFacets = groupFacets,
                sourceFacets = sourceFacets,
                rawBookCount = rawBookCount,
                onShelfQueryChange = onShelfQueryChange,
                onToggleShelfStatus = onToggleShelfStatus,
                onToggleShelfGroup = onToggleShelfGroup,
                onToggleShelfSource = onToggleShelfSource,
                onClearShelfFilter = onClearShelfFilter,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
