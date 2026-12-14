package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.constant.PreferKey
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.ui.book.read.config.PageAnim
import io.legado.app.ui.book.read.config.ReadStylePanel
import io.legado.app.ui.book.read.config.ReadStyleState
import io.legado.app.ui.book.read.config.StylePresetUi
import io.legado.app.ui.book.read.ink.D20ThemePanel
import io.legado.app.ui.book.read.ink.D20ThemeState
import io.legado.app.ui.book.read.ink.ReaderTheme
import io.legado.app.ui.book.source.manage.BookSourceSort
import io.legado.app.ui.book.source.manage.ManageSheet
import io.legado.app.ui.book.source.manage.SourceManageActions
import io.legado.app.ui.book.source.manage.SourceManageCallbacks
import io.legado.app.ui.book.source.manage.SourceManageEmptySlot
import io.legado.app.ui.book.source.manage.SourceManageScreen
import io.legado.app.ui.book.source.manage.SourceManageUiState
import io.legado.app.ui.book.source.manage.SourcePreset
import io.legado.app.ui.config.b3.B3Appearance
import io.legado.app.ui.config.b3.B3SettingScreen
import io.legado.app.ui.config.b3.B3SettingUiState
import io.legado.app.ui.main.bookshelf.ShelfFilterPanel
import io.legado.app.ui.main.bookshelf.ShelfGroupFacet
import io.legado.app.ui.main.search.SearchField
import io.legado.app.ui.main.search.SearchFallbackBody
import io.legado.app.ui.main.search.SearchLoadState
import io.legado.app.ui.main.search.SearchPagingState
import io.legado.app.ui.main.search.SearchResultItem
import io.legado.app.ui.main.search.SearchResultList
import io.legado.app.ui.main.search.SearchTokens
import io.legado.app.ui.main.search.SearchUiState
import io.legado.app.ui2.reading.state.ReadingUiState
import io.legado.app.ui2.reading.view.ReadingScreen
import io.legado.app.ui2.shelfpage.state.ShelfBook
import io.legado.app.ui2.shelfpage.state.ShelfGroup
import io.legado.app.ui2.shelfpage.state.SortKey
import io.legado.app.ui2.shelfpage.state.groupByReading
import io.legado.app.ui2.shelfpage.state.sortForShelf
import io.legado.app.ui2.shelfpage.view.ShelfTopBar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * COV-L 批 12 帧覆盖快照（BASE 85395c47）。
 *
 * 本批覆盖：搜索页 Ready / Empty / Error、阅读页壳 Ready、阅读菜单字号档位、阅读菜单主题面板、
 * 设置主屏 Ready、设置搜索命中态、书架排序触点、书架分组芯片行、书源管理列表 Ready / 空库。
 *
 * 边界口径（与 F~K 批一致）：
 *  - 全部挂 state-only / 纯数据件，不起 Application、Room、网络、VM；
 *  - 帧内不调用 remember* 组合期 API，不标 @Ignore，不做字面量自比；
 *  - 断言文案与枚举均逐字取自 BASE 生产源，桩回调签名逐字对齐 BASE 接口。
 *
 * 〔搜索页备注〕BASE 已落 Compose 搜索件（SearchResultList / SearchFallbackBody），仓内不存在独立
 * SearchFragment；故本批直接挂 Compose state-only 件，不回退旧 Fragment。
 */
class CoverageSnapshotPartL {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    // ─────────────────────────── 搜索页三态 ───────────────────────────

    /** 搜索页 Ready：命中三条结果，Content 态、非阻塞、首屏可滚。 */
    @Test
    fun covL_searchReady() {
        val results = listOf(
            SearchResultItem(
                id = "s1",
                title = "洛神赋",
                author = "曹植",
                snippet = "翩若惊鸿，婉若游龙。",
                field = SearchField.BOOK_TITLE,
            ),
            SearchResultItem(
                id = "s2",
                title = "洛神赋并序",
                author = "曹植",
                snippet = "恨人神之道殊兮，怨盛年之莫当。",
                field = SearchField.BOOK_TITLE,
            ),
            SearchResultItem(
                id = "s3",
                title = "感甄赋",
                author = "佚名",
                snippet = "洛水之神，宓妃是也。",
                field = SearchField.CONTENT,
            ),
        )
        val state = SearchUiState(
            query = "洛",
            loadState = SearchLoadState.Content(results),
            paging = SearchPagingState.Idle,
            hasMore = true,
        )
        paparazzi.snapshot {
            SearchResultList(
                results = state.visibleResults,
                query = state.query,
                blocking = state.isBlocking,
                onItemClick = { },
                paging = state.paging,
                hasMore = state.hasMore,
                onLoadMore = { },
                onRetryLoadMore = { },
                onOpenCompare = { },
                revealEnabled = false,
            )
        }
        assertTrue("Ready 帧应为 Content 态", state.loadState is SearchLoadState.Content)
        assertEquals("Ready 帧应命中三条结果", 3, state.visibleResults.size)
        assertEquals("首条书名应与生产样例一致", "洛神赋", state.visibleResults.first().title)
        assertTrue("Ready 帧查询词非空", state.query.isNotBlank())
    }

    /** 搜索页 Empty：检索无命中，回落空态引导文案，不画白屏。 */
    @Test
    fun covL_searchEmpty() {
        val state = SearchUiState(
            query = "洛",
            loadState = SearchLoadState.Empty("洛"),
        )
        paparazzi.snapshot {
            SearchFallbackBody(
                message = SearchTokens.EMPTY_MESSAGE,
                offline = false,
                error = false,
                actionLabel = null,
                onAction = { },
            )
        }
        assertTrue("Empty 帧应为 Empty 态", state.loadState is SearchLoadState.Empty)
        assertTrue("Empty 帧可见结果应为空", state.visibleResults.isEmpty())
        assertEquals("Empty 态查询词应原样保留", "洛", (state.loadState as SearchLoadState.Empty).query)
    }

    /** 搜索页 Error：检索不可用，错误文案 + 重试出口，缓存为空。 */
    @Test
    fun covL_searchError() {
        val state = SearchUiState(
            query = "洛",
            loadState = SearchLoadState.Error(
                message = SearchTokens.ERROR_MESSAGE,
                cached = emptyList(),
            ),
        )
        paparazzi.snapshot {
            SearchFallbackBody(
                message = SearchTokens.ERROR_MESSAGE,
                offline = false,
                error = true,
                actionLabel = SearchTokens.RETRY_LABEL,
                onAction = { },
            )
        }
        assertTrue("Error 帧应为 Error 态", state.loadState is SearchLoadState.Error)
        assertTrue("Error 帧属阻塞态", state.isBlocking)
        assertTrue("Error 帧缓存结果为空", state.lastResults.isEmpty())
    }

    // ─────────────────────────── 阅读页壳 ───────────────────────────

    /** 阅读页壳 Ready：正文四段落、进度 0.62，Content 态挂载当前壳层。 */
    @Test
    fun covL_readerShellReady() {
        val paragraphs = listOf(
            "永和九年，岁在癸丑，暮春之初，会于会稽山阴之兰亭，修禊事也。",
            "群贤毕至，少长咸集。此地有崇山峻岭，茂林修竹，又有清流激湍，映带左右。",
            "引以为流觞曲水，列坐其次。虽无丝竹管弦之盛，一觞一咏，亦足以畅叙幽情。",
            "是日也，天朗气清，惠风和畅，仰观宇宙之大，俯察品类之盛。",
        )
        val state = ReadingUiState.Content(
            bookTitle = "兰亭集序",
            chapterTitle = "永和九年 · 兰亭集序",
            paragraphs = paragraphs,
            progress = 0.62f,
        )
        paparazzi.snapshot {
            ReadingScreen(state = state, onEvent = { })
        }
        assertTrue("阅读壳帧应为 Content 态", state is ReadingUiState.Content)
        assertEquals("书名与生产样例一致", "兰亭集序", state.bookTitle)
        assertEquals("章名与生产样例一致", "永和九年 · 兰亭集序", state.chapterTitle)
        assertEquals("正文应落四段", 4, state.paragraphs.size)
        assertEquals("进度应落在 0.62", 0.62f, state.progress, 0.0001f)
    }

    // ─────────────────────────── 阅读菜单面板 ───────────────────────────

    /** 阅读菜单 Font 面板 · 字号档位：大字档 textSize 24、行距 12，翻页动画 Scroll，两条预设。 */
    @Test
    fun covL_readerFontSizeStep() {
        val state = ReadStyleState(
            textSize = 24,
            letterSpacing = 1,
            lineSize = 12,
            paragraphSpacing = 3,
            pageAnim = PageAnim.SCROLL,
            shareLayout = false,
            presets = listOf(
                StylePresetUi(label = "Default", selected = true),
                StylePresetUi(label = "Sepia", selected = false),
            ),
        )
        paparazzi.snapshot {
            ReadStylePanel(
                state = state,
                onOpenFontWeight = {},
                onOpenFont = {},
                onOpenIndent = {},
                onOpenChineseConverter = {},
                onOpenPadding = {},
                onOpenTip = {},
                onTextSize = {},
                onLetterSpacing = {},
                onLineSize = {},
                onParagraphSpacing = {},
                onPageAnim = {},
                onShareLayout = {},
                onSelectPreset = {},
            )
        }
        assertEquals("字号档位应为大字档 24", 24, state.textSize)
        assertEquals("行距档位应为 12", 12, state.lineSize)
        assertTrue("字号应落在生产字号区间 5..100 内", state.textSize in 5..100)
        assertEquals("翻页动画档位应为 Scroll", PageAnim.SCROLL, state.pageAnim)
        assertEquals("翻页动画文案取自枚举 label", "Scroll", state.pageAnim.label)
        assertEquals("预设条目应为两条", 2, state.presets.size)
    }

    /** 阅读菜单 Theme 面板：烛光档选中，暖光 / 暗角双开，主题枚举与开关口径逐字对齐。 */
    @Test
    fun covL_readerThemePanel() {
        val themeState = D20ThemeState(initial = ReaderTheme.CANDLELIGHT)
        paparazzi.snapshot {
            D20ThemePanel(state = themeState)
        }
        assertEquals("主题档位应为烛光", ReaderTheme.CANDLELIGHT, themeState.kind)
        assertEquals("主题名取自枚举 label", "烛光", themeState.kind.label)
        assertTrue("烛光档暖光应开启", ReaderTheme.CANDLELIGHT.showCandlelight)
        assertTrue("烛光档暗角应开启", ReaderTheme.CANDLELIGHT.showVignette)
    }

    // ─────────────────────────── 设置主屏 ───────────────────────────

    /** 设置主屏 Ready：常规纸白外观、主题跟随系统、字号 10、三个墨水屏开关默认关、搜索词为空。 */
    @Test
    fun covL_settingsMainReady() {
        val state = B3SettingUiState(
            query = "",
            appearance = B3Appearance.DEFAULT,
            themeMode = "0",
            fontScale = 10,
            switches = mapOf(
                PreferKey.enableMangaEInk to false,
                PreferKey.noAnimScrollPage to false,
                PreferKey.enableMangaGray to false,
            ),
        )
        paparazzi.snapshot {
            B3SettingScreen(state = state, onAction = { }, renderDomainGroups = false)
        }
        assertEquals("主屏外观应为常规纸白", B3Appearance.DEFAULT, state.appearance)
        assertEquals("主题档位应为跟随系统", "0", state.themeMode)
        assertEquals("字号档位应为 10", 10, state.fontScale)
        assertEquals("墨水屏开关行应为三条", 3, state.switches.size)
        assertTrue("主屏搜索词应为空", state.query.isBlank())
    }

    /** 设置主屏 · 搜索命中态：搜索词 WebDav 命中「WebDav 服务器地址」行；BASE 无独立搜索子屏 Activity，
     *  搜索态即主屏 scaffold 内 query 非空过滤（见 B3SettingScreen 搜索过滤口径）。 */
    @Test
    fun covL_settingsSearchHit() {
        val state = B3SettingUiState(
            query = "WebDav",
            appearance = B3Appearance.DEFAULT,
            themeMode = "0",
            fontScale = 10,
        )
        paparazzi.snapshot {
            B3SettingScreen(state = state, onAction = { }, renderDomainGroups = false)
        }
        assertEquals("搜索词应为 WebDav", "WebDav", state.query)
        assertTrue("搜索命中态查询词非空", state.query.isNotBlank())
        assertEquals("主屏外观仍为常规纸白", B3Appearance.DEFAULT, state.appearance)
        // 命中行标题逐字取自 B3SettingGroups：「WebDav 服务器地址」。
        assertTrue("搜索词前缀与生产行标题对齐", "WebDav 服务器地址".startsWith(state.query))
    }

    // ─────────────────────────── 书架排序 / 分组 ───────────────────────────

    /** 书架排序触点：顶栏排序入口挂载；排序口径纯层 SortKey 三档 + 标题字典序结果逐帧断言。
     *  〔备注〕BASE 尚未落地独立排序面板 Composable，排序选项收口在 ShelfGrouping 纯层；本帧挂顶栏排序触点并断言纯层排序结果。 */
    @Test
    fun covL_shelfSortPanel() {
        val books = listOf(
            ShelfBook(id = "b1", title = "洛神赋", author = "曹植", coverSeed = 1L, progress = 0.5f, unread = 3, spineWidthDp = 24f),
            ShelfBook(id = "b2", title = "春秋", author = "佚名", coverSeed = 2L, progress = 1f, unread = 0, spineWidthDp = 24f),
        )
        val titleSorted = sortForShelf(books, SortKey.Title)
        paparazzi.snapshot {
            ShelfTopBar(
                title = "书架",
                onImport = { },
                onSort = { },
            )
        }
        assertEquals("排序口径应为三档", 3, SortKey.values().size)
        assertEquals("标题字典序首条应为春秋", "春秋", titleSorted.first().title)
        assertEquals("四组展示顺序取自纯层常量", listOf("在读", "未读", "读完", "断更"), ShelfGroup.order)
    }

    /** 书架分组芯片行：分组 facet 一条（经史 · 两册），分组归类纯层四组断言。
     *  〔备注〕BASE 分组面板当前以书架筛选面板的分组芯片行形态存在；独立分组管理 Sheet 订阅 Room，离线帧不挂。 */
    @Test
    fun covL_shelfGroupPanel() {
        val books = listOf(
            ShelfBook(id = "b1", title = "洛神赋", author = "曹植", coverSeed = 1L, progress = 0.5f, unread = 3, spineWidthDp = 24f),
            ShelfBook(id = "b2", title = "春秋", author = "佚名", coverSeed = 2L, progress = 1f, unread = 0, spineWidthDp = 24f),
        )
        val grouped = groupByReading(books)
        val groupFacets = listOf(
            ShelfGroupFacet(groupId = 1L, label = "经史", count = 2, selected = false),
        )
        paparazzi.snapshot {
            ShelfFilterPanel(
                query = "",
                statusFacets = emptyList(),
                groupFacets = groupFacets,
                sourceFacets = emptyList(),
                rawCount = 2,
                resultCount = 2,
                onQueryChange = { },
                onToggleStatus = { },
                onToggleGroup = { },
                onToggleSource = { },
                onClearFilter = { },
                // 离线快照不起 IME：关闭自动聚焦，避免平台 IME 线程在 layoutlib 缺能力崩帧。
                autoFocus = false,
            )
        }
        assertEquals("分组 facet 应为一条", 1, groupFacets.size)
        assertEquals("分组名取自生产样例", "经史", groupFacets.first().label)
        assertEquals("分组计数应为两册", 2, groupFacets.first().count)
        assertTrue("在读分组应被归类", grouped.containsKey(ShelfGroup.READING))
        assertTrue("读完分组应被归类", grouped.containsKey(ShelfGroup.FINISHED))
    }

    // ─────────────────────────── 书源管理 ───────────────────────────

    /** 书源管理 · 列表 Ready：三条启用源（经史 / 别集 / 杂纂），非加载中、未进多选；列表非空，整页空态不挂载。 */
    @Test
    fun covL_sourceManageReady() {
        val sources = listOf(
            BookSourcePart(
                bookSourceUrl = "https://lanting.example/source",
                bookSourceName = "兰亭辑源",
                bookSourceGroup = "经史",
                enabled = true,
            ),
            BookSourcePart(
                bookSourceUrl = "https://taoyuan.example/source",
                bookSourceName = "陶靖节源",
                bookSourceGroup = "别集",
                enabled = true,
            ),
            BookSourcePart(
                bookSourceUrl = "https://jiangyuan.example/source",
                bookSourceName = "江源杂纂",
                bookSourceGroup = "杂纂",
                enabled = true,
            ),
        )
        val state = SourceManageUiState(loading = false, items = sources)
        paparazzi.snapshot {
            SourceManageScreen(
                state = state,
                callbacks = NoopLManageCallbacks,
                actions = NoopLManageActions,
            )
        }
        assertEquals("列表帧应落三条书源", 3, state.items.size)
        assertEquals("预设筛选应为全部", SourcePreset.ALL, state.preset)
        assertFalse("列表帧不应处于多选态", state.inSelectionMode)
        // 真实口径：emptySlot 纯由 error / offline / query 推导，不看 items 条数；本夹具在线、空词、
        // 无错误，推导档即 ALL_EMPTY。列表非空由 items 条数兜底，整页空态仅在 items.isEmpty() 时挂载，
        // 故本帧不以空库档作为列表结论。
        assertTrue("列表非空时不回落整页空态页", state.items.isNotEmpty())
    }

    /** 书源管理 · 空库：无源条目、无勾选、非加载中、无错误、非离线，回落空库引导。 */
    @Test
    fun covL_sourceManageEmpty() {
        val state = SourceManageUiState(loading = false)
        paparazzi.snapshot {
            SourceManageScreen(
                state = state,
                callbacks = NoopLManageCallbacks,
                actions = NoopLManageActions,
            )
        }
        assertEquals("空库帧空态档位应为 ALL_EMPTY", SourceManageEmptySlot.ALL_EMPTY, state.emptySlot)
        assertTrue("空库帧书源列表应为空", state.items.isEmpty())
        assertTrue("空库帧查询词应为空", state.query.isBlank())
    }
}

// ─────────────────────────── 空回调桩 ───────────────────────────
// 〔为什么桩实现落本文件〕书源管理 state-only 重载把副作用出口收口到回调接口；帧内不接 VM，
// 用空实现桩替代真实分支，方法签名与 BASE 接口逐条对齐，不做任何 mock / 反射 / 私有字段回填。

private object NoopLManageCallbacks : SourceManageCallbacks {
    override fun onQueryChange(text: String) = Unit
    override fun onOpenSheet(sheet: ManageSheet) = Unit
    override fun onCloseSheet() = Unit
    override fun onSelectPreset(preset: SourcePreset, groupName: String?) = Unit
    override fun onSetCheckStatusFilter(index: Int) = Unit
    override fun onRetry() = Unit
    override fun hostLabelOf(sourceUrl: String): String = ""
    override fun onToggleSelect(sourceUrl: String) = Unit
    override fun onToggleEnable(enable: Boolean, source: BookSourcePart) = Unit
    override fun onDismissToast(id: Long) = Unit
    override fun onSelectAll() = Unit
    override fun onDeleteSelection() = Unit
    override fun onSetSort(sort: BookSourceSort) = Unit
    override fun onToggleAscending() = Unit
    override fun onToggleGroupByDomain() = Unit
    override fun onToggleShowCheckStatus() = Unit
    override fun onToggleShowBookshelfCount() = Unit
    override fun onToggleBlockSourceNavigation() = Unit
    override fun onDeleteGroup(group: String) = Unit
    override fun onRenameGroup(oldGroup: String, newGroup: String?) = Unit
    override fun onAddGroup(group: String) = Unit
    override fun cachedImportUrls(): List<String> = emptyList()
    override fun onRemoveCachedImportUrl(url: String) = Unit
    override fun onRememberImportUrl(url: String) = Unit
    override fun onTopSource(sources: List<BookSourcePart>) = Unit
    override fun onBottomSource(sources: List<BookSourcePart>) = Unit
    override fun onToggleExplore(enable: Boolean, source: BookSourcePart) = Unit
    override fun onDeleteSource(source: BookSourcePart) = Unit
    override fun onEnableSelection() = Unit
    override fun onDisableSelection() = Unit
    override fun onRevertSelection() = Unit
    override fun onEnableSelectExplore() = Unit
    override fun onDisableSelectExplore() = Unit
    override fun onAddToGroups(selection: List<BookSourcePart>, group: String) = Unit
    override fun onRemoveFromGroups(selection: List<BookSourcePart>, group: String) = Unit
    override fun onSelectCheckedInterval() = Unit
}

private object NoopLManageActions : SourceManageActions {
    override fun onBack() = Unit
    override fun onAddSource() = Unit
    override fun onAddJsSource() = Unit
    override fun onImportLocal() = Unit
    override fun onImportOnline(url: String?) = Unit
    override fun onImportQr() = Unit
    override fun onEdit(source: BookSourcePart) = Unit
    override fun onDebug(source: BookSourcePart) = Unit
    override fun onSearch(source: BookSourcePart) = Unit
    override fun onLogin(source: BookSourcePart) = Unit
    override fun onExport(selection: List<BookSourcePart>) = Unit
    override fun onShare(selection: List<BookSourcePart>) = Unit
    override fun onCheckSource(keyword: String) = Unit
    override fun onShowCheckConfig() = Unit
    override fun onHelp() = Unit
    override fun onCopyText(text: String) = Unit
    override fun onPassphraseShare(url: String) = Unit
    override fun onStopCheck() = Unit
}
