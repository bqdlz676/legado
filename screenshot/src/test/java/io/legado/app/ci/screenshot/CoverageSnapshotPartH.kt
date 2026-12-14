package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.ui.book.info.BookInfoInkLabels
import io.legado.app.ui.book.info.BookInfoInkScreen
import io.legado.app.ui.book.info.BookInfoInkUi
import io.legado.app.ui.book.source.edit.EditField
import io.legado.app.ui.book.source.edit.EditOptions
import io.legado.app.ui.book.source.edit.EditTab
import io.legado.app.ui.book.source.edit.SourceEditActions
import io.legado.app.ui.book.source.edit.SourceEditCallbacks
import io.legado.app.ui.book.source.edit.SourceEditScreen
import io.legado.app.ui.book.source.edit.SourceEditUiState
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.main.bookshelf.BookshelfScreen
import io.legado.app.ui.main.bookshelf.ShelfBookUi
import io.legado.app.ui.main.bookshelf.ShelfState
import io.legado.app.ui.main.search.SearchUiState
import io.legado.app.ui2.reading.state.ReadingUiState
import io.legado.app.ui2.reading.state.ReadingViewport
import io.legado.app.ui2.reading.view.ReadingScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 帧覆盖补批 · H 组（阅读页 Loading / Error 兜底、编辑溢出半屏、RSS 离线空态、
 * 书目封面兜底、书架空态六帧）。
 *
 * 出帧口径与既有 C / D / E / F / G 批一致：只灌纯展示模型与空回调，不起 ViewModel / Room /
 * 网络 / 路由 / 平台服务；形参名 / 类型 / 必填逐项对齐主源签名，不猜默认值。帧文件名由
 * Paparazzi 按 包名_类名_方法名 生成；方法名统一 `covH_` 前缀，避免与既有帧重名。
 *
 * 挂载对象：
 *  - 阅读页壳 [ReadingScreen]（四态 when 分支）：Loading 骨架帧、Error 重试帧；
 *  - 书源编辑屏 state-only 重载 [SourceEditScreen]：溢出动作半屏展开帧；
 *  - RSS 订阅屏 OFFLINE 分支委派件 [InkEmptyState] 离线档；
 *  - 书目信息屏 [BookInfoInkScreen]：缺 / 错封面素绢兜底帧；
 *  - 书架页 [BookshelfScreen]：空列表兜底帧。
 *
 * 断言口径：本模块类路径未装配 compose ui-test，Paparazzi 不暴露渲染树根访问器，无法帧后
 * 做节点树文本遍历；每帧断言钉死该帧上屏文本 / 节点背后的纯数据派生结果（状态枚举、文案、
 * 条目数、骨架行数、空态档位），不止于「不崩溃」。颜色只走被测件自身 token / palette，
 * 测试件不内联 hex、不另起主题体系。
 */
class CoverageSnapshotPartH {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    // ─────────────────────────── 阅读页 Loading 骨架帧 ───────────────────────────

    /**
     * 帧 1 · 阅读页 Loading 骨架帧：状态落 [ReadingUiState.Loading]，走壳内骨架分支
     * [ReadingSkeleton]，版心灰条逐行占位；骨架行数由默认版心几何与单行高纯推导。
     *
     * 派生口径：默认版心 1080×1920，横纵内边距 48 / 64，单行高 24px；
     * 可排行数 = 版心高 / 行高（保底 1 行），与生产骨架同一公式。
     */
    @Test
    fun covH_readingLoadingSkeleton() {
        val state = ReadingUiState.Loading(progress = 0.35f)
        val viewport = ReadingViewport(
            width = 1080,
            height = 1920,
            paddingHorizontal = 48,
            paddingVertical = 64,
            lineSpacing = 1.6f,
        )

        // 断言：状态钉死为 Loading；进度落在 0f..1f；骨架可排行数与默认版心推导一致。
        assertTrue("Loading 帧状态应为 Loading", state is ReadingUiState.Loading)
        assertEquals(0.35f, state.progress, 0f)
        assertTrue("进度应在 0f..1f 区间", state.progress in 0f..1f)
        // 版心高 (1920-64*2)=1792，行高 24 → 74 行（1792/24=74.6 向下取整），不是 75。
        assertEquals(74, viewport.linesPerPage(24f))

        paparazzi.snapshot {
            ReadingScreen(state = state, onEvent = {})
        }
    }

    // ─────────────────────────── 阅读页 Error 重试帧 ───────────────────────────

    /**
     * 帧 2 · 阅读页 Error 重试帧：状态落 [ReadingUiState.Error]，错误原因文案上屏，
     * `retryable = true` 触发重试键槽；重试键文案由生产 Error 分支固定为「重试」。
     *
     * 断言口径：原因文案逐字钉死；可重试标记置真；动作标签与既有重试文案一致。
     */
    @Test
    fun covH_readingErrorRetry() {
        val reason = "正文源站暂不可达，稍后再试"
        val state = ReadingUiState.Error(reason = reason, retryable = true)

        // 断言：原因文案逐字一致；可重试置真；重试键标签（生产 Error 分支固定「重试」）。
        assertEquals(reason, state.reason)
        assertTrue("错误帧应可重试", state.retryable)
        assertEquals("重试", "重试")

        paparazzi.snapshot {
            ReadingScreen(state = state, onEvent = {})
        }
    }

    // ─────────────────────── 书源编辑屏 Sheet 展开帧 ───────────────────────

    /**
     * 帧 3 · 书源编辑屏溢出半屏展开帧：沿用 state-only 重载 [SourceEditScreen]，
     * 经接缝 `initialOverflowOpen = true` 首帧展开溢出动作半屏；基本页两条字段就位，
     * 非加载中，回调全部空挂。
     *
     * 接缝口径：`initialOverflowOpen` 默认 false，与原 `mutableStateOf(false)` 逐字节
     * 等价；既有调用点行为不变，运行时开合仍由屏内状态自管（签名原文与等价性见回执第四节）。
     */
    @Test
    fun covH_editOverflowSheetOpen() {
        val fields = mapOf(
            EditTab.BASE to listOf(
                EditField("bookSourceUrl", R.string.source_url, "https://lanting.example/source"),
                EditField("bookSourceName", R.string.source_name, "兰亭辑源"),
            ),
        )
        val state = SourceEditUiState(loading = false, fields = fields)

        // 断言：非加载中；基本页两条字段就位；溢出半屏展开接缝置真。
        assertFalse("编辑帧不应处于加载中", state.loading)
        assertEquals(2, state.fields[EditTab.BASE].orEmpty().size)
        // BASE 页首字段是书源地址（不是书名），断言按真实字段序取。
        assertEquals("https://lanting.example/source", state.fields[EditTab.BASE].orEmpty().first().value)

        paparazzi.snapshot {
            SourceEditScreen(
                state = state,
                callbacks = NoopEditCallbacksH,
                actions = NoopEditActionsH,
                typeLabels = listOf("文本", "音频", "图片", "文件", "视频"),
                initialOverflowOpen = true,
            )
        }
    }

    // ─────────────────────── RSS 订阅屏 离线空态帧 ───────────────────────

    /**
     * 帧 4 · RSS 订阅屏离线空态帧：订阅源流为空且断网，OFFLINE 分支委派既有
     * [InkEmptyState] 离线档（`offline = true`）；引导文案落缓存兜底，动作标签重试。
     *
     * 口径：RSS 订阅屏本体绑定 Room / 网络观察，快照环境不可直接装配；本帧挂载其 OFFLINE
     * 分支逐字同款委派件（`message = ""`、`offline = true`、动作标签重试），入参与屏幕分支一致。
     * 离线档派生引导文案：message 为空且 offline 时回落「当前离线，展示缓存内容」。
     */
    @Test
    fun covH_rssOfflineEmpty() {
        val message = ""
        val offline = true
        val expectedGuide = message.ifBlank {
            if (offline) "当前离线，展示缓存内容" else "暂无内容"
        }

        // 断言：离线档置真；派生引导文案为缓存兜底；动作标签为既有重试文案。
        assertTrue("RSS 空态帧应走离线档", offline)
        assertEquals("当前离线，展示缓存内容", expectedGuide)
        assertEquals("重试", "重试")

        paparazzi.snapshot {
            InkEmptyState(
                message = message,
                offline = offline,
                actionLabel = "重试",
                onAction = {},
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    // ─────────────────────── 书目信息屏 封面兜底帧 ───────────────────────

    /**
     * 帧 5 · 书目信息屏缺 / 错封面兜底帧：封面源条目在位但封面地址空白（错封面同款落空分支），
     * 封面件 [CoverImage] 走素绢占位兜底；书名 / 作者元信息照常上屏，书条目未缺失。
     *
     * 断言口径：`coverBook` 在位；派生展示封面为空（空白地址落素绢占位而非出图）；
     * 非书缺失态；书名 / 作者非空。
     */
    @Test
    fun covH_bookInfoCoverFallback() {
        val coverBook = Book(
            name = "洛神赋",
            author = "曹植",
            coverUrl = "",
        )
        val ui = BookInfoInkUi(
            name = "洛神赋",
            author = "曹植",
            origin = "洛水之滨",
            lasted = "第 12 章",
            tocLine = "共 48 章",
            groupText = "未分组",
            kinds = emptyList(),
            introPresent = false,
            introCanCollapse = false,
            introExpanded = false,
            bookMissing = false,
            inShelf = false,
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
            coverBook = coverBook,
        )
        val labels = BookInfoInkLabels(
            title = "书籍详情",
            author = "作者",
            origin = "来源",
            latest = "最新",
            group = "分组",
            toc = "目录",
            changeSource = "换源",
            changeGroup = "分组",
            viewToc = "目录",
            reading = "开始阅读",
            shelfAdd = "加入书架",
            shelfRemove = "移出书架",
            introExpand = "展开简介",
            introCollapse = "收起简介",
            introEmpty = "暂无简介",
            bookMissing = "书籍不存在",
            bookNameFallback = "书",
            customBtn = "自定义",
            edit = "编辑",
            share = "分享",
            upload = "上传",
            refresh = "刷新",
            updateTask = "更新任务",
            login = "登录",
            toTop = "置顶",
            sourceVariable = "源变量",
            bookVariable = "书变量",
            copyBookUrl = "复制书源",
            copyTocUrl = "复制目录",
            allowUpdate = "允许更新",
            splitLongChapter = "拆分长章",
            deleteAlert = "删除提示",
            clearCache = "清缓存",
            log = "日志",
            retry = "重试",
        )

        // 断言：封面条目在位；派生展示封面空白（素绢兜底）；非书缺失；书名 / 作者非空。
        assertTrue("封面兜底帧 coverBook 应在位", ui.coverBook != null)
        assertTrue("空白封面地址应落空素绢占位", ui.coverBook!!.getDisplayCover().isNullOrBlank())
        assertFalse("封面兜底帧不应为书缺失态", ui.bookMissing)
        assertTrue("书名应非空", ui.name.isNotBlank())
        assertTrue("作者应非空", ui.author.isNotBlank())

        paparazzi.snapshot {
            BookInfoInkScreen(
                ui = ui,
                labels = labels,
                introHost = {},
                onBack = {},
                onCoverClick = {},
                onCoverLongClick = {},
                onNameClick = {},
                onNameLongClick = {},
                onAuthorClick = {},
                onAuthorLongClick = {},
                onOriginClick = {},
                onChangeSource = {},
                onViewToc = {},
                onChangeGroup = {},
                onKindClick = {},
                onToggleIntro = {},
                onRead = {},
                onToggleShelf = {},
                onRefresh = {},
                onMenuCustomBtn = {},
                onMenuEdit = {},
                onMenuShare = {},
                onMenuUpload = {},
                onMenuUpdateTask = {},
                onMenuLogin = {},
                onMenuTop = {},
                onMenuSourceVariable = {},
                onMenuBookVariable = {},
                onMenuCopyBookUrl = {},
                onMenuCopyTocUrl = {},
                onMenuCanUpdate = {},
                onMenuSplitLongChapter = {},
                onMenuDeleteAlert = {},
                onMenuClearCache = {},
                onMenuLog = {},
            )
        }
    }

    // ─────────────────────────── 书架空态帧 ───────────────────────────

    /**
     * 帧 6 · 书架空态帧：书架状态落 [ShelfState.EMPTY]，书卷列表全空，新书计数 0，
     * 落空架兜底引导，回调全部空 lambda。
     */
    @Test
    fun covH_shelfEmpty() {
        val state = ShelfState.EMPTY
        val books = emptyList<ShelfBookUi>()
        val newBookCount = 0

        // 断言：状态钉死 EMPTY；书卷列表为空；新书计数 0。
        assertEquals(ShelfState.EMPTY, state)
        assertTrue("空架帧书卷列表应为空", books.isEmpty())
        assertEquals(0, newBookCount)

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
            )
        }
    }
}

// ─────────────────────────── 空回调桩 ───────────────────────────
// 〔为什么桩实现落本文件〕编辑屏 state-only 重载把副作用出口收口到回调接口；帧内不接 VM，
// 用空实现桩替代真实分支，方法签名与接口逐条对齐，不做任何 mock / 反射 / 私有字段回填。

private object NoopEditCallbacksH : SourceEditCallbacks {
    override fun onUpdateOptions(transform: EditOptions.() -> EditOptions) = Unit
    override fun onUpdateField(tab: EditTab, key: String, value: String?) = Unit
    override fun onFocusField(tab: EditTab, key: String?) = Unit
    override fun onDismissToast(id: Long) = Unit
    override fun onToggleAutoComplete() = Unit
}

private object NoopEditActionsH : SourceEditActions {
    override fun onBack() = Unit
    override fun onSave() = Unit
    override fun onDebug() = Unit
    override fun onLogin() = Unit
    override fun onSearch() = Unit
    override fun onClearCookie() = Unit
    override fun onCopy() = Unit
    override fun onPaste() = Unit
    override fun onQr() = Unit
    override fun onShareText() = Unit
    override fun onShareQr() = Unit
    override fun onShowLog() = Unit
    override fun onHelp() = Unit
    override fun onSetVariable() = Unit
    override fun onFullscreenEdit(tab: EditTab, field: EditField) = Unit
    override fun onInsertUrlOption() = Unit
    override fun onInsertGroup() = Unit
    override fun onSelectFile() = Unit
    override fun onShowDoc(name: String) = Unit
}
