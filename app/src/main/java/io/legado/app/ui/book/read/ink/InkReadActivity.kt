package io.legado.app.ui.book.read.ink

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.lifecycleScope
import io.legado.app.constant.EventBus
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookHighlight
import io.legado.app.data.entities.BookProgress
import io.legado.app.data.entities.BookSource
import io.legado.app.help.IntentData
import io.legado.app.help.book.isAudio
import io.legado.app.help.bubble.BubbleResolver
import io.legado.app.help.bubble.NotebookStore
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.core.compute.card.ShareCardBackground
import io.legado.app.ui.book.read.sharecard.ShareCardBatchOptions
import io.legado.app.ui.book.read.sharecard.ShareCardExcerptPickerSheet
import io.legado.app.ui.book.read.sharecard.ShareCardExporter
import io.legado.app.ui.book.read.sharecard.ShareCardFlow
import io.legado.app.ui.book.read.sharecard.ShareCardInput
import io.legado.app.ui.book.read.sharecard.ShareCardPreviewSheet
import io.legado.app.ui.book.read.sharecard.ShareWatermarkConfig
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.book.changesource.ChangeBookSourceDialog
import io.legado.app.ui.book.read.ReadBookViewModel
import io.legado.app.ui.book.read.TypographyPanelSheet
import io.legado.app.ui.book.read.config.ReadAloudActions
import io.legado.app.ui.book.read.config.ReadAloudLabels
import io.legado.app.ui.book.read.config.ReadAloudPanel
import io.legado.app.ui.book.read.config.ReadAloudState
import io.legado.app.ui.book.read.config.SpeakEngineDialog
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.book.read.headerfooter.HeaderFooterPanelSheet
import io.legado.app.ui.book.read.headerfooter.HeaderFooterPanelState
import io.legado.app.ui.book.read.page.ContentTextView
import io.legado.app.ui.book.search.SourceCompareSheetDialog
import io.legado.app.ui.book.read.page.ReaderDetailRequest
import io.legado.app.ui.book.read.page.delegate.PageDelegate
import io.legado.app.ui.book.read.page.provider.TextPageFactory
import io.legado.app.ui.book.searchContent.SearchContentActivity
import io.legado.app.ui.book.searchContent.SearchResult
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.dict.DictDialog
import io.legado.app.ui.main.PaintActivity
import io.legado.app.ui.widget.DialogHosts
import io.legado.app.ui.widget.NoopReaderPanelHost
import io.legado.app.ui.widget.ReaderPanelHost
import io.legado.app.ui.widget.dialog.SleepTimerDialog
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.eventObservable
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.sendToClip
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import io.legado.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 落文 · 竖排阅读壳宿主（U5-A 灵魂闭环入口）。
 *
 * 职责：把 Legado 既有「书 / 章 / 正文」加载管线（[ReadBook] + [ReadBookViewModel]）
 * 接到 Compose 阅读壳 [InkReaderBook] 上——本类只做状态搬运与导航接线，
 * 不复制排版 / 解析逻辑；竖排分页、气泡解析分别由 vertical / bubble 冻结引擎完成。
 *
 * 闭环：书架 / 详情页带 bookUrl 进入本页 → ViewModel 初始化书章 →
 * [ReadBook.CallBack] 回填章节正文 → [InkReaderBook] 竖排渲染 →
 * 点字出气泡 → 动作经 [InkActionDispatcher] 分发地图 / 人物 / 纪年 / 关系页。
 *
 * 性能（切片-08）：前后相邻章由 ReadBook 预载，翻章即取已就绪邻章，翻章 0 白屏。
 *
 * 兜底：章节尚未加载完成时正文为空串，壳与引擎按空页兜底，不出空白态、不崩；
 * 正文加载完成后回调刷新，状态自动回填。
 *
 * 视觉口径（换肤收口）：本类是宿主接线件，不自绘 Compose 根容器 / 顶栏 / 三态纸面；
 * 阅读壳视觉由 [InkReaderBook] → [InkReaderShell] 承接，各半屏 Sheet 归自身件收口。
 * 本单不在 Activity 层落硬编码色值 / 裸 dp；旧 AlertDialog 提示框沿用既有 lib.dialogs
 * 通道，随后续对话框换肤批次另行收口。
 */
class InkReadActivity : AppCompatActivity(), ContentTextView.CallBack, ChangeBookSourceDialog.CallBack,
    SleepTimerDialog.CallBack {

    private val viewModel: ReadBookViewModel by viewModels()

    /**
     * 阅读控制器提升为 Activity 字段：硬件键 / 媒体键翻页通道在 Composable 之外也要能拿到，
     * 故不再由 remember 在组合内创建，改在 onCreate 实例化后传入 [InkReaderBook]。
     */
    private lateinit var controller: InkReadController

    /**
     * 云端进度领先确认对话框（对照旧壳 `ReadBookActivity.syncDialog`）。
     * 同一冲突二次弹起前先收旧框；宿主销毁时一并 dismiss，避免对话框持有已销毁宿主。
     */
    private var syncDialog: AlertDialog? = null

    /** 已提示过缺包的书籍 bookUrl；同一本书只提示一次，换书后按新 bookUrl 重新判定。 */
    private var hintedBookUrl: String? = null

    /**
     * 内容编辑面板状态与数据桥（B31 承接件第 1 件）。
     * 菜单通道 [onMenu] 打开本面板；草稿 / 搜索 / 离场确认状态在 [contentEditState]，
     * 磁盘 / 书源读写收口在 [contentEditStore]，本 Activity 只做状态搬运与回调接线。
     */
    private val contentEditState = InkContentEditState()
    private val contentEditStore = InkContentEditStore()

    /**
     * 半屏面板互斥协调位（X4 接线，X106 扩排版位）：正文样式面板在场真值在 [panelMutex.styleVisible]、
     * 排版面板在 [panelMutex.typoVisible]，与内容编辑面板 [contentEditState.visible] 三者不得同时为真。
     * 编辑面板开合 / 草稿真值仍归 [contentEditState]，本件只持样式 / 排版两侧协调位，不复制编辑状态。
     */
    private val panelMutex = InkPanelMutexState()

    /**
     * 页眉 / 页脚面板在场协调位（X113）：开合 1 bit 独立持有，不回改 [panelMutex] 既有三向互斥层；
     * 打开本面板前先收口编辑 / 样式 / 排版面板，不同屏叠加。
     */
    private val headerFooterState = HeaderFooterPanelState()

    /** 进程重建后是否已带草稿恢复；带草稿则跳过二次磁盘加载，避免覆盖未保存改动。 */
    private var editRestoredWithDraft = false

    /** 目录章节行是否已回灌壳内目录面板；只回灌一次，换书由 loadChapterList 回调再置位。 */
    private var tocChaptersLoaded = false

    /**
     * 点字详情半屏宿主接线件（B1；Q-832 抽出同目录 [ReaderSheetHost]）：覆盖层挂载 /
     * 开合闸 / 只读快照收口在该件内；状态持有者纯层不持 Activity，摘层收口见 [ReaderSheetHost.release]。
     */
    private val readerSheetHost = ReaderSheetHost(this)

    /**
     * X54 书摘卡半屏预览挂接位：预览半屏先出真实渲染位图（开关 / 档位 / 署名可改并即时回帧），
     * 用户在预览内确认后再走 [ShareCardFlow] 导出；入参与开合状态由 Activity 持有，预览件纯展示。
     */
    private var previewCardInput: ShareCardInput? = null
    private var previewCardVisible by mutableStateOf(false)

    /**
     * X89 多选摘录清单半屏在场位：条目来自真实划线 / 书签 DAO（清单半屏内 IO 读取），
     * 确认后走 [ShareCardFlow.exportBatch] 批量导出；本 Activity 只持有开合位与回执收口。
     */
    private var excerptPickerVisible by mutableStateOf(false)

    /**
     * 朗读设置半屏在场位（B 系 service 链：[ReadAloud] / [BaseReadAloudService]）。
     * 不接 X74 独立引擎桥件，不在新壳并存第二套 TTS 运行时；
     * 面板快照由宿主从服务真值 / 既有偏好映射，面板件不持 Context / VM / SP / DAO。
     */
    private var aloudPanelVisible by mutableStateOf(false)

    /** 朗读面板快照：打开时从 service 链真值回灌；动作落点回写后同步刷新本地镜像。 */
    private var aloudPlaying by mutableStateOf(!BaseReadAloudService.pause)
    private var aloudEngineName by mutableStateOf("")
    private var aloudTimerMinutes by mutableStateOf(0)
    private var aloudChapterToStop by mutableStateOf(BaseReadAloudService.chapterToStop)
    private var aloudTimeMinute by mutableStateOf(BaseReadAloudService.timeMinute)
    private var aloudSpeechRate by mutableStateOf(AppConfig.ttsSpeechRate)
    private var aloudFollowSystem by mutableStateOf(AppConfig.ttsFlowSys)

    /**
     * 底部面板计数注入点（承接旧阅读面面板栈计数语义）：备忘录等底部面板挂载 / 卸载
     * 时经 [DialogHosts.reader] 回调到本计数器；仅维护计数，不改变既有面板可见性行为。
     * Activity 销毁时回落到 [NoopReaderPanelHost]，避免全局单例持有已销毁宿主。
     */
    private var panelDialog = 0
    private val readerPanelHost = object : ReaderPanelHost {
        override fun onPanelAttached(activity: Context?) {
            panelDialog++
        }

        override fun onPanelDetached(activity: Context?) {
            if (panelDialog > 0) panelDialog--
        }
    }

    /**
     * MEDIA_BUTTON 广播接收器（交接清单 #11 遗留：新壳此前未订阅媒体键）。
     * 耳机线控 / 蓝牙遥控的上一曲 / 下一曲在此翻页，播放暂停键交朗读切换；
     * 键码 → 命令的纯解析规则在 [InkPageKeys]，本接收器只取 KeyEvent 转发。
     */
    private val mediaButtonReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_MEDIA_BUTTON) return
            @Suppress("DEPRECATION")
            val event = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return
            controller.handleMediaKey(event.keyCode)
        }
    }

    // ── 书 / 章状态真值唯一在 ReadBook（R5，B4-06）；本 Activity 不再存第二份镜像 ──

    private val tocLauncher = registerForActivityResult(TocActivityResult()) { result ->
        result ?: return@registerForActivityResult
        val index = result[0] as Int
        val chapterPos = result[1] as Int
        val highlightLayoutTitleLength = (result.getOrNull(5) as? Int)?.takeIf { it >= 0 }
        val highlightAnchorText = result.getOrNull(6) as? String
        val pdfPageIndex = (result.getOrNull(7) as? Int)?.takeIf { it >= 0 }
        viewModel.openChapter(
            index = index,
            durChapterPos = chapterPos,
            highlightLayoutTitleLength = highlightLayoutTitleLength,
            highlightAnchorText = highlightAnchorText,
            pdfPageIndex = pdfPageIndex,
        )
    }

    /**
     * 全书搜索启动器（对照旧壳 `searchContentActivity`）：复用外部 `SearchContentActivity`，
     * 回传命中清单经 [BookSearchHit] 映射交控制器壳内状态；本 Activity 只做结果搬运，
     * 不复制检索算法。
     */
    private val bookSearchLauncher =
        registerForActivityResult(StartActivityContract(SearchContentActivity::class.java)) { result ->
            val intent = result.data ?: return@registerForActivityResult
            val key = intent.getLongExtra("key", System.currentTimeMillis())
            val current = IntentData.get<SearchResult>("searchResult$key")
            val list = IntentData.get<List<SearchResult>>("searchResultList$key")
            if (current != null && list != null && ::controller.isInitialized) {
                controller.applyBookSearchResults(current.query, list.map { it.toBookSearchHit() })
            }
        }

    /**
     * ReadBook 全局回调适配：章节内容就绪 / 翻页 / 书变更 / 单页排版完成 / 章节列表重载 /
     * 云端进度冲突 / 选中态清理等模型信号均按旧壳同口径回源壳内状态；旧菜单条、旧分页
     * delegate 等竖排壳无对应物的部分，落到回源重排或留待后续批次，不在此复制旧 UI 态。
     */
    private val readCallback = object : ReadBook.CallBack {
        override fun upMenuView() {
            // 同口径对照 ReadBookActivity:1911-1917：旧侧重排菜单与章标题；竖排壳菜单 / 标题
            // 由 Compose 自 ReadBook 状态派生，回源刷新章锚即可，不另存菜单镜像。
            refreshFromReadBook()
        }

        override fun loadChapterList(book: Book) {
            // 同口径对照 ReadBookActivity:1919-1922：章节列表重载交 ViewModel；旧侧
            // ReadBook.upMsg 的菜单提示条在竖排壳无观察物，本侧不复制该菜单态。
            tocChaptersLoaded = false
            viewModel.loadChapterList(book)
        }

        override fun upContent(
            relativePosition: Int,
            resetPageOffset: Boolean,
            readPositionVersion: Long?,
            success: (() -> Unit)?,
        ) {
            refreshFromReadBook()
            success?.invoke()
        }

        override suspend fun upContentAwait(
            relativePosition: Int,
            resetPageOffset: Boolean,
            readPositionVersion: Long?,
            success: (() -> Unit)?,
        ) {
            refreshFromReadBook()
            success?.invoke()
        }

        override fun pageChanged() {
            refreshFromReadBook()
        }

        override fun contentLoadFinish() {
            refreshFromReadBook()
        }

        override fun upPageAnim(upRecorder: Boolean) {
            // 同口径对照 ReadBookActivity:1995-2000：旧侧按翻页动画偏好重绑 PageDelegate；
            // 竖排壳翻页动画由 VerticalPageView 固定，无 delegate 切换物，本回调落到回源重排。
            refreshFromReadBook()
        }

        override fun notifyBookChanged() {
            refreshFromReadBook()
        }

        override fun sureNewProgress(progress: BookProgress) {
            // 同口径对照 ReadBookActivity:3478-3488：云端进度领先当前时先问用户，确认后
            // 脱朗读跟随并回写进度；拒绝则留在本地进度，不静默采用云端进度。
            syncDialog?.dismiss()
            syncDialog = alert(R.string.get_book_progress) {
                setMessage(R.string.cloud_progress_exceeds_current)
                okButton {
                    ReadAloud.detachReadAloudFollow()
                    ReadBook.setProgress(progress)
                }
                noButton()
            }
        }

        override fun cancelSelect() {
            // 同口径对照 ReadBookActivity:2009-2013：内容更新前清掉瞬时选中 / 锚定态；
            // 竖排壳文本选区尚未接入（归 B4-08~B4-10 剥桩），先清气泡锚点，不留残留高亮。
            if (::controller.isInitialized) controller.dismissBubble()
        }

        override fun onLayoutPageCompleted(index: Int, page: io.legado.app.ui.book.read.page.entities.TextPage) {
            // 同口径对照 ReadBookActivity:3127-3130：单页排版完成后回源进度；旧侧走
            // readView.onLayoutPageCompleted + 进度节流，竖排壳只重算派生进度，不按页重排。
            if (::controller.isInitialized) controller.refreshProgress()
        }

        override fun onLayoutCompleted() {
            refreshFromReadBook()
        }
    }

    // ── 换源半屏宿主回调（ChangeBookSourceDialog.CallBack） ──────────────────────
    // 半屏点选落库仍走既有 ChangeBookSourceViewModel.changeSource 链路；本宿主只承接
    // apply 回调交回阅读 ViewModel，不另立落库回路、不直连 DAO / 网络。

    override val oldBook: Book?
        get() = ReadBook.book

    override fun changeTo(
        source: BookSource,
        book: Book,
        toc: List<BookChapter>,
        onSuccess: () -> Unit,
    ) {
        // 非有声走既有阅读 ViewModel 换源链：migrateTo 保留 durChapterPos 字符锚点并按新目录
        // 映射章序，resetData / loadContent 在锚点章正文上重排，不回章首；有声分支本宿主不承接。
        if (!book.isAudio) {
            viewModel.changeTo(book, toc, onSuccess)
        }
    }

    // ── 定时选择对话框回调（SleepTimerDialog.CallBack） ──────────────────────────
    // 分钟 / 章节定时落点直调既有 [ReadAloud] 接口；面板本地镜像同步刷新，标签回显一致。

    override fun onSleepTimerMinute(minute: Int) {
        aloudTimeMinute = minute
        aloudChapterToStop = 0
        ReadAloud.setTimer(this, minute)
    }

    override fun onSleepTimerChapter(count: Int) {
        aloudChapterToStop = count
        ReadAloud.setChapterStop(this, count)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 宋体注入：先探 assets/fonts/ 内置子集，缺失则回退系统 serif（子集待 U9 收口）。
        InkFonts.ensureSerifLoaded(applicationContext)

        // 预热字典 / 纪年 / 人物 / 地名 Provider，避免首点气泡冷启动卡顿。
        runCatching { BubbleResolver.preload(this) }

        ReadBook.register(readCallback)
        viewModel.initData(intent)
        refreshFromReadBook()

        // 出场持久化回填（Q-763）：私有目录行式文本，IO 收后台线程；文件缺失 / 坏行静默兜底。
        lifecycleScope.launch(Dispatchers.IO) {
            AppearanceStore.restore(applicationContext)
        }

        // 进程重建恢复编辑面板草稿：带草稿直接沿用；无草稿（加载中被重建）回磁盘重载兜底。
        val editRestored = contentEditState.restoreFromBundle(savedInstanceState, STATE_EDIT_PANEL)
        editRestoredWithDraft = editRestored && contentEditState.content.isNotEmpty()
        if (editRestored && !editRestoredWithDraft) reloadContentEdit()

        // 控制器在组合外实例化，供 onKeyDown / 媒体键通道直接调用；朗读切换回调接服务起停。
        controller = InkReadController(this)
        controller.onReadAloudToggle = {
            if (BaseReadAloudService.isRun) ReadAloud.pause(this) else ReadAloud.play(this)
        }

        // 点字详情半屏覆盖层挂独立 ComposeView：InkHalfSheet 以 dialog 模式起独立窗口，
        // 宿主阅读页不被重排 / 重算 layout（切片-11 §5.4）；幂等只挂一次。
        readerSheetHost.attachReaderSheetOverlay()

        // 底部面板计数注入：本宿主承接备忘录等底部面板的挂载 / 卸载计数回调。
        DialogHosts.reader = readerPanelHost

        // 旋转 / 配置变更重建恢复（Q-838，方案 A）：从 savedInstanceState 回灌在场请求；
        // 换书 / 字段损坏 / 离场段残留三类静默不恢复，不叠层、不播入场动画。
        readerSheetHost.restoreStateFromBundle(savedInstanceState)

        // 返回键 / 系统手势返回统一出口：层级裁决全部在 controller.handleBack()，
        // 与手势路由 GestureRouter.onBack 走同一函数；Activity 只按裁决结果做副作用
        // （暂停提示 / 退出回书架），不在此复制气泡 / 朗读 / 偏好判定。
        onBackPressedDispatcher.addCallback(this) {
            when (controller.handleBack()) {
                InkBackResult.BubbleDismissed -> Unit
                InkBackResult.ReadAloudPaused -> toastOnUi(R.string.read_aloud_pause)
                InkBackResult.ReturnKeyLocked -> Unit
                InkBackResult.ExitToShelf -> finish()
            }
        }

        // MEDIA_BUTTON 总线订阅（对齐旧 ReadBookActivity 的 observeEvent(MEDIA_BUTTON)）：
        // true = 起朗读；false = 按当前暂停态反切。观察者随 Activity 生命周期自动注销。
        eventObservable<Boolean>(EventBus.MEDIA_BUTTON).observe(this, Observer { playing ->
            if (playing) {
                ReadAloud.play(this)
            } else {
                ReadBook.readAloud(!BaseReadAloudService.pause)
            }
        })

        // 朗读态总线同步：服务起 / 停 / 暂停事件回贴面板播放态快照，避免面板在场时按钮三态与
        // service 真值背离（口径同 legacy ReadAloudDialog 对 ALOUD_STATE 的订阅）。
        eventObservable<Int>(EventBus.ALOUD_STATE).observe(this, Observer {
            aloudPlaying = !BaseReadAloudService.pause
        })

        // 定时总线订阅（口径同 legacy ReadAloudDialog.observeLiveBus 的 READ_ALOUD_DS /
        // READ_ALOUD_CHAPTER_STOP）：服务侧分钟 / 章节停变更后回贴面板定时镜像，避免定时标签
        // 滞后到下次重开面板才回灌；观察者随 Activity 生命周期自动注销。
        eventObservable<Int>(EventBus.READ_ALOUD_DS).observe(this, Observer {
            aloudTimeMinute = it
            aloudChapterToStop = 0
            aloudTimerMinutes = it
        })
        eventObservable<Int>(EventBus.READ_ALOUD_CHAPTER_STOP).observe(this, Observer {
            if (it > 0) {
                aloudChapterToStop = it
                aloudTimerMinutes = 0
            }
        })

        setContent {
            // 兜底入口真实接线：web → 浏览器网页搜索当前气泡词条；notebook → 生字本本地落库并回执。
            val fallbackHandler: (String) -> Unit = fallbackHandler@{ kind ->
                val token = controller.bubbleContent?.token?.trim().orEmpty()
                if (token.isEmpty()) return@fallbackHandler
                when (kind) {
                    "web" -> runCatching {
                        val url = "https://www.baidu.com/s?wd=" + Uri.encode(token)
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                    "notebook" -> {
                        val ok = NotebookStore.add(
                            context = this@InkReadActivity,
                            token = token,
                            bookName = ReadBook.book?.name.orEmpty(),
                            chapterTitle = ReadBook.curTextChapter?.title.orEmpty(),
                        )
                        Toast.makeText(
                            this@InkReadActivity,
                            if (ok) "已加入生字本" else "生字本已有该条",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }

            // 词典待查词：弹外部 DictDialog（D 类范围外复用），回执后清待查位。
            LaunchedEffect(controller.pendingDictWord) {
                val word = controller.pendingDictWord ?: return@LaunchedEffect
                showDialogFragment(DictDialog(word))
                controller.clearPendingDictWord()
            }
            // 全书搜索待发词：拉起外部 SearchContentActivity，回执后清待发位。
            LaunchedEffect(controller.pendingBookSearchQuery) {
                val query = controller.pendingBookSearchQuery ?: return@LaunchedEffect
                openBookSearch(query)
                controller.clearPendingBookSearchQuery()
            }

            // D20 阅读设置半屏显隐；底栏「菜单」通道先开汇总面板，正文编辑作为面板内次级入口保留。
            var optionsVisible by remember { mutableStateOf(false) }

            // X4：「更多」轻菜单在场位在同包桥接件 [InkReaderMenuBridge]（壳长按手势写入，本层组合
            // 读取）。菜单与 D20 汇总面板互不同屏：菜单抬起即收汇总面板，汇总面板通道再收菜单。
            LaunchedEffect(InkReaderMenuBridge.moreMenuVisible) {
                if (InkReaderMenuBridge.moreMenuVisible) optionsVisible = false
            }

            // 书摘分享入参快照：由选中段装配既有 ShareCard 入参；无选中返回 null，面板走空态。
            val shareParams = controller.shareEntry.prepare(
                bookName = ReadBook.book?.name.orEmpty(),
                author = ReadBook.book?.author.orEmpty(),
                date = shareDateKey(),
                horizontal = controller.modeState.isHorizontal,
                theme = controller.themeState.theme,
            )

            // 快照喂入预览状态机：预览行只消费状态机持有件，不在面板另算一份；
            // 无选中（null）时状态机保持 CLOSED，不产空卡。
            LaunchedEffect(shareParams) {
                controller.openSharePreview(shareParams)
            }

            InkReaderBook(
                onCatalog = { tocLauncher.launch(ReadBook.book?.bookUrl.orEmpty()) },
                onTts = { runCatching { ReadAloud.play(this@InkReadActivity) } },
                // 菜单通道：打开 D20 阅读设置汇总面板（模式 / 主题 / 目录 / 高亮 / 书摘 / 计时 + 三簇面板）。
                // 开汇总面板前先收 X4 轻菜单，两类半屏不同屏叠加。
                onMenu = {
                    InkReaderMenuBridge.closeMoreMenu()
                    optionsVisible = true
                },
                onSeek = { fraction -> controller.seekTo(fraction) },
                controller = controller,
                onFallback = fallbackHandler,
                onSelectionHostReady = { controller.selectionHost = it },
            )

            // D20 阅读设置汇总面板：六簇设置 + patch210 三簇面板统一挂载于此半屏。
            D20ReaderOptionsSheet(
                visible = optionsVisible,
                onDismiss = {
                    optionsVisible = false
                    controller.dismissSharePreview()
                },
                controller = controller,
                onPickChapter = { index ->
                    optionsVisible = false
                    controller.openChapter(index)
                },
                onShare = onShare@{ _request ->
                    // X54：先出半屏实时预览（真实渲染位图，可切水印开关 / 档位 / 改署名并即时回帧），
                    // 用户在预览内确认后再走 [ShareCardFlow] 导出；无选中仍提示先选正文，空卡不进预览。
                    val text = controller.shareEntry.selectedText
                    val title = controller.shareEntry.chapterTitle
                    if (text.isBlank()) {
                        Toast.makeText(
                            this@InkReadActivity,
                            "先选中一段正文，再生成书摘卡",
                            Toast.LENGTH_SHORT,
                        ).show()
                        return@onShare
                    }
                    val book = ReadBook.book
                    val totalChapter = book?.totalChapterNum ?: 0
                    val durChapter = book?.durChapterIndex ?: 0
                    val progressText = if (totalChapter > 0) {
                        val pct = ((durChapter + 1) * 100 / totalChapter).coerceIn(0, 100)
                        "第${durChapter + 1}章 / 共$totalChapter 章 · ${pct}%"
                    } else {
                        ""
                    }
                    previewCardInput = ShareCardInput(
                        bookTitle = book?.name.orEmpty(),
                        author = book?.author.orEmpty(),
                        chapterTitle = title,
                        excerpt = text,
                        progressText = progressText,
                    )
                    previewCardVisible = true
                },
                onEditContent = {
                    optionsVisible = false
                    openContentEdit()
                },
                onOpenCompare = {
                    optionsVisible = false
                    openCompareSheet()
                },
                // X89：打开多选摘录清单半屏；开清单前先收 D20 汇总面板与「更多」轻菜单，不同屏叠加。
                onPickBatch = {
                    InkReaderMenuBridge.closeMoreMenu()
                    optionsVisible = false
                    excerptPickerVisible = true
                },
            )

            // 内容编辑面板覆盖层：状态在 contentEditState，数据读写走 contentEditStore。
            InkContentEditSheet(
                state = contentEditState,
                onSave = { saveContentEdit() },
                onReset = { resetContentEdit() },
                onRename = { renameContentEdit(it) },
                onCopyAll = { copyAllContent() },
                onTogglePlainText = { togglePlainText(it) },
                onReload = { reloadContentEdit() },
                onDismiss = { handleContentEditDismiss() },
            )

            // X4「更多」轻菜单半屏：条目跳内容编辑 / 正文样式；菜单是唯一场外入口，打开任一面板
            // 前先收菜单。菜单自身与 D20 汇总面板互斥（见上方 LaunchedEffect），不同屏叠加。
            InkMoreMenuSheet(
                visible = InkReaderMenuBridge.moreMenuVisible,
                onDismiss = { InkReaderMenuBridge.closeMoreMenu() },
                onOpenContentEdit = {
                    InkReaderMenuBridge.closeMoreMenu()
                    openContentEdit()
                },
                onOpenStyle = {
                    InkReaderMenuBridge.closeMoreMenu()
                    openStylePanel()
                },
                onOpenTypography = {
                    InkReaderMenuBridge.closeMoreMenu()
                    openTypographyPanel()
                },
                onOpenHeaderFooter = {
                    InkReaderMenuBridge.closeMoreMenu()
                    openHeaderFooterPanel()
                },
                onOpenPaint = { openPaintSlate() },
                // 加书签直达：先收菜单（与上方各分支同口径），再走当前页书签写入与判重反馈。
                onAddBookmark = {
                    InkReaderMenuBridge.closeMoreMenu()
                    addBookmarkAtCurrentPage()
                },
                // 朗读设置：先收菜单，再拉起 B 系 service 链朗读半屏（不接 X74 独立桥件）。
                onOpenReadAloud = {
                    InkReaderMenuBridge.closeMoreMenu()
                    openReadAloudPanel()
                },
            )

            // X4 正文样式半屏：在场真值在 [panelMutex]，与内容编辑 / 排版面板互斥；滑杆回写配置后经
            // [applyStyleChange] 走壳内既有引擎重建 / 重排路径刷新正文，关闭收口落盘 [persistStyle]。
            InkStylePanelSheet(
                visible = panelMutex.styleVisible,
                onDismiss = {
                    panelMutex.closeStyle()
                    persistStyle()
                },
                onStyleChanged = { applyStyleChange() },
            )

            // X106 排版半屏：在场真值在 [panelMutex.typoVisible]，与内容编辑 / 正文样式面板互斥；
            // 七项排版值回写配置后经 [applyStyleChange] 走壳内既有重组路径刷新正文，关闭收口落盘
            // [persistStyle]。壳件签名与 [InkStylePanelSheet] 同口径，面板主体不持引擎 / Activity 引用。
            TypographyPanelSheet(
                visible = panelMutex.typoVisible,
                onDismiss = {
                    panelMutex.closeTypo()
                    persistStyle()
                },
                onStyleChanged = { applyStyleChange() },
            )

            // X113 页眉 / 页脚半屏：在场真值在 [headerFooterState]，与编辑 / 样式 / 排版面板互斥；
            // 开关 / 勾选 / 边距回写配置后经 [applyStyleChange] 走壳内既有重组路径刷新正文，关闭收口落盘
            // [persistStyle]。壳件签名与 [TypographyPanelSheet] 同口径，面板主体不持引擎 / Activity 引用。
            HeaderFooterPanelSheet(
                visible = headerFooterState.visible,
                onDismiss = {
                    headerFooterState.close()
                    persistStyle()
                },
                onStyleChanged = { applyStyleChange() },
            )

            // X54 书摘卡半屏预览：真实离屏渲染位图，水印开关 / 档位 / 署名改动即时回帧；
            // 确认导出回调 [exportShareCardFromPreview]，复制纯文本回调 [copyShareCardPlain]。
            previewCardInput?.let { input ->
                ShareCardPreviewSheet(
                    visible = previewCardVisible,
                    input = input,
                    watermark = ShareWatermarkConfig(enabled = true),
                    onDismiss = { previewCardVisible = false },
                    onExport = ::exportShareCardFromPreview,
                    onCopyPlain = ::copyShareCardPlain,
                )
            }

            // X89 多选摘录清单半屏：条目取真实划线 / 书签；确认导出回调 [exportExcerptBatch]，
            // 纯文本兜底回调 [copyExcerptPlain]。题字读写归 [ShareCardSettings] 同一 SP 键。
            ShareCardExcerptPickerSheet(
                visible = excerptPickerVisible,
                bookUrl = ReadBook.book?.bookUrl.orEmpty(),
                bookName = ReadBook.book?.name.orEmpty(),
                bookAuthor = ReadBook.book?.author.orEmpty(),
                watermark = ShareWatermarkConfig(enabled = true),
                onDismiss = { excerptPickerVisible = false },
                onExport = ::exportExcerptBatch,
                onCopyPlain = ::copyExcerptPlain,
            )

            // 朗读设置半屏（B 系 service 链）：状态取 [BaseReadAloudService] / [AppConfig] / [ReadAloud]
            // 真值，动作直调既有模型接口；引擎切换走 [SpeakEngineDialog]，定时选择走 [SleepTimerDialog]。
            // 不构造 X74 独立引擎桥件，不在新壳并存第二套 TTS 运行时。
            InkHalfSheet(
                visible = aloudPanelVisible,
                onDismiss = { aloudPanelVisible = false },
                dialog = true,
                content = {
                    ReadAloudPanel(
                        state = ReadAloudState(
                            playing = aloudPlaying,
                            engineName = aloudEngineName,
                            timerMinutes = aloudTimerMinutes,
                            timerLabel = aloudTimerLabel(),
                            speechRate = aloudSpeechRate,
                            speechRateLabel = aloudSpeechRateLabel(),
                            followSystem = aloudFollowSystem,
                        ),
                        labels = ReadAloudLabels(
                            playingTitle = getString(R.string.read_aloud_t),
                            pausedTitle = getString(R.string.read_aloud_pause),
                            engineTitle = getString(R.string.speak_engine),
                            timerTitle = getString(R.string.set_timer),
                            timerOpenLabel = getString(R.string.sleep_timer_title),
                            speedTitle = getString(R.string.read_aloud_speed),
                            followSystem = getString(R.string.flow_sys),
                            reduceLabel = getString(R.string.tts_speech_reduce),
                            addLabel = getString(R.string.tts_speech_add),
                            prevChapter = getString(R.string.previous_chapter),
                            prevSentence = getString(R.string.prev_sentence),
                            playLabel = getString(R.string.audio_play),
                            pauseLabel = getString(R.string.pause),
                            stopLabel = getString(R.string.stop),
                            nextSentence = getString(R.string.next_sentence),
                            nextChapter = getString(R.string.next_chapter),
                            catalog = getString(R.string.chapter_list),
                            mainMenu = getString(R.string.main_menu),
                            backstage = getString(R.string.to_backstage),
                            setting = getString(R.string.setting),
                        ),
                        actions = ReadAloudActions(
                            onPickEngine = {
                                runCatching {
                                    SpeakEngineDialog().show(supportFragmentManager, "speakEngineDialog")
                                }.onFailure { toastOnUi(R.string.tip_read_aloud_engine_open_failed) }
                            },
                            onPrevChapter = {
                                if (ReadAloud.followReadAloudPosition) {
                                    ReadAloud.prevChapter(this)
                                } else {
                                    ReadBook.moveToPrevChapter(upContent = true, toLast = false)
                                }
                            },
                            onPrevSentence = { ReadAloud.prevParagraph(this) },
                            onPlayPause = {
                                if (BaseReadAloudService.isRun) ReadAloud.pause(this) else ReadAloud.play(this)
                            },
                            onStop = { ReadAloud.stop(this) },
                            onNextSentence = { ReadAloud.nextParagraph(this) },
                            onNextChapter = {
                                if (ReadAloud.followReadAloudPosition) {
                                    ReadAloud.nextChapter(this)
                                } else {
                                    ReadBook.moveToNextChapter(upContent = true)
                                }
                            },
                            onTimerChange = { minute ->
                                val clamped = minute.coerceIn(0, 180)
                                AppConfig.ttsTimer = clamped
                                aloudTimeMinute = clamped
                                aloudChapterToStop = 0
                                aloudTimerMinutes = clamped
                                ReadAloud.setTimer(this, clamped)
                            },
                            onTimerLabelClick = {
                                runCatching {
                                    showDialogFragment(
                                        SleepTimerDialog.newInstance(
                                            BaseReadAloudService.timeMinute,
                                            BaseReadAloudService.chapterToStop,
                                        ),
                                    )
                                }.onFailure { toastOnUi(R.string.tip_sleep_timer_open_failed) }
                            },
                            onFollowSystemChange = { checked ->
                                aloudFollowSystem = checked
                                AppConfig.ttsFlowSys = checked
                                upTtsSpeechRate()
                            },
                            onSpeechRateChange = { rate ->
                                aloudSpeechRate = rate.coerceIn(0, 45)
                                AppConfig.ttsSpeechRate = aloudSpeechRate
                                upTtsSpeechRate()
                            },
                            onSpeechReduce = {
                                if (aloudSpeechRate > 0) {
                                    aloudSpeechRate -= 1
                                    AppConfig.ttsSpeechRate = aloudSpeechRate
                                    upTtsSpeechRate()
                                }
                            },
                            onSpeechAdd = {
                                if (aloudSpeechRate < 45) {
                                    aloudSpeechRate += 1
                                    AppConfig.ttsSpeechRate = aloudSpeechRate
                                    upTtsSpeechRate()
                                }
                            },
                            onOpenCatalog = {
                                aloudPanelVisible = false
                                tocLauncher.launch(ReadBook.book?.bookUrl.orEmpty())
                            },
                            onOpenMainMenu = {
                                aloudPanelVisible = false
                                InkReaderMenuBridge.closeMoreMenu()
                                optionsVisible = true
                            },
                            onOpenBackstage = { finish() },
                            // 朗读偏好设置槽位：新壳偏好面板批次未落地；先收面板，不打开 legacy
                            // ReadAloudConfigDialog（见决议表 H5，三件 legacy 控制面随清退批次处置）。
                            onOpenSetting = { aloudPanelVisible = false },
                            onDismiss = { aloudPanelVisible = false },
                        ),
                    )
                },
            )
        }
    }

    /**
     * singleTask 二次唤起换书：既有实例被新 Intent 拉起时补喂 bookUrl / index / chapterPos，
     * 口径对齐旧 ReadBookActivity.onNewIntent（ReadBookActivity.kt:709-719）。
     * 未覆写本回调时，新 intent 不会进 initData，阅读面停在上一本书。
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.initData(intent)
    }

    override fun onStart() {
        super.onStart()
        // 动态注册媒体键接收器；NOT_EXPORTED：只消费系统 MEDIA_BUTTON 广播，不对外暴露入口。
        ContextCompat.registerReceiver(
            this,
            mediaButtonReceiver,
            IntentFilter(Intent.ACTION_MEDIA_BUTTON),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        // 计时前台恢复：进阅读页 / 回前台开始累计；未初始化时跳过。
        if (::controller.isInitialized) controller.readerResume()
    }

    override fun onStop() {
        // 离开阅读上下文落盘一次（Q-763）：后台线程写私有目录，异常静默兜底，不阻塞退出链路。
        lifecycleScope.launch(Dispatchers.IO) {
            AppearanceStore.persist(applicationContext)
        }
        // 计时暂停入账：切后台 / 离开阅读页把区间落盘，不足一分钟不计入。
        if (::controller.isInitialized) controller.readerPause()
        runCatching { unregisterReceiver(mediaButtonReceiver) }
        super.onStop()
    }

    /**
     * 硬件键翻页通道：音量键 / 方向键 / 翻页键 / 空格上翻下翻；未识别键交系统默认处理。
     * 键位解析与翻页门禁在控制器纯逻辑层，此处只转发键码，不重复判定手势分区。
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (controller.handleHardwareKey(keyCode, event.repeatCount)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        // 摘详情半屏覆盖层：移除 Window 内 ComposeView 并收口状态持有者，避免 Window / View 泄漏；
        // 摘层细节与幂等口径见 [ReaderSheetHost.release]。
        readerSheetHost.release()
        // 回落面板计数默认实现，避免全局注册表持有已销毁宿主。
        DialogHosts.reader = NoopReaderPanelHost
        syncDialog?.dismiss()
        syncDialog = null
        ReadBook.unregister(readCallback)
        // 控制器摘挂回路（B4-05 验收遗留 O1）：清两级缓存 / 引擎缓存与 View 监听闭包，
        // 避免控制器闭包持有已销毁宿主；ReadBook 全局单例反注册在上一行已完成。
        if (::controller.isInitialized) controller.release()
        super.onDestroy()
    }

    /** 拉起外部全书检索页；书未就绪静默返回。对照旧壳 `openSearchActivity` 入参口径。 */
    private fun openBookSearch(query: String) {
        val book = ReadBook.book ?: return
        bookSearchLauncher.launch {
            putExtra("bookUrl", book.bookUrl)
            putExtra("searchChapterIndex", ReadBook.durChapterIndex)
            putExtra("searchWord", query)
        }
    }

    /**
     * 打开既有换源半屏（[SourceCompareSheetDialog]，与详情 / 有声 / 漫画同一套）。
     *
     * 互斥收口：开半屏前先收「更多」轻菜单与 D20 汇总面板，两类半屏不同屏叠加；
     * 书未就绪静默返回，不造空壳半屏。
     */
    private fun openCompareSheet() {
        val book = ReadBook.book ?: return
        InkReaderMenuBridge.closeMoreMenu()
        showDialogFragment(SourceCompareSheetDialog.newInstance(book))
    }

    /**
     * X54：预览半屏确认后导出书摘卡。复用既有 [ShareCardFlow] 主链（plan → 离屏渲染 → PNG 落盘），
     * 不在预览件另写导出；图片通道失败时回落 [copyShareCardPlain] 纯文本剪贴板兜底，不谎报已生成。
     */
    private fun exportShareCardFromPreview(cfg: ShareWatermarkConfig, background: ShareCardBackground) {
        val input = previewCardInput ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            val result = ShareCardFlow.export(
                context = this@InkReadActivity,
                input = input,
                watermark = cfg,
                background = background,
            )
            if (result.items.isNotEmpty()) {
                val first = result.items.first()
                controller.notifyShareExportResult(first.uri?.toString())
                ShareCardExporter.shareImages(this@InkReadActivity, result.items)
                controller.shareEntry.clear()
                withContext(Dispatchers.Main) {
                    previewCardVisible = false
                    Toast.makeText(
                        this@InkReadActivity,
                        "已导出 ${first.widthPx}×${first.heightPx}（${first.byteSize / 1024} KB）",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } else {
                controller.notifyShareExportResult(null)
                copyShareCardPlain()
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@InkReadActivity,
                        "图片导出失败（${result.failureReason ?: "未知原因"}），书摘文字已复制",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    /** X54：纯文本兜底复制（预览「复制」与图片失败回落同一条剪贴板口径）。 */
    private fun copyShareCardPlain() {
        val input = previewCardInput ?: return
        val payload = if (input.chapterTitle.isBlank()) {
            input.excerpt
        } else {
            "${input.chapterTitle}\n\n${input.excerpt}"
        }
        getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("落文书摘", payload))
        controller.shareEntry.clear()
    }

    /**
     * X89：多选清单确认后批量导出。真跑 [ShareCardFlow.exportBatch]（批量装配 → 离屏渲染 →
     * 逐卡落盘 → 可选长图拼接），回执按既有口径回显卡数 / 体积 / 长图卡数；部分失败收口在
     * 批量结果的 failureReason 字段，不向 UI 抛异常；整批失败保留清单半屏可重试。
     */
    private fun exportExcerptBatch(inputs: List<ShareCardInput>, cfg: ShareWatermarkConfig) {
        if (inputs.isEmpty()) {
            Toast.makeText(this, "暂无划线或书签，无可摘内容", Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch(Dispatchers.IO) {
            val result = ShareCardFlow.exportBatch(
                context = this@InkReadActivity,
                inputs = inputs,
                watermark = cfg,
                options = ShareCardBatchOptions(),
            )
            withContext(Dispatchers.Main) {
                if (result.items.isEmpty()) {
                    Toast.makeText(
                        this@InkReadActivity,
                        "导出失败（${result.failureReason ?: "未知原因"}）",
                        Toast.LENGTH_LONG,
                    ).show()
                    return@withContext
                }
                ShareCardExporter.shareImages(this@InkReadActivity, result.items)
                val totalKb = result.items.sumOf { it.byteSize } / 1024
                val longPart = result.longImage?.let {
                    " · 长图 ${it.cardCount} 卡 · ${it.byteSize / 1024} KB"
                }.orEmpty()
                val partial = result.failureReason?.let { "（$it）" }.orEmpty()
                Toast.makeText(
                    this@InkReadActivity,
                    "已导出 ${result.items.size} 张卡 · 约 $totalKb KB$longPart$partial",
                    Toast.LENGTH_LONG,
                ).show()
                excerptPickerVisible = false
            }
        }
    }

    /** X89：多选清单纯文本兜底复制；清单半屏已拼好书名 / 章节 / 正文，宿主只收口剪贴板。 */
    private fun copyExcerptPlain(text: String) {
        if (text.isBlank()) return
        getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("落文书摘", text))
    }

    // ── 内容编辑面板接线（B31 承接件第 1 件） ──────────────────────────────

    /** 菜单入口：从 [ReadBook] 取当前书 / 章 / 标题构造编辑目标，打开面板并回读磁盘正文。 */
    private fun openContentEdit() {
        // 互斥收口：编辑面板在场前先收样式 / 排版 / 页眉页脚面板，开合位不得同时为真。
        panelMutex.closeStyle()
        panelMutex.closeTypo()
        headerFooterState.close()
        val book = ReadBook.book ?: return
        val chapterIndex = ReadBook.durChapterIndex
        val title = ReadBook.curTextChapter
            ?.takeIf { it.chapter.bookUrl == book.bookUrl && it.chapter.index == chapterIndex }
            ?.title
            ?: book.durChapterTitle?.takeIf { book.durChapterIndex == chapterIndex }
            ?: ""
        val target = InkEditTarget(book.bookUrl, chapterIndex, ReadBook.durChapterPos)
        contentEditState.open(target, title.orEmpty(), getPrefBoolean(PREF_PLAIN_TEXT, false))
        reloadContentEdit()
    }

    /** 回读当前章可编辑正文；书 / 章 / 内容缺失与异常各走可读兜底，不留白、不崩。 */
    private fun reloadContentEdit() {
        val target = contentEditState.target ?: return
        lifecycleScope.launch {
            when (val result = contentEditStore.load(target)) {
                is EditLoadResult.Ok -> contentEditState.applyLoaded(result.content, result.title)
                EditLoadResult.BookMissing ->
                    contentEditState.applyLoadError(getString(R.string.book_not_exist))
                EditLoadResult.ChapterMissing ->
                    contentEditState.applyLoadError(getString(R.string.content_empty))
                EditLoadResult.ContentMissing ->
                    contentEditState.applyLoadError(getString(R.string.content_empty))
                is EditLoadResult.Failed -> contentEditState.applyLoadError(
                    result.message.ifBlank { getString(R.string.unknown_error) },
                )
            }
        }
    }

    /** 保存草稿正文；成功后基线刷新并收口面板，失败留在面板给可读提示。 */
    private fun saveContentEdit() {
        val target = contentEditState.target ?: return
        contentEditState.markSaving(true)
        lifecycleScope.launch {
            when (val result = contentEditStore.save(target, contentEditState.content)) {
                is EditSaveResult.Ok -> {
                    contentEditState.markContentSaved()
                    contentEditState.showMessage(EditMessageKind.SUCCESS, getString(R.string.success))
                    contentEditState.close()
                }
                EditSaveResult.BookMissing ->
                    contentEditState.showMessage(EditMessageKind.FAILURE, getString(R.string.book_not_exist))
                EditSaveResult.ChapterMissing ->
                    contentEditState.showMessage(EditMessageKind.FAILURE, getString(R.string.content_empty))
                EditSaveResult.Conflict ->
                    contentEditState.showMessage(
                        EditMessageKind.FAILURE,
                        getString(R.string.content_edit_conflict),
                    )
                is EditSaveResult.Failed -> contentEditState.showMessage(
                    EditMessageKind.FAILURE,
                    result.message.ifBlank { getString(R.string.unknown_error) },
                )
            }
            contentEditState.markSaving(false)
        }
    }

    /** 标题改名落盘；成功回填展示标题并刷新基线，失败给失败提示。 */
    private fun renameContentEdit(newTitle: String) {
        val target = contentEditState.target ?: return
        lifecycleScope.launch {
            when (val result = contentEditStore.rename(target, newTitle)) {
                is EditSaveResult.Ok -> {
                    contentEditState.markTitleSaved(result.displayTitle ?: newTitle)
                    contentEditState.showMessage(EditMessageKind.SUCCESS, getString(R.string.success))
                }
                else -> contentEditState.showMessage(
                    EditMessageKind.FAILURE,
                    getString(R.string.unknown_error),
                )
            }
        }
    }

    /** 重置当前章：清本地缓存并按书源重新拉取，回读成功后刷新草稿与基线。 */
    private fun resetContentEdit() {
        val target = contentEditState.target ?: return
        lifecycleScope.launch {
            when (val result = contentEditStore.reset(target)) {
                is EditLoadResult.Ok -> contentEditState.applyLoaded(result.content, result.title)
                else -> contentEditState.showMessage(
                    EditMessageKind.FAILURE,
                    getString(R.string.unknown_error),
                )
            }
        }
    }

    /** 复制全部：标题 + 正文进剪贴板，回执轻提示。 */
    private fun copyAllContent() {
        sendToClip("${contentEditState.title}\n${contentEditState.content}")
        contentEditState.showMessage(EditMessageKind.INFO, getString(R.string.copy_complete))
    }

    /** 纯文本模式开关：状态切换 + 偏好持久化，键与旧版一致，老用户设置不丢。 */
    private fun togglePlainText(plain: Boolean) {
        contentEditState.plainText = plain
        putPrefBoolean(PREF_PLAIN_TEXT, plain)
    }

    /** 遮罩 / 取消关闭请求：离场裁决在状态层，脏数据先弹放弃确认。 */
    private fun handleContentEditDismiss() {
        contentEditState.requestDismiss()
    }

    // ── 正文样式面板接线（X4 承接件） ──────────────────────────────────────────

    /**
     * 打开正文样式面板。互斥收口：内容编辑 / 排版面板在场时不叠开样式面板（编辑离场闸由其
     * 自身状态件裁决，本层不强行丢弃草稿）；其余未在场才收排版侧并置样式侧开合位。
     */
    private fun openStylePanel() {
        if (contentEditState.visible || panelMutex.typoVisible || headerFooterState.visible) return
        panelMutex.closeTypo()
        headerFooterState.close()
        panelMutex.openStyle()
    }

    /**
     * 打开排版面板（字号 / 行距 / 段距 / 边距 / 缩进 / 字体 / 对齐，X106）。互斥收口：内容编辑 /
     * 正文样式面板在场时不叠开排版面板；其余未在场先收样式侧，再置排版侧开合位。
     */
    private fun openTypographyPanel() {
        if (contentEditState.visible || panelMutex.styleVisible || headerFooterState.visible) return
        panelMutex.closeStyle()
        headerFooterState.close()
        panelMutex.openTypo()
    }

    /**
     * 打开页眉 / 页脚面板（章节名 / 书名 / 时间 / 电量、页码 / 进度 / 时间、页边留白，X113）。
     * 互斥收口：内容编辑 / 正文样式 / 排版面板在场时不叠开本面板；其余未在场先收样式 / 排版侧，
     * 再置本侧开合位。
     */
    private fun openHeaderFooterPanel() {
        if (contentEditState.visible || panelMutex.styleVisible || panelMutex.typoVisible) return
        panelMutex.closeStyle()
        panelMutex.closeTypo()
        headerFooterState.open()
    }

    /**
     * 画板总入口：拉起既有墨板宿主 [PaintActivity]，不在阅读壳内新造画板界面。
     * 为什么带书名 / 章节名：PaintActivity 批注模式按这两个 extras 装配批注元信息；
     * 正文纯文本与页截图 extras 待批注截图链路落地后再补（无 extras 时宿主回落自由画板，不崩）。
     */
    private fun openPaintSlate() {
        InkReaderMenuBridge.closeMoreMenu()
        val intent = Intent(this, PaintActivity::class.java).apply {
            putExtra(PaintActivity.EXTRA_BOOK_NAME, ReadBook.book?.name.orEmpty())
            putExtra(PaintActivity.EXTRA_CHAPTER_NAME, ReadBook.curTextChapter?.title.orEmpty())
        }
        runCatching { startActivity(intent) }
            .onFailure { toastOnUi(R.string.tip_paint_slate_open_failed) }
    }

    /**
     * 在当前阅读位置落一条书签（P2 单 1「更多」菜单直达）。
     * 位置取 [ReadBook.durChapterPos]（章内字符偏移，与排版字号无关）；摘录取当前页纯文本前若干字；
     * 同书同章偏移 ±1 字内视为同一处，连点只落一条；DAO 异常 runCatching 收口并 Toast 失败提示，不静默落空。
     */
    private fun addBookmarkAtCurrentPage() {
        val book = ReadBook.book ?: run {
            Toast.makeText(this, "当前没有可读书籍", Toast.LENGTH_SHORT).show()
            return
        }
        val chapterIndex = ReadBook.durChapterIndex
        val chapterPos = ReadBook.durChapterPos.coerceAtLeast(0)
        val chapterName = ReadBook.curTextChapter?.title.orEmpty()
        val excerpt = InkBookmarkCore.excerpt(controller.currentTextPage()?.text)

        lifecycleScope.launch {
            val duplicate = withContext(Dispatchers.IO) {
                runCatching {
                    appDb.bookmarkDao.getByBook(book.name, book.author).any { old ->
                        InkBookmarkCore.isSameSpot(old.chapterIndex, old.chapterPos, chapterIndex, chapterPos)
                    }
                }.getOrDefault(false)
            }
            if (duplicate) {
                Toast.makeText(this@InkReadActivity, "这一处已经有书签", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val bookmark = InkBookmarkCore.assemble(
                        book.name,
                        book.author,
                        chapterIndex,
                        chapterPos,
                        chapterName,
                        excerpt,
                    )
                    appDb.bookmarkDao.insert(bookmark)
                    true
                }.getOrDefault(false)
            }
            val toastText = if (saved) "已加书签" else "书签写入失败，请稍后再试"
            Toast.makeText(this@InkReadActivity, toastText, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 拉起朗读设置半屏（B 系 service 链）。打开前从服务真值 / 既有偏好回灌面板快照：
     * 播放态取 [BaseReadAloudService.pause] 取反，引擎名取 [ReadAloud.getEngineName]，
     * 定时 / 语速 / 跟随系统取 [BaseReadAloudService] 与 [AppConfig] 既有键；引擎名读取异常
     * 回落空串兜底，不抛异常、不造假引擎名。
     */
    private fun openReadAloudPanel() {
        aloudPlaying = !BaseReadAloudService.pause
        aloudEngineName = runCatching { ReadAloud.getEngineName(this) }.getOrDefault("")
        aloudChapterToStop = BaseReadAloudService.chapterToStop
        aloudTimeMinute = BaseReadAloudService.timeMinute
        aloudTimerMinutes = when {
            aloudTimeMinute > 0 -> aloudTimeMinute
            aloudChapterToStop > 0 -> 0
            else -> AppConfig.ttsTimer
        }
        aloudSpeechRate = AppConfig.ttsSpeechRate
        aloudFollowSystem = AppConfig.ttsFlowSys
        aloudPanelVisible = true
    }

    /** 语速落点即时生效：刷新引擎语速；朗读中先暂停再续读，口径同 legacy upTtsSpeechRate。 */
    private fun upTtsSpeechRate() {
        ReadAloud.upTtsSpeechRate(this)
        if (!BaseReadAloudService.pause) {
            ReadAloud.pause(this)
            ReadAloud.resume(this)
        }
    }

    /** 定时标签：章节停 > 0 报章节数，否则分钟数，都为零报未设置。 */
    private fun aloudTimerLabel(): String = when {
        aloudChapterToStop > 0 -> getString(R.string.sleep_timer_chapters, aloudChapterToStop)
        aloudTimeMinute > 0 -> getString(R.string.timer_m, aloudTimeMinute)
        else -> getString(R.string.set_timer)
    }

    /** 语速回显：(档位 + 5) / 10f，与旧 tv_tts_speed_value 同换算。 */
    private fun aloudSpeechRateLabel(): String = ((aloudSpeechRate + 5) / 10f).toString()

    /**
     * 样式滑杆回写后的正文重组：交控制器既有 [InkReadController.layoutIfNeeded] 路径——
     * 样式指纹（行距 / 标题行距 / 标题数字间距）变化即废弃旧引擎重建，按新度量重排当前页；
     * 本层不复制排版 / 分页逻辑。页面尺寸未就绪时控制器内部安全空转。
     */
    private fun applyStyleChange() {
        controller.layoutIfNeeded(controller.pageView.width, controller.pageView.height)
    }

    /** 样式面板关闭后落盘：[ReadBookConfig.save] 把排版配置与提示字号序列化回配置文件。 */
    private fun persistStyle() {
        ReadBookConfig.save()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        contentEditState.saveToBundle(outState, STATE_EDIT_PANEL)
        readerSheetHost.saveRestoreState(outState)
    }

    /**
     * ReadBook 全局回调刷新：交控制器从 ReadBook 回源当前章 / 页；
     * 控制器尚未初始化（initData 早于控制器实例化）时跳过，等控制器就位后的挂载效应回源。
     */
    private fun refreshFromReadBook() {
        if (!::controller.isInitialized) return
        controller.syncChapterFromReadBook()
        if (!tocChaptersLoaded) loadTocChapters()
        checkMissingPackHint()
    }

    /**
     * 缺包提示：书籍归属未安装数据包时弹可操作提示（去补齐 → 跳数据馆）。
     * 同一本书只提示一次；判定 / 跳转口径归 [PackMissingHintConnector]，本类不写匹配规则。
     */
    private fun checkMissingPackHint() {
        val book = ReadBook.book ?: return
        if (hintedBookUrl == book.bookUrl) return
        hintedBookUrl = book.bookUrl
        when (val state = PackMissingHintConnector.evaluate(book)) {
            is PackMissingHintConnector.PackHintState.Absent -> Unit
            is PackMissingHintConnector.PackHintState.Present -> showMissingPackHint(state)
        }
    }

    /** 缺包提示框：主按钮跳数据馆补齐；次按钮关闭，不阻断阅读。 */
    private fun showMissingPackHint(state: PackMissingHintConnector.PackHintState.Present) {
        alert("数据包未安装") {
            setMessage(state.reason)
            positiveButton("去补齐") {
                PackMissingHintConnector.requestOpenDataStore(state.packId, state.reason)
            }
            negativeButton("暂不")
        }
    }

    /** 目录章节行回灌 DAO；空书 / 缺章节安全空操作。已读标记按章序号 ≤ 当前章序号派生。 */
    private fun loadTocChapters() {
        val book = ReadBook.book ?: return
        tocChaptersLoaded = true
        lifecycleScope.launch {
            val rows = appDb.bookChapterDao.getChapterList(book.bookUrl).map { chapter ->
                D20TocPanelModel.RawChapter(
                    index = chapter.index,
                    title = chapter.title,
                    read = chapter.index <= ReadBook.durChapterIndex,
                )
            }
            controller.setTocChapters(rows)
        }
    }

    /** 分享卡日期串（yyyy-MM-dd）；格式与既有卡片日期口径一致。 */
    private fun shareDateKey(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
            .format(java.util.Date())

    // ── ContentTextView.CallBack（B4-07 文字面宿主桥接） ──────────────────────────
    // 旧壳由 ReadView 承接 pageFactory / pageDelegate；新壳 C 阶段文字面为静态单页上屏，
    // 工厂经 ReadBookTextDataSource 只读映射 ReadBook 唯一状态源。下列 10 处桩回调
    // （滚动 / 选区起止 / 图片长按与点击 / 取消选区 / 点评 / 高亮点击 / 高亮规则点击 /
    // 详情半屏请求）只由旧分页 View 在旧手势链路下回调；竖排壳自绘 VerticalPageView
    // 不经此桥触发，故当前无可转发的壳内物。属在册延后债务（B4-08~B4-10 剥桩批次，
    // 见 docs/锚点/B4-07-文字面上屏.md §二交接、docs/审计-旧Activity双实现清点.md:159），
    // 不是静默吞回调：桩体不抢手势、不弹旧对话框、不出空气泡；剥桩批次接线时逐条替换。

    /** 旧分页引擎工厂：懒构造，数据源只读映射 ReadBook；不另存章 / 页镜像（R5）。 */
    private val textPageFactory: TextPageFactory by lazy {
        TextPageFactory(ReadBookTextDataSource { refreshFromReadBook() })
    }

    override val headerHeight: Int = 0

    override val imgBgPaddingStart: Int = 0

    override val pageFactory: TextPageFactory get() = textPageFactory

    override val pageDelegate: PageDelegate? = null

    override val isScroll: Boolean = false

    override var isSelectingSearchResult: Boolean = false

    override fun onReadScroll(offset: Int) = Unit

    override fun upSelectedStart(x: Float, y: Float, top: Float) {
        // TODO(未接线): 差哪一跳 —— 回调只给 px 坐标；壳侧拖柄入口 InkSelectionHost.dragStartTo
        // 收正文偏移，宿主未暴露「流偏移 → 拖起点」换算入口；新壳拖柄由 InkSelectionDragHandles
        // 内部驱动，不经此 CallBack。
    }

    override fun upSelectedEnd(x: Float, y: Float) {
        // TODO(未接线): 差哪一跳 —— 同上；dragEndTo 缺流偏移入口，壳侧拖柄不经此回调。
    }

    override fun onImageLongPress(x: Float, y: Float, src: String) = Unit

    override fun onCancelSelect() {
        controller.selectionHost?.cancel()
    }

    override fun onLongScreenshotTouchEvent(event: MotionEvent): Boolean = false

    override fun oldClickImg(src: String): Boolean = false

    override fun clickImg(click: String, src: String) = Unit

    override fun onReviewClick(paragraphNum: Int, count: Int, chapterIndex: Int) = Unit

    override fun onHighlightClick(highlight: BookHighlight, x: Float, y: Float) {
        controller.selectionHost?.editExisting(highlight)
    }

    override fun onHighlightRuleClick(ruleId: Long, x: Float, y: Float) {
        // TODO(未接线): 差哪一跳 —— 选区宿主 / 控制器无规则高亮（ruleId）入口；旧壳规则菜单
        // （编辑 / 管理 / 停用规则）在新壳无对应物，未接。
    }

    override fun openReaderSheet(request: ReaderDetailRequest) {
        // 入口闸 / 快照采集 / 覆盖层挂载全部收口在 [ReaderSheetHost]；本回调只做转发，
        // 不在 Activity 内复制状态与窗口逻辑。
        // bookId 兜底注入（Q-843）：四个点字入口分散在页面渲染域 ContentTextView，本回调是
        // 全仓唯一收口点；在收口点按当前书 bookUrl 补注入，避免逐个改入口四处重复、也不越界
        // 触碰页面渲染域。注入纯规则在文件内 [withBookIdFallback]，纯 JVM 可测、不持宿主。
        val bookUrl = ReadBook.book?.bookUrl
        readerSheetHost.open(withBookIdFallback(request, bookUrl))
    }

    companion object {
        /** 纯文本模式偏好键，与旧 ContentEditDialog 同键，老用户设置不丢。 */
        private const val PREF_PLAIN_TEXT = "contentEditPlainText"

        /** 编辑面板 savedInstanceState 前缀，隔离宿主其它状态键。 */
        private const val STATE_EDIT_PANEL = "inkContentEdit"
    }
}

/**
 * bookId 兜底注入纯规则（Q-843；纯 JVM 可测，签名不持 Activity / Context / 任何 Android 类型）。
 *
 * 〔为什么收口在转发点而非四个入口〕
 * 点字请求由页面渲染域 `ContentTextView` 四处构造（YEAR / PERSON / PLACE / CHAR），
 * 逐个填 `bookId` 既扩面又会与页面渲染域冲突；`openReaderSheet` 是这些入口抛向宿主的
 * 唯一收口回调，在此一处补注入即覆盖全部入口，渲染域代码零改动。
 *
 * 〔规则〕
 * 1. 当前书 `bookUrl` 非空、请求 `bookId` 为 null 或纯空白 → 用 bookUrl 覆盖；
 * 2. 请求 `bookId` 已有非空值 → 原样保留，不覆盖；
 * 3. `bookUrl` 为 null 或纯空白 → 请求原样转发，`bookId` 保持原值（含 null），不写入空串。
 */
/** 外部检索结果 → 壳内命中快照；只搬运展示字段，不复制 Spanned 渲染。 */
private fun SearchResult.toBookSearchHit(): BookSearchHit = BookSearchHit(
    chapterIndex = chapterIndex,
    chapterTitle = chapterTitle,
    pageIndex = pageIndex,
    snippet = resultText,
    query = query,
)

internal fun withBookIdFallback(
    request: ReaderDetailRequest,
    bookUrl: String?,
): ReaderDetailRequest {
    val currentUrl = bookUrl?.takeIf { it.isNotBlank() } ?: return request
    if (!request.bookId.isNullOrBlank()) return request
    return request.copy(bookId = currentUrl)
}