package io.legado.app.ui.video

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.view.textclassifier.TextClassifier
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import com.shuyu.gsyvideoplayer.listener.GSYSampleCallBack
import io.legado.app.R
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.RssSource
import io.legado.app.help.GlideImageGetter
import io.legado.app.help.TextViewTagHandler
import io.legado.app.help.WebCacheManager
import io.legado.app.help.book.removeType
import io.legado.app.help.config.AppConfig
import io.legado.app.help.gsyVideo.VideoPlayer
import io.legado.app.help.http.ForegroundWebViewGate
import io.legado.app.help.webView.PooledWebView
import io.legado.app.help.webView.WebJsExtensions
import io.legado.app.help.webView.WebJsExtensions.Companion.getInjectionString
import io.legado.app.help.webView.WebJsExtensions.Companion.nameCache
import io.legado.app.help.webView.WebJsExtensions.Companion.nameJava
import io.legado.app.help.webView.WebJsExtensions.Companion.nameSource
import io.legado.app.help.webView.WebViewPool
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.model.SourceCallBack
import io.legado.app.model.VideoPlay
import io.legado.app.service.VideoPlayService
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.association.OnLineImportActivity
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.rss.favorites.RssFavoritesDialog
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.video.config.SettingsDialog
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.ui.widget.image.CoverImageView
import io.legado.app.ui.widget.text.ScrollTextView
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.dpToPx
import io.legado.app.utils.gone
import io.legado.app.utils.longSnackbar
import io.legado.app.utils.observeEvent
import io.legado.app.utils.observeEventSticky
import io.legado.app.utils.openUrl
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setHtml
import io.legado.app.utils.setMarkdown
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.toggleSystemBar
import io.legado.app.utils.visible
import io.noties.markwon.Markwon
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.html.HtmlPlugin
import io.noties.markwon.image.glide.GlideImagesPlugin
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 落文 · 视频播放页（C8 Compose 自绘壳）。
 *
 * 壳层（顶栏 / 选集 / 剧集 / 动作）改为 Compose；GSY 播放器、封面、简介图文沿用既有
 * View 实现并经 [AndroidView] 内嵌（播放器为第三方控件、简介为 Markwon/HTML/池化 WebView
 * 既有管线，不在本单重做）。
 */
class VideoPlayerActivity : AppCompatActivity(),
    SettingsDialog.CallBack, RssFavoritesDialog.Callback {

    private val viewModel by viewModels<VideoPlayerViewModel>()

    // ---- 内嵌 View（播放器 / 封面 / 简介），工厂外先建，保证 onCreate 流程可引用 ----
    private lateinit var playerView: VideoPlayer
    private lateinit var coverImageView: CoverImageView
    private lateinit var introTextView: ScrollTextView
    private lateinit var introContainer: android.widget.FrameLayout

    // ---- Compose 状态 ----
    private var titleState by mutableStateOf("")
    private var bookNameState by mutableStateOf("")
    private var authorState by mutableStateOf("")
    private var dataVisibleState by mutableStateOf(true)
    private var volumesState by mutableStateOf<List<BookChapter>>(emptyList())
    private var episodesState by mutableStateOf<List<BookChapter>>(emptyList())
    private var selectedEpisode by mutableStateOf(-1)
    private var selectedVolume by mutableStateOf(-1)
    private var customBtnVisibleState by mutableStateOf(false)
    private var starMode by mutableStateOf(StarMode.HIDDEN)
    private var addShelfConfirmOpen by mutableStateOf(false)

    private var pooledWebView: PooledWebView? = null
    // Q-858：前台在飞闸许可持有标记；与池实例同生同灭，destroyWeb/onDestroy 配对归还。
    private var foregroundPermitHeld = false
    private var isIntroTextViewAttached = false
    private var initGetter = false
    private val imgAvailableWidth by lazy {
        val textView = introTextView
        textView.width - textView.paddingLeft - textView.paddingRight - 8.dpToPx()
    }
    private val glideImageGetter by lazy {
        initGetter = true
        GlideImageGetter(
            this,
            introTextView,
            lifecycle,
            imgAvailableWidth,
            VideoPlay.source?.getKey(),
        )
    }
    private val textViewTagHandler by lazy {
        TextViewTagHandler(object : TextViewTagHandler.OnButtonClickListener {
            override fun onButtonClick(name: String, click: String) {
                viewModel.onButtonClick(this@VideoPlayerActivity, "info button $name", click)
            }
        })
    }

    private var isNew = true
    private var forwardedToFloatingWindow = false
    private var isFullScreen = false
    private var orientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

    private val bookSourceEditResult =
        registerForActivityResult(StartActivityContract(BookSourceEditActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                viewModel.upSource {
                    customBtnVisibleState = (VideoPlay.source as? BookSource)?.customButton == true
                }
            }
        }
    private val rssSourceEditResult =
        registerForActivityResult(StartActivityContract(RssSourceEditActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                viewModel.upSource()
            }
        }
    private val tocActivityResult = registerForActivityResult(TocActivityResult()) {
        it?.let {
            if (it[2] as Boolean) {
                VideoPlay.chapterInVolumeIndex = it[0] as Int
                val durChapterPos = it[1] as Int
                VideoPlay.durVolumeIndex = it[3] as Int
                VideoPlay.chapterInVolumeIndex = it[4] as Int
                VideoPlay.upEpisodes()
                VideoPlay.saveRead(durChapterPos)
                episodesState = VideoPlay.episodes ?: emptyList()
                upView()
                VideoPlay.startPlay(playerView)
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 先建内嵌 View，再进 Compose 编排。
        playerView = VideoPlayer(this)
        coverImageView = CoverImageView(this)
        introTextView = ScrollTextView(this, null).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                revealOnFocusHint = false
            }
        }
        introContainer = android.widget.FrameLayout(this)

        setupRouting(savedInstanceState)

        viewModel.upStarMenuData.observe(this) { upStarMenu() }

        observeEventSticky<String>(EventBus.VIDEO_SUB_TITLE) {
            titleState = it
        }
        observeEvent<ArrayList<Int>>(EventBus.UP_VIDEO_INFO) {
            it.forEach { value ->
                when (value) {
                    1 -> upEpisodesView()
                }
            }
        }

        setContent {
            ToolPageScaffold(
                title = titleState.ifBlank { getString(R.string.loading) },
                onBack = { onBackPressedDispatcher.onBackPressed() },
                actions = buildToolbarActions(),
            ) {
                Column(Modifier.fillMaxSize().background(ComponentTokens.bgPage)) {
                    AndroidView(
                        factory = { playerView },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (dataVisibleState) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Row(verticalAlignment = Alignment.Top) {
                                AndroidView(
                                    factory = { coverImageView },
                                    modifier = Modifier.width(96.dp).height(128.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    BasicText(
                                        bookNameState,
                                        style = TextStyle(
                                            color = ComponentTokens.textPrimary,
                                            fontSize = 17.sp,
                                            fontFamily = FontFamily.Serif,
                                        ),
                                    )
                                    if (authorState.isNotBlank()) {
                                        BasicText(
                                            authorState,
                                            style = TextStyle(
                                                color = ComponentTokens.textSecondary,
                                                fontSize = 13.sp,
                                            ),
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                    }
                                }
                            }
                            AndroidView(
                                factory = { introContainer },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                            )
                            if (volumesState.isNotEmpty()) {
                                ChapterRow(volumesState, selectedVolume, true)
                            }
                            if (episodesState.isNotEmpty()) {
                                ChapterRow(
                                    episodesState,
                                    selectedEpisode,
                                    false,
                                    onTocClick = ::openToc,
                                )
                            }
                        }
                    }
                }
            }
            AddShelfConfirmDialog()
        }

        onBackPressedDispatcher.addCallback(this) {
            if (isFullScreen) {
                toggleFullScreen()
                return@addCallback
            }
            finish()
        }
    }

    /** 路由与初始化（旧 `onActivityCreated` 口径，悬浮窗前置分支语义不变）。 */
    private fun setupRouting(savedInstanceState: Bundle?) {
        isNew = intent.getBooleanExtra("isNew", true)
        if (isNew &&
            intent.action == null &&
            VideoPlay.defaultFloatWindow &&
            !intent.getBooleanExtra("forceNormalPlayer", false)
        ) {
            forwardedToFloatingWindow = true
            intent.putExtra("forwardedToFloatingWindow", true)
            playerView.needDestroy = false
            ContextCompat.startForegroundService(
                this,
                Intent(intent).setClass(this, VideoPlayService::class.java),
            )
            super.finish()
            return
        }
        playerView.enlargeImageRes = R.drawable.ic_fullscreen
        if (isNew) {
            intent.getStringExtra("videoUrl")?.let {
                VideoPlay.videoUrl = it
                VideoPlay.singleUrl = true
            }
            intent.getStringExtra("videoTitle")?.let {
                titleState = it
                VideoPlay.videoTitle = it
            }
            val sourceKey = intent.getStringExtra("sourceKey")
            val sourceType = intent.getIntExtra("sourceType", 0)
            val bookUrl = intent.getStringExtra("bookUrl")
            val record = intent.getStringExtra("record")
            VideoPlay.inBookshelf = intent.getBooleanExtra("inBookshelf", true)
            if (!VideoPlay.initSource(sourceKey, sourceType, bookUrl, record)) {
                finish()
                return
            }
            VideoPlay.startPlay(playerView)
            VideoPlay.saveRead()
        } else {
            VideoPlay.clonePlayState(playerView)
            playerView.setSurfaceToPlay()
            playerView.startAfterPrepared()
            titleState = VideoPlay.videoTitle ?: ""
        }
        setupPlayerView()
        initView()
        upView()
    }

    private fun initView() {
        window.decorView.setBackgroundColor(backgroundColor)
        val book = VideoPlay.book
        if (book == null) {
            dataVisibleState = false
            return
        }
        showBook(book)
        episodesState = VideoPlay.episodes ?: emptyList()
        volumesState = VideoPlay.volumes
        selectedEpisode = VideoPlay.chapterInVolumeIndex
        selectedVolume = VideoPlay.durVolumeIndex
    }

    private fun showBook(book: Book) {
        coverImageView.load(book, false)
        bookNameState = book.name
        book.getRealAuthor().takeIf { it.isNotEmpty() }?.let {
            authorState = it
        } ?: run { authorState = "" }
        showBookIntro(book)
    }

    inner class CustomWebViewClient : WebViewClient() {
        private val jsStr = getInjectionString
        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?,
        ): Boolean {
            request?.let {
                val uri = it.url
                return when (uri.scheme) {
                    "http", "https" -> false
                    "legado", "yuedu" -> {
                        startActivity<OnLineImportActivity> {
                            data = uri
                        }
                        true
                    }

                    else -> {
                        window.decorView.longSnackbar(R.string.jump_to_another_app, R.string.confirm) {
                            openUrl(uri)
                        }
                        true
                    }
                }
            }
            return true
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            view?.evaluateJavascript(jsStr, null)
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            view?.post {
                introContainer.requestLayout()
            }
        }
    }

    private fun showBookIntro(book: Book) {
        val intro = book.getDisplayIntro()
        if (intro.isNullOrBlank()) {
            destroyWeb()
            introContainer.removeAllViews()
            isIntroTextViewAttached = false
            introContainer.gone()
            return
        }
        introContainer.visible()
        if (intro.startsWith("<useweb>")) {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 8) {
                introTextView.text = intro
                return
            }
            val html = intro.substring(8, lastIndex)
            showVideoIntroWeb(html)
            return
        }
        val tvIntro = introTextView
        if (!isIntroTextViewAttached || pooledWebView != null) {
            destroyWeb()
            introContainer.removeAllViews()
            tvIntro.text = null
            introContainer.addView(tvIntro)
            isIntroTextViewAttached = true
        }
        if (intro.startsWith("<usehtml>")) {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 9) {
                tvIntro.text = intro
                return
            }
            val html = intro.substring(9, lastIndex)
            tvIntro.setHtml(
                html,
                glideImageGetter,
                textViewTagHandler,
                imgOnLongClickListener = {
                    showDialogFragment(PhotoDialog(it, VideoPlay.source?.getKey()))
                },
                imgOnClickListener = {
                    viewModel.onButtonClick(this@VideoPlayerActivity, "info image", it)
                },
            )
        } else if (intro.startsWith("<md>")) {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 4) {
                tvIntro.text = intro
                return
            }
            val mark = intro.substring(4, lastIndex)
            lifecycleScope.launch {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    tvIntro.setTextClassifier(TextClassifier.NO_OP)
                }
                val context = this@VideoPlayerActivity
                val markwon: Markwon
                val markdown = withContext(IO) {
                    markwon = Markwon.builder(context)
                        .usePlugin(
                            GlideImagesPlugin.create(
                                Glide.with(context)
                                    .applyDefaultRequestOptions(
                                        RequestOptions()
                                            .override(imgAvailableWidth)
                                            .encodeQuality(88),
                                    ),
                            ),
                        )
                        .usePlugin(HtmlPlugin.create())
                        .usePlugin(TablePlugin.create(context))
                        .build()
                    markwon.toMarkdown(mark)
                }
                tvIntro.setMarkdown(
                    markwon,
                    markdown,
                    imgOnLongClickListener = { source ->
                        showDialogFragment(PhotoDialog(source, VideoPlay.source?.getKey()))
                    },
                )
            }
        } else {
            tvIntro.text = intro
        }
    }

    private fun showVideoIntroWeb(html: String) {
        val reused = pooledWebView
        if (reused != null) {
            attachVideoIntroWeb(reused, html)
            return
        }
        lifecycleScope.launch {
            // Q-858：前台取池先过独立在飞闸；许可不足 FIFO 排队，不静默丢弃。
            ForegroundWebViewGate.acquire()
            if (!isActive) {
                ForegroundWebViewGate.release()
                return@launch
            }
            foregroundPermitHeld = true
            val pooled = WebViewPool.acquire(this@VideoPlayerActivity)
            val webView = pooled.realWebView
            webView.onResume()
            webView.webViewClient = CustomWebViewClient()
            webView.addJavascriptInterface(WebCacheManager, nameCache)
            VideoPlay.source?.let {
                webView.addJavascriptInterface(it, nameSource)
                val webJsExtensions = WebJsExtensions(it, null, webView)
                webView.addJavascriptInterface(webJsExtensions, nameJava)
            }
            pooledWebView = pooled
            attachVideoIntroWeb(pooled, html)
        }
    }

    private fun attachVideoIntroWeb(pooled: PooledWebView, html: String) {
        val webView = pooled.realWebView
        if (isIntroTextViewAttached || pooledWebView == null) {
            isIntroTextViewAttached = false
            introContainer.removeAllViews()
            introContainer.addView(webView)
        }
        val bookUrl = VideoPlay.book?.bookUrl
            ?.takeIf { it.startsWith("http", true) }
            ?.substringBefore(",")
        webView.loadDataWithBaseURL(bookUrl, html, "text/html", "utf-8", bookUrl)
    }

    private fun upView() {
        upEpisodesView()
        upVolumesView()
    }

    private fun upEpisodesView() {
        episodesState = VideoPlay.episodes ?: emptyList()
        selectedEpisode = VideoPlay.chapterInVolumeIndex
    }

    private fun upVolumesView() {
        volumesState = VideoPlay.volumes
        selectedVolume = VideoPlay.durVolumeIndex
    }

    @androidx.compose.runtime.Composable
    private fun ChapterRow(
        chapters: List<BookChapter>,
        selected: Int,
        isVolume: Boolean,
        onTocClick: (() -> Unit)? = null,
    ) {
        LazyRow(
            Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onTocClick != null) {
                item {
                    Box(
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onTocClick() },
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            getString(R.string.chapter_list),
                            style = TextStyle(
                                color = ComponentTokens.stoneBlue,
                                fontSize = 14.sp,
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            itemsIndexed(chapters) { index, chapter ->
                val isSelected = index == selected
                Box(
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onChapterClick(chapter, index, isVolume) },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        chapter.title,
                        style = TextStyle(
                            color = if (isSelected) ComponentTokens.stoneBlue
                            else ComponentTokens.textSecondary,
                            fontSize = 14.sp,
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }

    private fun openToc() {
        VideoPlay.book?.bookUrl?.let { tocActivityResult.launch(it) }
    }

    private fun onChapterClick(chapter: BookChapter, index: Int, isVolume: Boolean) {
        if (isVolume) {
            if (index != VideoPlay.durVolumeIndex) {
                VideoPlay.durVolumeIndex = index
                VideoPlay.chapterInVolumeIndex = 0
                VideoPlay.upEpisodes()
                episodesState = VideoPlay.episodes ?: emptyList()
                VideoPlay.saveRead(0)
                upVolumesView()
                VideoPlay.startPlay(playerView)
            }
        } else {
            if (index != VideoPlay.chapterInVolumeIndex) {
                VideoPlay.chapterInVolumeIndex = index
                VideoPlay.saveRead(0)
                upEpisodesView()
                VideoPlay.startPlay(playerView)
            }
        }
    }

    private fun buildToolbarActions(): List<ToolAction> {
        val actions = mutableListOf<ToolAction>()
        if (customBtnVisibleState) {
            actions.add(ToolAction(getString(R.string.custom_button), onClick = { onCustomButton() }))
        }
        when (starMode) {
            StarMode.FILLED -> actions.add(
                ToolAction(getString(R.string.in_favorites), onClick = { onStarClick() }),
            )

            StarMode.EMPTY -> actions.add(
                ToolAction(getString(R.string.out_favorites), onClick = { onStarClick() }),
            )

            StarMode.HIDDEN -> Unit
        }
        actions.add(ToolAction(getString(R.string.float_window), onClick = { startFloatingWindow() }))
        actions.add(ToolAction(getString(R.string.config_settings), onClick = {
            showDialogFragment(SettingsDialog(this))
        }))
        if (VideoPlay.source?.hasLogin() == true) {
            actions.add(ToolAction(getString(R.string.login), onClick = { onLoginClick() }))
        }
        actions.add(ToolAction(getString(R.string.copy_play_url), onClick = { onCopyPlayUrl() }))
        actions.add(ToolAction(getString(R.string.open_other_video_player), onClick = { onOpenOtherPlayer() }))
        actions.add(ToolAction(getString(R.string.edit_book_source), onClick = { onEditSource() }))
        actions.add(ToolAction(getString(R.string.log), onClick = { showDialogFragment<AppLogDialog>() }))
        return actions
    }

    private fun onCustomButton() {
        (VideoPlay.source as? BookSource)?.let { source ->
            VideoPlay.book?.let { book ->
                SourceCallBack.callBackBtn(
                    this,
                    SourceCallBack.CLICK_CUSTOM_BUTTON,
                    source,
                    book,
                    VideoPlay.chapter,
                    BookType.video,
                )
            }
        }
    }

    private fun onStarClick() {
        viewModel.addFavorite {
            VideoPlay.rssStar?.let { showDialogFragment(RssFavoritesDialog(it)) }
        }
    }

    private fun onLoginClick() {
        VideoPlay.source?.let { s ->
            when (s) {
                is BookSource -> {
                    startActivity<SourceLoginActivity> {
                        putExtra("bookType", BookType.video)
                    }
                }

                is RssSource -> {
                    startActivity<SourceLoginActivity> {
                        putExtra("type", "rssSource")
                        putExtra("key", s.getKey())
                    }
                }
            }
        }
    }

    private fun onCopyPlayUrl() {
        val url = VideoPlay.videoUrl
        if (url.isNullOrBlank()) {
            this.toastOnUi("暂无播放地址")
            return
        }
        VideoPlay.book?.let {
            SourceCallBack.callBackBtn(
                this,
                SourceCallBack.CLICK_COPY_PLAY_URL,
                VideoPlay.source as? BookSource,
                it,
                VideoPlay.chapter,
                BookType.video,
                url,
            ) {
                sendToClip(url)
            }
        }
    }

    private fun onOpenOtherPlayer() {
        val url = VideoPlay.videoUrl
        if (url.isNullOrBlank()) {
            this.toastOnUi("暂无播放地址")
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(url.toUri(), "video/*")
        }
        startActivity(intent)
    }

    private fun onEditSource() {
        VideoPlay.source?.let { s ->
            when (s) {
                is BookSource -> bookSourceEditResult.launch {
                    putExtra("sourceUrl", s.getKey())
                }

                is RssSource -> rssSourceEditResult.launch {
                    putExtra("sourceUrl", s.getKey())
                }
            }
        }
    }

    private fun upStarMenu() {
        if (VideoPlay.rssStar != null) {
            starMode = StarMode.FILLED
        } else if (VideoPlay.rssRecord != null) {
            starMode = StarMode.EMPTY
        } else {
            starMode = StarMode.HIDDEN
        }
    }

    private fun toggleFullScreen() {
        isFullScreen = !isFullScreen
        toggleSystemBar(!isFullScreen)
        if (isFullScreen) {
            orientation = requestedOrientation
            requestedOrientation = if (VideoPlay.isPortraitVideo) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            supportActionBar?.hide()
            dataVisibleState = false
            playerView.startWindowFullscreen(this, false, false)
        } else {
            requestedOrientation = orientation
            supportActionBar?.show()
            if (VideoPlay.book != null) {
                dataVisibleState = true
            }
            playerView.postDelayed({
                playerView.backFromFull(this)
            }, if (VideoPlay.isPortraitVideo) 300 else 0)
            upView()
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("SwitchIntDef")
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (isFullScreen) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN)
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            window.addFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN)
            when (newConfig.orientation) {
                Configuration.ORIENTATION_LANDSCAPE -> {
                    if (!VideoPlay.isPortraitVideo) {
                        toggleFullScreen()
                    }
                }

                Configuration.ORIENTATION_PORTRAIT -> {
                    if (VideoPlay.isPortraitVideo) {
                        toggleFullScreen()
                    }
                }
            }
        }
    }

    private fun setupPlayerView() {
        val displayMetrics = resources.displayMetrics
        val screenWidth = displayMetrics.widthPixels
        val screenHeight = displayMetrics.heightPixels
        val layoutParams = playerView.layoutParams
        layoutParams.width = screenWidth
        val videoWidth = playerView.currentVideoWidth
        val videoHeight = playerView.currentVideoHeight
        val height = if (videoWidth > 0 && videoHeight > 0) {
            screenWidth * videoHeight / videoWidth
        } else {
            screenWidth * 9 / 16
        }
        layoutParams.height = if (height < screenHeight / 2) height else screenHeight / 2
        playerView.layoutParams = layoutParams
        playerView.isNeedOrientationUtils = false
        playerView.fullscreenButton.setOnClickListener { toggleFullScreen() }
        playerView.setBackFromFullScreenListener { toggleFullScreen() }
        playerView.setVideoAllCallBack(object : GSYSampleCallBack() {
            @SuppressLint("SourceLockedOrientationActivity")
            override fun onPrepared(url: String?, vararg objects: Any?) {
                super.onPrepared(url, *objects)
                playerView.post {
                    val player = playerView.getCurrentPlayer()
                    if (VideoPlay.lockCurScreen && !player.getLockCurScreen()) {
                        player.lockTouchLogic()
                    }
                    val videoWidth = playerView.currentVideoWidth
                    val videoHeight = playerView.currentVideoHeight
                    if (videoWidth > 0 && videoHeight > 0) {
                        val layoutParams = playerView.layoutParams
                        val parentWidth = playerView.width
                        val aspectRatio = videoHeight.toFloat() / videoWidth.toFloat()
                        val isPortraitVideo = if (aspectRatio > 1.2) true else false
                        VideoPlay.isPortraitVideo = isPortraitVideo
                        if (isFullScreen && isPortraitVideo) {
                            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                            return@post
                        }
                        if (VideoPlay.startFull && VideoPlay.autoPlay && !isFullScreen) {
                            toggleFullScreen()
                            return@post
                        }
                        val height = (parentWidth * aspectRatio).toInt()
                        val displayMetrics = resources.displayMetrics
                        val screenHeight = displayMetrics.heightPixels
                        layoutParams.height = if (height < screenHeight / 2) height else screenHeight / 2
                        playerView.layoutParams = layoutParams
                    }
                }
            }
        })
    }

    private fun startFloatingWindow() {
        VideoPlay.savePlayState(playerView)
        val intent = Intent(this, VideoPlayService::class.java).apply {
            putExtra("isNew", false)
        }
        ContextCompat.startForegroundService(this, intent)
        playerView.needDestroy = false
        finish()
    }

    override fun finish() {
        val book = VideoPlay.book ?: return super.finish()
        if (VideoPlay.inBookshelf) {
            callBackBookEnd()
            return super.finish()
        }
        if (!AppConfig.showAddToShelfAlert) {
            callBackBookEnd()
            viewModel.removeFromBookshelf { super.finish() }
        } else {
            addShelfConfirmOpen = true
        }
    }

    @androidx.compose.runtime.Composable
    private fun AddShelfConfirmDialog() {
        if (!addShelfConfirmOpen) return
        val book = VideoPlay.book ?: return
        androidx.compose.ui.window.Dialog(onDismissRequest = { addShelfConfirmOpen = false }) {
            Column(
                Modifier
                    .background(ComponentTokens.bgSurface)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                BasicText(
                    getString(R.string.add_to_bookshelf),
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 17.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                BasicText(
                    getString(R.string.check_add_bookshelf, book.name),
                    style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 14.sp),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    io.legado.app.ui.components.InkButton(
                        getString(R.string.no),
                        {
                            addShelfConfirmOpen = false
                            callBackBookEnd()
                            viewModel.removeFromBookshelf { super.finish() }
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    io.legado.app.ui.components.InkButton(
                        getString(R.string.ok),
                        {
                            addShelfConfirmOpen = false
                            VideoPlay.book?.removeType(BookType.notShelf)
                            VideoPlay.book?.save()
                            VideoPlay.inBookshelf = true
                            setResult(RESULT_OK)
                        },
                    )
                }
            }
        }
    }

    private fun callBackBookEnd() {
        SourceCallBack.callBackBook(
            SourceCallBack.END_READ,
            VideoPlay.source as BookSource?,
            VideoPlay.book,
            VideoPlay.chapter,
        )
    }

    override fun updateFavorite(title: String?, group: String?) {
        viewModel.updateFavorite(title, group)
    }

    override fun deleteFavorite() {
        viewModel.delFavorite()
    }

    override fun onStart() {
        super.onStart()
        if (initGetter) {
            glideImageGetter.start()
        }
    }

    override fun onStop() {
        super.onStop()
        if (initGetter) {
            glideImageGetter.stop()
        }
    }

    override fun onDestroy() {
        destroyWeb()
        super.onDestroy()
        if (initGetter) {
            glideImageGetter.clear()
        }
        if (!forwardedToFloatingWindow) {
            VideoPlay.saveRead()
            VideoPlay.stopLoading()
            playerView.getCurrentPlayer().release()
        }
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun destroyWeb() {
        pooledWebView?.let { WebViewPool.release(it) }
        pooledWebView = null
        if (foregroundPermitHeld) {
            ForegroundWebViewGate.release()
            foregroundPermitHeld = false
        }
    }

    private enum class StarMode { HIDDEN, FILLED, EMPTY }
}
