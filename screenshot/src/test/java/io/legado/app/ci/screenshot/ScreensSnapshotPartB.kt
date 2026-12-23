package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.data.entities.ReplaceRule
import io.legado.app.data.entities.SearchBook
import io.legado.app.ui.book.explore.ExploreCategory
import io.legado.app.ui.book.explore.ExploreShowScreen
import io.legado.app.ui.book.searchContent.ContentSearchScope
import io.legado.app.ui.book.searchContent.SearchContentScreen
import io.legado.app.ui.book.searchContent.SearchContentStatus
import io.legado.app.ui.book.searchContent.SearchResult
import io.legado.app.ui.codex.InkCodexScreen
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.main.explore.ExploreLoadState
import io.legado.app.ui.main.explore.InkExploreScreen
import io.legado.app.ui.map.replay.ReplayScreenHost
import io.legado.app.ui.map.sandbox.TerrainElevation
import io.legado.app.ui.replace.ReplaceRuleListState
import io.legado.app.ui.replace.ReplaceRuleScreen
import io.legado.app.ui.replace.edit.ReplaceEditScreen
import io.legado.app.ui.replace.edit.ReplaceEditState
import io.legado.app.ui.rss.favorites.RssFavoritesScreen
import io.legado.app.ui.rss.ink.RssTopAction
import io.legado.app.ui.rss.read.ink.ReadRssShell
import io.legado.app.ui.rss.source.debug.RssSourceDebugScreen
import org.junit.Rule
import org.junit.Test

/**
 * 整屏快照帧 · B 组（发现 / 回放壳 / 替换 / 收藏 / RSS 调试 / 器谱）。
 *
 * 出帧口径与 [BookshelfSnapshotTest] 一致：只灌展示模型与空回调，不起数据库订阅、
 * 不跳转页面、不触平台服务；参数名 / 类型 / 必填逐项对齐主源签名。
 */
class ScreensSnapshotPartB {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 发现页 · 首帧骨架加载态（骨架灰块 + 暖金光带相位，未到内容数据）。 */
    @Test
    fun exploreLoading() {
        paparazzi.snapshot {
            InkExploreScreen(state = ExploreLoadState.Loading)
        }
    }

    /** 3D 战役回放壳 · 平面高程兜底（注入 Flat，不在截图期解码 DEM 资产）。 */
    @Test
    fun replayHostFlatTerrain() {
        paparazzi.snapshot {
            ReplayScreenHost(elevation = TerrainElevation.Flat)
        }
    }

    /** 替换规则页 · 空规则集兜底态。 */
    @Test
    fun replaceRuleEmpty() {
        paparazzi.snapshot {
            ReplaceRuleScreen(
                state = ReplaceRuleListState(loading = false, rules = emptyList()),
                onBack = {},
                onQueryChange = {},
                onFilter = {},
                onToggleSelect = {},
                onSelectAll = {},
                onRevert = {},
                onToggleEnabled = { _, _ -> },
                onEdit = {},
                onRequestDelete = {},
                onDismissConfirm = {},
                onExecuteDelete = {},
                onDeleteSelection = {},
                onEnableSelection = {},
                onDisableSelection = {},
                onAddGroupSelection = {},
                onRemoveGroupSelection = {},
                onTopSelection = {},
                onBottomSelection = {},
                onShareSelection = {},
                onExportSelection = {},
                onTop = {},
                onBottom = {},
                onMove = { _, _ -> },
                onAdd = {},
                onImportLocal = {},
                onOpenImportOnline = {},
                onCloseImportUrl = {},
                onImportOnline = {},
                onImportQr = {},
                onOpenGroupManage = {},
                onCloseGroupManage = {},
                onGroupAdd = {},
                onGroupRename = { _, _ -> },
                onGroupDelete = {},
                onToggleManual = {},
                onHelp = {},
                onRetry = {},
                onDismissHelp = {},
            )
        }
    }

    /** 替换规则编辑页 · 已填草稿态（匹配 / 替换文本就位，未保存退出确认未弹）。 */
    @Test
    fun replaceEditDraft() {
        paparazzi.snapshot {
            ReplaceEditScreen(
                state = ReplaceEditState(
                    rule = ReplaceRule(name = "标题", pattern = "旧文", replacement = "新文"),
                ),
                onBack = {},
                onPatch = {},
                onPreviewInput = {},
                onSave = {},
                onCopy = {},
                onPaste = {},
                onFullEdit = {},
                onHelp = {},
                onRequestExit = {},
                onDismissConfirmExit = {},
                onConfirmExit = {},
                onDismissHelp = {},
            )
        }
    }

    /** 收藏夹页 · 空条目兜底态（分组与条目均空，空态文案不崩屏）。 */
    @Test
    fun rssFavoritesEmpty() {
        paparazzi.snapshot {
            RssFavoritesScreen(
                title = "收藏夹",
                groups = emptyList(),
                currentGroup = "",
                stars = emptyList(),
                deleteGroupLabel = "删除分组",
                deleteAllLabel = "清空收藏",
                onBack = {},
                onGroupSelect = {},
                onRead = {},
                onDelete = {},
                onDeleteGroup = {},
                onDeleteAll = {},
            )
        }
    }

    /** RSS 源调试页 · 无日志空态（非加载中、无调试日志，落空态文案）。 */
    @Test
    fun rssSourceDebugEmpty() {
        paparazzi.snapshot {
            RssSourceDebugScreen(
                title = "RSS 源调试",
                query = "",
                onQueryChange = {},
                helpOpen = false,
                logs = emptyList(),
                loading = false,
                sortLabel = "默认排序",
                onSubmit = {},
                onMy = {},
                onSystem = {},
                onSortClick = {},
                onSortLongClick = {},
                onContent = {},
                onShowListSrc = {},
                onShowContentSrc = {},
                onBack = {},
            )
        }
    }

    /** 器谱页 · 首帧扫描态（目录条目尚未回填，进度骨架就位）。 */
    @Test
    fun codexScanning() {
        paparazzi.snapshot {
            InkCodexScreen(onBack = {})
        }
    }

    /** 发现分类分页 · 有书卷常态（分类条 + 两条目书卷，封面走首字兜底，回调全部空 lambda）。 */
    @Test
    fun exploreShowBooks() {
        paparazzi.snapshot {
            ExploreShowScreen(
                title = "诸子百家",
                books = listOf(
                    SearchBook(
                        bookUrl = "rss://zuozhuan/zhuan",
                        origin = "春秋左传",
                        originName = "春秋左传",
                        name = "左传·隐公元年",
                        author = "左丘明",
                        kind = "经部 春秋",
                        latestChapterTitle = "隐公元年",
                        intro = "郑伯克段于鄢，初郑武公娶于申，曰武姜。",
                    ),
                    SearchBook(
                        bookUrl = "rss://luoshenfu/zhi",
                        origin = "洛神赋",
                        originName = "洛神赋",
                        name = "洛神赋并序",
                        author = "曹植",
                        kind = "集部 辞赋",
                        latestChapterTitle = "全篇",
                        intro = "翩若惊鸿，婉若游龙，荣曜秋菊，华茂春松。",
                    ),
                ),
                categories = listOf(
                    ExploreCategory(title = "全部", url = "all"),
                    ExploreCategory(title = "经部", url = "jing"),
                    ExploreCategory(title = "集部", url = "ji"),
                ),
                selectedCategory = ExploreCategory(title = "全部", url = "all"),
                page = 1,
                addBooksBusy = false,
                categoriesVisible = true,
                readRecordChecked = false,
                loadingBottom = false,
                loadingTop = false,
                bottomMessage = null,
                topMessage = null,
                hasMore = true,
                onBack = {},
                onToggleCategories = {},
                onToggleReadRecord = {},
                onAddLoadedBooks = {},
                onPickPage = {},
                onSelectCategory = {},
                onBookClick = {},
                onLoadMore = {},
                onLoadTop = {},
                inBookshelf = { false },
                hasReadRecord = { false },
                listState = LazyListState(0, 0),
                actions = listOf(ToolAction(label = "分类", onClick = {})),
            )
        }
    }

    /** 发现分类分页 · 空卷册边界态（无书卷且非在途，落空态引导文案，分类条隐藏）。 */
    @Test
    fun exploreShowEmpty() {
        paparazzi.snapshot {
            ExploreShowScreen(
                title = "诸子百家",
                books = emptyList(),
                categories = emptyList(),
                selectedCategory = null,
                page = 1,
                addBooksBusy = false,
                categoriesVisible = false,
                readRecordChecked = false,
                loadingBottom = false,
                loadingTop = false,
                bottomMessage = "此分类暂无可读卷册",
                topMessage = null,
                hasMore = false,
                onBack = {},
                onToggleCategories = {},
                onToggleReadRecord = {},
                onAddLoadedBooks = {},
                onPickPage = {},
                onSelectCategory = {},
                onBookClick = {},
                onLoadMore = {},
                onLoadTop = {},
                inBookshelf = { false },
                hasReadRecord = { false },
                listState = LazyListState(0, 0),
                actions = emptyList(),
            )
        }
    }

    /** RSS 文章阅读壳 · 正文就绪常态（标题区 + 来源时间就位，正文槽挂古典段落占位，不挂 WebView）。 */
    @Test
    fun rssArticleReady() {
        paparazzi.snapshot {
            ReadRssShell(
                title = "洛神赋（并序）",
                sourceName = "洛水文汇",
                pubDate = "建安二十一年 · 冬",
                heroImage = null,
                origin = "",
                loading = false,
                errorMessage = null,
                emptyBody = false,
                actions = listOf(RssTopAction(label = "分享", onClick = {})),
                progress = 62,
                onBack = {},
                onRetry = {},
                webContent = {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        BasicText("其形也，翩若惊鸿，婉若游龙，荣曜秋菊，华茂春松。")
                        Spacer(Modifier.height(10.dp))
                        BasicText("髣髴兮若轻云之蔽月，飘飖兮若流风之回雪。")
                    }
                },
            )
        }
    }

    /** RSS 文章阅读壳 · 拉取失败边界态（错误文案 + 重试入口，标题区与正文槽让位失败叠加层）。 */
    @Test
    fun rssArticleFailed() {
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

    /** 书内全文搜索 · 有命中常态（章节名 / 正文命中分组，计数与范围条就位，回调全部空 lambda）。 */
    @Test
    fun searchContentDone() {
        paparazzi.snapshot {
            SearchContentScreen(
                query = "惊鸿",
                results = listOf(
                    SearchResult(
                        resultText = "其形也，翩若惊鸿，婉若游龙",
                        chapterTitle = "洛神赋",
                        query = "惊鸿",
                        chapterIndex = 0,
                        isTitleHit = false,
                        queryIndexInResult = 6,
                        queryMatchLength = 2,
                    ),
                    SearchResult(
                        resultText = "左传 · 隐公元年 · 郑伯克段于鄢",
                        chapterTitle = "隐公元年",
                        query = "惊鸿",
                        chapterIndex = 1,
                        isTitleHit = true,
                        queryIndexInResult = 0,
                        queryMatchLength = 2,
                    ),
                ),
                countText = "命中 2 处",
                loading = false,
                stopVisible = false,
                status = SearchContentStatus.DONE,
                message = "",
                history = listOf("洛神", "左传"),
                scope = ContentSearchScope.ALL,
                replaceEnabled = false,
                regexEnabled = false,
                currentChapterIndex = 0,
                onBack = {},
                onSubmitQuery = {},
                onStop = {},
                onSetReplace = {},
                onSetRegex = {},
                onSelectScope = {},
                onOpenResult = { _, _ -> },
                onPickHistory = {},
                onClearHistory = {},
                onRetry = {},
                onScrollToTop = {},
                onScrollToBottom = {},
                listState = LazyListState(0, 0),
            )
        }
    }

    /** 书内全文搜索 · 零命中边界态（搜过但无结果，落空结果文案，不挂重试以外的侧效）。 */
    @Test
    fun searchContentEmpty() {
        paparazzi.snapshot {
            SearchContentScreen(
                query = "夔龙",
                results = emptyList(),
                countText = "命中 0 处",
                loading = false,
                stopVisible = false,
                status = SearchContentStatus.EMPTY,
                message = "未在本章与全书找到「夔龙」",
                history = listOf("洛神"),
                scope = ContentSearchScope.ALL,
                replaceEnabled = false,
                regexEnabled = false,
                currentChapterIndex = 0,
                onBack = {},
                onSubmitQuery = {},
                onStop = {},
                onSetReplace = {},
                onSetRegex = {},
                onSelectScope = {},
                onOpenResult = { _, _ -> },
                onPickHistory = {},
                onClearHistory = {},
                onRetry = {},
                onScrollToTop = {},
                onScrollToBottom = {},
                listState = LazyListState(0, 0),
            )
        }
    }
}
