package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.data.entities.RssSource
import io.legado.app.ui.book.search.SourceCompareSheet
import io.legado.app.ui.components.SelectionAction
import io.legado.app.ui.components.SelectionState
import io.legado.app.ui.components.viewlayer.ChapterListScreen
import io.legado.app.ui.main.bookshelf.BookshelfScreen
import io.legado.app.ui.main.bookshelf.ShelfState
import io.legado.app.ui.main.chrono.ChronoScreen
import io.legado.app.ui.main.chrono.ChronoViewState
import io.legado.app.ui.main.search.SearchPagingState
import io.legado.app.ui.main.search.SearchResultList
import io.legado.app.ui.main.search.SearchUiState
import io.legado.app.ui.main.search.SourceCompareSheetState
import io.legado.app.ui.map.globe.host.GlobeHostController
import io.legado.app.ui.map.globe.host.GlobeScreenHost
import io.legado.app.ui.rss.read.ink.ReadRssShell
import io.legado.app.ui.rss.source.manage.ink.RssSourceManageShell
import org.junit.Rule
import org.junit.Test

/**
 * 帧覆盖补批 · D 组（空态 / 错误态 / 边界态兜底帧）。
 *
 * 出帧口径与既有 C 批一致：只灌展示模型与空回调，不起数据库订阅、
 * 不跳转页面、不触平台服务；形参名 / 类型 / 必填逐项对齐主源签名，不猜默认值。
 * 空态一律经被测件可见参数 / fixture 构造：空列表、null 错误消息、离线开关、缺失年份，
 * 不反射私有字段、不 mock 真实分支、不改生产件。
 * 帧文件名由 Paparazzi 按 包名_类名_方法名 生成；方法名统一 `covD_` 前缀，避免与既有帧重名。
 *
 * 覆盖边界：书架空 / 搜索无结果 / 换源源候选空 / RSS 订阅源空 / 章节目录空 /
 * 阅读壳加载失败 / 地图离线兜底 / 纪年页年份缺失。
 */
class CoverageSnapshotPartD {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 书架空 · 空架兜底态：[ShelfState.EMPTY] + 书卷列表全空，回调全部空 lambda。 */
    @Test
    fun covD_shelfEmpty() {
        paparazzi.snapshot {
            BookshelfScreen(
                state = ShelfState.EMPTY,
                books = emptyList(),
                newBookCount = 0,
                onOpenBook = {},
                onImport = {},
                onDeleteBook = {},
                onRetry = {},
                searchUiState = SearchUiState(),
                onAttachSearch = { _, _ -> },
                onDetachSearch = {},
                onQueryChange = {},
                onSubmitSearch = {},
                onPickHistory = {},
                onRemoveHistory = {},
                onClearHistory = {},
                onClearQuery = {},
                onOpenSearchItem = {},
                onRetrySearch = {},
                onLoadMore = {},
                onRetryLoadMore = {},
            )
        }
    }

    /** 搜索无结果 · 结果列表空：results 为空列表，分页 Idle 且不再加载，内部落空态引导，不出空白。 */
    @Test
    fun covD_searchNoResult() {
        paparazzi.snapshot {
            SearchResultList(
                results = emptyList(),
                query = "夔龙",
                blocking = false,
                onItemClick = {},
                paging = SearchPagingState.Idle,
                hasMore = false,
                onLoadMore = {},
                onRetryLoadMore = {},
                onOpenCompare = {},
                revealEnabled = false,
            )
        }
    }

    /** 书源列表空 · 换源半屏无源候选：候选源 / 未响应清单全空，推荐源与当前源键为 null，兜底文案收口。 */
    @Test
    fun covD_sourceEmpty() {
        paparazzi.snapshot {
            SourceCompareSheet(
                state = SourceCompareSheetState(
                    bookKey = "洛神赋::曹植",
                    title = "洛神赋",
                    author = "曹植",
                    entries = emptyList(),
                    recommendedKey = null,
                    selectedKey = null,
                    failedSources = emptyList(),
                ),
                onPick = {},
                onDismiss = {},
            )
        }
    }

    /** RSS 订阅空 · 订阅源列表全空：sources 空列表，非加载 / 非离线 / 无错误消息，空选择态，回调空挂。 */
    @Test
    fun covD_rssSubscriptionEmpty() {
        val selection = SelectionState<RssSource>(keyOf = { it.sourceUrl })
        paparazzi.snapshot {
            RssSourceManageShell(
                sources = emptyList(),
                loading = false,
                errorMessage = null,
                offline = false,
                selection = selection,
                mainSelectionAction = SelectionAction(id = 1, label = "删除", danger = true, onClick = {}),
                selectionActions = emptyList(),
                onToggleSelect = {},
                onAdd = {},
                onImportLocal = {},
                onImportOnline = {},
                onImportQr = {},
                onGroupManage = {},
                onImportDefault = {},
                onEdit = {},
                onToggleEnable = {},
                onTop = {},
                onBottom = {},
                onMove = { _, _ -> },
                onDelete = {},
                onReload = {},
                onRetry = {},
                onQueryChange = {},
            )
        }
    }

    /** 章节空 · 章节目录全空：chapters 空列表，当前下标 -1、当前章节信息空串，顶部 / 底部回调空挂。 */
    @Test
    fun covD_chapterEmpty() {
        paparazzi.snapshot {
            ChapterListScreen(
                chapters = emptyList(),
                currentIndex = -1,
                currentInfo = "",
                onSelect = {},
                onTop = {},
                onBottom = {},
            )
        }
    }

    /** 阅读加载失败 · 阅读壳错误态：errorMessage 非空走错误兜底分支，正文区由重试回调收口，非加载 / 非空正文。 */
    @Test
    fun covD_readerLoadFailed() {
        paparazzi.snapshot {
            ReadRssShell(
                title = "洛神赋（并序）",
                sourceName = null,
                pubDate = null,
                heroImage = null,
                origin = "",
                loading = false,
                errorMessage = "正文源站暂不可达，稍后再试",
                emptyBody = false,
                actions = emptyList(),
                progress = 0,
                onBack = {},
                onRetry = {},
                webContent = {},
            )
        }
    }

    /** 地图无网兜底 · 离线降级：宿主控制器 [GlobeHostController] 注入后经 `setOnline(false)` 断网，
     *  球面回退程序化 / 种子舆图兜底，不触网络与定位权限。 */
    @Test
    fun covD_mapOfflineFallback() {
        val host = GlobeHostController().apply { controller.setOnline(false) }
        paparazzi.snapshot {
            GlobeScreenHost(host = host, active = false)
        }
    }

    /** 编年页年份缺失 · 年代未知：year 为 null，世系行全空且 rowsMissing 兜底标记置真，干支位落占位符，不抛异常。 */
    @Test
    fun covD_chronoMissingYear() {
        paparazzi.snapshot {
            ChronoScreen(
                state = ChronoViewState(
                    year = null,
                    yearLabel = "年代未载",
                    ganzhi = "—",
                    agoText = "",
                    dayGanzhi = "—",
                    rows = emptyList(),
                    rowsMissing = true,
                ),
                onShiftYear = {},
            )
        }
    }
}
