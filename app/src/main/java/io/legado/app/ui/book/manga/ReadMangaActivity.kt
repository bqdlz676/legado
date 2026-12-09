package io.legado.app.ui.book.manga

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.core.view.doOnNextLayout
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.integration.recyclerview.RecyclerViewPreloader
import com.bumptech.glide.request.target.Target.SIZE_ORIGINAL
import com.bumptech.glide.util.FixedPreloadSizeProvider
import io.legado.app.BuildConfig
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookProgress
import io.legado.app.data.entities.BookSource
import io.legado.app.databinding.ViewLoadMoreBinding
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.isImage
import io.legado.app.help.book.isPdf
import io.legado.app.help.book.removeType
import io.legado.app.help.config.AppConfig
import io.legado.app.help.storage.Backup
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.CacheBook
import io.legado.app.model.ReadManga
import io.legado.app.model.localBook.PdfFile
import io.legado.app.receiver.NetworkChangedListener
import io.legado.app.ui.book.changesource.ChangeBookSourceDialog
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.book.manga.config.MangaColorFilterConfig
import io.legado.app.ui.book.manga.config.MangaColorFilterDialog
import io.legado.app.ui.book.manga.config.MangaEpaperDialog
import io.legado.app.ui.book.manga.config.MangaFooterConfig
import io.legado.app.ui.book.manga.config.MangaFooterSettingDialog
import io.legado.app.ui.book.manga.entities.BaseMangaPage
import io.legado.app.ui.book.manga.entities.MangaPage
import io.legado.app.ui.book.manga.ink.MangaChapterOption
import io.legado.app.ui.book.manga.ink.MangaFallbackKind
import io.legado.app.ui.book.manga.ink.MangaOptionRow
import io.legado.app.ui.book.manga.ink.MangaReaderShell
import io.legado.app.ui.book.manga.ink.MangaShellActions
import io.legado.app.ui.book.manga.ink.MangaUiState
import io.legado.app.ui.book.manga.recyclerview.MangaAdapter
import io.legado.app.ui.book.manga.recyclerview.MangaLayoutManager
import io.legado.app.ui.book.manga.recyclerview.ScrollTimer
import io.legado.app.ui.book.manga.recyclerview.WebtoonFrame
import io.legado.app.ui.book.manga.recyclerview.WebtoonRecyclerView
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.number.NumberPickerDialog
import io.legado.app.ui.widget.recycler.LoadMoreView
import io.legado.app.utils.ACache
import io.legado.app.utils.GSON
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.fastBinarySearch
import io.legado.app.utils.findCenterViewPosition
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getCompatColor
import io.legado.app.utils.gone
import io.legado.app.utils.observeEvent
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.toggleSystemBar
import io.legado.app.utils.visible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DecimalFormat
import kotlin.math.ceil

/**
 * 落文 · 漫画阅读宿主（界面层已整体换成 Compose 新壳，阅读链路原样保留）。
 *
 * 职责切分：
 *  - 阅读逻辑（书 / 章 / 页加载、图片 Glide 分页、缩放、横排、预下载、进度同步）仍在
 *  [ReadManga] 模型、[ReadMangaViewModel]、recyclerview 包内，本类不复制、不改写；
 *  - 本类只做：引擎视图装配、模型真值 → [MangaUiState] 单向搬运、壳动作回调接线、生命周期收口；
 *  - 界面全部由 [MangaReaderShell] Compose 自绘，旧横排 View 菜单体系整体废弃。
 *
 * 保留能力：打开 / 翻页 / 切章 / 双击与双指缩放 / 长按存图 / 横竖排 / 电纸 / 灰度 /
 * 自动翻页 / 自动滚动 / 预下载 / 换源 / 目录 / 刷新 / 下载，行为对齐原版。
 */
class ReadMangaActivity : AppCompatActivity(),
    ReadManga.Callback, ChangeBookSourceDialog.CallBack, MangaColorFilterDialog.Callback,
    ScrollTimer.ScrollCallback, MangaEpaperDialog.Callback {

    // ── 既有分页 / 缩放引擎（逻辑层，原样保留；仅在宿主装配，不做界面改写） ──
    private val mLayoutManager by lazy { MangaLayoutManager(this) }
    private val mAdapter: MangaAdapter by lazy { MangaAdapter(this) }
    private val mSizeProvider by lazy {
        FixedPreloadSizeProvider<Any>(resources.displayMetrics.widthPixels, SIZE_ORIGINAL)
    }
    private val mPagerSnapHelper: PagerSnapHelper by lazy { PagerSnapHelper() }
    private val webtoonFrame by lazy { WebtoonFrame(this) }
    private val recyclerView by lazy { WebtoonRecyclerView(this) }

    private lateinit var mMangaFooterConfig: MangaFooterConfig
    private val mLabelBuilder by lazy { StringBuilder() }

    private var mRecyclerViewPreloader: RecyclerViewPreloader<Any>? = null
    private val networkChangedListener by lazy { NetworkChangedListener(this) }

    private var justInitData: Boolean = false
    private var contentUpdateId = 0
    private var syncDialog: AlertDialog? = null

    private val mScrollTimer by lazy {
        ScrollTimer(this, recyclerView, lifecycleScope).apply {
            setSpeed(AppConfig.mangaAutoPageSpeed)
        }
    }
    private var enableAutoScrollPage = false
    private var enableAutoScroll = false
    private val mLinearInterpolator by lazy { LinearInterpolator() }

    private val loadMoreView by lazy {
        LoadMoreView(this).apply {
            setBackgroundColor(getCompatColor(R.color.book_ant_10))
            setLoadingColor(R.color.white)
            setLoadingTextColor(R.color.white)
        }
    }

    /** 壳可读状态：模型真值单向灌到这里，Compose 只观察。 */
    private val uiState = MangaUiState()

    /** 壳动作桥：面板 / 浮层事件统一回传本类，取数落库不泄漏到 Compose 层。 */
    private val actions = object : MangaShellActions {
        override fun onToggleMenu(open: Boolean) = setMenuOpen(open)
        override fun onOpenCatalog() { closePanel(); tocActivity.launch(ReadManga.book?.bookUrl.orEmpty()) }
        // 接口动作回 Unit；模型翻章返回的布尔（是否翻得动）就地忽略，翻不动时模型内部已不动作。
        override fun onPrevChapter() { ReadManga.moveToPrevChapter() }
        override fun onNextChapter() { ReadManga.moveToNextChapter() }
        override fun onChangeSource() {
            ReadManga.book?.let { showDialogFragment(ChangeBookSourceDialog(it.name, it.author)) }
        }
        override fun onOpenBookInfo() = openBookInfo()
        override fun onRefresh() { showLoading(); ReadManga.book?.let { viewModel.refreshContentDur(it) } }
        // 批量下载：打开章节多选面板；章节快照由宿主从章节库灌入，确认后走既有缓存链路。
        override fun onDownload() = openDownloadPanel()
        override fun onDownloadChapters(indexes: List<Int>) = startDownloadChapters(indexes)
        // 取消本书在途批量缓存：按书走既有 remove 链路，已落盘章节保留。
        override fun onCancelDownload() = cancelBatchDownload()
        // 缓存当前章：与批量面板并存，只回填当前章图片，不替代批量下载。
        override fun onDownloadCurrentChapter() = triggerDownload()
        override fun onOpenColorFilter() = showDialogFragment(MangaColorFilterDialog())
        override fun onOpenFooterConfig() = showDialogFragment(MangaFooterSettingDialog())
        override fun onOpenEpaperThreshold() = showDialogFragment(MangaEpaperDialog())
        override fun onRetry() = retryLoad()
        override fun onSeek(fraction: Float) = seekTo(fraction)
        override fun onOption(key: String) = handleOption(key)
        override fun onDismissPanel() = setMenuOpen(false)
        override fun onDismissDownloadPanel() { uiState.downloadPanelVisible = false }
    }

    // 打开目录返回选择章节结果
    private val tocActivity = registerForActivityResult(TocActivityResult()) {
        it?.let {
            val pdfPage = it[TocActivityResult.PDF_PAGE_INDEX] as Int
            val position = if (ReadManga.book?.isPdf == true && pdfPage >= 0) {
                pdfPage % PdfFile.PAGE_SIZE
            } else it[1] as Int
            viewModel.openChapter(it[0] as Int, position)
        }
    }
    // 选保存图片目录
    private val selectImageDir = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            ACache.get().put(AppConst.imagePathKey, uri.toString())
            viewModel.saveImage(it.value, uri)
        }
    }
    // 打开书籍详情返回：书被删除则回传结果码并收口本页；否则回填当前内容。
    private val bookInfoActivity =
        registerForActivityResult(StartActivityContract(BookInfoActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                setResult(RESULT_DELETED)
                super.finish()
            } else {
                ReadManga.loadOrUpContent()
            }
        }

    val viewModel: ReadMangaViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        upLayoutInDisplayCutoutMode()
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this) { finish() }
        ReadManga.register(this)
        upSystemUiVisibility(false)
        initEngineViews()
        observeLiveBus()
        mMangaFooterConfig =
            GSON.fromJsonObject<MangaFooterConfig>(AppConfig.mangaFooterConfig).getOrNull()
                ?: MangaFooterConfig()

        setContent {
            MangaReaderShell(
                engineView = webtoonFrame,
                state = uiState,
                actions = actions,
            )
        }
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        viewModel.initData(intent)
        justInitData = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.initData(intent)
    }

    /**
     * 装配既有引擎视图：RecyclerView + 布局管理器 + 预加载 + 翻页吸附 + 手势回调。
     * 这套装配与旧 initRecyclerView 同口径，只是视图由代码 new 出、挂进 Compose AndroidView。
     */
    private fun initEngineViews() {
        val mangaColorFilter =
            GSON.fromJsonObject<MangaColorFilterConfig>(AppConfig.mangaColorFilter).getOrNull()
                ?: MangaColorFilterConfig()
        mAdapter.run {
            setMangaImageColorFilter(mangaColorFilter)
            enableMangaEInk(AppConfig.enableMangaEInk, AppConfig.mangaEInkThreshold)
            enableGray(AppConfig.enableMangaGray)
        }
        setHorizontalScroll(AppConfig.enableMangaHorizontalScroll)

        recyclerView.run {
            adapter = mAdapter
            itemAnimator = null
            layoutManager = mLayoutManager
            setHasFixedSize(true)
            setDisableClickScroll(AppConfig.disableClickScroll)
            setDisableMangaScale(AppConfig.disableMangaScale)
            setRecyclerViewPreloader(AppConfig.mangaPreDownloadNum)
            setPreScrollListener { _, _, _, position ->
                // requested page 布局完成前，回调仍描述旧页；与旧实现同口径跳过加载遮罩期。
                if (!uiState.loading && mAdapter.isNotEmpty()) {
                    val item = mAdapter.getItem(position)
                    if (item is BaseMangaPage) {
                        ReadManga.durChapterPos = if (item is MangaPage) {
                            item.index
                        } else {
                            (item.index - 1).coerceAtLeast(0)
                        }
                        if (ReadManga.durChapterIndex < item.chapterIndex) {
                            ReadManga.moveToNextChapter()
                        } else if (ReadManga.durChapterIndex > item.chapterIndex) {
                            ReadManga.moveToPrevChapter()
                        } else {
                            ReadManga.curPageChanged()
                        }
                        if (item is MangaPage) upInfoBar(item)
                    }
                }
            }
            longTapListener = { event ->
                if (!AppConfig.mangaLongClickSaveImage) {
                    false
                } else {
                    val position = findChildViewUnder(event.x, event.y)
                        ?.let { getChildAdapterPosition(it) } ?: RecyclerView.NO_POSITION
                    (mAdapter.getItem(position) as? MangaPage)?.let {
                        saveImage(it.mImageUrl)
                        true
                    } ?: false
                }
            }
        }
        webtoonFrame.addView(
            recyclerView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        webtoonFrame.run {
            onTouchMiddle {
                // 中间点按开合浮层；加载遮罩期不响应，避免与首屏加载抢手势。
                if (!uiState.overlayVisible && !uiState.loading) setMenuOpen(true)
            }
            onNextPage { scrollToNext() }
            onPrevPage { scrollToPrev() }
        }
        mAdapter.addFooterView { ViewLoadMoreBinding.bind(loadMoreView) }
        loadMoreView.setOnClickListener {
            if (!loadMoreView.isLoading && ReadManga.hasNextChapter) {
                loadMoreView.startLoad()
                ReadManga.loadOrUpContent()
            }
        }
        loadMoreView.gone()
    }

    /** 订阅全局事件（页脚配置变更等）；基类不再代调，由宿主在 onCreate 显式收口。 */
    private fun observeLiveBus() {
        observeEvent<MangaFooterConfig>(EventBus.UP_MANGA_CONFIG) {
            mMangaFooterConfig = it
            val item = mAdapter.getItem(recyclerView.findCenterViewPosition())
            upInfoBar(item)
        }
        // 缓存队列 / 在途态变化（入队、完成、取消、服务心跳）后回填本书批量在途态，驱动取消入口显隐。
        observeEvent<String>(EventBus.UP_DOWNLOAD) { refreshDownloadRunning() }
    }

    /** 回填本书是否有手动批量缓存在途；只认本书模型的 manual 工作态，阅读预取借阅票不计入。 */
    private fun refreshDownloadRunning() {
        val book = ReadManga.book
        uiState.downloadRunning = if (book == null) {
            false
        } else {
            CacheBook.cacheBookMap[book.bookUrl]?.hasManualWork() == true
        }
    }

    // ── ReadManga.Callback：模型内容回填到壳状态 ──

    override fun upContent() {
        lifecycleScope.launch {
            val updateId = ++contentUpdateId
            uiState.bookName = ReadManga.book?.name.orEmpty()
            val data = ReadManga.mangaContents
            val pos = data.pos
            val list = data.items
            val curFinish = data.curFinish
            val nextFinish = data.nextFinish
            mAdapter.submitList(list) {
                if (uiState.loading && curFinish) {
                    upInfoBar(list.getOrNull(pos))
                    mLayoutManager.scrollToPositionWithOffset(pos, 0)
                    recyclerView.doOnNextLayout {
                        if (updateId == contentUpdateId) {
                            uiState.loading = false
                            loadMoreView.visible()
                            // 章节为空：出空态兜底画面，不留白屏。
                            uiState.fallback = if (mAdapter.isEmpty()) MangaFallbackKind.EMPTY else MangaFallbackKind.NONE
                        }
                    }
                }
                if (curFinish) {
                    when {
                        !ReadManga.hasNextChapter -> loadMoreView.noMore("暂无章节了！")
                        nextFinish -> loadMoreView.stopLoad()
                        else -> loadMoreView.startLoad()
                    }
                }
            }
        }
    }

    /**
     * 由当前页构造底部页码文案与总进度；口径沿用旧 InfoBar 的 MangaFooterConfig 取舍。
     * 文案 / 进度同时灌入 [uiState]，壳只负责呈现，不重算格式。
     */
    private fun upInfoBar(page: Any?) {
        if (page !is MangaPage) return
        val chapterIndex = page.chapterIndex
        val chapterSize = page.chapterSize
        val chapterPos = page.index
        val imageCount = page.imageCount
        val chapterName = page.mChapterName
        uiState.chapterTitle = chapterName

        mLabelBuilder.clear()
        mMangaFooterConfig.run {
            if (!hideChapterName) mLabelBuilder.append(chapterName).append(" ")

            if (!hidePageNumber) {
                if (!hidePageNumberLabel) mLabelBuilder.append(getString(R.string.manga_check_page_number))
                mLabelBuilder.append("${chapterPos + 1}/${imageCount}").append(" ")
            }
            if (!hideChapter) {
                if (!hideChapterLabel) mLabelBuilder.append(getString(R.string.manga_check_chapter))
                mLabelBuilder.append("${chapterIndex + 1}/${chapterSize}").append(" ")
            }
            if (!hideProgressRatio) {
                if (!hideProgressRatioLabel) mLabelBuilder.append(getString(R.string.manga_check_progress))
                val percent = when {
                    chapterSize == 0 || imageCount == 0 && chapterIndex == 0 -> "0.0%"
                    imageCount == 0 -> DecimalFormat("0.0%").format((chapterIndex + 1.0f) / chapterSize)
                    else -> {
                        var pct = DecimalFormat("0.0%").format(
                            chapterIndex * 1.0f / chapterSize + 1.0f /
                                chapterSize * (chapterPos + 1) / imageCount.toDouble()
                        )
                        if (pct == "100.0%" && (chapterIndex + 1 != chapterSize || chapterPos + 1 != imageCount)) {
                            pct = "99.9%"
                        }
                        pct
                    }
                }
                mLabelBuilder.append(percent)
            }
        }
        uiState.infoLabel = mLabelBuilder.toString().trim()

        val fraction = if (chapterSize == 0) {
            0f
        } else {
            val pageRatio = if (imageCount == 0) 0f else (chapterPos + 1f) / imageCount
            ((chapterIndex + pageRatio) / chapterSize).coerceIn(0f, 1f)
        }
        uiState.progress = fraction
    }

    override fun onResume() {
        super.onResume()
        ReadManga.readStartTime = System.currentTimeMillis()
        networkChangedListener.register()
        networkChangedListener.onNetworkChanged = {
            // 联网恢复且非首屏初始化、已在书架时同步进度（与旧实现同口径）。
            if (AppConfig.syncBookProgressPlus && NetworkUtils.isAvailable() && !justInitData && ReadManga.inBookshelf) {
                // 具名入参绑定 newProgressAction，避免尾参 lambda 位置歧义导致进度类型推不出。
                ReadManga.syncProgress(newProgressAction = { progress -> sureNewProgress(progress) })
            }
        }
        if (enableAutoScrollPage) mScrollTimer.isEnabledPage = true
        if (enableAutoScroll) mScrollTimer.isEnabled = true
    }

    override fun onPause() {
        super.onPause()
        ReadManga.upReadTime()
        if (ReadManga.inBookshelf) {
            ReadManga.saveRead()
            if (!BuildConfig.DEBUG) {
                if (AppConfig.syncBookProgressPlus) ReadManga.syncProgress() else ReadManga.uploadProgress()
            }
        }
        if (!BuildConfig.DEBUG) Backup.autoBack(this)
        ReadManga.cancelPreDownloadTask()
        networkChangedListener.unRegister()
        mScrollTimer.isEnabledPage = false
        mScrollTimer.isEnabled = false
    }

    override fun loadFail(msg: String, retry: Boolean) {
        lifecycleScope.launch {
            if (uiState.loading) {
                uiState.loading = false
                // 断网与加载失败分流：离线走离线兜底，其余走失败兜底；二者都带画面不白屏。
                uiState.fallback = if (!NetworkUtils.isAvailable()) MangaFallbackKind.OFFLINE else MangaFallbackKind.ERROR
                uiState.fallbackMessage = msg
                uiState.fallbackRetryable = retry
            } else {
                loadMoreView.error(null, "加载失败，点击重试")
            }
        }
    }

    override fun onDestroy() {
        ReadManga.unregister(this)
        super.onDestroy()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        Glide.get(this).clearMemory()
    }

    override fun sureNewProgress(progress: BookProgress) {
        syncDialog?.dismiss()
        syncDialog = alert(R.string.get_book_progress) {
            setMessage(R.string.cloud_progress_exceeds_current)
            okButton { ReadManga.setProgress(progress) }
            noButton()
        }
    }

    override fun showLoading() {
        lifecycleScope.launch {
            contentUpdateId++
            uiState.loading = true
            uiState.fallback = MangaFallbackKind.NONE
        }
    }

    override fun startLoad() {
        lifecycleScope.launch { loadMoreView.startLoad() }
    }

    override fun scrollBy(distance: Int) {
        val horizontal = mLayoutManager.orientation == LinearLayoutManager.HORIZONTAL
        val direction = if (mLayoutManager.reverseLayout) -1 else 1
        if (if (horizontal) !recyclerView.canScrollHorizontally(direction)
            else !recyclerView.canScrollVertically(1)) {
            return
        }
        val time = ceil(16f / distance * 10000).toInt()
        recyclerView.smoothScrollBy(
            if (horizontal) 10000 * direction else 0,
            if (horizontal) 0 else 10000, mLinearInterpolator, time,
        )
    }

    override fun scrollPage() = scrollToNext()

    override val oldBook: Book? get() = ReadManga.book

    override fun changeTo(
        source: BookSource,
        book: Book,
        toc: List<BookChapter>,
        onSuccess: () -> Unit,
    ) {
        if (book.isImage) {
            uiState.loading = true
            viewModel.changeTo(book, toc, onSuccess)
        } else {
            toastOnUi("所选择的源不是漫画源")
        }
    }

    override fun updateColorFilter(config: MangaColorFilterConfig) {
        mAdapter.setMangaImageColorFilter(config)
        updateWindowBrightness(config.l)
    }

    override fun updateEepaper(value: Int) {
        mAdapter.updateThreshold(value)
    }

    // ── 浮层开合 / 系统栏 / 定时器联动 ──

    private fun setMenuOpen(open: Boolean) {
        uiState.overlayVisible = open
        upSystemUiVisibility(open)
        rebuildOptions()
    }

    private fun closePanel() = setMenuOpen(false)

    private fun upSystemUiVisibility(menuIsVisible: Boolean) {
        toggleSystemBar(menuIsVisible)
        if (!menuIsVisible) recyclerView.requestFocus()
        if (enableAutoScroll) mScrollTimer.isEnabled = !menuIsVisible
        if (enableAutoScrollPage) mScrollTimer.isEnabledPage = !menuIsVisible
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val isDown = event.action == 0
        if (!uiState.overlayVisible && !uiState.loading) {
            val direction = when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> if (mLayoutManager.reverseLayout) 1 else -1
                KeyEvent.KEYCODE_DPAD_RIGHT -> if (mLayoutManager.reverseLayout) -1 else 1
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_PAGE_UP -> -1
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> 1
                KeyEvent.KEYCODE_SPACE -> if (event.isShiftPressed) -1 else 1
                else -> 0
            }
            if (direction != 0) {
                if (isDown) scrollPageTo(direction)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun setRecyclerViewPreloader(maxPreload: Int) {
        mRecyclerViewPreloader?.let { recyclerView.removeOnScrollListener(it) }
        mRecyclerViewPreloader = RecyclerViewPreloader(
            Glide.with(this), mAdapter, mSizeProvider, maxPreload
        )
        recyclerView.addOnScrollListener(mRecyclerViewPreloader!!)
    }

    private fun setHorizontalScroll(enable: Boolean) {
        val anchor = recyclerView.currentPagePosition()
        val resumeAutoScroll = enableAutoScroll && !uiState.overlayVisible
        if (resumeAutoScroll) mScrollTimer.isEnabled = false
        recyclerView.stopScroll()
        mPagerSnapHelper.attachToRecyclerView(null)
        mAdapter.isHorizontal = enable
        recyclerView.layoutDirection = View.LAYOUT_DIRECTION_LTR
        mLayoutManager.orientation = if (enable) LinearLayoutManager.HORIZONTAL else LinearLayoutManager.VERTICAL
        mLayoutManager.reverseLayout = enable && AppConfig.mangaRightToLeft
        webtoonFrame.rightToLeft = mLayoutManager.reverseLayout
        if (anchor != RecyclerView.NO_POSITION) {
            mLayoutManager.scrollToPositionWithOffset(anchor, 0)
            recyclerView.doOnNextLayout {
                updatePageSnap()
                if (resumeAutoScroll) mScrollTimer.isEnabled = true
            }
        } else {
            updatePageSnap()
            if (resumeAutoScroll) mScrollTimer.isEnabled = true
        }
    }

    private fun updatePageSnap() {
        val snap = AppConfig.enableMangaHorizontalScroll && !enableAutoScroll &&
            !AppConfig.disableHorizontalPageSnap && !AppConfig.disableMangaPageAnim
        mPagerSnapHelper.attachToRecyclerView(if (snap) recyclerView else null)
    }

    private fun setDisableMangaScale(disable: Boolean) {
        webtoonFrame.disableMangaScale = disable
        recyclerView.disableMangaScale = disable
        if (disable) recyclerView.resetZoom()
    }

    private fun setDisableClickScroll(disable: Boolean) {
        webtoonFrame.disabledClickScroll = disable
    }

    private fun upLayoutInDisplayCutoutMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun scrollToNext() = scrollPageTo(1)
    private fun scrollToPrev() = scrollPageTo(-1)

    private fun scrollPageTo(direction: Int) {
        if (uiState.loading) return
        var dx = 0
        var dy = 0
        if (AppConfig.enableMangaHorizontalScroll) {
            val physicalDirection = if (mLayoutManager.reverseLayout) -direction else direction
            if (!recyclerView.canScrollHorizontally(physicalDirection)) return
            dx = recyclerView.run { width - paddingStart - paddingEnd } * physicalDirection
        } else {
            if (!recyclerView.canScrollVertically(direction)) return
            dy = recyclerView.run { height - paddingTop - paddingBottom } * direction
        }
        if (AppConfig.disableMangaPageAnim) recyclerView.scrollBy(dx, dy)
        else recyclerView.smoothScrollBy(dx, dy)
    }

    private fun showNumberPickerDialog(min: Int, title: String, initValue: Int, callback: (Int) -> Unit) {
        NumberPickerDialog(this)
            .setTitle(title)
            .setMaxValue(9999)
            .setMinValue(min)
            .setValue(initValue)
            .show { callback.invoke(it) }
    }

    override fun finish() {
        val book = ReadManga.book ?: return super.finish()
        if (ReadManga.inBookshelf) return super.finish()
        if (!AppConfig.showAddToShelfAlert) {
            viewModel.removeFromBookshelf { super.finish() }
        } else {
            alert(title = getString(R.string.add_to_bookshelf)) {
                setMessage(getString(R.string.check_add_bookshelf, book.name))
                okButton {
                    ReadManga.book?.removeType(BookType.notShelf)
                    ReadManga.book?.save()
                    ReadManga.inBookshelf = true
                    setResult(RESULT_OK)
                }
                noButton { viewModel.removeFromBookshelf { super.finish() } }
            }
        }
    }

    fun updateWindowBrightness(brightness: Int) {
        val layoutParams = window.attributes
        val normalizedBrightness = brightness.toFloat() / 255.0f
        layoutParams.screenBrightness = normalizedBrightness.coerceIn(0f, 1f)
        window.attributes = layoutParams
        window.decorView.postInvalidate()
    }

    // 页内跳转是宿主内部辅助方法（seekTo 调用），不在壳动作接口上暴露；故不加 override。
    private fun skipToPage(index: Int) {
        val durChapterIndex = ReadManga.durChapterIndex
        val itemPos = mAdapter.getItems().fastBinarySearch {
            val chapterIndex: Int
            val pageIndex: Int
            if (it is BaseMangaPage) {
                chapterIndex = it.chapterIndex
                pageIndex = it.index
            } else {
                error("unknown item type")
            }
            val delta = chapterIndex - durChapterIndex
            if (delta != 0) delta else pageIndex - index
        }
        if (itemPos > -1) {
            mLayoutManager.scrollToPositionWithOffset(itemPos, 0)
            upInfoBar(mAdapter.getItem(itemPos))
            ReadManga.durChapterPos = index
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> { scrollToPrev(); return true }
            KeyEvent.KEYCODE_VOLUME_DOWN -> { scrollToNext(); return true }
        }
        return super.onKeyDown(keyCode, event)
    }

    // ── 面板动作接线：把旧菜单开关映射到既有 AppConfig / 引擎通道 ──

    /** 目录面板开关行快照；开合面板或设置变更后重算，勾选态真值在 AppConfig。 */
    private fun rebuildOptions() {
        val rows = mutableListOf(
            MangaOptionRow("horizontal", "横向翻页", AppConfig.enableMangaHorizontalScroll),
            MangaOptionRow("rtl", "右起左排", AppConfig.mangaRightToLeft),
            MangaOptionRow("scale", "禁用缩放", AppConfig.disableMangaScale),
            MangaOptionRow("long_save", "长按存图", AppConfig.mangaLongClickSaveImage),
            MangaOptionRow("click_scroll", "禁用点按翻页", AppConfig.disableClickScroll),
            MangaOptionRow("gray", "灰度图片", AppConfig.enableMangaGray),
            MangaOptionRow("eink", "电纸模式", AppConfig.enableMangaEInk),
            MangaOptionRow("hide_title", "隐藏书名", AppConfig.hideMangaTitle),
            MangaOptionRow("auto_page", "自动翻页", enableAutoScrollPage),
            MangaOptionRow("auto_scroll", "自动滚动", enableAutoScroll),
            MangaOptionRow("snap", "横向不吸附", AppConfig.disableHorizontalPageSnap),
            MangaOptionRow("page_anim", "关闭翻页动画", AppConfig.disableMangaPageAnim),
            MangaOptionRow("preload_num", "预下载数量（${AppConfig.mangaPreDownloadNum}）"),
            MangaOptionRow("auto_speed", "自动翻页速度（${AppConfig.mangaAutoPageSpeed}s）"),
        )
        uiState.options = rows
    }

    /** 面板行点按分发；key 与 [rebuildOptions] 行一一对应。 */
    private fun handleOption(key: String) {
        when (key) {
            "horizontal" -> {
                AppConfig.enableMangaHorizontalScroll = !AppConfig.enableMangaHorizontalScroll
                setHorizontalScroll(AppConfig.enableMangaHorizontalScroll)
                mAdapter.notifyDataSetChanged()
            }
            "rtl" -> {
                AppConfig.mangaRightToLeft = !AppConfig.mangaRightToLeft
                setHorizontalScroll(AppConfig.enableMangaHorizontalScroll)
            }
            "scale" -> {
                AppConfig.disableMangaScale = !AppConfig.disableMangaScale
                setDisableMangaScale(AppConfig.disableMangaScale)
            }
            "long_save" -> AppConfig.mangaLongClickSaveImage = !AppConfig.mangaLongClickSaveImage
            "click_scroll" -> {
                AppConfig.disableClickScroll = !AppConfig.disableClickScroll
                setDisableClickScroll(AppConfig.disableClickScroll)
            }
            "gray" -> {
                AppConfig.enableMangaGray = !AppConfig.enableMangaGray
                // 灰度与电纸互斥（旧菜单同口径）：开灰度则关电纸。
                if (AppConfig.enableMangaGray) AppConfig.enableMangaEInk = false
                mAdapter.enableGray(AppConfig.enableMangaGray)
            }
            "eink" -> {
                AppConfig.enableMangaEInk = !AppConfig.enableMangaEInk
                if (AppConfig.enableMangaEInk) AppConfig.enableMangaGray = false
                mAdapter.enableMangaEInk(AppConfig.enableMangaEInk, AppConfig.mangaEInkThreshold)
            }
            // 隐藏书名：只翻既有 AppConfig 键；标题行在模型回填时按该键取舍，不另存副本。
            "hide_title" -> AppConfig.hideMangaTitle = !AppConfig.hideMangaTitle
            "auto_page" -> {
                enableAutoScrollPage = !enableAutoScrollPage
                mScrollTimer.isEnabledPage = enableAutoScrollPage
                if (enableAutoScrollPage) {
                    enableAutoScroll = false
                    mScrollTimer.isEnabled = false
                }
                updatePageSnap()
            }
            "auto_scroll" -> {
                enableAutoScroll = !enableAutoScroll
                mScrollTimer.isEnabled = enableAutoScroll
                if (enableAutoScroll) {
                    enableAutoScrollPage = false
                    mScrollTimer.isEnabledPage = false
                }
                updatePageSnap()
            }
            "snap" -> {
                AppConfig.disableHorizontalPageSnap = !AppConfig.disableHorizontalPageSnap
                updatePageSnap()
            }
            "page_anim" -> {
                AppConfig.disableMangaPageAnim = !AppConfig.disableMangaPageAnim
                updatePageSnap()
            }
            "preload_num" -> showNumberPickerDialog(0, getString(R.string.pre_download), AppConfig.mangaPreDownloadNum) {
                AppConfig.mangaPreDownloadNum = it
                setRecyclerViewPreloader(it)
            }
            "auto_speed" -> showNumberPickerDialog(
                1, getString(R.string.setting_manga_auto_page_speed), AppConfig.mangaAutoPageSpeed
            ) {
                AppConfig.mangaAutoPageSpeed = it
                mScrollTimer.setSpeed(it)
                if (enableAutoScrollPage) mScrollTimer.isEnabledPage = true
            }
        }
        rebuildOptions()
    }

    /** 兜底重试：清兜底态回到加载，走既有内容回填通道。 */
    private fun retryLoad() {
        uiState.fallback = MangaFallbackKind.NONE
        uiState.loading = true
        ReadManga.loadOrUpContent()
    }

    /** 按总进度比例跳章 / 页；超出当前章范围时回到对应章首页。 */
    private fun seekTo(fraction: Float) {
        val chapterSize = ReadManga.chapterSize
        if (chapterSize <= 0) return
        val targetChapter = (fraction * chapterSize).toInt().coerceIn(0, chapterSize - 1)
        if (targetChapter != ReadManga.durChapterIndex) {
            viewModel.openChapter(targetChapter, 0)
        } else {
            val chapter = ReadManga.curMangaChapter
            val imageCount = chapter?.imageCount ?: 0
            val page = (fraction * imageCount).toInt().coerceAtLeast(0)
            skipToPage(page)
        }
    }

    private fun saveImage(src: String) {
        val path = ACache.get().getAsString(AppConst.imagePathKey)
        if (path.isNullOrEmpty()) selectImageDir.launch { value = src }
        else viewModel.saveImage(src, path.toUri())
    }

    /** 缓存当前章节：走既有内容回填通道把当前章图片落到缓存；批量多章由面板另走缓存链路。 */
    private fun triggerDownload() {
        ReadManga.loadOrUpContent()
        toastOnUi("已开始缓存当前章节")
    }

    /**
     * 打开批量离线缓存面板：IO 线程灌章节快照（含每章已缓存标记），快照就绪后再展开面板。
     * 章节列表取既有章节库；已缓存探针与 CacheBook 链路同口径（BookHelp 图片缓存）。
     */
    private fun openDownloadPanel() {
        val book = ReadManga.book ?: return
        lifecycleScope.launch {
            val chapters = withContext(Dispatchers.IO) {
                appDb.bookChapterDao.getChapterList(book.bookUrl).map { chapter ->
                    MangaChapterOption(
                        index = chapter.index,
                        title = chapter.title,
                        cached = BookHelp.hasImageContent(book, chapter),
                    )
                }
            }
            uiState.downloadChapters = chapters
            uiState.downloadPanelVisible = true
        }
    }

    /**
     * 批量缓存：选中章节按连续段分组，逐段走既有 CacheBook 服务链路（与旧版离线缓存对话框同链）。
     * 已缓存章由链路内部探针跳过；空选择不启动下载任务，面板随后收口。
     */
    private fun startDownloadChapters(indexes: List<Int>) {
        val book = ReadManga.book ?: return
        if (indexes.isEmpty()) return
        indexes.sorted().distinct().groupContiguous().forEach { (start, end) ->
            CacheBook.start(this, book, start, end)
        }
        // 入队后先置在途态；UP_DOWNLOAD 事件随后按模型真值回填纠正。
        uiState.downloadRunning = true
        uiState.downloadPanelVisible = false
        toastOnUi("已开始缓存 ${indexes.size} 章")
    }

    /**
     * 取消本书在途批量缓存：调既有按书取消 API（CacheBook.remove → 服务 remove 动作 → 本书模型 stop()）。
     * stop 链路只清内存排队 / 在途票与手动任务，不删已落盘的章节图片缓存；取消后界面回到可再次开始状态。
     */
    private fun cancelBatchDownload() {
        val book = ReadManga.book ?: return
        CacheBook.remove(this, book.bookUrl)
        uiState.downloadRunning = false
        uiState.downloadPanelVisible = false
        toastOnUi("已取消，已下载的章节保留")
    }

    /** 把升序章号压成连续段（起，止）；不连续处断开，供缓存链路按段入队。 */
    private fun List<Int>.groupContiguous(): List<Pair<Int, Int>> {
        if (isEmpty()) return emptyList()
        val result = mutableListOf<Pair<Int, Int>>()
        var rangeStart = first()
        var prev = rangeStart
        for (index in drop(1)) {
            if (index == prev + 1) {
                prev = index
            } else {
                result += rangeStart to prev
                rangeStart = index
                prev = index
            }
        }
        result += rangeStart to prev
        return result
    }

    private fun openBookInfo() {
        ReadManga.book?.let {
            bookInfoActivity.launch {
                putExtra("name", it.name)
                putExtra("author", it.author)
            }
        }
    }

    companion object {
        /** 回传「本书已删除」结果码；旧横排壳常量已下线，本页自持一份，值 100 与历史调用一致。 */
    private const val RESULT_DELETED = 100
    }
}
