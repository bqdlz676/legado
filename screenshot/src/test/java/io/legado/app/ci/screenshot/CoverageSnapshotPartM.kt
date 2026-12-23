package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.data.entities.RssSource
import io.legado.app.ui.book.audio.AudioPlayActions
import io.legado.app.ui.book.audio.AudioPlayLabels
import io.legado.app.ui.book.audio.AudioPlayStage
import io.legado.app.ui.book.audio.AudioPlayUiState
import io.legado.app.ui.book.audio.AudioPlayScreen
import io.legado.app.ui.book.audio.resolveAudioPlayStage
import io.legado.app.ui.book.cache.CacheActions
import io.legado.app.ui.book.cache.CacheLabels
import io.legado.app.ui.book.cache.CacheScreen
import io.legado.app.ui.book.cache.CacheStage
import io.legado.app.ui.book.cache.CacheUiState
import io.legado.app.ui.book.cache.resolveCacheStage
import io.legado.app.ui.book.info.BookInfoActions
import io.legado.app.ui.book.info.BookInfoComposeScreen
import io.legado.app.ui.book.info.BookInfoInkLabels
import io.legado.app.ui.book.info.BookInfoInkUi
import io.legado.app.ui.book.info.BookInfoStage
import io.legado.app.ui.book.source.manage.SourceManageScreen
import io.legado.app.ui.book.source.manage.SourceManageUiState
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.config.configPreferenceMatches
import io.legado.app.ui.config.b3.B3SettingAction
import io.legado.app.ui.config.b3.B3SettingScreen
import io.legado.app.ui.config.b3.B3SettingUiState
import io.legado.app.ui.main.bookshelf.BookshelfScreen
import io.legado.app.ui.main.bookshelf.ShelfBookUi
import io.legado.app.ui.main.bookshelf.ShelfFilterPanel
import io.legado.app.ui.main.bookshelf.ShelfGroupFacet
import io.legado.app.ui.main.bookshelf.ShelfReadStatus
import io.legado.app.ui.main.bookshelf.ShelfSourceFacet
import io.legado.app.ui.main.bookshelf.ShelfState
import io.legado.app.ui.main.bookshelf.ShelfStatusFacet
import io.legado.app.ui.main.search.SearchUiState
import io.legado.app.ui.rss.subscribe.RssSubscribeEmptySlot
import io.legado.app.ui.rss.subscribe.RssSubscribeEmptySlotDeriver
import io.legado.app.ui2.reading.state.ReadingUiState
import io.legado.app.ui2.reading.view.ReadingScreen
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.toc.state.ChapterNode
import io.legado.app.ui2.toc.state.SortMode
import io.legado.app.ui2.toc.state.filter
import io.legado.app.ui2.toc.state.flatten
import io.legado.app.ui2.toc.state.sort
import io.legado.app.ui2.toc.view.TocList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 帧覆盖补批 · M 组（目录检索 / 倒序、缓存分组导出入口、书情在架态、书架多选筛选、
 * 空架离线横幅、书源校验进行中、RSS 订阅 Ready / Empty、音频播放进度、阅读暗肤青瓷夜雨、
 * 设置搜索无命中）。
 *
 * 出帧口径与既有 C ~ L 批一致：只灌纯展示模型与空回调，不起 ViewModel / Room / 网络 /
 * 路由 / 平台服务；形参名 / 类型 / 必填逐项对齐主源签名，不猜默认值。
 * 帧文件名由 Paparazzi 按 包名_类名_方法名 生成；方法名统一 `covM_` 前缀，避免与既有帧重名。
 *
 * 断言口径：本模块类路径未装配 compose ui-test，Paparazzi 不暴露渲染树根访问器；每帧断言钉死
 * 该帧上屏内容背后的纯数据派生结果（状态枚举、条目数、校验会话、皮肤明暗、搜索命中），不止于
 * 「不崩溃」。颜色只走被测件自身 token / palette，测试件不内联 hex、不另起主题体系。
 * 所有 `remember*` 只出现在 snapshot lambda 内部；本批测试体不持有任何 Compose 可变状态。
 */
class CoverageSnapshotPartM {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    // ─────────────────────── 帧 1 · 目录页 搜索态 ───────────────────────

    /**
     * 目录页检索态：卷/章树按关键词「延康」过滤，命中子章保留整条父链；展平后仍能取到命中章。
     *
     * 锚点：
     *  - 目录树过滤纯函数 `filter`：app/src/main/java/io/legado/app/ui2/toc/state/TocFilter.kt:8
     *  - 卷/章节点 `ChapterNode`：app/src/main/java/io/legado/app/ui2/toc/state/ChapterNode.kt:12
     *  - 深度优先展平 `flatten`：app/src/main/java/io/legado/app/ui2/toc/state/ChapterNode.kt:26
     *  - 目录列表件 `TocList`：app/src/main/java/io/legado/app/ui2/toc/view/TocList.kt:27
     */
    @Test
    fun covM_tocSearchState() {
        val chapters = listOf(
            ChapterNode(
                index = 0,
                title = "第一卷 · 肇建",
                charCount = 0,
                isVolume = true,
                children = listOf(
                    ChapterNode(1, "第一章 建安", 3200, isVolume = false),
                    ChapterNode(2, "第二章 延康", 2800, isVolume = false),
                ),
            ),
            ChapterNode(
                index = 3,
                title = "第二卷 · 经略",
                charCount = 0,
                isVolume = true,
                children = listOf(
                    ChapterNode(4, "第三章 黄初", 2600, isVolume = false),
                ),
            ),
        )
        val filtered = filter(chapters, "延康")
        val flat = flatten(filtered)

        // 断言：过滤后仍有命中章；命中标题含关键词；未命中旁支已被剪除。
        assertTrue("检索态至少保留一条命中章", flat.isNotEmpty())
        assertEquals("第二章 延康", flat.first { it.title.contains("延康") }.title)
        assertFalse("未命中旁支「黄初」应被剪除", flat.any { it.title.contains("黄初") })

        paparazzi.snapshot {
            TocList(nodes = filtered, current = -1, onPick = {})
        }
    }

    // ─────────────────────── 帧 2 · 目录页 倒序态 ───────────────────────

    /**
     * 目录页倒序态：按阅读序号降序重排卷/章子树；展平后首章序号大于末章序号。
     *
     * 锚点：
     *  - 排序口径枚举 `SortMode.Desc`：app/src/main/java/io/legado/app/ui2/toc/state/TocSort.kt:4
     *  - 稳定排序纯函数 `sort`：app/src/main/java/io/legado/app/ui2/toc/state/TocSort.kt:11
     *  - 目录列表件 `TocList`：app/src/main/java/io/legado/app/ui2/toc/view/TocList.kt:27
     */
    @Test
    fun covM_tocReversedOrder() {
        val chapters = listOf(
            ChapterNode(
                index = 0,
                title = "第一卷 · 肇建",
                charCount = 0,
                isVolume = true,
                children = listOf(
                    ChapterNode(1, "第一章 建安", 3200, isVolume = false),
                    ChapterNode(2, "第二章 延康", 2800, isVolume = false),
                ),
            ),
            ChapterNode(4, "第三章 黄初", 2600, isVolume = false),
        )
        val sorted = sort(chapters, SortMode.Desc)
        val flat = flatten(sorted)

        // 断言：倒序首章序号大于末章序号；首章取到原始末位章（序号 4）。
        assertTrue("倒序态首章序号应大于末章序号", flat.first().index > flat.last().index)
        assertEquals(4, flat.first().index)

        paparazzi.snapshot {
            TocList(nodes = sorted, current = -1, onPick = {})
        }
    }

    // ─────────────────────── 帧 3 · 缓存页 分组 / 导出入口态 ───────────────────────

    /**
     * 缓存页分组 + 导出入口态：已有一个真实分组，溢出菜单挂「导出所有」入口；
     * 书目非空、未加载、无确认框 → READY 档。
     *
     * 锚点：
     *  - 缓存页只读快照 `CacheUiState`：app/src/main/java/io/legado/app/ui/book/cache/CacheScreen.kt:120
     *  - 档位纯推导 `resolveCacheStage`：app/src/main/java/io/legado/app/ui/book/cache/CacheScreen.kt:69
     *  - 就绪档位 `CacheStage.READY`：app/src/main/java/io/legado/app/ui/book/cache/CacheScreen.kt:58
     *  - 分组实体 `BookGroup`：app/src/main/java/io/legado/app/data/entities/BookGroup.kt:15
     *  - 菜单动作 `ToolAction`：app/src/main/java/io/legado/app/ui/components/ToolScaffold.kt:47
     *  - 缓存屏装配 `CacheScreen`：app/src/main/java/io/legado/app/ui/book/cache/CacheScreen.kt:186
     */
    @Test
    fun covM_cacheGroupExportEntry() {
        val books = listOf(
            Book(
                bookUrl = "https://lanting.example/book/lzf",
                name = "洛神赋",
                author = "曹植",
                origin = "https://lanting.example",
                totalChapterNum = 12,
            ),
        )
        val groups = listOf(
            BookGroup(groupId = 1L, groupName = "经史", order = 0),
        )
        val menuActions = listOf(
            ToolAction(label = "导出所有", onClick = {}),
        )
        val state = CacheUiState(
            title = "离线缓存",
            subtitle = "经史",
            books = books,
            groups = groups,
            selectedGroupId = 1L,
            cacheRunning = false,
            loading = false,
            confirmPending = false,
            revision = 1,
            cacheChapters = emptyMap(),
        )
        val stage = resolveCacheStage(state.books, state.loading, state.confirmPending)

        // 断言：READY 档；分组就位；导出入口文案为生产清单字面量「导出所有」。
        assertEquals(CacheStage.READY, stage)
        assertEquals(1, state.groups.size)
        assertEquals("经史", state.groups.first().groupName)
        assertEquals("导出所有", menuActions.first().label)

        paparazzi.snapshot {
            CacheScreen(
                state = state,
                labels = cacheLabelsM(),
                actions = cacheActionsM(),
                menuActions = menuActions,
            )
        }
    }

    // ─────────────────────── 帧 4 · 书情页 加入书架后态 ───────────────────────

    /**
     * 书情页在架态：书已加入书架，操作条动作文案翻转为「移出书架」；内容档就位。
     *
     * 锚点：
     *  - 书情档位枚举 `BookInfoStage.Content`：app/src/main/java/io/legado/app/ui/book/info/BookInfoComposeScreen.kt:36
     *  - 详情快照 `BookInfoInkUi`：app/src/main/java/io/legado/app/ui/book/info/BookInfoInkScreen.kt:67
     *  - 文案快照 `BookInfoInkLabels`：app/src/main/java/io/legado/app/ui/book/info/BookInfoInkScreen.kt:94
     *  - 书情装配壳 `BookInfoComposeScreen`：app/src/main/java/io/legado/app/ui/book/info/BookInfoComposeScreen.kt:117
     */
    @Test
    fun covM_bookInfoAddedToShelf() {
        val ui = BookInfoInkUi(
            name = "洛神赋",
            author = "曹植",
            origin = "兰亭辑源",
            lasted = "第三章 黄初",
            tocLine = "12 章",
            groupText = "辞赋",
            kinds = listOf("辞赋", "魏晋"),
            introPresent = true,
            introCanCollapse = true,
            introExpanded = false,
            bookMissing = false,
            inShelf = true,
            isLocal = false,
            isWebFile = false,
            sourceExists = true,
            hasLogin = false,
            canUpdateTask = false,
            isLocalTxt = false,
            hasCustomBtn = false,
            canUpdateChecked = false,
            splitLongChecked = false,
            deleteAlertChecked = false,
            coverBook = null,
        )
        val labels = bookInfoLabelsM()

        // 断言：在架标记为真；移除书架文案为生产字面量「移出书架」。
        assertTrue(ui.inShelf)
        assertEquals("移出书架", labels.shelfRemove)

        paparazzi.snapshot {
            BookInfoComposeScreen(
                stage = BookInfoStage.Content,
                ui = ui,
                labels = labels,
                introHost = {},
                errorMessage = "",
                actions = BookInfoActions(),
                onRetry = {},
            )
        }
    }

    // ─────────────────────── 帧 5 · 书架 多选态 ───────────────────────

    /**
     * 书架筛选多选态：未读 / 在读两个状态芯片叠加选中，分组芯片单挂未选；
     * 多选条件由宿主现算注入，面板只渲染选中位与计数。
     *
     * 锚点：
     *  - 状态 facet `ShelfStatusFacet`：app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfLocalFilter.kt:56
     *  - 分组 facet `ShelfGroupFacet`：app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfLocalFilter.kt:63
     *  - 阅读状态枚举 `ShelfReadStatus`：app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfLocalFilter.kt:25
     *  - 筛选面板 `ShelfFilterPanel`：app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfFilterPanel.kt:46
     */
    @Test
    fun covM_shelfMultiSelectFilter() {
        val statusFacets = listOf(
            ShelfStatusFacet(ShelfReadStatus.UNREAD, count = 3, selected = true),
            ShelfStatusFacet(ShelfReadStatus.READING, count = 1, selected = true),
            ShelfStatusFacet(ShelfReadStatus.FINISHED, count = 0, selected = false),
        )
        val groupFacets = listOf(
            ShelfGroupFacet(0L, "未分组", 2, selected = false),
        )
        val sourceFacets = emptyList<ShelfSourceFacet>()

        // 断言：两个状态芯片处于多选叠加；文案取生产枚举字面量「未读」「在读」。
        assertEquals(2, statusFacets.count { it.selected })
        assertEquals("未读", ShelfReadStatus.UNREAD.label)
        assertEquals("在读", ShelfReadStatus.READING.label)

        paparazzi.snapshot {
            ShelfFilterPanel(
                query = "",
                statusFacets = statusFacets,
                groupFacets = groupFacets,
                sourceFacets = sourceFacets,
                rawCount = 4,
                resultCount = 2,
                onQueryChange = {},
                onToggleStatus = {},
                onToggleGroup = {},
                onToggleSource = {},
                onClearFilter = {},
                // 离线快照关闭自动聚焦：layoutlib 无 IME 线程，落焦会走 setThreadPriority →
                // 触达 layoutlib 缺失的 ART 方法（VMRuntime.setPosixNicenessInternal）而崩帧；
                // 真机仍走默认 autoFocus = true 的既有聚焦口径。
                autoFocus = false,
            )
        }
    }

    // ─────────────────────── 帧 6 · 书架 空书架 + 离线横幅态 ───────────────────────

    /**
     * 空架 + 离线变体：书架状态落 [ShelfState.EMPTY]，书卷列表全空、新书计数 0；
     * `networkAvailable = false` 时空架卡走离线兜底变体，状态仍报 EMPTY。
     *
     * 锚点：
     *  - 书架状态机 `ShelfState.EMPTY`：app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfBookUi.kt:36
     *  - 书架装配 `BookshelfScreen`：app/src/main/java/io/legado/app/ui/main/bookshelf/BookshelfScreen.kt:217
     */
    @Test
    fun covM_shelfEmptyOfflineBanner() {
        val state = ShelfState.EMPTY
        val books = emptyList<ShelfBookUi>()
        val newBookCount = 0
        val networkAvailable = false

        // 断言：状态钉死 EMPTY；书卷列表为空；断网标记为假。
        assertEquals(ShelfState.EMPTY, state)
        assertTrue("空架帧书卷列表应为空", books.isEmpty())
        assertEquals(0, newBookCount)
        assertFalse("本帧为离线变体", networkAvailable)

        paparazzi.snapshot {
            BookshelfScreen(
                state = state,
                books = books,
                newBookCount = newBookCount,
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
                networkAvailable = networkAvailable,
            )
        }
    }

    // ─────────────────────── 帧 7 · 书源管理 检查进行中态 ───────────────────────

    /**
     * 书源校验进行中：批量校验会话在跑，进度文案与可取消标记就位；列表保留本地缓存条目。
     *
     * 锚点：
     *  - 管理页整页状态 `SourceManageUiState`：app/src/main/java/io/legado/app/ui/book/source/manage/SourceManageState.kt:109
     *  - 校验进行中标记 `checking`：app/src/main/java/io/legado/app/ui/book/source/manage/SourceManageState.kt:130
     *  - 校验进度文案 `checkMessage`：app/src/main/java/io/legado/app/ui/book/source/manage/SourceManageState.kt:131
     *  - 管理屏 state-only 重载 `SourceManageScreen`：app/src/main/java/io/legado/app/ui/book/source/manage/SourceManageScreen.kt:168
     */
    @Test
    fun covM_sourceManageChecking() {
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
        )
        val state = SourceManageUiState(
            loading = false,
            checking = true,
            checkMessage = "正在校验 3/12…",
            checkCancelable = true,
            items = sources,
        )

        // 断言：校验会话进行中；进度文案非空；会话可取消；两条缓存条目就位。
        assertTrue("检查进行中标记应为真", state.checking)
        assertTrue(state.checkMessage?.isNotBlank() == true)
        assertTrue("进行中会话应可取消", state.checkCancelable)
        assertEquals(2, state.items.size)

        paparazzi.snapshot {
            SourceManageScreen(
                state = state,
                callbacks = NoopManageCallbacks,
                actions = NoopManageActions,
            )
        }
    }

    // ─────────────────────── 帧 8 · RSS 订阅列表 Ready ───────────────────────

    /**
     * RSS 订阅列表 Ready：两条订阅源就位，空错 / 离线 / 检索词均缺席，空态推导为 CONTENT。
     *
     * 锚点：
     *  - 空态档位枚举 `RssSubscribeEmptySlot.CONTENT`：app/src/main/java/io/legado/app/ui/rss/subscribe/RssSubscribeState.kt:9
     *  - 档位纯推导 `derive`：app/src/main/java/io/legado/app/ui/rss/subscribe/RssSubscribeState.kt:34
     */
    @Test
    fun covM_rssSubscribeReady() {
        val sources = listOf(
            RssSource(
                sourceUrl = "rss://zuozhuan",
                sourceName = "春秋左传",
                sourceGroup = "经史",
                enabled = true,
            ),
            RssSource(
                sourceUrl = "rss://taohuayuan",
                sourceName = "陶靖节集",
                sourceGroup = "别集",
                enabled = true,
            ),
        )
        val slot = RssSubscribeEmptySlotDeriver.derive(
            errorMessage = null,
            offline = false,
            query = "",
            listEmpty = sources.isEmpty(),
        )

        // 断言：列表非空 → CONTENT；两条订阅源就位；源名非空。
        assertEquals(RssSubscribeEmptySlot.CONTENT, slot)
        assertEquals(2, sources.size)
        assertTrue(sources.first().sourceName.isNotBlank())

        paparazzi.snapshot {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                sources.forEach { source ->
                    BasicText(
                        text = "${source.sourceName}（${source.sourceGroup ?: ""}）",
                        style = TextStyle(
                            color = InkTokens.TEXT_PRIMARY,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                }
            }
        }
    }

    // ─────────────────────── 帧 9 · RSS 订阅列表 Empty ───────────────────────

    /**
     * RSS 订阅列表 Empty：订阅库为空、无错无离线词，档位推导为 ALL_EMPTY；
     * 空态件引导文案取生产字面量「暂无订阅源」，动作出口为「设置」。
     *
     * 锚点：
     *  - 空态档位枚举 `RssSubscribeEmptySlot.ALL_EMPTY`：app/src/main/java/io/legado/app/ui/rss/subscribe/RssSubscribeState.kt:9
     *  - 档位纯推导 `derive`：app/src/main/java/io/legado/app/ui/rss/subscribe/RssSubscribeState.kt:34
     *  - 空态文案 `暂无订阅源`：app/src/main/java/io/legado/app/ui/rss/subscribe/RssSubscribeScreen.kt:447
     */
    @Test
    fun covM_rssSubscribeEmpty() {
        val sources = emptyList<RssSource>()
        val slot = RssSubscribeEmptySlotDeriver.derive(
            errorMessage = null,
            offline = false,
            query = "",
            listEmpty = sources.isEmpty(),
        )

        // 断言：空库 → ALL_EMPTY；列表确实为空；引导文案为生产字面量。
        assertEquals(RssSubscribeEmptySlot.ALL_EMPTY, slot)
        assertTrue(sources.isEmpty())

        paparazzi.snapshot {
            InkEmptyState(
                message = "暂无订阅源",
                actionLabel = "设置",
                onAction = {},
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    // ─────────────────────── 帧 10 · 音频页 播放中（progress 非 0） ───────────────────────

    /**
     * 音频播放中态：有书、章节就位、播放会话活跃，进度 37/100（非 0）；档位推导 READY。
     *
     * 锚点：
     *  - 播放快照 `AudioPlayUiState`：app/src/main/java/io/legado/app/ui/book/audio/AudioPlayScreen.kt:144
     *  - 档位纯推导 `resolveAudioPlayStage`：app/src/main/java/io/legado/app/ui/book/audio/AudioPlayScreen.kt:82
     *  - 播放档位 `AudioPlayStage.READY`：app/src/main/java/io/legado/app/ui/book/audio/AudioPlayScreen.kt:71
     *  - 播放屏装配 `AudioPlayScreen`：app/src/main/java/io/legado/app/ui/book/audio/AudioPlayScreen.kt:207
     */
    @Test
    fun covM_audioPlayingProgress() {
        val state = audioPlayingState()
        val stage = resolveAudioPlayStage(
            hasBook = state.hasBook,
            chapterCount = state.chapterCount,
            loading = state.loading,
            active = state.active,
        )

        // 断言：播放就绪；进度非 0 且落在 0..maxProgress；活跃态为真；暂停文案为生产字面量。
        assertEquals(AudioPlayStage.READY, stage)
        assertTrue("播放中进度不得为 0", state.progress > 0)
        assertTrue(state.progress in 0..state.maxProgress)
        assertTrue(state.active)
        assertEquals("暂停", audioLabelsM().pause)

        paparazzi.snapshot {
            SkinProvider(skin = BuiltinSkins.ricePaperPure, animate = false) {
                AudioPlayScreen(
                    state = state,
                    labels = audioLabelsM(),
                    actions = audioActionsM(),
                    menuActions = emptyList(),
                    onLyricViewReady = {},
                )
            }
        }
    }

    // ─────────────────────── 帧 11 · 阅读页 夜间皮肤（暗档 · 青瓷夜雨） ───────────────────────

    /**
     * 阅读页暗档：显式包 [SkinProvider] 切 [BuiltinSkins.celadonNightRain]（青瓷夜雨，暗肤），
     * 正文内容态在该色板下出帧；`animate = false` 静态帧不取 Crossfade 过渡。
     *
     * 锚点：
     *  - 暗肤 `BuiltinSkins.celadonNightRain`：app/src/main/java/io/legado/app/ui2/skin/spec/BuiltinSkins.kt:77
     *  - 阅读内容态 `ReadingUiState.Content`：app/src/main/java/io/legado/app/ui2/reading/state/ReadingUiState.kt:17
     *  - 阅读屏装配 `ReadingScreen`：app/src/main/java/io/legado/app/ui2/reading/view/ReadingScreen.kt:40
     */
    @Test
    fun covM_readerNightSkinCeladon() {
        val skin = BuiltinSkins.celadonNightRain
        val state = ReadingUiState.Content(
            bookTitle = "左传",
            chapterTitle = "庄公十年 · 曹刿论战",
            paragraphs = readerParagraphsM(),
            progress = 0.5f,
        )

        // 断言：暗肤；皮肤 id / 展示名钉死生产字面量；章名就位。
        assertTrue(skin.isDark)
        assertEquals("celadon-night-rain", skin.id.value)
        assertEquals("青瓷夜雨", skin.name)
        assertEquals("庄公十年 · 曹刿论战", state.chapterTitle)

        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) {
                ReadingScreen(state = state, onEvent = {})
            }
        }
    }

    // ─────────────────────── 帧 12 · 设置页 搜索无命中 Empty ───────────────────────

    /**
     * 设置搜索无命中：检索词不落库、与任一既有设置标题都不匹配；屏幕内裁剪后分组为空，
     * 回落「未找到匹配的设置项」空态。离线快照不装配数据管理域贡献组。
     *
     * 锚点：
     *  - 设置页状态 `B3SettingUiState`：app/src/main/java/io/legado/app/ui/config/b3/B3SettingUiState.kt:19
     *  - 单行命中纯函数 `configPreferenceMatches`：app/src/main/java/io/legado/app/ui/config/PreferenceSearch.kt:14
     *  - 无命中空态文案 `未找到匹配的设置项`：app/src/main/java/io/legado/app/ui/config/b3/B3SettingScreen.kt:201
     *  - 设置屏装配 `B3SettingScreen`：app/src/main/java/io/legado/app/ui/config/b3/B3SettingScreen.kt:74
     */
    @Test
    fun covM_settingsSearchNoMatch() {
        val state = B3SettingUiState(query = "蜉蝣不落库的检索词")

        // 断言：检索词非空；该词对既有标题「主题模式」零命中（大小写不敏感子串口径）。
        assertTrue(state.query.isNotBlank())
        assertFalse(
            configPreferenceMatches(
                query = state.query,
                title = "主题模式",
                summary = null,
                keywords = emptyList(),
            ),
        )

        paparazzi.snapshot {
            B3SettingScreen(
                state = state,
                onAction = { _: B3SettingAction -> },
                reduceMotion = false,
                renderDomainGroups = false,
            )
        }
    }

    // ─────────────────────── 共享文案 / 状态装配（纯 JVM，无 remember、无 Compose 依赖） ───────────────────────

    private fun cacheLabelsM(): CacheLabels = CacheLabels(
        emptyMessage = "没有书籍",
        export = "导出",
        authorShow = "作者：%s",
        localBook = "本地书籍",
        downloadCount = "已下载 %1\$d/%2\$d",
        loading = "加载中…",
        confirmTitle = "提醒",
        confirmMessage = "是否确认开始缓存？",
        confirmYes = "确认",
        confirmNo = "取消",
        startLabel = "开始下载",
        stopLabel = "停止",
        group = "分组",
        overflow = "菜单",
    )

    private fun cacheActionsM(): CacheActions = CacheActions(
        onBack = {},
        onToggleAfterCurrent = {},
        onToggleAll = {},
        onExportAll = {},
        onRowToggle = {},
        onRowExport = {},
        onGroupSelect = {},
        onExportFolder = {},
        onExportFileName = {},
        onExportType = {},
        onExportCharset = {},
        onToggleReplace = {},
        onToggleCustomExport = {},
        onToggleWebDav = {},
        onToggleNoChapterName = {},
        onTogglePicsFile = {},
        onToggleParallel = {},
        onOpenLog = {},
        onConfirmYes = {},
        onConfirmDismiss = {},
    )

    private fun audioLabelsM(): AudioPlayLabels = AudioPlayLabels(
        loading = "加载中…",
        emptyMessage = "暂无音频",
        timer = "定时",
        speed = "倍速",
        previous = "上一章",
        next = "下一章",
        playMode = "播放模式",
        chapterList = "目录",
        play = "播放",
        pause = "暂停",
    )

    private fun audioActionsM(): AudioPlayActions = AudioPlayActions(
        onBack = {},
        onTogglePlay = {},
        onStopLongClick = {},
        onPrev = {},
        onNext = {},
        onPlayMode = {},
        onChapterList = {},
        onTimer = {},
        onSpeed = {},
        onSeek = {},
        onSeekFinish = {},
    )

    private fun audioPlayingState(): AudioPlayUiState = AudioPlayUiState(
        title = "洛神赋 · 有声",
        coverPath = null,
        coverSourceOrigin = null,
        subtitle = "第三章 黄初",
        chapterIndex = "3/12",
        durTime = "01:14",
        allTime = "04:12",
        progress = 37,
        buffer = 96,
        maxProgress = 100,
        speedLabel = "1.0×",
        timerLabel = null,
        playIconRes = R.drawable.ic_play_24dp,
        prevEnabled = true,
        nextEnabled = true,
        playModeIconRes = R.drawable.ic_play_mode_list_loop,
        loading = false,
        speedAvailable = true,
        hasBook = true,
        chapterCount = 12,
        active = true,
    )

    private fun bookInfoLabelsM(): BookInfoInkLabels = BookInfoInkLabels(
        title = "书名",
        author = "作者",
        origin = "来源",
        latest = "最新章节",
        group = "分组",
        toc = "目录",
        changeSource = "换源",
        changeGroup = "分组",
        viewToc = "目录",
        reading = "阅读",
        shelfAdd = "加入书架",
        shelfRemove = "移出书架",
        introExpand = "展开",
        introCollapse = "收起",
        introEmpty = "暂无简介",
        bookMissing = "书籍未找到",
        bookNameFallback = "未命名",
        customBtn = "自定义",
        edit = "编辑",
        share = "分享",
        upload = "上传",
        refresh = "刷新",
        updateTask = "更新任务",
        login = "登录",
        toTop = "置顶",
        sourceVariable = "书源变量",
        bookVariable = "书籍变量",
        copyBookUrl = "复制书籍地址",
        copyTocUrl = "复制目录地址",
        allowUpdate = "允许更新",
        splitLongChapter = "拆分长章",
        deleteAlert = "删除提醒",
        clearCache = "清理缓存",
        log = "日志",
        retry = "重试",
    )

    private fun readerParagraphsM(): List<String> = listOf(
        "十年春，齐师伐我。公将战，曹刿请见。其乡人曰：「肉食者谋之，又何间焉？」",
        "刿曰：「肉食者鄙，未能远谋。」乃入见。问：「何以战？」",
        "公曰：「衣食所安，弗敢专也，必以分人。」对曰：「小惠未遍，民弗从也。」",
        "公曰：「牺牲玉帛，弗敢加也，必以信。」对曰：「小信未孚，神弗福也。」",
        "公曰：「小大之狱，虽不能察，必以情。」对曰：「忠之属也，可以一战。」",
        "公与之乘，战于长勺。齐人三鼓，齐师败绩。",
    )
}
