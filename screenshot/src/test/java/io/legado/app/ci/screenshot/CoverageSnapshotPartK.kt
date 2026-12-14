package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookSourcePart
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
import io.legado.app.ui.book.source.manage.BookSourceSort
import io.legado.app.ui.book.source.manage.ManageSheet
import io.legado.app.ui.book.source.manage.SourceManageActions
import io.legado.app.ui.book.source.manage.SourceManageCallbacks
import io.legado.app.ui.book.source.manage.SourceManageScreen
import io.legado.app.ui.book.source.manage.SourceManageUiState
import io.legado.app.ui.book.source.manage.SourcePreset
import io.legado.app.ui.font.FontItemUi
import io.legado.app.ui.font.FontSelectPanel
import io.legado.app.ui.font.FontSelectState
import io.legado.app.ui.main.bookshelf.BooksealBridge
import io.legado.app.ui.main.bookshelf.BooksealSheet
import io.legado.app.core.host.bookseal.BooksealStage
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.toc.skeleton.TocEmpty
import io.legado.app.ui2.toc.state.ChapterNode
import io.legado.app.ui2.toc.state.TocUiState
import io.legado.app.ui2.toc.state.flatten
import io.legado.app.ui2.toc.view.TocList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 帧覆盖补批 · K 组（目录卷章树 / 离线缓存 / 书情三档 / 音频昼夜双肤 / 藏书印 Sheet /
 * 阅读菜单字体页签 / 书源离线横幅）。
 *
 * 出帧口径与既有 C ~ J 批一致：只灌纯展示模型与空回调，不起 ViewModel / Room / 网络 /
 * 路由 / 平台服务；形参名 / 类型 / 必填逐项对齐主源签名，不猜默认值。
 * 帧文件名由 Paparazzi 按 包名_类名_方法名 生成；方法名统一 `covK_` 前缀，避免与既有帧重名。
 *
 * 断言口径：本模块类路径未装配 compose ui-test，Paparazzi 不暴露渲染树根访问器；每帧断言钉死
 * 该帧上屏内容背后的纯数据派生结果（状态枚举、条目数、章数、皮肤明暗、快照印面），不止于
 * 「不崩溃」。颜色只走被测件自身 token / palette，测试件不内联 hex、不另起主题体系。
 * 所有 `remember*` 只出现在 snapshot lambda 内部；本批测试体不持有任何 Compose 可变状态。
 */
class CoverageSnapshotPartK {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    // ─────────────────────── 帧 1 · 目录页就绪（卷分组 + 当前章高亮） ───────────────────────

    /**
     * 目录页就绪：两卷共五章灌卷/章树；当前章定位到「第二章 延康」，展平后卷头在前、后代紧随。
     *
     * 锚点：
     *  - 就绪态模型 `TocUiState.Ready`：app/src/main/java/io/legado/app/ui2/toc/state/TocUiState.kt:17
     *  - 卷/章节点 `ChapterNode`：app/src/main/java/io/legado/app/ui2/toc/state/ChapterNode.kt:12
     *  - 深度优先展平 `flatten`：app/src/main/java/io/legado/app/ui2/toc/state/ChapterNode.kt:26
     *  - 目录列表件 `TocList`：app/src/main/java/io/legado/app/ui2/toc/view/TocList.kt:27
     */
    @Test
    fun covK_tocScreenReady() {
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
        val ready = TocUiState.Ready(chapters = chapters, current = 2)
        val flat = flatten(chapters)

        // 断言：展平五章；两卷分组；当前章序号 2 且标题为「第二章 延康」。
        assertEquals(5, flat.size)
        assertEquals(2, flat.count { it.isVolume })
        assertEquals(2, ready.current)
        assertEquals("第二章 延康", flat.first { it.index == ready.current }.title)

        paparazzi.snapshot {
            TocList(nodes = chapters, current = ready.current, onPick = {})
        }
    }

    // ─────────────────────── 帧 2 · 目录页空态 ───────────────────────

    /**
     * 目录页空态：未解析出任何章节；空态不可重试，主文案回落「尚无目录」，渲染层给引导文案。
     *
     * 锚点：
     *  - 空态枚举 `TocUiState.Empty`：app/src/main/java/io/legado/app/ui2/toc/state/TocUiState.kt:20
     *  - 主文案派生 `headline`：app/src/main/java/io/legado/app/ui2/toc/state/TocUiState.kt:26
     *  - 可重试派生 `canRetry`：app/src/main/java/io/legado/app/ui2/toc/state/TocUiState.kt:34
     *  - 目录空态件 `TocEmpty`：app/src/main/java/io/legado/app/ui2/toc/skeleton/TocEmpty.kt:28
     */
    @Test
    fun covK_tocScreenEmpty() {
        val empty: TocUiState = TocUiState.Empty

        // 断言：空态主文案为「尚无目录」；空态不允许重试。
        assertEquals("尚无目录", empty.headline())
        assertFalse(empty.canRetry())

        paparazzi.snapshot {
            TocEmpty(reason = "尚无目录", onRetry = {})
        }
    }

    // ─────────────────────── 帧 3 · 缓存页就绪（书目行 + 进度） ───────────────────────

    /**
     * 缓存页就绪：两本在线书就位，首本已缓存 7/12 章；状态机解析为 READY，行进度由导出进度回调派生。
     *
     * 锚点：
     *  - 缓存页快照 `CacheUiState`：app/src/main/java/io/legado/app/ui/book/cache/CacheScreen.kt:120
     *  - 档位纯推导 `resolveCacheStage`：app/src/main/java/io/legado/app/ui/book/cache/CacheScreen.kt:69
     *  - 就绪档位 `CacheStage.READY`：app/src/main/java/io/legado/app/ui/book/cache/CacheScreen.kt:58
     *  - 缓存屏装配 `CacheScreen`：app/src/main/java/io/legado/app/ui/book/cache/CacheScreen.kt:186
     */
    @Test
    fun covK_cacheScreenReady() {
        val books = listOf(
            Book(
                bookUrl = "https://lanting.example/book/lzf",
                name = "洛神赋",
                author = "曹植",
                origin = "https://lanting.example",
                totalChapterNum = 12,
            ),
            Book(
                bookUrl = "https://taoyuan.example/book/lwjx",
                name = "兰亭集序",
                author = "王羲之",
                origin = "https://taoyuan.example",
                totalChapterNum = 8,
            ),
        )
        val cachedChapters = mapOf(
            books.first().bookUrl to HashSet<String>().apply { repeat(7) { add("chapter-$it") } },
        )
        val state = CacheUiState(
            title = "离线缓存",
            subtitle = "全部",
            books = books,
            groups = emptyList(),
            selectedGroupId = 0,
            cacheRunning = false,
            loading = false,
            confirmPending = false,
            revision = 1,
            cacheChapters = cachedChapters,
            exportProgress = { 60 },
        )
        val stage = resolveCacheStage(state.books, state.loading, state.confirmPending)

        // 断言：非空且未在加载 → READY；两本书就位；首本缓存章节数 7。
        assertEquals(CacheStage.READY, stage)
        assertEquals(2, state.books.size)
        assertEquals(7, state.cacheChapters.getValue(books.first().bookUrl).size)

        paparazzi.snapshot {
            CacheScreen(
                state = state,
                labels = cacheLabels(),
                actions = cacheActions(),
                menuActions = emptyList(),
            )
        }
    }

    // ─────────────────────── 帧 4 · 缓存页空态（无缓存档） ───────────────────────

    /**
     * 缓存页空态：书架空档，未在加载、无确认框；状态机解析为 EMPTY，渲染层回落引导文案。
     *
     * 锚点：
     *  - 缓存页快照 `CacheUiState`：app/src/main/java/io/legado/app/ui/book/cache/CacheScreen.kt:120
     *  - 档位纯推导 `resolveCacheStage`：app/src/main/java/io/legado/app/ui/book/cache/CacheScreen.kt:69
     *  - 空档 `CacheStage.EMPTY`：app/src/main/java/io/legado/app/ui/book/cache/CacheScreen.kt:58
     *  - 缓存屏装配 `CacheScreen`：app/src/main/java/io/legado/app/ui/book/cache/CacheScreen.kt:186
     */
    @Test
    fun covK_cacheScreenEmpty() {
        val state = CacheUiState(
            title = "离线缓存",
            subtitle = "全部",
            books = emptyList(),
            groups = emptyList(),
            selectedGroupId = 0,
            cacheRunning = false,
            loading = false,
            confirmPending = false,
            revision = 1,
            cacheChapters = emptyMap(),
        )
        val stage = resolveCacheStage(state.books, state.loading, state.confirmPending)

        // 断言：空表 + 未加载 → EMPTY；书目行表为空。
        assertEquals(CacheStage.EMPTY, stage)
        assertTrue(state.books.isEmpty())

        paparazzi.snapshot {
            CacheScreen(
                state = state,
                labels = cacheLabels(),
                actions = cacheActions(),
                menuActions = emptyList(),
            )
        }
    }

    // ─────────────────────── 帧 5 · 书情页就绪 ───────────────────────

    /**
     * 书情页就绪：封面槽 / 书名 / 作者 / 简介 / 操作条同框；简介存在且可折叠，书在架。
     *
     * 锚点：
     *  - 书情档位枚举 `BookInfoStage`：app/src/main/java/io/legado/app/ui/book/info/BookInfoComposeScreen.kt:36
     *  - 详情快照 `BookInfoInkUi`：app/src/main/java/io/legado/app/ui/book/info/BookInfoInkScreen.kt:66
     *  - 书情装配壳 `BookInfoComposeScreen`：app/src/main/java/io/legado/app/ui/book/info/BookInfoComposeScreen.kt:117
     */
    @Test
    fun covK_bookInfoReady() {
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

        // 断言：就绪档模型书在架、未标缺失；书名 / 作者就位；两个分类标签；简介在场。
        assertFalse(ui.bookMissing)
        assertTrue(ui.inShelf)
        assertTrue(ui.name.isNotBlank())
        assertTrue(ui.author.isNotBlank())
        assertEquals(2, ui.kinds.size)
        assertTrue(ui.introPresent)

        paparazzi.snapshot {
            BookInfoComposeScreen(
                stage = BookInfoStage.Content,
                ui = ui,
                labels = bookInfoLabels(),
                introHost = {},
                errorMessage = "",
                actions = BookInfoActions(),
                onRetry = {},
            )
        }
    }

    // ─────────────────────── 帧 6 · 书情页加载骨架档 ───────────────────────

    /**
     * 书情页加载骨架：数据尚未回灌，壳层出骨架呼吸条，不画空列表；快照挂最小展示模型兜底。
     *
     * 锚点：
     *  - 书情档位枚举 `BookInfoStage.Loading`：app/src/main/java/io/legado/app/ui/book/info/BookInfoComposeScreen.kt:36
     *  - 书情装配壳 `BookInfoComposeScreen`：app/src/main/java/io/legado/app/ui/book/info/BookInfoComposeScreen.kt:117
     *  - 详情快照 `BookInfoInkUi`：app/src/main/java/io/legado/app/ui/book/info/BookInfoInkScreen.kt:66
     */
    @Test
    fun covK_bookInfoLoading() {
        val ui = BookInfoInkUi(
            name = "",
            author = "",
            origin = "",
            lasted = "",
            tocLine = "",
            groupText = "",
            kinds = emptyList(),
            introPresent = false,
            introCanCollapse = false,
            introExpanded = false,
            bookMissing = false,
            inShelf = false,
            isLocal = false,
            isWebFile = false,
            sourceExists = false,
            hasLogin = false,
            canUpdateTask = false,
            isLocalTxt = false,
            hasCustomBtn = false,
            canUpdateChecked = false,
            splitLongChecked = false,
            deleteAlertChecked = false,
            coverBook = null,
        )

        // 断言：加载骨架档模型——书名 / 简介均未回灌，不画内容行。
        assertTrue(ui.name.isEmpty())
        assertFalse(ui.introPresent)

        paparazzi.snapshot {
            BookInfoComposeScreen(
                stage = BookInfoStage.Loading,
                ui = ui,
                labels = bookInfoLabels(),
                introHost = {},
                errorMessage = "",
                actions = BookInfoActions(),
                onRetry = {},
            )
        }
    }

    // ─────────────────────── 帧 7 · 书情页失败可重试档 ───────────────────────

    /**
     * 书情页失败档：携带人读原因，空态件带重试动作；重试文案由 labels 透传，回调空挂。
     *
     * 锚点：
     *  - 书情档位枚举 `BookInfoStage.Error`：app/src/main/java/io/legado/app/ui/book/info/BookInfoComposeScreen.kt:36
     *  - 失败档重试动作标签 `labels.retry`：app/src/main/java/io/legado/app/ui/book/info/BookInfoInkScreen.kt:128
     *  - 书情装配壳 `BookInfoComposeScreen`：app/src/main/java/io/legado/app/ui/book/info/BookInfoComposeScreen.kt:117
     */
    @Test
    fun covK_bookInfoError() {
        val ui = BookInfoInkUi(
            name = "",
            author = "",
            origin = "",
            lasted = "",
            tocLine = "",
            groupText = "",
            kinds = emptyList(),
            introPresent = false,
            introCanCollapse = false,
            introExpanded = false,
            bookMissing = true,
            inShelf = false,
            isLocal = false,
            isWebFile = false,
            sourceExists = false,
            hasLogin = false,
            canUpdateTask = false,
            isLocalTxt = false,
            hasCustomBtn = false,
            canUpdateChecked = false,
            splitLongChecked = false,
            deleteAlertChecked = false,
            coverBook = null,
        )
        val reason = "目录解析失败，请重试"

        // 断言：失败档模型书标缺失；原因文案非空；重试标签就位。
        assertTrue(ui.bookMissing)
        assertTrue(reason.isNotBlank())
        assertTrue(bookInfoLabels().retry.isNotBlank())

        paparazzi.snapshot {
            BookInfoComposeScreen(
                stage = BookInfoStage.Error,
                ui = ui,
                labels = bookInfoLabels(),
                introHost = {},
                errorMessage = reason,
                actions = BookInfoActions(),
                onRetry = {},
            )
        }
    }

    // ─────────────────────── 帧 8 · 音频页夜间皮肤（绢帛墨金） ───────────────────────

    /**
     * 音频页夜间档：silkInkGold 暗肤下顶栏与控制区同框；有书、章节就位、播放中 → READY。
     *
     * 锚点：
     *  - 夜间皮肤 `BuiltinSkins.silkInkGold`：app/src/main/java/io/legado/app/ui2/skin/spec/BuiltinSkins.kt:15
     *  - 播放快照 `AudioPlayUiState`：app/src/main/java/io/legado/app/ui/book/audio/AudioPlayScreen.kt:144
     *  - 档位纯推导 `resolveAudioPlayStage`：app/src/main/java/io/legado/app/ui/book/audio/AudioPlayScreen.kt:82
     *  - 播放屏装配 `AudioPlayScreen`：app/src/main/java/io/legado/app/ui/book/audio/AudioPlayScreen.kt:207
     */
    @Test
    fun covK_audioLateNight() {
        val skin = BuiltinSkins.silkInkGold
        val state = audioReadyState()
        val stage = resolveAudioPlayStage(
            hasBook = state.hasBook,
            chapterCount = state.chapterCount,
            loading = state.loading,
            active = state.active,
        )

        // 断言：暗肤；播放就绪；章节计数 12。
        assertTrue(skin.isDark)
        assertEquals(AudioPlayStage.READY, stage)
        assertEquals(12, state.chapterCount)

        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) {
                AudioPlayScreen(
                    state = state,
                    labels = audioLabels(),
                    actions = audioActions(),
                    menuActions = emptyList(),
                    onLyricViewReady = {},
                )
            }
        }
    }

    // ─────────────────────── 帧 9 · 音频页日间皮肤（宣纸素白） ───────────────────────

    /**
     * 音频页日间档：ricePaperPure 亮肤下顶栏与控制区同框；同一就绪快照，仅皮肤明暗翻转。
     *
     * 锚点：
     *  - 日间皮肤 `BuiltinSkins.ricePaperPure`：app/src/main/java/io/legado/app/ui2/skin/spec/BuiltinSkins.kt:139
     *  - 播放快照 `AudioPlayUiState`：app/src/main/java/io/legado/app/ui/book/audio/AudioPlayScreen.kt:144
     *  - 档位纯推导 `resolveAudioPlayStage`：app/src/main/java/io/legado/app/ui/book/audio/AudioPlayScreen.kt:82
     *  - 播放屏装配 `AudioPlayScreen`：app/src/main/java/io/legado/app/ui/book/audio/AudioPlayScreen.kt:207
     */
    @Test
    fun covK_audioDay() {
        val skin = BuiltinSkins.ricePaperPure
        val state = audioReadyState()
        val stage = resolveAudioPlayStage(
            hasBook = state.hasBook,
            chapterCount = state.chapterCount,
            loading = state.loading,
            active = state.active,
        )

        // 断言：亮肤；播放就绪；进度落在 0..maxProgress 区间。
        assertFalse(skin.isDark)
        assertEquals(AudioPlayStage.READY, stage)
        assertTrue(state.progress in 0..state.maxProgress)

        paparazzi.snapshot {
            SkinProvider(skin = skin, animate = false) {
                AudioPlayScreen(
                    state = state,
                    labels = audioLabels(),
                    actions = audioActions(),
                    menuActions = emptyList(),
                    onLyricViewReady = {},
                )
            }
        }
    }

    // ─────────────────────── 帧 10 · 书架藏书印 Sheet 打开态 ───────────────────────

    /**
     * 藏书印 Sheet 打开态：桥接初始未落印，core 状态机停在 Empty、印面快照为空；Sheet 本体在场展开。
     *
     * 锚点：
     *  - 藏书印接线桥 `BooksealBridge`：app/src/main/java/io/legado/app/ui/main/bookshelf/BooksealBridge.kt:21
     *  - 宿主四态枚举 `BooksealStage`：core/src/main/java/io/legado/app/core/host/bookseal/BooksealModel.kt:70
     *  - 藏书印半屏件 `BooksealSheet`：app/src/main/java/io/legado/app/ui/main/bookshelf/BooksealSheet.kt:46
     */
    @Test
    fun covK_shelfSealSheet() {
        val bridge = BooksealBridge()

        // 断言：初始阶段 Empty；未落印，快照印面为空。
        assertEquals(BooksealStage.Empty, bridge.stage())
        assertTrue(bridge.snapshot().impression == null)

        paparazzi.snapshot {
            BooksealSheet(visible = true, onDismiss = {})
        }
    }

    // ─────────────────────── 帧 11 · 阅读菜单 Font 页签展开态 ───────────────────────

    /**
     * 阅读菜单字体页签展开：内置默认项 + 私有目录字体项同列，默认项选中；选择 / 导入 / 打开目录回调空挂。
     *
     * 锚点：
     *  - 字体条目模型 `FontItemUi`：app/src/main/java/io/legado/app/ui/font/FontSelectPanel.kt:43
     *  - 字体选择快照 `FontSelectState`：app/src/main/java/io/legado/app/ui/font/FontSelectPanel.kt:51
     *  - 字体选择面板 `FontSelectPanel`：app/src/main/java/io/legado/app/ui/font/FontSelectPanel.kt:65
     */
    @Test
    fun covK_readerMenuFontTab() {
        val items = listOf(
            FontItemUi(key = "", name = "系统默认", sourceLabel = "内置", selected = true),
            FontItemUi(key = "serif-song", name = "思源宋体", sourceLabel = "私有目录", selected = false),
        )
        val state = FontSelectState(title = "字体选择", items = items)

        // 断言：两条字体项；首项为内置默认且选中。
        assertEquals(2, state.items.size)
        assertEquals("", state.items.first().key)
        assertTrue(state.items.first().selected)

        paparazzi.snapshot {
            FontSelectPanel(
                state = state,
                onSelect = {},
                onDefault = {},
                onOpenFolder = {},
                onImport = {},
                onDismiss = {},
            )
        }
    }

    // ─────────────────────── 帧 12 · 书源管理离线横幅态 ───────────────────────

    /**
     * 书源管理离线横幅：离线标记 + 已有缓存条目同框，[SourceManageUiState.showOfflineBanner]
     * 推导为真；列表非空才出轻提示条，离线空库仍走整页 OFFLINE 档（本帧不复刻）。
     *
     * 锚点：
     *  - 管理页整页状态 `SourceManageUiState`：app/src/main/java/io/legado/app/ui/book/source/manage/SourceManageState.kt:109
     *  - 离线横幅可见性纯推导 `showOfflineBanner`：SourceManageState.kt:162
     *  - 可见条目表 `items`：SourceManageState.kt:121
     *  - 管理屏 state-only 重载 `SourceManageScreen`：app/src/main/java/io/legado/app/ui/book/source/manage/SourceManageScreen.kt:168
     */
    @Test
    fun covK_sourceManageOfflineBanner() {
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
        val state = SourceManageUiState(loading = false, offline = true, items = sources)

        // 断言：离线 + 列表非空 → 横幅可见；两条缓存条目就位。
        assertTrue("离线且有缓存条目时应出离线横幅", state.showOfflineBanner)
        assertEquals(2, state.items.size)

        paparazzi.snapshot {
            SourceManageScreen(
                state = state,
                callbacks = NoopManageCallbacks,
                actions = NoopManageActions,
            )
        }
    }

    // ─────────────────────── 共享空回调 / 文案装配（纯 JVM，无 remember、无 Compose 依赖） ───────────────────────

    private fun cacheLabels(): CacheLabels = CacheLabels(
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

    private fun cacheActions(): CacheActions = CacheActions(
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

    private fun audioLabels(): AudioPlayLabels = AudioPlayLabels(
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

    private fun audioActions(): AudioPlayActions = AudioPlayActions(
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

    private fun audioReadyState(): AudioPlayUiState = AudioPlayUiState(
        title = "洛神赋 · 有声",
        coverPath = null,
        coverSourceOrigin = null,
        subtitle = "第三章 黄初",
        chapterIndex = "3/12",
        durTime = "03:20",
        allTime = "04:12",
        progress = 80,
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

    private fun bookInfoLabels(): BookInfoInkLabels = BookInfoInkLabels(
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
}

/** 书源管理空回调桩：实现归宿主 Activity，快照帧只空挂，不触平台服务。 */
private object NoopManageCallbacks : SourceManageCallbacks {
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
}

/** 书源管理空动作桩：实现归宿主 Activity，快照帧只空挂。 */
private object NoopManageActions : SourceManageActions {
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
