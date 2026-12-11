package io.legado.app.ui.book.read.ink

import android.content.BroadcastReceiver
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
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookHighlight
import io.legado.app.data.appDb
import io.legado.app.data.entities.Bookmark
import io.legado.app.data.entities.BookProgress
import io.legado.app.help.bubble.BubbleResolver
import io.legado.app.help.bubble.NotebookStore
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.ui.book.read.page.provider.ChapterProvider
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.book.read.ReadBookViewModel
import io.legado.app.ui.book.read.sharecard.ShareCardExporter
import io.legado.app.ui.book.read.sharecard.ShareCardFlow
import io.legado.app.ui.book.read.sharecard.ShareCardInput
import io.legado.app.ui.book.read.sharecard.ShareCardPreviewSheet
import io.legado.app.ui.book.read.sharecard.ShareWatermarkConfig
import io.legado.app.ui.book.read.page.ContentTextView
import io.legado.app.ui.book.read.page.ReaderDetailRequest
import io.legado.app.ui.book.read.page.delegate.PageDelegate
import io.legado.app.ui.book.read.page.provider.TextPageFactory
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.utils.eventObservable
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.sendToClip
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
 */
class InkReadActivity : AppCompatActivity(), ContentTextView.CallBack {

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

    /**
     * 内容编辑面板状态与数据桥（B31 承接件第 1 件）。
     * 菜单通道 [onMenu] 打开本面板；草稿 / 搜索 / 离场确认状态在 [contentEditState]，
     * 磁盘 / 书源读写收口在 [contentEditStore]，本 Activity 只做状态搬运与回调接线。
     */
    private val contentEditState = InkContentEditState()
    private val contentEditStore = InkContentEditStore()

    /**
     * 正文样式面板开合协调位（与内容编辑面板互斥，两侧不同时在场）。
     * 样式面板无草稿，进程重建回落到关闭态即可；真实开合位在 [InkPanelMutexState]，
     * 不再用 Composition-local 布尔自写自读，便于接缝层直接读位断言互斥。
     */
    private val panelMutex = InkPanelMutexState()

    /** 进程重建后是否已带草稿恢复；带草稿则跳过二次磁盘加载，避免覆盖未保存改动。 */
    private var editRestoredWithDraft = false

    /**
     * 点字详情半屏宿主接线件（B1；Q-832 抽出同目录 [ReaderSheetHost]）：覆盖层挂载 /
     * 开合闸 / 只读快照收口在该件内；状态持有者纯层不持 Activity，摘层收口见 [ReaderSheetHost.release]。
     */
    private val readerSheetHost = ReaderSheetHost(this)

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

            // 「更多」菜单在场态；样式面板开合位在宿主字段 [panelMutex]（与编辑面板互斥）。
            var moreMenuVisible by remember { mutableStateOf(false) }
            // 书摘卡预览：非空即在场（数据自身就是可见态，避免「可见但没内容」的空白卡）。
            var sharePreviewInput by remember { mutableStateOf<ShareCardInput?>(null) }

            InkReaderBook(
                onCatalog = { tocLauncher.launch(ReadBook.book?.bookUrl.orEmpty()) },
                onTts = { runCatching { ReadAloud.play(this@InkReadActivity) } },
                // 菜单通道：打开「更多」半屏菜单（内容编辑 / 正文样式）；面板跳转回调在下方覆盖层收口。
                onMenu = { moreMenuVisible = true },
                // 对照阅读：只读拉起并行对照面板宿主；不回写进度 / 字号 / 主题 / 翻页模式，正文与批注由目标 Activity 自 ReadBook 现读。
                onParallelReading = {
                    startActivity(Intent(this@InkReadActivity, ParallelReadingActivity::class.java))
                },
                onSeek = { fraction -> controller.seekTo(fraction) },
                controller = controller,
                onFallback = fallbackHandler,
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

            // 「更多」菜单半屏：条目跳转内容编辑 / 正文样式，复用既有 InkHalfSheet 容器。
            InkMoreMenuSheet(
                visible = moreMenuVisible,
                onDismiss = { moreMenuVisible = false },
                onOpenContentEdit = {
                    moreMenuVisible = false
                    openContentEdit()
                },
                onOpenStyle = {
                    // 互斥收口：菜单先收，样式面板位置真；编辑面板未在场（菜单为唯一场外入口）。
                    moreMenuVisible = false
                    panelMutex.openStyle()
                },
                onAddBookmark = {
                    moreMenuVisible = false
                    addBookmarkAtCurrentPage()
                },
                onOpenShareCard = {
                    moreMenuVisible = false
                    // 摘当前页文字：页首字位置只有引擎知道，故经控制器出页缝取，不截整章正文。
                    openShareCardPreview()
                },
            )

            // 书摘卡半屏：真实离屏位图实时预览；空摘录由预览件出确定兜底，不产空卡。
            sharePreviewInput?.let { input ->
                ShareCardPreviewSheet(
                    visible = true,
                    input = input,
                    watermark = ShareWatermarkConfig(enabled = true),
                    onDismiss = { sharePreviewInput = null },
                    onExport = { cfg -> exportShareCard(input, cfg) },
                    onCopyPlain = { copySharePlain(input) },
                )
            }

            // 正文样式面板覆盖层：拖动经 onStyleChanged 走既有样式变更 / 重组路径；关闭收口并落盘。
            InkStylePanelSheet(
                visible = panelMutex.styleVisible,
                onDismiss = {
                    panelMutex.closeStyle()
                    persistStyle()
                },
                onStyleChanged = { applyStyleChange() },
            )
        }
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
    }

    override fun onStop() {
        // 离开阅读上下文落盘一次（Q-763）：后台线程写私有目录，异常静默兜底，不阻塞退出链路。
        lifecycleScope.launch(Dispatchers.IO) {
            AppearanceStore.persist(applicationContext)
        }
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
        syncDialog?.dismiss()
        syncDialog = null
        ReadBook.unregister(readCallback)
        // 控制器摘挂回路（B4-05 验收遗留 O1）：清两级缓存 / 引擎缓存与 View 监听闭包，
        // 避免控制器闭包持有已销毁宿主；ReadBook 全局单例反注册在上一行已完成。
        if (::controller.isInitialized) controller.release()
        super.onDestroy()
    }

    // ── 内容编辑面板接线（B31 承接件第 1 件） ──────────────────────────────

    /** 菜单入口：从 [ReadBook] 取当前书 / 章 / 标题构造编辑目标，打开面板并回读磁盘正文。 */
    private fun openContentEdit() {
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

    /**
     * 在当前阅读位置落一条书签（长计划 N-042）。
     *
     * 位置取 `ReadBook.durChapterPos`（章内字符偏移，与排版无关），摘录取当前页首 24 字；
     * 同章同偏移 ±1 字视为同一处，连点两下只落一条——否则列表里会出现两条一模一样的书签。
     */
    private fun addBookmarkAtCurrentPage() {
        val book = ReadBook.book
        val chapter = ReadBook.curTextChapter
        val anchor = BookmarkAnchor.build(
            chapterIndex = ReadBook.durChapterIndex,
            chapterPos = ReadBook.durChapterPos,
            chapterName = chapter?.title,
            pageText = controller.currentPagePlainText(),
        )
        lifecycleScope.launch {
            val duplicate = withContext(Dispatchers.IO) {
                appDb.bookmarkDao.all.any {
                    it.bookName == book?.name &&
                        it.chapterIndex == anchor.chapterIndex &&
                        kotlin.math.abs(it.chapterPos - anchor.chapterPos) <= BookmarkAnchor.SAME_SPOT_TOLERANCE
                }
            }
            if (duplicate) {
                Toast.makeText(this@InkReadActivity, "这一处已经有书签", Toast.LENGTH_SHORT).show()
                return@launch
            }
            withContext(Dispatchers.IO) {
                appDb.bookmarkDao.insert(
                    Bookmark(
                        bookName = book?.name.orEmpty(),
                        bookAuthor = book?.author.orEmpty(),
                        chapterIndex = anchor.chapterIndex,
                        chapterPos = anchor.chapterPos,
                        chapterName = anchor.chapterName,
                        bookText = anchor.excerpt,
                    ),
                )
            }
            Toast.makeText(this@InkReadActivity, "已加书签", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 打开书摘卡预览半屏：摘当前页纯文本装配 [ShareCardInput]；页文字为空给确定提示，
     * 不进预览、不产空卡。书名 / 作者 / 章节 / 进度全部经 [ReadBook] 现读，不在此复制排版逻辑。
     */
    private fun openShareCardPreview() {
        val excerpt = controller.currentPagePlainText()
        if (excerpt.isNullOrBlank()) {
            Toast.makeText(this@InkReadActivity, "这一页没有可摘的文字", Toast.LENGTH_SHORT).show()
            return
        }
        val book = ReadBook.book
        sharePreviewInput = ShareCardInput(
            bookTitle = book?.name.orEmpty(),
            author = book?.author.orEmpty(),
            chapterTitle = ReadBook.curTextChapter?.title.orEmpty(),
            excerpt = excerpt,
            progressText = shareProgressText(),
        )
    }

    /** 进度脚注文案：章节序 / 总章数；章数未知回落空串，不在脚注印 0/0。 */
    private fun shareProgressText(): String {
        val book = ReadBook.book ?: return ""
        val total = book.totalChapterNum
        return if (total > 0) "第 ${ReadBook.durChapterIndex + 1}/$total 章" else ""
    }

    /**
     * 主导出链：预览确认后走 [ShareCardFlow.export] 同一条装配 → 离屏渲染 → 落盘 → 系统分享；
     * 成功条目交 [ShareCardExporter.shareImages] 拉起选择器；图片通道落空回落剪贴板纯文本，
     * 不伪造成功回执、不抛崩。
     */
    private fun exportShareCard(input: ShareCardInput, watermark: ShareWatermarkConfig) {
        lifecycleScope.launch {
            val result = ShareCardFlow.export(this@InkReadActivity, input, watermark)
            if (result.items.isNotEmpty()) {
                ShareCardExporter.shareImages(this@InkReadActivity, result.items)
                sharePreviewInput = null
            } else {
                sendToClip(plainTextOf(input))
                toastOnUi(result.failureReason ?: "图片导出失败，书摘文字已复制")
            }
        }
    }

    /** 纯文本兜底：复制书摘四要素到剪贴板（无障碍 / 图片通道不可用时的唯一发出路径）。 */
    private fun copySharePlain(input: ShareCardInput) {
        sendToClip(plainTextOf(input))
        toastOnUi("书摘文字已复制")
    }

    /** 书摘纯文本拼装：书名 / 章节 / 正文 / 进度，缺段不落空分隔符。 */
    private fun plainTextOf(input: ShareCardInput): String = buildString {
        append("《").append(input.bookTitle).append("》")
        if (input.chapterTitle.isNotBlank()) append('\n').append(input.chapterTitle)
        append('\n').append(input.excerpt)
        if (input.progressText.isNotBlank()) append('\n').append(input.progressText)
    }

    /**
     * 纯文本分享（书摘卡无图通道时的兜底，也是无障碍用户唯一能用的分享路径）。
     * 用系统选择器而不是内置分享面板：不引第三方 SDK，也不再造一套分享 UI。
     */
    private fun sharePlainText(text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { startActivity(Intent.createChooser(send, "分享书摘")) }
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

    /**
     * 正文样式变更后的重组（既有样式变更路径，对照旧 ReadStyleDialog 的 UP_CONFIG(8,5)）：
     * 先 [ChapterProvider.upStyle] 按新配置刷新排版度量（行距 / 标题间距 / 字号画笔），
     * 再 [ReadBook.loadContent] 重建当前章分页；章正文就绪由 ReadBook 回调 upContent 回源
     * [refreshFromReadBook] → 控制器 syncChapterFromReadBook 重排上屏，不只改配置对象不刷新。
     */
    private fun applyStyleChange() {
        ChapterProvider.upStyle()
        ReadBook.loadContent(ReadBook.durChapterIndex, resetPageOffset = false)
    }

    /**
     * 样式面板关闭后落盘（沿用旧 ReadStyleDialog / TipConfigDialog 现存写回口径）：
     * [ReadBookConfig.save] 后台把 configList + shareConfig 序列化回 readConfig.json /
     * shareReadConfig.json；[ReadTipConfig] 提示字号写入同一 config，随此一并持久化。
     */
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
    }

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

    override fun upSelectedStart(x: Float, y: Float, top: Float) = Unit

    override fun upSelectedEnd(x: Float, y: Float) = Unit

    override fun onImageLongPress(x: Float, y: Float, src: String) = Unit

    override fun onCancelSelect() = Unit

    override fun onLongScreenshotTouchEvent(event: MotionEvent): Boolean = false

    override fun oldClickImg(src: String): Boolean = false

    override fun clickImg(click: String, src: String) = Unit

    override fun onReviewClick(paragraphNum: Int, count: Int, chapterIndex: Int) = Unit

    override fun onHighlightClick(highlight: BookHighlight, x: Float, y: Float) = Unit

    override fun onHighlightRuleClick(ruleId: Long, x: Float, y: Float) = Unit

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
internal fun withBookIdFallback(
    request: ReaderDetailRequest,
    bookUrl: String?,
): ReaderDetailRequest {
    val currentUrl = bookUrl?.takeIf { it.isNotBlank() } ?: return request
    if (!request.bookId.isNullOrBlank()) return request
    return request.copy(bookId = currentUrl)
}
