package io.legado.app.ui.book.manga

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.doOnNextLayout
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.viewbinding.ViewBinding
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.integration.recyclerview.RecyclerViewPreloader
import com.bumptech.glide.request.target.Target.SIZE_ORIGINAL
import com.bumptech.glide.util.FixedPreloadSizeProvider
import io.legado.app.BuildConfig
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.AppConst
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.constant.ReadResultCodes
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookProgress
import io.legado.app.data.entities.BookSource
import io.legado.app.databinding.ViewLoadMoreBinding
import io.legado.app.help.book.isImage
import io.legado.app.help.book.isPdf
import io.legado.app.help.book.removeType
import io.legado.app.help.config.AppConfig
import io.legado.app.help.storage.Backup
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.AutoTask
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
import io.legado.app.ui.book.manga.recyclerview.MangaAdapter
import io.legado.app.ui.book.manga.recyclerview.MangaLayoutManager
import io.legado.app.ui.book.manga.recyclerview.ScrollTimer
import io.legado.app.ui.book.manga.recyclerview.WebtoonFrame
import io.legado.app.ui.book.manga.recyclerview.WebtoonRecyclerView
import io.legado.app.ui.book.read.FollowUpState
import io.legado.app.ui.book.read.MangaMenu
import io.legado.app.ui.book.read.MangaMenuOverlay
import io.legado.app.ui.book.read.showBookDownloadDialog
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.search.SourceCompareSheetDialog
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkLoadingDots
import io.legado.app.ui.components.effect.InkExplosion
import io.legado.app.ui.components.effect.InkExplosionConfig
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui2.perf.PerformanceRedlineTokens
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui.widget.ReaderInfoBarView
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
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DecimalFormat
import kotlin.math.ceil

/**
 * 落文 · 漫画阅读壳宿主（Compose 承接件）。
 *
 * 旧 `activity_manga.xml` / `ActivityMangaBinding` 链已删除：本类把旧 View 渲染链
 * （[WebtoonFrame] > [WebtoonRecyclerView] + [MangaAdapter]）经 [AndroidView] 包裹保留，
 * 内部实现不改写；壳层（顶栏 / 底栏 / 加载 / 错误 / 追更胶囊）由 Compose 按落文视觉体系重做。
 *
 * 数据流仍走 [ReadManga] + [ReadMangaViewModel]：章节加载、进度保存 / 恢复、预下载、换源回调
 * 逐条对照旧壳，不复制排版 / 解析逻辑。
 */
class ReadMangaActivity : VMBaseActivity<ViewBinding, ReadMangaViewModel>(),
    ReadManga.Callback, ChangeBookSourceDialog.CallBack, MangaMenu.CallBack,
    MangaColorFilterDialog.Callback, ScrollTimer.ScrollCallback, MangaEpaperDialog.Callback {

    private val mLayoutManager by lazy {
        MangaLayoutManager(this)
    }
    private val mAdapter: MangaAdapter by lazy {
        MangaAdapter(this)
    }

    private val mSizeProvider by lazy {
        FixedPreloadSizeProvider<Any>(resources.displayMetrics.widthPixels, SIZE_ORIGINAL)
    }

    private val mPagerSnapHelper: PagerSnapHelper by lazy {
        PagerSnapHelper()
    }

    private lateinit var mMangaFooterConfig: MangaFooterConfig
    private val mLabelBuilder by lazy { StringBuilder() }

    private var mMenu: Menu? = null

    private var mRecyclerViewPreloader: RecyclerViewPreloader<Any>? = null

    private val networkChangedListener by lazy {
        NetworkChangedListener(this)
    }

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
    private val mLinearInterpolator by lazy {
        LinearInterpolator()
    }

    private val loadMoreView by lazy {
        LoadMoreView(this).apply {
            setBackgroundColor(getCompatColor(R.color.book_ant_10))
            setLoadingColor(R.color.white)
            setLoadingTextColor(R.color.white)
        }
    }

    // ── Compose 壳内包裹的旧 View 渲染链（内部实现保留，不改写） ──
    private lateinit var webtoonFrame: WebtoonFrame
    private lateinit var recyclerView: WebtoonRecyclerView
    private lateinit var infoBar: ReaderInfoBarView

    // ── 壳层 Compose 状态 ──
    private var loadingVisible by mutableStateOf(false)
    private var progressVisible by mutableStateOf(!AppConfig.isEInkMode)
    private var retryVisible by mutableStateOf(false)
    private var retryMessage by mutableStateOf("")
    private var retryButtonVisible by mutableStateOf(true)

    /** 空章节兜底态：当前章解析完成但页列表为空（含全书无章节）；壳层绘制空态，不留白屏。 */
    private var emptyChapterVisible by mutableStateOf(false)

    /** 「更多」半屏在场态；书名标题供顶栏 Compose 落点。 */
    private var moreVisible by mutableStateOf(false)
    private var bookName by mutableStateOf("")

    private val menuState by lazy { MangaMenu(this) }
    private val followState by lazy { FollowUpState() }

    /** 切章墨爆触发序号：每次章节切换自增，驱动一轮粒子转场。 */
    private var burstTick by mutableIntStateOf(0)

    private val loadingViewVisible get() = loadingVisible

    //打开目录返回选择章节返回结果
    private val tocActivity = registerForActivityResult(TocActivityResult()) {
        it?.let {
            val pdfPage = it[TocActivityResult.PDF_PAGE_INDEX] as Int
            val position = if (ReadManga.book?.isPdf == true && pdfPage >= 0) {
                pdfPage % PdfFile.PAGE_SIZE
            } else it[1] as Int
            viewModel.openChapter(it[0] as Int, position)
        }
    }
    private val bookInfoActivity =
        registerForActivityResult(StartActivityContract(BookInfoActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                setResult(ReadResultCodes.RESULT_DELETED)
                super.finish()
            } else {
                ReadManga.loadOrUpContent()
            }
        }
    private val selectImageDir = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            ACache.get().put(AppConst.imagePathKey, uri.toString())
            viewModel.saveImage(it.value, uri)
        }
    }

    override val viewModel by viewModels<ReadMangaViewModel>()

    override val isComposeContentView = true

    private val df by lazy {
        DecimalFormat("0.0%")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        upLayoutInDisplayCutoutMode()
        super.onCreate(savedInstanceState)
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        onBackPressedDispatcher.addCallback(this) { finish() }
        ReadManga.register(this)
        upSystemUiVisibility(false)
        initReaderViews()
        mMangaFooterConfig =
            GSON.fromJsonObject<MangaFooterConfig>(AppConfig.mangaFooterConfig).getOrNull()
                ?: MangaFooterConfig()
        refreshFollowUpState()
    }

    override fun observeLiveBus() {
        observeEvent<MangaFooterConfig>(EventBus.UP_MANGA_CONFIG) {
            mMangaFooterConfig = it
            val item = mAdapter.getItem(recyclerView.findCenterViewPosition())
            upInfoBar(item)
        }
        observeEvent<String>(EventBus.UP_DOWNLOAD) {
            refreshFollowUpState()
        }
    }

    override fun renderCompose() {
        setContent {
            MangaReaderShell(
                frame = webtoonFrame,
                infoBar = infoBar,
                menu = menuState,
                follow = followState,
                loadingVisible = loadingVisible,
                progressVisible = progressVisible,
                retryVisible = retryVisible,
                retryMessage = retryMessage,
                retryButtonVisible = retryButtonVisible,
                emptyChapterVisible = emptyChapterVisible,
                burstTick = burstTick,
                bookName = bookName,
                moreVisible = moreVisible,
                moreOptions = mangaOptions(),
                onRetry = {
                    retryVisible = false
                    emptyChapterVisible = false
                    loadingVisible = true
                    ReadManga.loadOrUpContent()
                },
                onToggleFollow = ::onToggleFollow,
                onRetryFollow = ::onRetryFollow,
                onBack = { finish() },
                onOpenMore = { moreVisible = true },
                onMoreDismiss = { moreVisible = false },
                onMoreOption = { optionId ->
                    dispatchMangaOption(optionId)
                    moreVisible = false
                },
            )
        }
    }

    /** 装配旧渲染链：帧 / 列表 / 适配器 / 预加载 / 手势区，接线口径对照旧 initRecyclerView。 */
    private fun initReaderViews() {
        recyclerView = WebtoonRecyclerView(this).apply {
            descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
            isFocusableInTouchMode = true
        }
        webtoonFrame = WebtoonFrame(this).apply {
            addView(
                recyclerView,
                android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        }
        infoBar = ReaderInfoBarView(this)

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
                // Until the requested page is laid out, callbacks still describe the old page.
                if (!loadingViewVisible && mAdapter.isNotEmpty()) {
                    val item = mAdapter.getItem(position)
                    if (item is BaseMangaPage) {
                        // Capture the new chapter's page before its transition saves progress.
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
                        if (item is MangaPage) {
                            menuState.upSeekBar(item.index, item.imageCount)
                            upInfoBar(item)
                        }
                    }
                }
            }
            longTapListener = { event ->
                if (!AppConfig.mangaLongClickSaveImage) {
                    false
                } else {
                    val position = findChildViewUnder(event.x, event.y)
                        ?.let { getChildAdapterPosition(it) }
                        ?: RecyclerView.NO_POSITION
                    (mAdapter.getItem(position) as? MangaPage)?.let {
                        saveImage(it.mImageUrl)
                        true
                    } ?: false
                }
            }
        }
        webtoonFrame.run {
            onTouchMiddle {
                if (!menuState.visible && !loadingViewVisible) {
                    openMenu()
                }
            }
            onNextPage {
                scrollToNext()
            }
            onPrevPage {
                scrollToPrev()
            }
        }
        mAdapter.addFooterView {
            ViewLoadMoreBinding.bind(loadMoreView)
        }
        loadMoreView.setOnClickListener {
            if (!loadMoreView.isLoading && ReadManga.hasNextChapter) {
                loadMoreView.startLoad()
                ReadManga.loadOrUpContent()
            }
        }
        loadMoreView.gone()
    }

    private fun saveImage(src: String) {
        val path = ACache.get().getAsString(AppConst.imagePathKey)
        if (path.isNullOrEmpty()) {
            selectImageDir.launch { value = src }
        } else {
            viewModel.saveImage(src, path.toUri())
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.initData(intent)
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        viewModel.initData(intent)
        justInitData = true
    }

    override fun upContent() {
        lifecycleScope.launch {
            val updateId = ++contentUpdateId
            setTitle(ReadManga.book?.name)
            bookName = ReadManga.book?.name.orEmpty()
            menuState.bookName = bookName
            // This only snapshots the loaded chapters and clamps the reading position.
            // Keep snapshots ordered; an older IO task must not overwrite a newer list.
            val data = ReadManga.mangaContents
            val pos = data.pos
            val list = data.items
            val curFinish = data.curFinish
            val nextFinish = data.nextFinish
            mAdapter.submitList(list) {
                // 空章节兜底：章已落定但页列表为空（或全书无章节）才翻空态；加载 / 失败态优先级更高。
                emptyChapterVisible = list.isEmpty() && (curFinish || ReadManga.chapterSize == 0)
                if (loadingViewVisible && curFinish) {
                    infoBar.isVisible = true
                    upInfoBar(list[pos])
                    mLayoutManager.scrollToPositionWithOffset(pos, 0)
                    recyclerView.doOnNextLayout {
                        if (updateId == contentUpdateId) {
                            // 旧壳在此隐藏 flLoading 加载块；帧级防串：旧 IO 任务不得回清新一批的加载态。
                            loadingVisible = false
                            loadMoreView.visible()
                            ReadManga.curMangaChapter?.let { chapter ->
                                menuState.upSeekBar(ReadManga.durChapterPos, chapter.imageCount)
                            }
                        }
                    }
                }

                if (curFinish) {
                    if (!ReadManga.hasNextChapter) {
                        loadMoreView.noMore("暂无章节了！")
                    } else if (nextFinish) {
                        loadMoreView.stopLoad()
                    } else {
                        loadMoreView.startLoad()
                    }
                }
            }
            refreshFollowUpState()
        }
    }

    private fun upInfoBar(page: Any?) {
        if (page !is MangaPage) {
            return
        }
        val chapterIndex = page.chapterIndex
        val chapterSize = page.chapterSize
        val chapterPos = page.index
        val imageCount = page.imageCount
        val chapterName = page.mChapterName
        menuState.chapterName = chapterName
        menuState.chapterUrl = ReadManga.curMangaChapter?.chapter?.url ?: ""
        mMangaFooterConfig.run {
            mLabelBuilder.clear()
            infoBar.isGone = hideFooter
            infoBar.textInfoAlignment = footerOrientation

            if (!hideChapterName) {
                mLabelBuilder.append(chapterName).append(" ")
            }

            if (!hidePageNumber) {
                if (!hidePageNumberLabel) {
                    mLabelBuilder.append(getString(R.string.manga_check_page_number))
                }
                mLabelBuilder.append("${chapterPos + 1}/${imageCount}").append(" ")
            }

            if (!hideChapter) {
                if (!hideChapterLabel) {
                    mLabelBuilder.append(getString(R.string.manga_check_chapter))
                }
                mLabelBuilder.append("${chapterIndex + 1}/${chapterSize}").append(" ")
            }

            if (!hideProgressRatio) {
                if (!hideProgressRatioLabel) {
                    mLabelBuilder.append(getString(R.string.manga_check_progress))
                }
                val percent = if (chapterSize == 0 || imageCount == 0 && chapterIndex == 0) {
                    "0.0%"
                } else if (imageCount == 0) {
                    df.format((chapterIndex + 1.0f) / chapterSize.toDouble())
                } else {
                    var percent =
                        df.format(
                            chapterIndex * 1.0f / chapterSize + 1.0f /
                                    chapterSize * (chapterPos + 1) / imageCount.toDouble()
                        )
                    if (percent == "100.0%" && (chapterIndex + 1 != chapterSize || chapterPos + 1 != imageCount)) {
                        percent = "99.9%"
                    }
                    percent
                }
                mLabelBuilder.append(percent)
            }
        }
        infoBar.update(
            if (mLabelBuilder.isEmpty()) "" else mLabelBuilder.toString()
        )
    }

    override fun onResume() {
        super.onResume()
        ReadManga.readStartTime = System.currentTimeMillis()
        networkChangedListener.register()
        networkChangedListener.onNetworkChanged = {
            // 当网络是可用状态且无需初始化时同步进度（初始化中已有同步进度逻辑）
            if (AppConfig.syncBookProgressPlus && NetworkUtils.isAvailable() && !justInitData && ReadManga.inBookshelf) {
                ReadManga.syncProgress({ progress -> sureNewProgress(progress) })
            }
        }
        if (enableAutoScrollPage) {
            mScrollTimer.isEnabledPage = true
        }
        if (enableAutoScroll) {
            mScrollTimer.isEnabled = true
        }
    }

    override fun onPause() {
        super.onPause()
        ReadManga.upReadTime()
        if (ReadManga.inBookshelf) {
            ReadManga.saveRead()
            if (!BuildConfig.DEBUG) {
                if (AppConfig.syncBookProgressPlus) {
                    ReadManga.syncProgress()
                } else {
                    ReadManga.uploadProgress()
                }
            }
        }
        if (!BuildConfig.DEBUG) {
            Backup.autoBack(this)
        }
        ReadManga.cancelPreDownloadTask()
        networkChangedListener.unRegister()
        mScrollTimer.isEnabledPage = false
        mScrollTimer.isEnabled = false
    }

    override fun loadFail(msg: String, retry: Boolean) {
        lifecycleScope.launch {
            if (loadingViewVisible) {
                retryVisible = true
                loadingVisible = false
                emptyChapterVisible = false
                retryButtonVisible = retry
                retryMessage = msg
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
            okButton {
                ReadManga.setProgress(progress)
            }
            noButton()
        }
    }

    override fun showLoading() {
        lifecycleScope.launch {
            contentUpdateId++
            loadingVisible = true
            retryVisible = false
            emptyChapterVisible = false
        }
    }

    override fun startLoad() {
        lifecycleScope.launch {
            loadMoreView.startLoad()
        }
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

    override fun scrollPage() {
        scrollToNext()
    }

    override val oldBook: Book?
        get() = ReadManga.book

    override fun changeTo(
        source: BookSource,
        book: Book,
        toc: List<BookChapter>,
        onSuccess: () -> Unit,
    ) {
        if (book.isImage) {
            loadingVisible = true
            viewModel.changeTo(book, toc, onSuccess)
        } else {
            toastOnUi("所选择的源不是漫画源")
        }
    }

    override fun updateColorFilter(config: MangaColorFilterConfig) {
        mAdapter.setMangaImageColorFilter(config)
        updateWindowBrightness(config.l)
    }

    @SuppressLint("StringFormatMatches")
    override fun onCompatCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.book_manga, menu)
        upMenu(menu)
        return super.onCompatCreateOptionsMenu(menu)
    }

    /**
     * 菜单
     */
    @SuppressLint("StringFormatMatches", "NotifyDataSetChanged")
    override fun onCompatOptionsItemSelected(item: MenuItem): Boolean {
        dispatchMangaOption(item.itemId)
        return super.onCompatOptionsItemSelected(item)
    }

    /**
     * 漫画菜单动作分发：旧系统溢出菜单与 Compose「更多」半屏共用同一链路，业务动作不重写。
     * 开关项不再读 MenuItem 勾选态，改由既有 AppConfig / 运行态变量取反，两条入口行为一致。
     */
    private fun dispatchMangaOption(itemId: Int) {
        when (itemId) {
            R.id.menu_change_source -> {
                menuState.runMenuOut()
                ReadManga.book?.let {
                    // X25：换源入口收口到与书架长按同一块半屏（SourceCompareSheet）；
                    // 目录校验 / 源替换落库仍走既有 ChangeBookSourceViewModel → WebBook.changeSource 链路。
                    showDialogFragment(SourceCompareSheetDialog.newInstance(it))
                }
            }

            R.id.menu_catalog -> {
                ReadManga.book?.let {
                    tocActivity.launch(it.bookUrl)
                }
            }

            R.id.menu_refresh -> {
                showLoading()
                ReadManga.book?.let {
                    viewModel.refreshContentDur(it)
                }
            }

            R.id.menu_download -> {
                ReadManga.book?.let { showBookDownloadDialog(it) }
            }

            R.id.menu_pre_manga_number -> {
                showNumberPickerDialog(
                    0,
                    getString(R.string.pre_download),
                    AppConfig.mangaPreDownloadNum
                ) {
                    AppConfig.mangaPreDownloadNum = it
                    mMenu?.findItem(R.id.menu_pre_manga_number)?.title =
                        getString(R.string.pre_download_m, it)
                    setRecyclerViewPreloader(it)
                }
            }

            R.id.menu_disable_manga_scale -> {
                val next = !AppConfig.disableMangaScale
                AppConfig.disableMangaScale = next
                setDisableMangaScale(next)
            }

            R.id.menu_manga_long_click_save_image -> {
                AppConfig.mangaLongClickSaveImage = !AppConfig.mangaLongClickSaveImage
            }

            R.id.menu_disable_click_scroll -> {
                val next = !AppConfig.disableClickScroll
                AppConfig.disableClickScroll = next
                setDisableClickScroll(next)
            }

            R.id.menu_enable_auto_page -> {
                val next = !enableAutoScrollPage
                val menuMangaAutoPageSpeed = mMenu?.findItem(R.id.menu_manga_auto_page_speed)
                mScrollTimer.isEnabledPage = next
                menuMangaAutoPageSpeed?.isVisible = next
                enableAutoScrollPage = next
                enableAutoScroll = false
                mScrollTimer.isEnabled = false
                mMenu?.findItem(R.id.menu_enable_auto_scroll)?.isChecked = false
                updatePageSnap()
            }

            R.id.menu_manga_auto_page_speed -> {
                showNumberPickerDialog(
                    1, getString(R.string.setting_manga_auto_page_speed),
                    AppConfig.mangaAutoPageSpeed
                ) {
                    AppConfig.mangaAutoPageSpeed = it
                    mMenu?.findItem(R.id.menu_manga_auto_page_speed)?.title =
                        getString(R.string.manga_auto_page_speed, it)
                    mScrollTimer.setSpeed(it)
                    if (enableAutoScrollPage) {
                        mScrollTimer.isEnabledPage = true
                    }
                }
            }

            R.id.menu_manga_footer_config -> {
                showDialogFragment(MangaFooterSettingDialog())
            }

            R.id.menu_enable_horizontal_scroll -> {
                val next = !AppConfig.enableMangaHorizontalScroll
                AppConfig.enableMangaHorizontalScroll = next
                mMenu?.findItem(R.id.menu_disable_horizontal_page_snap)?.isVisible =
                    next && !AppConfig.disableMangaPageAnim
                mMenu?.findItem(R.id.menu_manga_right_to_left)?.isVisible = next
                setHorizontalScroll(next)
                mAdapter.notifyDataSetChanged()
            }

            R.id.menu_manga_right_to_left -> {
                AppConfig.mangaRightToLeft = !AppConfig.mangaRightToLeft
                setHorizontalScroll(AppConfig.enableMangaHorizontalScroll)
            }

            R.id.menu_manga_color_filter -> {
                menuState.runMenuOut()
                showDialogFragment(MangaColorFilterDialog())
            }

            R.id.menu_enable_auto_scroll -> {
                val next = !enableAutoScroll
                mScrollTimer.isEnabled = next
                mMenu?.findItem(R.id.menu_enable_auto_page)?.isChecked = false
                enableAutoScroll = next
                enableAutoScrollPage = false
                mScrollTimer.isEnabledPage = false
                mMenu?.findItem(R.id.menu_manga_auto_page_speed)?.isVisible = next
                updatePageSnap()
            }

            R.id.menu_hide_manga_title -> {
                AppConfig.hideMangaTitle = !AppConfig.hideMangaTitle
                ReadManga.loadContent()
            }

            R.id.menu_epaper_manga -> {
                val next = !AppConfig.enableMangaEInk
                AppConfig.enableMangaEInk = next
                mMenu?.findItem(R.id.menu_gray_manga)?.isChecked = false
                AppConfig.enableMangaGray = false
                mMenu?.findItem(R.id.menu_epaper_manga_setting)?.isVisible = next
                mAdapter.enableMangaEInk(next, AppConfig.mangaEInkThreshold)
            }

            R.id.menu_epaper_manga_setting -> {
                showDialogFragment(MangaEpaperDialog())
            }

            R.id.menu_disable_horizontal_page_snap -> {
                AppConfig.disableHorizontalPageSnap = !AppConfig.disableHorizontalPageSnap
                updatePageSnap()
            }

            R.id.menu_disable_manga_page_anim -> {
                val next = !AppConfig.disableMangaPageAnim
                mMenu?.findItem(R.id.menu_disable_horizontal_page_snap)?.isVisible =
                    AppConfig.enableMangaHorizontalScroll && !next
                AppConfig.disableMangaPageAnim = next
                updatePageSnap()
            }

            R.id.menu_gray_manga -> {
                val next = !AppConfig.enableMangaGray
                AppConfig.enableMangaGray = next
                mMenu?.findItem(R.id.menu_epaper_manga)?.isChecked = false
                AppConfig.enableMangaEInk = false
                mMenu?.findItem(R.id.menu_epaper_manga_setting)?.isVisible = false
                mAdapter.enableGray(next)
            }
        }
    }

    override fun openBookInfoActivity() {
        ReadManga.book?.let {
            bookInfoActivity.launch {
                putExtra("name", it.name)
                putExtra("author", it.author)
            }
        }
    }

    override fun upSystemUiVisibility(menuIsVisible: Boolean) {
        toggleSystemBar(menuIsVisible)
        if (!menuIsVisible) {
            // Keep focus in touch mode so Android delivers the first page key after a gesture.
            recyclerView.requestFocus()
        }
        if (enableAutoScroll) {
            mScrollTimer.isEnabled = !menuIsVisible
        }
        if (enableAutoScrollPage) {
            mScrollTimer.isEnabledPage = !menuIsVisible
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val action = event.action
        val isDown = action == 0

        if (keyCode == KeyEvent.KEYCODE_MENU) {
            if (isDown && !menuState.canShowMenu) {
                openMenu()
                return true
            }
            if (!isDown && !menuState.canShowMenu) {
                menuState.canShowMenu = true
                return true
            }
        }
        if (!menuState.visible && !loadingViewVisible) {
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
        if (mRecyclerViewPreloader != null) {
            recyclerView.removeOnScrollListener(mRecyclerViewPreloader!!)
        }
        mRecyclerViewPreloader = RecyclerViewPreloader(
            Glide.with(this), mAdapter, mSizeProvider, maxPreload
        )
        recyclerView.addOnScrollListener(mRecyclerViewPreloader!!)
    }

    private fun setHorizontalScroll(enable: Boolean) {
        val recycler = recyclerView
        val anchor = recycler.currentPagePosition()
        val resumeAutoScroll = enableAutoScroll && !menuState.visible
        if (resumeAutoScroll) mScrollTimer.isEnabled = false
        recycler.stopScroll()
        mPagerSnapHelper.attachToRecyclerView(null)
        mAdapter.isHorizontal = enable
        // Keep adapter positions in reading order. Only their horizontal placement is reversed.
        recycler.layoutDirection = View.LAYOUT_DIRECTION_LTR
        mLayoutManager.orientation = if (enable) LinearLayoutManager.HORIZONTAL else LinearLayoutManager.VERTICAL
        mLayoutManager.reverseLayout = enable && AppConfig.mangaRightToLeft
        webtoonFrame.rightToLeft = mLayoutManager.reverseLayout
        menuState.setRightToLeft(mLayoutManager.reverseLayout)
        if (anchor != RecyclerView.NO_POSITION) {
            mLayoutManager.scrollToPositionWithOffset(anchor, 0)
            recycler.doOnNextLayout {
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

    @SuppressLint("StringFormatMatches")
    private fun upMenu(menu: Menu) {
        this.mMenu = menu
        menu.findItem(R.id.menu_pre_manga_number).title =
            getString(R.string.pre_download_m, AppConfig.mangaPreDownloadNum)
        menu.findItem(R.id.menu_disable_manga_scale).isChecked = AppConfig.disableMangaScale
        menu.findItem(R.id.menu_manga_long_click_save_image).isChecked =
            AppConfig.mangaLongClickSaveImage
        menu.findItem(R.id.menu_disable_click_scroll).isChecked = AppConfig.disableClickScroll
        menu.findItem(R.id.menu_manga_auto_page_speed).title =
            getString(R.string.manga_auto_page_speed, AppConfig.mangaAutoPageSpeed)
        menu.findItem(R.id.menu_enable_horizontal_scroll).isChecked =
            AppConfig.enableMangaHorizontalScroll
        menu.findItem(R.id.menu_manga_right_to_left).run {
            isVisible = AppConfig.enableMangaHorizontalScroll
            isChecked = AppConfig.mangaRightToLeft
        }
        menu.findItem(R.id.menu_epaper_manga).isChecked = AppConfig.enableMangaEInk
        menu.findItem(R.id.menu_epaper_manga_setting).isVisible = AppConfig.enableMangaEInk
        menu.findItem(R.id.menu_disable_horizontal_page_snap).run {
            isVisible = AppConfig.enableMangaHorizontalScroll && !AppConfig.disableMangaPageAnim
            isChecked = AppConfig.disableHorizontalPageSnap || AppConfig.disableMangaPageAnim
        }
        menu.findItem(R.id.menu_disable_manga_page_anim).isChecked = AppConfig.disableMangaPageAnim
        menu.findItem(R.id.menu_gray_manga).isChecked = AppConfig.enableMangaGray
    }

    /**
     * 「更多」半屏条目清单：可见性 / 勾选态逐条对照旧 [upMenu] 规则，条目顺序对照 `book_manga.xml`。
     * 只读数态，不落库；动作由 [dispatchMangaOption] 收口到既有链路。
     */
    private fun mangaOptions(): List<MangaOption> {
        val horizontal = AppConfig.enableMangaHorizontalScroll
        val pageAnim = AppConfig.disableMangaPageAnim
        val autoAny = enableAutoScrollPage || enableAutoScroll
        return buildList {
            add(MangaOption(R.id.menu_change_source, R.string.change_origin))
            add(MangaOption(R.id.menu_refresh, R.string.refresh))
            add(MangaOption(R.id.menu_download, R.string.offline_cache))
            add(MangaOption(R.id.menu_catalog, R.string.chapter_list))
            add(MangaOption(R.id.menu_pre_manga_number, R.string.pre_download))
            add(MangaOption(R.id.menu_disable_manga_scale, R.string.disable_manga_scale, AppConfig.disableMangaScale))
            add(MangaOption(R.id.menu_manga_long_click_save_image, R.string.manga_long_click_save_image, AppConfig.mangaLongClickSaveImage))
            add(MangaOption(R.id.menu_disable_click_scroll, R.string.disable_manga_click_scroll, AppConfig.disableClickScroll))
            add(MangaOption(R.id.menu_enable_auto_page, R.string.enable_auto_page_scroll, enableAutoScrollPage))
            add(MangaOption(R.id.menu_enable_auto_scroll, R.string.enable_auto_scroll, enableAutoScroll))
            if (autoAny) {
                add(MangaOption(R.id.menu_manga_auto_page_speed, R.string.manga_auto_page_speed))
            }
            add(MangaOption(R.id.menu_enable_horizontal_scroll, R.string.enable_manga_horizontal_scroll, horizontal))
            if (horizontal) {
                add(MangaOption(R.id.menu_manga_right_to_left, R.string.manga_right_to_left, AppConfig.mangaRightToLeft))
            }
            if (horizontal && !pageAnim) {
                add(
                    MangaOption(
                        R.id.menu_disable_horizontal_page_snap,
                        R.string.disable_horizontal_page_snap,
                        AppConfig.disableHorizontalPageSnap || pageAnim,
                    ),
                )
            }
            add(MangaOption(R.id.menu_disable_manga_page_anim, R.string.disable_manga_page_anim, pageAnim))
            add(MangaOption(R.id.menu_manga_footer_config, R.string.manga_footer_config))
            add(MangaOption(R.id.menu_manga_color_filter, R.string.manga_color_filter))
            add(MangaOption(R.id.menu_hide_manga_title, R.string.hide_manga_title, AppConfig.hideMangaTitle))
            add(MangaOption(R.id.menu_epaper_manga, R.string.manga_epaper, AppConfig.enableMangaEInk))
            if (AppConfig.enableMangaEInk) {
                add(MangaOption(R.id.menu_epaper_manga_setting, R.string.manga_epaper_setting))
            }
            add(MangaOption(R.id.menu_gray_manga, R.string.enable_manga_gray, AppConfig.enableMangaGray))
        }
    }

    private fun setDisableMangaScale(disable: Boolean) {
        webtoonFrame.disableMangaScale = disable
        recyclerView.disableMangaScale = disable
        if (disable) {
            recyclerView.resetZoom()
        }
    }

    private fun setDisableClickScroll(disable: Boolean) {
        webtoonFrame.disabledClickScroll = disable
    }

    /** 打开菜单并回填书源名（旧菜单 titleBar 书源动作落点）。 */
    private fun openMenu() {
        menuState.runMenuIn()
        menuState.sourceName = ReadManga.bookSource?.bookSourceName ?: getString(R.string.book_source)
    }

    private fun upLayoutInDisplayCutoutMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun scrollToNext() {
        scrollPageTo(1)
    }

    private fun scrollToPrev() {
        scrollPageTo(-1)
    }

    private fun scrollPageTo(direction: Int) {
        if (loadingViewVisible) return
        var dx = 0
        var dy = 0
        if (AppConfig.enableMangaHorizontalScroll) {
            val physicalDirection = if (mLayoutManager.reverseLayout) -direction else direction
            if (!recyclerView.canScrollHorizontally(physicalDirection)) return
            dx = recyclerView.run {
                width - paddingStart - paddingEnd
            } * physicalDirection
        } else {
            if (!recyclerView.canScrollVertically(direction)) return
            dy = recyclerView.run {
                height - paddingTop - paddingBottom
            } * direction
        }
        if (AppConfig.disableMangaPageAnim) {
            recyclerView.scrollBy(dx, dy)
        } else {
            recyclerView.smoothScrollBy(dx, dy)
        }
    }

    private fun showNumberPickerDialog(
        min: Int,
        title: String,
        initValue: Int,
        callback: (Int) -> Unit,
    ) {
        NumberPickerDialog(this)
            .setTitle(title)
            .setMaxValue(9999)
            .setMinValue(min)
            .setValue(initValue)
            .show {
                callback.invoke(it)
            }
    }

    override fun finish() {
        val book = ReadManga.book ?: return super.finish()

        if (ReadManga.inBookshelf) {
            return super.finish()
        }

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
        // 强制刷新屏幕
        window.decorView.postInvalidate()
    }

    override fun skipToPage(index: Int) {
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
            if (delta != 0) {
                delta
            } else {
                pageIndex - index
            }
        }
        if (itemPos > -1) {
            mLayoutManager.scrollToPositionWithOffset(itemPos, 0)
            upInfoBar(mAdapter.getItem(itemPos))
            ReadManga.durChapterPos = index
            burstTick++
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> {
                scrollToPrev()
                return true
            }

            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                scrollToNext()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun updateEepaper(value: Int) {
        mAdapter.updateThreshold(value)
    }

    // ── 追更 / 预取屏侧接线 ──

    /** 从既有来源聚合追更状态（AutoTask 规则 + CacheBook 缓存进度 + 网络可达性）。 */
    private fun refreshFollowUpState() {
        val book = ReadManga.book ?: return
        lifecycleScope.launch {
            val rule = withContext(IO) { AutoTask.findBookUpdateTask(AutoTask.all(), book) }
            followState.enabled = rule?.enable ?: false
            followState.lastRunAt = rule?.lastRunAt ?: 0L
            followState.errorMessage = rule?.lastError ?: ""
            followState.newCount = (ReadManga.chapterSize - 1 - ReadManga.durChapterIndex).coerceAtLeast(0)
            val model = CacheBook.cacheBookMap[book.bookUrl]
            followState.running = model?.isRun() == true
            followState.waiting = model?.waitCount ?: 0
            followState.runningCount = model?.onDownloadCount ?: 0
            // 成功 / 失败集合挂在 CacheBook 全局对象上（键为 bookUrl+url），按本书 bookUrl 前缀过滤取本批计数；
            // CacheBookModel 自身不暴露成功 / 失败计数，这是既有来源里唯一可复用的口径。
            followState.successCount = CacheBook.successDownloadSet.count { it.startsWith(book.bookUrl) }
            followState.errorCount = CacheBook.errorDownloadMap.count { it.key.startsWith(book.bookUrl) }
            followState.offline = !NetworkUtils.isAvailable()
        }
    }

    /** 追更开关落库：无规则则按既有生成口径建书源追更任务，有规则则切 enable。 */
    private fun onToggleFollow(checked: Boolean) {
        val book = ReadManga.book ?: return
        lifecycleScope.launch {
            val rule = withContext(IO) { AutoTask.findBookUpdateTask(AutoTask.all(), book) }
            if (checked) {
                val target = rule ?: AutoTask.buildBookUpdateTask(book, book.name)
                AutoTask.upsert(target.copy(enable = true), this@ReadMangaActivity)
            } else if (rule != null) {
                AutoTask.updateEnabled(listOf(rule.id), false, this@ReadMangaActivity)
            }
            refreshFollowUpState()
        }
    }

    /** 预取失败重试：重新入队当前章至末章缓存，并刷新当前 / 邻章。 */
    private fun onRetryFollow() {
        val book = ReadManga.book ?: return
        CacheBook.start(this, book, ReadManga.durChapterIndex, ReadManga.chapterSize - 1)
        ReadManga.loadOrUpContent()
        refreshFollowUpState()
    }
}

/**
 * 漫画阅读壳 Compose 布局。
 *
 * 图层自底向上：旧渲染链（AndroidView 包裹）→ 页脚烙印信息栏 → 加载 / 错误态 → 墨爆转场 → 菜单浮层。
 */
@Composable
private fun MangaReaderShell(
    frame: WebtoonFrame,
    infoBar: ReaderInfoBarView,
    menu: MangaMenu,
    follow: FollowUpState,
    loadingVisible: Boolean,
    progressVisible: Boolean,
    retryVisible: Boolean,
    retryMessage: String,
    retryButtonVisible: Boolean,
    emptyChapterVisible: Boolean,
    burstTick: Int,
    bookName: String,
    moreVisible: Boolean,
    moreOptions: List<MangaOption>,
    onRetry: () -> Unit,
    onToggleFollow: (Boolean) -> Unit,
    onRetryFollow: () -> Unit,
    onBack: () -> Unit,
    onOpenMore: () -> Unit,
    onMoreDismiss: () -> Unit,
    onMoreOption: (Int) -> Unit,
) {
    val context = LocalContext.current
    // 当前皮肤色板：只在组合期读 LocalSkin.current；缺省回落绢帛墨金，壳层不硬编码色值。
    val palette = LocalSkin.current.palette

    // 菜单进退：顶 / 底栏共用同一档 spring（InkMotion.sheetSpring 面板档 0.72 阻尼 / 320 刚度），
    // 不一滑一淡；离场段保留子树直到进度回 0。弹簧规格收口 InkMotion，壳内不手填阻尼刚度。
    val menuEnter = rememberSpringEnter(menu.visible, InkMotion.sheetSpring<Float>())

    // 帧率自适应粒子档位：50fps 以上满档，30–50 中档，30 以下轻档；墨晕 / 墨斑 / 冲击环层次不砍，
    // 只收飞溅碎点同屏数量，帧率掉档不减观感层次。
    var qualityTier by remember { mutableIntStateOf(2) }
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        var sampleStart = 0L
        var frames = 0
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    frames++
                    if (sampleStart == 0L) sampleStart = lastNanos
                    if (now - sampleStart >= 500_000_000L) {
                        val fps = frames * 1_000_000_000f / (now - sampleStart)
                        qualityTier = when {
                            fps >= PerformanceRedlineTokens.LOW_END_TARGET_FPS -> 2
                            fps >= PerformanceRedlineTokens.LOW_MID_TARGET_FPS -> 1
                            else -> 0
                        }
                        frames = 0
                        sampleStart = now
                    }
                }
                lastNanos = now
            }
        }
    }
    val explosionConfig = when (qualityTier) {
        0 -> InkExplosionConfig(inkCount = 12, goldCount = 4)
        1 -> InkExplosionConfig(inkCount = 22, goldCount = 6)
        else -> InkExplosionConfig(inkCount = 34, goldCount = 8)
    }

    // 整屏底取 ComponentTokens.bgPage 冻结纸面色；不内联 hex，换肤走 token 槽位派生。
    Box(Modifier.fillMaxSize().background(ComponentTokens.bgPage)) {
        // 旧渲染链：帧内列表 / 缩放 / 双击 / 预加载全部保留在旧 View 内部。
        AndroidView(factory = { frame }, modifier = Modifier.fillMaxSize())

        // 翻页提示烙印：章节 / 页码 / 进度信息栏，贴底排布并让出导航栏与区块呼吸，不压图。
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
        ) {
            AndroidView(
                factory = { infoBar },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp),
            )
        }

        // 加载态：绢帛底 + 三暖金点依次亮灭 + 加载文案（旧 flLoading 落点；指示件换组件库金点，
        // 不引系统 ProgressBar，进度开关 progressVisible 口径不变）。
        if (loadingVisible) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(ComponentTokens.bgPage),
            ) {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    // 金点指示件在加载期常驻：progressVisible 只控百分比数字，不把指示件整组隐去。
                    InkLoadingDots(modifier = Modifier.height(20.dp))
                    Spacer(Modifier.height(ComponentTokens.spaceBlock24))
                    androidx.compose.foundation.text.BasicText(
                        text = context.getString(R.string.loading),
                        style = TextStyle(
                            // 加载文案属三级辅助字：取皮肤 textTertiary 槽，不在壳内派生柔墨透明度。
                            color = Color(palette.textTertiary),
                            fontSize = 14.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                }
            }
        }

        // 加载失败 / 重试态（旧 llRetry 落点）：空态组件落墨点 + 说明文案；整片可点重试保留旧行为，
        // retryButtonVisible=false 时不渲染重试入口（旧壳同口径）。
        if (retryVisible) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(ComponentTokens.bgPage)
                    .semantics {
                        role = Role.Button
                        contentDescription = retryMessage.ifBlank { context.getString(R.string.retry) }
                    }
                    .clickable(onClick = onRetry),
            ) {
                InkEmptyState(
                    message = retryMessage.ifBlank { context.getString(R.string.read_record_no_chapter) },
                    modifier = Modifier.align(Alignment.Center),
                    actionLabel = if (retryButtonVisible) context.getString(R.string.retry) else null,
                    onAction = onRetry,
                )
            }
        }

        // 空章节兜底态：章已落定但无页（或全书无章节）；非加载 / 非失败时才在场，附重试入口回灌内容。
        if (emptyChapterVisible && !loadingVisible && !retryVisible) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(ComponentTokens.bgPage),
            ) {
                InkEmptyState(
                    message = context.getString(R.string.read_record_no_chapter),
                    modifier = Modifier.align(Alignment.Center),
                    actionLabel = context.getString(R.string.retry),
                    onAction = onRetry,
                )
            }
        }

        // 切章墨爆转场：一轮粒子爆发，覆盖整屏但不消费翻页手势。
        if (burstTick > 0) {
            InkExplosion(
                trigger = burstTick,
                config = explosionConfig,
                modifier = Modifier.matchParentSize(),
            )
        }

        // 菜单浮层：顶栏 / 底栏毛玻璃 + 追更胶囊。
        if (menu.visible || menuEnter.progress > 0f) {
            MangaMenuOverlay(
                menu = menu,
                follow = follow,
                enter = menuEnter,
                onToggleFollow = onToggleFollow,
                onRetry = onRetryFollow,
                onBack = onBack,
                onOpenMore = onOpenMore,
                modifier = Modifier.matchParentSize(),
            )
        }

        // 「更多」半屏：旧系统溢出菜单 21 项动作的 Compose 落点，叠在菜单浮层之上。
        MangaMoreMenuSheet(
            visible = moreVisible,
            options = moreOptions,
            onDismiss = onMoreDismiss,
            onOption = onMoreOption,
        )
    }
}
