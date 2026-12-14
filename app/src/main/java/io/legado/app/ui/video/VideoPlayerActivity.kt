package io.legado.app.ui.video

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.view.textclassifier.TextClassifier
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import androidx.viewbinding.ViewBinding
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import com.shuyu.gsyvideoplayer.listener.GSYSampleCallBack
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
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
import io.legado.app.help.exoplayer.CodecMonitor
import io.legado.app.help.gsyVideo.VideoPlayer
import io.legado.app.help.http.ForegroundWebViewGate
import io.legado.app.help.webView.PooledWebView
import io.legado.app.help.webView.WebProfile
import io.legado.app.help.webView.WebJsExtensions
import io.legado.app.help.webView.WebViewSecurityBaseline
import io.legado.app.help.webView.WebJsExtensions.Companion.getInjectionString
import io.legado.app.help.webView.WebJsExtensions.Companion.nameCache
import io.legado.app.help.webView.WebJsExtensions.Companion.nameJava
import io.legado.app.help.webView.WebJsExtensions.Companion.nameSource
import io.legado.app.help.webView.WebViewPool
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.VideoPlay
import io.legado.app.service.VideoPlayService
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.model.SourceCallBack
import io.legado.app.ui.association.OnLineImportActivity
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.rss.favorites.RssFavoritesDialog
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.video.config.SettingsDialog
import io.legado.app.ui.widget.TitleBar
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.ui.widget.image.CoverImageView
import io.legado.app.ui.widget.image.ImageButton
import io.legado.app.ui.widget.text.ScrollTextView
import io.legado.app.ui2.skin.spec.SkinRegistry
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.dpToPx
import io.legado.app.utils.gone
import io.legado.app.utils.invisible
import io.legado.app.utils.longSnackbar
import io.legado.app.utils.observeEvent
import io.legado.app.utils.observeEventSticky
import io.legado.app.utils.openUrl
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setHtml
import io.legado.app.utils.setMarkdown
import io.legado.app.utils.setTintMutate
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

class VideoPlayerActivity : VMBaseActivity<ViewBinding, VideoPlayerViewModel>(),
    SettingsDialog.CallBack,RssFavoritesDialog.Callback {
    override val isComposeContentView = true
    override val viewModel by viewModels<VideoPlayerViewModel>()

    // 旧 XML 骨架宿主：GSY 表面 / 简介 / 选集列表等旧 View 整体经 AndroidView 挂进 Compose 壳正文槽；
    // 解码器 / Surface / 缓冲策略一律留在 playerView 既有链路，本类不另立播放状态机。
    private lateinit var legacyHost: ViewGroup
    private val playerView: VideoPlayer by lazy { legacyHost.findViewById(R.id.playerView) }
    private val titleBar: TitleBar by lazy { legacyHost.findViewById(R.id.title_bar) }
    private val chapters: RecyclerView by lazy { legacyHost.findViewById(R.id.chapters) }
    private val emptyEpisode: TextView by lazy { legacyHost.findViewById(R.id.empty_episode) }
    private val volumes: RecyclerView by lazy { legacyHost.findViewById(R.id.volumes) }
    private val dataView: View by lazy { legacyHost.findViewById(R.id.data) }
    private val chaptersContainer: View by lazy { legacyHost.findViewById(R.id.chapters_container) }
    private val tvIntroContainer: FrameLayout by lazy { legacyHost.findViewById(R.id.tv_intro_container) }
    private val ivCover: CoverImageView by lazy { legacyHost.findViewById(R.id.iv_cover) }
    private val ivChapter: ImageButton by lazy { legacyHost.findViewById(R.id.iv_chapter) }
    private val tvName: TextView by lazy { legacyHost.findViewById(R.id.tv_name) }
    private val tvAuthor: TextView by lazy { legacyHost.findViewById(R.id.tv_author) }
    private val errorMessage: TextView by lazy { legacyHost.findViewById(R.id.error_message) }
    private val stateError: ViewGroup by lazy { legacyHost.findViewById(R.id.state_error) }
    private val btnRetry: TextView by lazy { legacyHost.findViewById(R.id.btn_retry) }

    private var starMenuItem: MenuItem? = null
    private var isIntroTextViewAttached = false
    private val introTextView by lazy {
        val inflater = LayoutInflater.from(this)
        val view = inflater.inflate(R.layout.view_book_intro, tvIntroContainer, false) as ScrollTextView
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            view.revealOnFocusHint = false
        }
        view
    }
    private var pooledWebView: PooledWebView? = null
    // Q-858：前台在飞闸许可持有标记；与池实例同生同灭，destroyWeb/onDestroy 配对归还。
    private var foregroundPermitHeld = false
    private val imgAvailableWidth by lazy {
        val textView = introTextView
        textView.width - textView.paddingLeft - textView.paddingRight - 8.dpToPx()
    }
    private var initGetter = false
    // 壳编排状态：正文 playerView（旧 VideoPlayer）原样保留，这里只驱动顶栏、播控条与三档浮层。
    private var pageTitle by mutableStateOf("")
    private var pageStage by mutableStateOf(VideoPageStage.LOADING)
    private var pageMessage by mutableStateOf("")
    private var playingState by mutableStateOf(false)
    private var progressState by mutableStateOf(0f)
    private val glideImageGetter by lazy {
        initGetter = true
        GlideImageGetter(
            this,
            introTextView,
            lifecycle,
            imgAvailableWidth,
            VideoPlay.source?.getKey()
        )
    }

    private val textViewTagHandler by lazy {
        TextViewTagHandler(object : TextViewTagHandler.OnButtonClickListener {
            override fun onButtonClick(name: String, click: String) {
                viewModel.onButtonClick(this@VideoPlayerActivity, "info button $name" , click)
            }
        })
    }
    private var isNew = true
    private var forwardedToFloatingWindow = false
    private var isFullScreen = false
    private var orientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    private var menuCustomBtn: MenuItem? = null
    private val bookSourceEditResult =
        registerForActivityResult(StartActivityContract(BookSourceEditActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                viewModel.upSource {
                    menuCustomBtn?.isVisible = (VideoPlay.source as? BookSource)?.customButton == true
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
                if (VideoPlay.episodes.isNullOrEmpty()) {
                    chapters.visibility = View.GONE
                    emptyEpisode.visibility = View.VISIBLE
                } else {
                    emptyEpisode.visibility = View.GONE
                    chapters.visibility = View.VISIBLE
                    val adapter = chapters.adapter as? ChapterAdapter
                    adapter?.updateData(VideoPlay.episodes)
                }
                upView()
                VideoPlay.startPlay(playerView)
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onActivityCreated(savedInstanceState: Bundle?) {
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
                Intent(intent).setClass(this, VideoPlayService::class.java)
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
                titleBar.title = it
                VideoPlay.videoTitle = it
                pageTitle = it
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
            titleBar.title = VideoPlay.videoTitle
            pageTitle = VideoPlay.videoTitle.orEmpty()
        }
        setupPlayerView()
        initView()
        upView()
        onBackPressedDispatcher.addCallback(this) {
            if (isFullScreen) {
                toggleFullScreen()
                return@addCallback
            }
            finish()
        }
    }

    /** 装配 Compose 墨壳：旧 XML 骨架整体挂入 AndroidView 正文槽，顶栏 / 播控条 / 三档浮层由壳编排。 */
    override fun renderCompose() {
        legacyHost = LayoutInflater.from(this)
            .inflate(R.layout.activity_video_player, FrameLayout(this), false) as ViewGroup
        setContent {
            VideoPageShell(
                ui = VideoPageUi(
                    title = pageTitle,
                    message = pageMessage,
                    stage = pageStage,
                    playing = playingState,
                    progress = progressState,
                ),
                onBack = { onBackPressedDispatcher.onBackPressed() },
                onPlayPause = { togglePlayPause() },
                onSeek = { fraction -> seekToFraction(fraction) },
                onSpeed = { triggerSpeedEntry() },
                onFullscreen = { toggleFullScreen() },
                onRetry = { retryPlay() },
            ) {
                AndroidView(factory = { legacyHost }, modifier = Modifier.fillMaxSize())
            }
        }
    }

    private fun initView() {
        viewModel.upStarMenuData.observe(this) { upStarMenu() }
        // 旧 View 页运行期读不到 CompositionLocal：页面底色回落默认皮肤 paperBase 静态档。
        legacyHost.setBackgroundColor(Color(SkinRegistry.default.palette.paperBase).toArgb())
        // 旧标题栏由壳顶栏取代，隐藏避免双栏；正文 playerView（Surface / 解码器）原样保留。
        titleBar.gone()
        val book = VideoPlay.book
        if (book == null) {
            dataView.invisible()
            chaptersContainer.invisible()
            return
        }
        showBook(book)
        if (VideoPlay.episodes.isNullOrEmpty()) {
            // 无剧集 / 无章节兜底态：目录为空时显空态文案，不留白屏；数据回灌后由 upView 分支复位。
            chapters.gone()
            emptyEpisode.visible()
            pageStage = VideoPageStage.EMPTY
        } else {
            emptyEpisode.gone()
            chapters.visible()
            showToc(VideoPlay.episodes!!)
        }
        if (VideoPlay.volumes.isEmpty()) {
            volumes.gone()
        } else {
            volumes.visible()
            showVolumes(VideoPlay.volumes)
        }
    }

    private fun showBook(book: Book) {
        showCover(book)
        tvName.text = book.name
        book.getRealAuthor().takeIf { it.isNotEmpty() }?.let {
            tvAuthor.text = it
        } ?: tvAuthor.gone()
        showBookIntro(book)
    }

    inner class CustomWebViewClient : WebViewClient() {
        private val jsStr = getInjectionString
        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?
        ): Boolean {
            request?.let {
                val uri = it.url
                return when (val decision = WebViewSecurityBaseline.classify(uri, "VideoPlayerActivity")) {
                    is WebViewSecurityBaseline.SchemeDecision.Load -> false
                    is WebViewSecurityBaseline.SchemeDecision.InternalImport -> {
                        startActivity<OnLineImportActivity> {
                            data = uri
                        }
                        true
                    }

                    is WebViewSecurityBaseline.SchemeDecision.ExternalConfirm -> {
                        legacyHost.longSnackbar(R.string.jump_to_another_app, R.string.confirm) {
                            openUrl(decision.uri)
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
                tvIntroContainer.requestLayout()
            }
        }
    }

    private fun showBookIntro(book: Book) {
        val intro = book.getDisplayIntro()
        if (intro.isNullOrBlank()) {
            destroyWeb()
            tvIntroContainer.removeAllViews()
            isIntroTextViewAttached = false
            tvIntroContainer.gone()
            return
        }
        tvIntroContainer.visible()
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
            tvIntroContainer.removeAllViews()
            tvIntro.text = null
            tvIntroContainer.addView(tvIntro)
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
                    viewModel.onButtonClick(this@VideoPlayerActivity, "info image" , it)
                }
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
                                            .encodeQuality(88)
                                    )
                            )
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
                    }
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
            WebViewSecurityBaseline.apply(webView.settings, WebProfile.RemoteSource, "VideoPlayerActivity")
            WebViewSecurityBaseline.applyCookiePolicy(webView, "VideoPlayerActivity")
            webView.addJavascriptInterface(WebCacheManager, nameCache)
            WebViewSecurityBaseline.auditBridge("VideoPlayerActivity", nameCache)
            VideoPlay.source?.let {
                webView.addJavascriptInterface(it, nameSource)
                WebViewSecurityBaseline.auditBridge("VideoPlayerActivity", nameSource)
                val webJsExtensions = WebJsExtensions(it, null, webView)
                webView.addJavascriptInterface(webJsExtensions, nameJava)
                WebViewSecurityBaseline.auditBridge("VideoPlayerActivity", nameJava)
            }
            pooledWebView = pooled
            attachVideoIntroWeb(pooled, html)
        }
    }

    private fun attachVideoIntroWeb(pooled: PooledWebView, html: String) {
        val webView = pooled.realWebView
        if (isIntroTextViewAttached || pooledWebView == null) {
            isIntroTextViewAttached = false
            tvIntroContainer.removeAllViews()
            tvIntroContainer.addView(webView)
        }
        val bookUrl = VideoPlay.book?.bookUrl
            ?.takeIf { it.startsWith("http", true) }
            ?.substringBefore(",")
        webView.loadDataWithBaseURL(bookUrl, html, "text/html", "utf-8", bookUrl)
    }

    private fun showCover(book: Book) {
        ivCover.load(book, false)
    }

    private fun showToc(toc: List<BookChapter>) {
        ivChapter.setOnClickListener {
            VideoPlay.book?.bookUrl?.let {
                tocActivityResult.launch(it)
            }
        }
        val recyclerView = chapters
        val layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        recyclerView.layoutManager = layoutManager
        val adapter = ChapterAdapter(toc,VideoPlay.chapterInVolumeIndex, false) { chapter, index ->
            if (index != VideoPlay.chapterInVolumeIndex) {
                VideoPlay.chapterInVolumeIndex = index
                VideoPlay.saveRead(0)
                upEpisodesView()
                VideoPlay.startPlay(playerView)
            }
        }
        recyclerView.adapter = adapter
        scrollToDurChapter(recyclerView, VideoPlay.chapterInVolumeIndex)
    }

    private fun showVolumes(volumeList: List<BookChapter>) {
        val recyclerView = volumes
        val layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        recyclerView.layoutManager = layoutManager
        val adapter = ChapterAdapter(volumeList,VideoPlay.durVolumeIndex, true) { chapter, index ->
            if (index != VideoPlay.durVolumeIndex) {
                VideoPlay.durVolumeIndex = index
                VideoPlay.chapterInVolumeIndex = 0
                VideoPlay.upEpisodes()
                if (VideoPlay.episodes.isNullOrEmpty()) {
                    chapters.visibility = View.GONE
                    emptyEpisode.visibility = View.VISIBLE
                } else {
                    emptyEpisode.visibility = View.GONE
                    chapters.visibility = View.VISIBLE
                    val adapter = chapters.adapter as? ChapterAdapter
                    adapter?.updateData(VideoPlay.episodes)
                }
                VideoPlay.saveRead(0)
                upVolumesView()
                VideoPlay.startPlay(playerView)
            }
        }
        recyclerView.adapter = adapter
        scrollToDurChapter(recyclerView, VideoPlay.durVolumeIndex)
    }

    private fun scrollToDurChapter(recyclerView: RecyclerView, index: Int) {
        recyclerView.postDelayed({
            val layoutManager = recyclerView.layoutManager as? LinearLayoutManager
            layoutManager?.run {
                val smoothScroller = object : LinearSmoothScroller(this@VideoPlayerActivity) {
                    override fun getHorizontalSnapPreference(): Int {
                        return SNAP_TO_START // 滚动到最左边
                    }
                }
                smoothScroller.targetPosition = index
                this.startSmoothScroll(smoothScroller)
            }
            val adapter = recyclerView.adapter as? ChapterAdapter
            adapter?.updateSelectedPosition(index)
        }, 200)
    }

    private fun upView() {
        upEpisodesView()
        upVolumesView()
    }

    private fun upEpisodesView() {
        if (!VideoPlay.episodes.isNullOrEmpty()) {
            scrollToDurChapter(chapters, VideoPlay.chapterInVolumeIndex)
        }
    }

    private fun upVolumesView() {
        if (!VideoPlay.volumes.isEmpty()) {
            scrollToDurChapter(volumes, VideoPlay.durVolumeIndex)
        }
    }

    private fun toggleFullScreen() {
        isFullScreen = !isFullScreen
        toggleSystemBar(!isFullScreen)
        if (isFullScreen) {
            orientation = requestedOrientation
            requestedOrientation = if (VideoPlay.isPortraitVideo) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT //竖屏
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE //横屏
            }
            supportActionBar?.hide()
            chaptersContainer.gone()
            dataView.gone()
            playerView.startWindowFullscreen(this, false, false)
        } else {
            requestedOrientation = orientation
            supportActionBar?.show()
            if (VideoPlay.book != null) {
                chaptersContainer.visible()
                dataView.visible()
            }
            playerView.postDelayed({
                playerView.backFromFull(this)
            }, if (VideoPlay.isPortraitVideo) 300 else 0)
            upView()
        }
    }

    /** 播放 / 暂停：触发控制器内部 start 条目，回灌 GSY 既有播放/暂停链路；壳内只翻本地图标态。 */
    private fun togglePlayPause() {
        playingState = !playingState
        playerView.findViewById<View>(R.id.start)?.performClick()
    }

    /** 进度跳转：按已夹取比例换算毫秒后 seekTo；不另立缓冲 / 进度状态机。 */
    private fun seekToFraction(fraction: Float) {
        val duration = playerView.getDuration()
        if (duration > 0) {
            playerView.seekTo((fraction * duration).toLong())
        }
    }

    /** 倍速入口：触发 GSY 控制器内部 playback_speed 条目，复用既有倍速面板链路。 */
    private fun triggerSpeedEntry() {
        playerView.findViewById<View>(R.id.playback_speed)?.performClick()
    }

    /** 失败重试：收回旧覆层与失败档，回灌既有 startPlay 解码链路，解码器 / Surface 不动。 */
    private fun retryPlay() {
        stateError.gone()
        pageStage = VideoPageStage.LOADING
        VideoPlay.startPlay(playerView)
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

    /**
     * 分辨率烙印：只读展示解码输出真实宽×高；尺寸未知时隐藏。
     * 仅取 playerView 已暴露的表面尺寸，不查询 / 不改动解码器与缓冲策略。
     */
    private fun refreshResolutionBadge() {
        val badge = playerView.findViewById<TextView>(R.id.resolution_badge) ?: return
        val width = playerView.currentVideoWidth
        val height = playerView.currentVideoHeight
        if (width > 0 && height > 0) {
            badge.text = "$width×$height"
            badge.visible()
        } else {
            badge.gone()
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
        val height = if (videoWidth > 0 && videoHeight > 0) (screenWidth * videoHeight / videoWidth) else (screenWidth * 9 / 16) //默认16:9
        //高度不超过一半屏幕
        layoutParams.height = if (height < screenHeight / 2) height else screenHeight / 2
        playerView.layoutParams = layoutParams
        playerView.isNeedOrientationUtils = false //关闭自带的屏幕方向控制
        playerView.fullscreenButton.setOnClickListener { toggleFullScreen() }
        playerView.setBackFromFullScreenListener { toggleFullScreen() }
        // 失败态视觉挂接：回调只驱动空态显隐；重试回灌既有 startPlay 解码链路，不改解码策略 / 缓冲参数。
        playerView.onErrorOverlay = {
            val lastError = CodecMonitor.snapshot().lastError
            errorMessage.text = lastError?.takeIf { it.isNotBlank() }
                ?: getString(R.string.read_record_no_chapter)
            stateError.visible()
            // 壳失败浮层：回调只回灌既有 startPlay；解码器 / Surface / 全屏切换链路不动。
            pageMessage = errorMessage.text.toString()
            pageStage = VideoPageStage.ERROR
        }
        btnRetry.setOnClickListener { retryPlay() }
        playerView.setVideoAllCallBack(object : GSYSampleCallBack() {
            @SuppressLint("SourceLockedOrientationActivity")
            override fun onPrepared(url: String?, vararg objects: Any?) {
                super.onPrepared(url, *objects)
                playerView.post {
                    // 起播成功即收回失败空态；分辨率烙印按真实解码尺寸刷新，未知尺寸隐藏。
                    stateError.gone()
                    // 起播成功收回加载 / 失败浮层；目录为空仍显空态。
                    pageStage = if (VideoPlay.episodes.isNullOrEmpty()) VideoPageStage.EMPTY else VideoPageStage.READY
                    playingState = true
                    refreshResolutionBadge()
                    val player = playerView.getCurrentPlayer()
                    if (VideoPlay.lockCurScreen &&  !player.getLockCurScreen()) {
                        player.lockTouchLogic()
                    }
                    //根据实际视频比例再次调整
                    val videoWidth = playerView.currentVideoWidth
                    val videoHeight = playerView.currentVideoHeight
                    if (videoWidth > 0 && videoHeight > 0) {
                        val layoutParams = playerView.layoutParams
                        val parentWidth = playerView.width
                        val aspectRatio = videoHeight.toFloat() / videoWidth.toFloat()
                        val isPortraitVideo = if (aspectRatio > 1.2) true else false
                        VideoPlay.isPortraitVideo = isPortraitVideo
                        if (isFullScreen && isPortraitVideo) {
                            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT //提前进入了全屏，并且默认横屏了，纠正回来
                            return@post
                        }
                        if (VideoPlay.startFull && VideoPlay.autoPlay && !isFullScreen) {
                            toggleFullScreen()
                            return@post
                        }
                        val height = (parentWidth * aspectRatio).toInt()
                        val displayMetrics = resources.displayMetrics
                        val screenHeight = displayMetrics.heightPixels
                        //高度不超过一半屏幕
                        layoutParams.height = if (height < screenHeight / 2) height else screenHeight / 2
                        playerView.layoutParams = layoutParams
                    }
                }
            }
        })
    }

    override fun onCompatCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.video_play, menu)
        return super.onCompatCreateOptionsMenu(menu)
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menuCustomBtn = menu.findItem(R.id.menu_custom_btn)?.also {
            it.isVisible = (VideoPlay.source as? BookSource)?.customButton == true
        }
        starMenuItem = menu.findItem(R.id.menu_rss_star)
        upStarMenu()
        return super.onPrepareOptionsMenu(menu)
    }

    private fun upStarMenu() {
        if (VideoPlay.rssStar != null) {
            starMenuItem?.isVisible = true
            starMenuItem?.setIcon(R.drawable.ic_star)
            starMenuItem?.setTitle(R.string.in_favorites)
            starMenuItem?.icon?.setTintMutate(Color(SkinRegistry.default.palette.textPrimary).toArgb())
        } else if(VideoPlay.rssRecord != null) {
            starMenuItem?.isVisible = true
            starMenuItem?.setIcon(R.drawable.ic_star_border)
            starMenuItem?.setTitle(R.string.out_favorites)
            starMenuItem?.icon?.setTintMutate(Color(SkinRegistry.default.palette.textPrimary).toArgb())
        } else {
            starMenuItem?.isVisible = false
        }
    }

    override fun onMenuOpened(featureId: Int, menu: Menu): Boolean {
        menu.findItem(R.id.menu_login)?.isVisible = VideoPlay.source?.hasLogin() == true
        return super.onMenuOpened(featureId, menu)
    }

    override fun onCompatOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_custom_btn -> {
                (VideoPlay.source as? BookSource)?.let {source ->
                    VideoPlay.book?.let { book ->
                        SourceCallBack.callBackBtn(
                            this,
                            SourceCallBack.CLICK_CUSTOM_BUTTON,
                            source,
                            book,
                            VideoPlay.chapter,
                            BookType.video
                        )
                    }
                }
            }
            R.id.menu_rss_star -> viewModel.addFavorite {
                VideoPlay.rssStar?.let { showDialogFragment(RssFavoritesDialog(it)) }
            }
            R.id.menu_float_window -> startFloatingWindow()
            R.id.menu_config_settings -> showDialogFragment(SettingsDialog(this))
            R.id.menu_login -> VideoPlay.source?.let {s ->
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

            R.id.menu_copy_video_url -> {
                val url = VideoPlay.videoUrl
                if (url.isNullOrBlank()){
                    this.toastOnUi("暂无播放地址")
                    return true
                }
                VideoPlay.book?.let {
                    SourceCallBack.callBackBtn(
                        this,
                        SourceCallBack.CLICK_COPY_PLAY_URL,
                        VideoPlay.source as? BookSource,
                        it,
                        VideoPlay.chapter,
                        BookType.video,
                        url
                    ) {
                        sendToClip(url)
                    }
                }
            }
            R.id.menu_open_other_video_player -> {
                val url = VideoPlay.videoUrl
                if (url.isNullOrBlank()){
                    this.toastOnUi("暂无播放地址")
                    return true
                }
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(url.toUri(), "video/*")
                }
                startActivity(intent)
            }
            R.id.menu_edit_source -> VideoPlay.source?.let {s  ->
                when (s) {
                    is BookSource -> bookSourceEditResult.launch {
                        putExtra("sourceUrl", s.getKey())
                    }
                    is RssSource -> rssSourceEditResult.launch {
                        putExtra("sourceUrl", s.getKey())
                    }
                }
            }

            R.id.menu_log -> showDialogFragment<AppLogDialog>()
        }
        return super.onCompatOptionsItemSelected(item)
    }

    private fun startFloatingWindow() {
        VideoPlay.savePlayState(playerView)
        // 启动悬浮窗服务
        val intent = Intent(this, VideoPlayService::class.java).apply {
            putExtra("isNew", false)
        }
        ContextCompat.startForegroundService(this, intent)
        playerView.needDestroy = false
        finish() //如果在播放器复刻前活动被销毁，会导致状态继承异常（这里服务创建很快，没发现异常）
    }

    override fun observeLiveBus() {

        observeEventSticky<String>(EventBus.VIDEO_SUB_TITLE) {
            titleBar.title = it
            pageTitle = it
        }

        observeEvent<ArrayList<Int>>(EventBus.UP_VIDEO_INFO) {
            it.forEach { value ->
                when (value) {
                    1 -> upEpisodesView()
                }
            }
        }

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
            alert(title = getString(R.string.add_to_bookshelf)) {
                setMessage(getString(R.string.check_add_bookshelf, book.name))
                okButton {
                    VideoPlay.book?.removeType(BookType.notShelf)
                    VideoPlay.book?.save()
                    VideoPlay.inBookshelf = true
                    setResult(RESULT_OK)
                }
                noButton {
                    callBackBookEnd()
                    viewModel.removeFromBookshelf { super.finish() }
                }
            }
        }
    }

    private fun callBackBookEnd() {
        SourceCallBack.callBackBook(SourceCallBack.END_READ, VideoPlay.source as BookSource?, VideoPlay.book, VideoPlay.chapter)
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
}
