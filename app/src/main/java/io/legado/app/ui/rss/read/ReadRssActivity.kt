package io.legado.app.ui.rss.read

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.content.res.Configuration
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import androidx.core.net.toUri
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.ui.rss.ink.stripHtmlToText
import io.legado.app.ui.rss.read.ink.ReadRssShell
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.script.rhino.runScriptWithContext
import androidx.viewbinding.ViewBinding
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.data.entities.RssArticle
import io.legado.app.constant.AppConst.imagePathKey
import io.legado.app.constant.AppLog
import io.legado.app.help.WebCacheManager
import io.legado.app.help.config.AppConfig
import io.legado.app.help.http.CookieManager
import io.legado.app.help.http.CookieStore
import io.legado.app.help.http.ForegroundWebViewGate
import io.legado.app.help.http.newCallResponse
import io.legado.app.help.http.text
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.lib.dialogs.selector
import io.legado.app.help.webView.PooledWebView
import io.legado.app.help.webView.WebProfile
import io.legado.app.help.webView.WebJsExtensions
import io.legado.app.help.webView.WebViewSecurityBaseline
import io.legado.app.help.webView.WebViewPool
import io.legado.app.help.webView.WebViewPool.BLANK_HTML
import io.legado.app.help.webView.WebViewPool.DATA_HTML
import io.legado.app.help.webView.shouldInjectPreloadJs
import io.legado.app.help.webView.toWebViewRequestConfig
import io.legado.app.model.Download
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.association.OnLineImportActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.rss.article.ReadRecordDialog
import io.legado.app.ui.rss.favorites.RssFavoritesDialog
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.utils.ACache
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.isTrue
import io.legado.app.utils.keepScreenOn
import io.legado.app.utils.longSnackbar
import io.legado.app.utils.openUrl
import io.legado.app.utils.share
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.startActivity
import io.legado.app.utils.textArray
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.toggleSystemBar
import io.legado.app.utils.visible
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.webView.WebJsExtensions.Companion.basicJs
import io.legado.app.help.webView.WebJsExtensions.Companion.JS_INJECTION
import io.legado.app.help.webView.WebJsExtensions.Companion.JS_URL
import io.legado.app.help.webView.WebJsExtensions.Companion.nameBasic
import io.legado.app.help.webView.WebJsExtensions.Companion.nameCache
import io.legado.app.help.webView.WebJsExtensions.Companion.nameJava
import io.legado.app.help.webView.WebJsExtensions.Companion.nameSource
import io.legado.app.help.webView.WebJsExtensions.Companion.nameUrl
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.apache.commons.text.StringEscapeUtils
import org.jsoup.Jsoup
import splitties.systemservices.powerManager
import java.io.ByteArrayInputStream
import java.lang.ref.WeakReference
import java.net.URLDecoder
import java.util.regex.PatternSyntaxException
import android.widget.FrameLayout
import androidx.core.graphics.createBitmap
import io.legado.app.help.http.okHttpClient

/**
 * 刷新订阅文章时是否保留原条目：源正文规则为空（靠描述渲染）即保留；描述规则非空才刷新。
 * R12 删旧碎片壳时该共享函数被连带误删，R25 按原始提交逐字恢复；同包 Activity 与测试直接引用。
 */
internal fun shouldPreserveRssArticleOnRefresh(
    ruleDescription: String?,
    ruleContent: String?,
) = ruleContent.isNullOrBlank() || !ruleDescription.isNullOrBlank()

/**
 * rss 阅读界面（落文 Compose 壳宿主，类名与 Manifest 入口不变）。
 *
 * 旧实现：`ActivityRssReadBinding` 视图链；本宿主保留 WebView 池化 / JS 注入 / 黑白名单 /
 * Cookie 与正文渲染链路原样，WebView 容器改由 AndroidView 包裹（WebView 实例仍走
 * [WebViewPool] 复用）。收藏 / 记录联动、已读标记、朗读、分享、浏览器打开、源码编辑、日志
 * 等动作逐条对齐旧菜单（见交付回执功能保全对照表）。
 */
class ReadRssActivity :
    VMBaseActivity<ViewBinding, ReadRssViewModel>(showOpenMenuIcon = false),
    RssFavoritesDialog.Callback {

    override val isComposeContentView = true
    override val viewModel by viewModels<ReadRssViewModel>()

    private lateinit var pooledWebView: PooledWebView
    private lateinit var currentWebView: WebView
    // Q-858：前台在飞闸许可持有标记；与池实例同生同灭，onDestroy 配对归还。
    private var foregroundPermitHeld = false

    private var isFullscreen = false
    private var wasScreenOff = false
    private var customWebViewCallback: WebChromeClient.CustomViewCallback? = null
    private var interfaceInjected: String? = null
    private var needClearHistory = true
    // shouldInterceptRequest runs off the main thread; never read WebView state there.
    @Volatile
    private var currentPageUrl: String? = null

    // ── Compose 视图状态 ──
    private var titleState by mutableStateOf("")
    private var progressState by mutableStateOf(0)
    // 阅读位置 0-100；null = 未加载 / 无滚动内容，底栏不显假数。
    private var readProgress by mutableStateOf<Int?>(null)
    private var starFavorited by mutableStateOf(false)
    private var ttsPlaying by mutableStateOf(false)
    private var webViewRef by mutableStateOf<WebView?>(null)
    private var webContainer: FrameLayout? = null
    private var fullscreenContainer: FrameLayout? = null
    // 五态快照：正文 / 链接 / 起始 HTML 任一到达即视为已载入；失败走 errorMessage，空正文走 emptyBody，断网走 offline。
    private var contentReady by mutableStateOf(false)
    private var errorMessage by mutableStateOf<String?>(null)
    private var emptyBody by mutableStateOf(false)
    private var offline by mutableStateOf(false)
    // 字号档：索引进 rssFontZoomSteps，落到 WebView settings.textZoom；会话内闭环，不写全局配置。
    private var fontZoomIndex by mutableStateOf(0)
    // 同源同分组条目快照：底部上一篇 / 下一篇按 link + sort 定位邻项。
    private var neighborArticles by mutableStateOf<List<RssArticle>>(emptyList())
    // 标题区元信息：首图 / 来源 / 时间，随条目快照刷新；WebView 内正文排版不动。
    private var articleHero by mutableStateOf<String?>(null)
    private var articleSource by mutableStateOf<String?>(null)
    private var articleDate by mutableStateOf<String?>(null)

    private val selectImageDir = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            ACache.get().put(imagePathKey, uri.toString())
            viewModel.saveImage(it.value, uri)
        }
    }

    private val rssJsExtensions by lazy { RssJsExtensions(this, viewModel.rssSource) }

    private val refreshNameList: MutableList<String> by lazy { mutableListOf() }

    private val editSourceResult = registerForActivityResult(
        StartActivityContract(RssSourceEditActivity::class.java)
    ) {
        if (it.resultCode == RESULT_OK) refresh()
    }

override fun onActivityCreated(savedInstanceState: Bundle?) {
        // 离线态首判：断网直接落整页离线兜底；重试时在 refresh() 里复判。
        offline = !NetworkUtils.isAvailable()
        lifecycleScope.launch {
            // Q-858：前台取池先过独立在飞闸；许可不足 FIFO 排队，不静默丢弃。
            ForegroundWebViewGate.acquire()
            if (!isActive) {
                ForegroundWebViewGate.release()
                return@launch
            }
            foregroundPermitHeld = true
            setupRssReadWebView()
        }
    }

    override fun renderCompose() {
        setContent {
            ReadRssShell(
                title = titleState,
                sourceName = articleSource,
                pubDate = articleDate,
                heroImage = articleHero,
                origin = viewModel.rssArticle?.origin ?: viewModel.origin.orEmpty(),
                loading = !contentReady,
                offline = offline,
                errorMessage = errorMessage,
                emptyBody = emptyBody,
                actions = topActions(),
                progress = progressState,
                readProgress = readProgress,
                fontZoomIndex = fontZoomIndex,
                canGoPrev = neighborIndex > 0,
                canGoNext = neighborIndex in 0 until neighborArticles.lastIndex,
                onBack = { onBackPressedDispatcher.onBackPressed() },
                onRetry = { refresh() },
                onFontZoomOut = {
                    fontZoomIndex = rssFontZoomStepDown(fontZoomIndex).also { applyFontZoom(it) }
                },
                onFontZoomIn = {
                    fontZoomIndex = rssFontZoomStepUp(fontZoomIndex).also { applyFontZoom(it) }
                },
                onOpenOrigin = { actionOpenBrowser() },
                onPrev = {
                    if (neighborIndex > 0) neighborArticles.getOrNull(neighborIndex - 1)?.let { openNeighbor(it) }
                },
                onNext = {
                    if (neighborIndex in 0 until neighborArticles.lastIndex) {
                        neighborArticles.getOrNull(neighborIndex + 1)?.let { openNeighbor(it) }
                    }
                },
            ) {
                // WebView 双槽原样保留：正文容器 + 全屏视频容器；内核挂载链路不动。
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).also { webContainer = it }
                    },
                    update = { container ->
                        webContainer = container
                        webViewRef?.let { wv ->
                            if (wv.parent !== container) container.addView(wv)
                        }
                    },
                )
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).also { fullscreenContainer = it }
                    },
                    update = { fullscreenContainer = it },
                )
            }
        }
    }

    /** 标题区元信息随条目快照刷新；正文 HTML 内自带的标题 / 出处不做剥离，排版能力不退化。 */
    private fun refreshArticleMeta() {
        val article = viewModel.rssArticle
        articleHero = article?.image
        articleSource = viewModel.rssSource?.sourceName ?: article?.origin
        articleDate = article?.pubDate
    }

    /** 当前条目在同源快照流中的下标；找不到返回 -1，上一篇 / 下一篇按钮据此置灰。 */
    private val neighborIndex: Int
        get() {
            val article = viewModel.rssArticle ?: return -1
            return neighborArticles.indexOfFirst { it.link == article.link && it.sort == article.sort }
        }

    /** 邻项跳转：复用既有 Activity start 入口与单顶复用协议，不另起路由业务。 */
    private fun openNeighbor(article: RssArticle) {
        ReadRssActivity.start(this, article.origin, article.title, article.link, article.sort)
    }

    /** 字号档落到 WebView `textZoom`；WebView 未取池时守卫跳过，不碰未初始化实例。 */
    private fun applyFontZoom(index: Int) {
        if (::currentWebView.isInitialized) {
            currentWebView.settings.textZoom = rssFontZoomAt(index)
        }
    }

    /**
     * 滚动位置换算 0-100；内容未撑开 / 视口未测量时回 null，底栏不显假数。
     * 占比钳制在 [0,1]，避免 WebView 内容高度与滚动像素口径漂移时越界。
     */
    private fun readPositionPercent(view: WebView, scrollY: Int): Int? {
        val contentHeight = view.contentHeight
        val viewHeight = view.height
        if (contentHeight <= 0 || viewHeight <= 0) return null
        val maxScroll = contentHeight - viewHeight
        if (maxScroll <= 0) return null
        val ratio = (scrollY.toFloat() / maxScroll).coerceIn(0f, 1f)
        return (ratio * 100).roundToInt()
    }

    private fun topActions(): List<io.legado.app.ui.rss.ink.RssTopAction> {
        val actions = mutableListOf<io.legado.app.ui.rss.ink.RssTopAction>()
        actions += io.legado.app.ui.rss.ink.RssTopAction(getString(R.string.refresh)) { actionRefresh() }
        actions += io.legado.app.ui.rss.ink.RssTopAction(
            if (starFavorited) getString(R.string.in_favorites) else getString(R.string.out_favorites)
        ) { actionFavorite() }
        actions += io.legado.app.ui.rss.ink.RssTopAction(getString(R.string.share)) { actionShare() }
        actions += io.legado.app.ui.rss.ink.RssTopAction(
            if (ttsPlaying) getString(R.string.aloud_stop) else getString(R.string.read_aloud)
        ) { actionReadAloud() }
        if (!viewModel.rssSource?.loginUrl.isNullOrBlank()) {
            actions += io.legado.app.ui.rss.ink.RssTopAction(getString(R.string.login)) { actionLogin() }
        }
        actions += io.legado.app.ui.rss.ink.RssTopAction(getString(R.string.open_in_browser)) { actionOpenBrowser() }
        actions += io.legado.app.ui.rss.ink.RssTopAction(getString(R.string.edit_source)) { actionEditSource() }
        actions += io.legado.app.ui.rss.ink.RssTopAction(getString(R.string.log)) { actionLog() }
        actions += io.legado.app.ui.rss.ink.RssTopAction(getString(R.string.read_record)) { actionRecord() }
        return actions
    }

    private fun setupRssReadWebView() {
        pooledWebView = WebViewPool.acquire(this)
        currentWebView = pooledWebView.realWebView
        webContainer?.addView(
            currentWebView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        webViewRef = currentWebView
        // 阅读位置监听：滚动时把可视区在正文高度中的占比回传底栏；无滚动内容 / 未加载回 null。
        currentWebView.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            readProgress = readPositionPercent(currentWebView, scrollY)
        }
        applyFontZoom(fontZoomIndex)

        viewModel.upStarMenuData.observe(this) { upStarMenu() }
        viewModel.upTtsMenuData.observe(this) { upTtsMenu(it) }
        viewModel.upTitleData.observe(this) { titleState = it }
        viewModel.neighborArticlesLiveData.observe(this) { neighborArticles = it }

        initView()
        initWebView()
        initLiveData()
        viewModel.initData(intent)
        currentWebView.clearHistory()

        onBackPressedDispatcher.addCallback(this) {
            if (fullscreenContainer?.childCount ?: 0 > 0) {
                customWebViewCallback?.onCustomViewHidden()
                return@addCallback
            }
            if (currentWebView.canGoBack()) {
                val list = currentWebView.copyBackForwardList()
                val size = list.size
                if (size == 1) {
                    finish()
                    return@addCallback
                }
                val currentIndex = list.currentIndex
                val currentItem = list.currentItem
                val currentUrl = currentItem?.originalUrl ?: BLANK_HTML
                val currentTitle = currentItem?.title
                // 从后往前找，找到第一个不同链接的页面，计算需要回退多少步，避免刷新后返回不灵
                var steps = 1
                for (i in currentIndex - 1 downTo 0) {
                    val item = list.getItemAtIndex(i)
                    val itemTitle = item.title
                    val index = refreshNameList.indexOf(itemTitle)
                    if (index != -1) {
                        refreshNameList.removeAt(index)
                        steps++
                        continue
                    }
                    val itemUrl = item.originalUrl
                    if (itemUrl == BLANK_HTML) {
                        finish()
                        return@addCallback
                    }
                    if (itemUrl != currentUrl || itemTitle != currentTitle) break
                    if (currentUrl == DATA_HTML) break
                    steps++
                }
                if (steps == size) {
                    finish()
                    return@addCallback
                }
                currentWebView.goBackOrForward(-steps)
                return@addCallback
            }
            finish()
        }
    }

    private fun refresh() {
        // 重试 / 刷新先回五态快照：清失败文案与空正文标记，复判离线，回到加载态再由新数据复位。
        offline = !NetworkUtils.isAvailable()
        errorMessage = null
        emptyBody = false
        contentReady = false
        readProgress = null
        refreshArticleMeta()
        if (viewModel.rssSource?.singleUrl == true) {
            currentWebView.reload()
            contentReady = true
            return
        }
        currentWebView.title?.let { refreshNameList.add(it) }
        viewModel.rssArticle?.let {
            if (shouldPreserveRssArticleOnRefresh(
                    viewModel.rssSource?.ruleDescription,
                    viewModel.rssSource?.ruleContent,
                )
            ) {
                start(this, it.origin, it.title, it.link, it.sort)
            } else {
                start(this, true, it.origin, it.title, it.link)
            }
        } ?: run {
            viewModel.initData(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        progressState = 30
        offline = !NetworkUtils.isAvailable()
        errorMessage = null
        emptyBody = false
        contentReady = false
        readProgress = null
        setIntent(intent)
        viewModel.initData(intent)
    }

    @SuppressLint("SwitchIntDef")
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        when (newConfig.orientation) {
            Configuration.ORIENTATION_LANDSCAPE -> {
                insetsController.hide(WindowInsetsCompat.Type.statusBars())
                insetsController.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }

            Configuration.ORIENTATION_PORTRAIT -> {
                insetsController.show(WindowInsetsCompat.Type.statusBars())
            }
        }
    }

    // ── 菜单动作（旧 rss_read.xml 条目逐条迁移） ──

    private fun actionRefresh() = refresh()

    private fun actionFavorite() {
        viewModel.addFavorite()
        viewModel.rssArticle?.let { showDialogFragment(RssFavoritesDialog(it)) }
    }

    private fun actionShare() {
        currentWebView.url?.let { share(it) }
            ?: viewModel.rssArticle?.let { share(it.link) }
            ?: toastOnUi(R.string.null_url)
    }

    private fun actionReadAloud() = readAloud()

    private fun actionLogin() {
        startActivity<SourceLoginActivity> {
            putExtra("type", "rssSource")
            putExtra("key", viewModel.rssSource?.sourceUrl)
        }
    }

    private fun actionOpenBrowser() {
        currentWebView.url?.let { openUrl(it) } ?: toastOnUi("url null")
    }

    private fun actionEditSource() {
        viewModel.rssSource?.sourceUrl?.let {
            editSourceResult.launch { putExtra("sourceUrl", it) }
        }
    }

    private fun actionLog() = showDialogFragment<AppLogDialog>()

    private fun actionRecord() =
        showDialogFragment(ReadRecordDialog(viewModel.rssSource?.sourceUrl))

    override fun updateFavorite(title: String?, group: String?) {
        viewModel.rssArticle?.let {
            if (title != null) it.title = title
            if (group != null) it.group = group
        }
        viewModel.updateFavorite()
    }

    override fun deleteFavorite() = viewModel.delFavorite()

    private fun initView() {
        // 窗口 insets 由 Compose 根视图消费，旧 root 兜底监听保留为无操作占位。
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun initWebView() {
        currentWebView.webChromeClient = CustomWebChromeClient()
        // R15 安全基线：远程订阅源剖面收口 file/content 跨域、混合内容与第三方 Cookie。
        WebViewSecurityBaseline.apply(currentWebView.settings, WebProfile.RemoteSource, "ReadRssActivity")
        WebViewSecurityBaseline.applyCookiePolicy(currentWebView, "ReadRssActivity")
        // 添加屏幕方向控制，网页关闭，openUI
        currentWebView.addJavascriptInterface(JSInterface(this), nameBasic)
        WebViewSecurityBaseline.auditBridge("ReadRssActivity", nameBasic)
        currentWebView.webViewClient = CustomWebViewClient()
        currentWebView.setOnLongClickListener {
            val hitTestResult = currentWebView.hitTestResult
            if (hitTestResult.type == WebView.HitTestResult.IMAGE_TYPE ||
                hitTestResult.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
            ) {
                hitTestResult.extra?.let { webPic ->
                    selector(
                        arrayListOf(
                            SelectItem(getString(R.string.action_save), "save"),
                            SelectItem(getString(R.string.select_folder), "selectFolder")
                        )
                    ) { _, charSequence, _ ->
                        when (charSequence.value) {
                            "save" -> saveImage(webPic)
                            "selectFolder" -> selectSaveFolder(null)
                        }
                    }
                    return@setOnLongClickListener true
                }
            }
            return@setOnLongClickListener false
        }
        currentWebView.setDownloadListener { url, _, contentDisposition, _, _ ->
            var fileName = URLUtil.guessFileName(url, contentDisposition, null)
            fileName = URLDecoder.decode(fileName, "UTF-8")
            currentWebView.longSnackbar(fileName, getString(R.string.action_download)) {
                Download.start(this, url, fileName)
            }
        }
    }

    private fun saveImage(webPic: String) {
        val path = ACache.get().getAsString(imagePathKey)
        if (path.isNullOrEmpty()) {
            selectSaveFolder(webPic)
        } else {
            viewModel.saveImage(webPic, path.toUri())
        }
    }

    private fun selectSaveFolder(webPic: String?) {
        val default = arrayListOf<SelectItem<Int>>()
        val path = ACache.get().getAsString(imagePathKey)
        if (!path.isNullOrEmpty()) default.add(SelectItem(path, -1))
        selectImageDir.launch {
            otherActions = default
            value = webPic
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun initLiveData() {
        viewModel.contentLiveData.observe(this) { content ->
            viewModel.rssArticle?.let {
                upWebviewSettings()
                initJavascriptInterface()
                val rssSource = viewModel.rssSource
                val html = viewModel.clHtml(content, rssSource?.style)
                val url = NetworkUtils.getAbsoluteURL(it.origin, it.link).substringBefore("@js")
                val baseUrl = if (rssSource?.loadWithBaseUrl == false) null else url
                currentPageUrl = url
                currentWebView.loadDataWithBaseURL(baseUrl, html, "text/html", "utf-8", url)
            }
            // 纯文本压空即空正文态；解析 / 选择复制 / 外链分流仍走 WebView 内核，不在此截断。
            emptyBody = stripHtmlToText(content).isBlank()
            refreshArticleMeta()
            contentReady = true
        }
        viewModel.urlLiveData.observe(this) { urlState ->
            val requestConfig = urlState.headerMap.toWebViewRequestConfig(urlState.getUserAgent())
            upWebviewSettings(requestConfig.userAgent)
            initJavascriptInterface()
            CookieManager.applyToWebView(urlState.url)
            currentPageUrl = urlState.url
            currentWebView.loadUrl(urlState.url, requestConfig.additionalHeaders)
            refreshArticleMeta()
            contentReady = true
        }
        viewModel.htmlLiveData.observe(this) { html ->
            viewModel.rssSource?.let {
                upWebviewSettings()
                initJavascriptInterface()
                val baseUrl = if (it.loadWithBaseUrl) it.sourceUrl else null
                currentPageUrl = it.sourceUrl
                currentWebView.loadDataWithBaseURL(baseUrl, html, "text/html", "utf-8", it.sourceUrl)
            }
            refreshArticleMeta()
            contentReady = true
        }
        viewModel.errorLiveData.observe(this) { message ->
            errorMessage = message
            contentReady = true
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun upWebviewSettings(userAgent: String? = null) {
        viewModel.rssSource?.let { s ->
            val sourceUserAgent = viewModel.headerMap
                .toWebViewRequestConfig(AppConfig.userAgent)
                .userAgent
            currentWebView.settings.run {
                this.userAgentString = userAgent ?: sourceUserAgent
                javaScriptEnabled = s.enableJs
                cacheMode = if (s.cacheFirst) WebSettings.LOAD_CACHE_ELSE_NETWORK else WebSettings.LOAD_DEFAULT
            }
        }
    }

    private fun initJavascriptInterface() {
        viewModel.rssSource?.let {
            if (interfaceInjected != it.sourceUrl) {
                interfaceInjected = it.sourceUrl
                if (!viewModel.hasPreloadJs) return
                val webJsExtensions = WebJsExtensions(it, this, currentWebView)
                currentWebView.addJavascriptInterface(webJsExtensions, nameJava)
                WebViewSecurityBaseline.auditBridge("ReadRssActivity", nameJava)
                currentWebView.addJavascriptInterface(it, nameSource)
                WebViewSecurityBaseline.auditBridge("ReadRssActivity", nameSource)
                currentWebView.addJavascriptInterface(WebCacheManager, nameCache)
                WebViewSecurityBaseline.auditBridge("ReadRssActivity", nameCache)
            }
        }
    }

    private fun upStarMenu() {
        starFavorited = viewModel.rssStar != null
    }

    private fun upTtsMenu(isPlaying: Boolean) {
        ttsPlaying = isPlaying
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun readAloud() {
        if (viewModel.tts?.isSpeaking == true) {
            viewModel.tts?.stop()
            upTtsMenu(false)
        } else {
            currentWebView.settings.javaScriptEnabled = true
            currentWebView.evaluateJavascript("document.documentElement.outerHTML") {
                val html = StringEscapeUtils.unescapeJson(it).replace("^\"|\"$".toRegex(), "")
                viewModel.readAloud(Jsoup.parse(html).textArray().joinToString("\n"))
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (powerManager.isInteractive) {
            wasScreenOff = false
            currentWebView.onPause()
        } else {
            wasScreenOff = true
        }
    }

    override fun onResume() {
        super.onResume()
        if (!wasScreenOff) currentWebView.onResume()
    }

    override fun onDestroy() {
        // 推迟取池时可能尚未完成初始化，lateinit 守卫避免销毁期二次崩溃。
        if (::pooledWebView.isInitialized) WebViewPool.release(pooledWebView)
        if (foregroundPermitHeld) {
            ForegroundWebViewGate.release()
            foregroundPermitHeld = false
        }
        super.onDestroy()
    }

    private class JSInterface(activity: ReadRssActivity) {
        private val activityRef: WeakReference<ReadRssActivity> = WeakReference(activity)

        @JavascriptInterface
        fun lockOrientation(orientation: String) {
            val ctx = activityRef.get()
            if (ctx != null && ctx.isFullscreen && !ctx.isFinishing && !ctx.isDestroyed) {
                ctx.runOnUiThread {
                    ctx.requestedOrientation = when (orientation) {
                        "portrait", "portrait-primary" -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        "portrait-secondary" -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
                        "landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        "landscape-primary" -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        "landscape-secondary" -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                        "any", "unspecified" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR
                        else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    }
                }
            }
        }

        @JavascriptInterface
        fun onCloseRequested() {
            val ctx = activityRef.get()
            if (ctx != null && !ctx.isFinishing && !ctx.isDestroyed) {
                ctx.runOnUiThread { ctx.finish() }
            }
        }
    }

    inner class CustomWebChromeClient : WebChromeClient() {
        override fun getDefaultVideoPoster(): Bitmap =
            super.getDefaultVideoPoster() ?: createBitmap(100, 100)

        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            super.onProgressChanged(view, newProgress)
            progressState = newProgress
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            isFullscreen = true
            webContainer?.visibility = View.INVISIBLE
            fullscreenContainer?.addView(view)
            customWebViewCallback = callback
            keepScreenOn(true)
            toggleSystemBar(false)
            if (viewModel.rssSource?.enableJs == false) {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
            }
        }

        override fun onHideCustomView() {
            isFullscreen = false
            fullscreenContainer?.removeAllViews()
            webContainer?.visible()
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            keepScreenOn(false)
            toggleSystemBar(true)
        }

        /* 覆盖 window.close() */
        override fun onCloseWindow(window: WebView?) {
            finish()
        }

        /* 监听网页日志 */
        override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
            viewModel.rssSource?.let { source ->
                if (source.showWebLog) {
                    val messageLevel = consoleMessage.messageLevel().name
                    val message = consoleMessage.message()
                    AppLog.put(
                        "${source.getTag()}${messageLevel}: $message",
                        NoStackTraceException("\n$message\n- Line ${consoleMessage.lineNumber()} of ${consoleMessage.sourceId()}")
                    )
                    return true
                }
            }
            return false
        }
    }

    inner class CustomWebViewClient : WebViewClient() {

        override fun shouldOverrideUrlLoading(
            view: WebView, request: WebResourceRequest
        ): Boolean = shouldOverrideUrlLoading(request.url)

        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION", "KotlinRedundantDiagnosticSuppress")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
            shouldOverrideUrlLoading(url.toUri())

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            currentPageUrl = url
            readProgress = null
            if (needClearHistory) {
                needClearHistory = false
                currentWebView.clearHistory()
            }
            super.onPageStarted(view, url, favicon)
            currentWebView.evaluateJavascript(basicJs, null)
        }

        private var jsInjected = false

        /**
         * 有黑名单：黑名单匹配返回空白；没有黑名单再判断白名单，白名单中的才通过；都没有不做处理。
         */
        override fun shouldInterceptRequest(
            view: WebView, request: WebResourceRequest
        ): WebResourceResponse? {
            val url = request.url.toString()
            val source = viewModel.rssSource ?: return super.shouldInterceptRequest(view, request)
            if (request.isForMainFrame) {
                if (viewModel.hasPreloadJs) {
                    jsInjected = false
                    if (url.startsWith("data:text/html;") || request.method == "POST") {
                        return super.shouldInterceptRequest(view, request)
                    }
                    return runBlocking(IO) {
                        getModifiedContentWithJs(url, request) ?: super.shouldInterceptRequest(view, request)
                    }
                }
                return super.shouldInterceptRequest(view, request)
            } else if (!jsInjected && url == nameUrl) {
                jsInjected = true
                val preloadJs = source.preloadJs ?: ""
                return WebResourceResponse(
                    "text/javascript",
                    "utf-8",
                    ByteArrayInputStream("(() => {$JS_INJECTION\n$preloadJs\n})();".toByteArray())
                )
            }
            val blacklist = source.contentBlacklist?.splitNotBlank(",")
            if (!blacklist.isNullOrEmpty()) {
                blacklist.forEach {
                    try {
                        if (url.startsWith(it) || url.matches(it.toRegex())) return createEmptyResource()
                    } catch (e: PatternSyntaxException) {
                        AppLog.put("黑名单规则正则语法错误 源名称:${source.sourceName} 正则:$it", e)
                    }
                }
            } else {
                val whitelist = source.contentWhitelist?.splitNotBlank(",")
                if (!whitelist.isNullOrEmpty()) {
                    var matched = false
                    whitelist.forEach {
                        try {
                            if (url.startsWith(it) || url.matches(it.toRegex())) matched = true
                        } catch (e: PatternSyntaxException) {
                            val msg = "白名单规则正则语法错误 源名称:${source.sourceName} 正则:$it"
                            AppLog.put(msg, e)
                        }
                    }
                    if (!matched) return createEmptyResource()
                }
            }
            if (AppConfig.isCronet && RssWebResourceProxy.shouldProxy(
                    url = url,
                    method = request.method,
                    isForMainFrame = request.isForMainFrame,
                    requestHeaders = request.requestHeaders,
                    preloadUrl = nameUrl,
                )
            ) {
                return runBlocking(IO) { getProxiedResource(request) }
            }
            return super.shouldInterceptRequest(view, request)
        }

        private suspend fun getProxiedResource(request: WebResourceRequest): WebResourceResponse {
            val url = request.url.toString()
            val sameOrigin = isSameOrigin(url)
            val sourceCookie = if (sameOrigin) {
                viewModel.headerMap.entries.firstOrNull {
                    it.key.equals("Cookie", ignoreCase = true)
                }?.value
            } else null
            val cookie = runCatching {
                CookieManager.mergeCookies(
                    sourceCookie,
                    runCatching { CookieStore.getCookie(url) }.getOrNull(),
                    runCatching { webCookieManager.getCookie(url) }.getOrNull(),
                )
            }.getOrNull()
            val response = try {
                okHttpClient.newCallResponse {
                    url(url)
                    method(request.method, null)
                    RssWebResourceProxy.requestHeaders(
                        sourceHeaders = if (sameOrigin) viewModel.headerMap else emptyMap(),
                        webViewHeaders = request.requestHeaders,
                        cookie = cookie,
                    ).forEach { (name, value) -> header(name, value) }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLog.put("RSS 子资源 Cronet 请求失败\n$url\n${error.localizedMessage}", error)
                return createProxyErrorResource()
            }

            response.headers("Set-Cookie").forEach { setCookie ->
                webCookieManager.setCookie(url, setCookie)
            }
            if (!RssWebResourceProxy.supportsStatus(response.code)) {
                response.close()
                AppLog.put("RSS 子资源收到不支持的重定向状态 ${response.code}\n$url")
                return createProxyErrorResource()
            }

            val body = response.body
            val contentType = body.contentType()?.toString()
            return WebResourceResponse(
                RssWebResourceProxy.mimeType(contentType) ?: "application/octet-stream",
                RssWebResourceProxy.encoding(contentType) ?: "utf-8",
                RssProxyResponseInputStream(response, body),
            ).also { webResponse ->
                webResponse.setStatusCodeAndReasonPhrase(
                    response.code,
                    RssWebResourceProxy.reasonPhrase(response.message),
                )
                webResponse.responseHeaders = RssWebResourceProxy.responseHeaders(response.headers)
            }
        }

        private fun createProxyErrorResource(): WebResourceResponse = WebResourceResponse(
            "text/plain", "utf-8",
            ByteArrayInputStream("RSS resource unavailable".toByteArray()),
        ).also { it.setStatusCodeAndReasonPhrase(502, "Bad Gateway") }

        private fun isSameOrigin(url: String): Boolean {
            val target = url.toUri()
            if (target.scheme !in setOf("http", "https") || target.host.isNullOrBlank()) return false
            val page = sequenceOf(
                currentPageUrl,
                viewModel.rssArticle?.let {
                    NetworkUtils.getAbsoluteURL(it.origin, it.link)
                },
            ).filterNotNull()
                .map(String::toUri)
                .firstOrNull { it.scheme in setOf("http", "https") && !it.host.isNullOrBlank() }
                ?: return false
            return target.scheme.equals(page.scheme, ignoreCase = true)
                && target.host.equals(page.host, ignoreCase = true)
                && (target.port == page.port || target.port == -1 && page.port == -1)
        }

        private suspend fun getModifiedContentWithJs(url: String, request: WebResourceRequest): WebResourceResponse? {
            try {
                val cookie = webCookieManager.getCookie(url)
                val res = okHttpClient.newCallResponse {
                    url(url)
                    method(request.method, null)
                    if (!cookie.isNullOrEmpty()) addHeader("Cookie", cookie)
                    request.requestHeaders?.forEach { (key, value) -> addHeader(key, value) }
                }
                res.headers("Set-Cookie").forEach { setCookie ->
                    webCookieManager.setCookie(url, setCookie)
                }
                val body = res.body
                val contentType = body.contentType()
                if (!shouldInjectPreloadJs(contentType, res.header("Content-Disposition"))) {
                    res.close()
                    return null
                }
                val mimeType = contentType?.toString()?.substringBefore(";") ?: "text/html"
                val charset = contentType?.charset() ?: Charsets.UTF_8
                val charsetName = charset.name()
                val bodyText = body.text().let { originalText ->
                    val headIndex = originalText.indexOf("<head", ignoreCase = true)
                    if (headIndex >= 0) {
                        val closingHeadIndex = originalText.indexOf('>', startIndex = headIndex)
                        if (closingHeadIndex >= 0) {
                            val insertPos = closingHeadIndex + 1
                            StringBuilder(originalText).insert(insertPos, JS_URL).toString()
                        } else originalText
                    } else originalText
                }
                return WebResourceResponse(
                    mimeType, charsetName,
                    ByteArrayInputStream(bodyText.toByteArray(charset))
                )
            } catch (_: Exception) {
                return null
            }
        }

        override fun onPageFinished(view: WebView, url: String) {
            super.onPageFinished(view, url)
            if (URLUtil.isNetworkUrl(url)) {
                webCookieManager.getCookie(url)?.takeIf { it.isNotBlank() }?.let { cookie ->
                    CookieStore.setCookie(url, cookie)
                }
            }
            view.title?.let { title ->
                if (title != url && title != view.url && title.isNotBlank() &&
                    url != BLANK_HTML && !url.contains(title)
                ) {
                    titleState = title
                } else {
                    titleState = viewModel.upTitleData.value ?: ""
                }
            }
            viewModel.rssSource?.injectJs?.let {
                if (it.isNotBlank()) view.evaluateJavascript(it, null)
            }
        }

        private fun createEmptyResource(): WebResourceResponse =
            WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream("".toByteArray()))

        private fun shouldOverrideUrlLoading(url: Uri): Boolean {
            viewModel.rssSource?.let { source ->
                source.shouldOverrideUrlLoading?.takeUnless(String::isNullOrBlank)?.let { js ->
                    val startTime = SystemClock.uptimeMillis()
                    val result = runCatching {
                        runScriptWithContext(lifecycleScope.coroutineContext) {
                            source.evalJS(js) {
                                put("java", rssJsExtensions)
                                put("url", url.toString())
                            }.toString()
                        }
                    }.onFailure {
                        AppLog.put("${source.getTag()}: url跳转拦截js出错", it)
                    }.getOrNull()
                    if (SystemClock.uptimeMillis() - startTime > 99) {
                        AppLog.put("${source.getTag()}: url跳转拦截js执行耗时过长")
                    }
                    if (result.isTrue()) return true
                }
            }
            return handleCommonSchemes(url)
        }

        private fun handleCommonSchemes(url: Uri): Boolean =
            when (val decision = WebViewSecurityBaseline.classify(url, "ReadRssActivity")) {
                is WebViewSecurityBaseline.SchemeDecision.Load -> false
                is WebViewSecurityBaseline.SchemeDecision.InternalImport -> {
                    startActivity<OnLineImportActivity> { data = url }
                    true
                }

                is WebViewSecurityBaseline.SchemeDecision.ExternalConfirm -> {
                    currentWebView.longSnackbar(R.string.jump_to_another_app, R.string.confirm) { openUrl(decision.uri) }
                    true
                }
            }

        @SuppressLint("WebViewClientOnReceivedSslError")
        override fun onReceivedSslError(
            view: WebView?, handler: SslErrorHandler?, error: SslError?
        ) {
            WebViewSecurityBaseline.recordSslError("ReadRssActivity", view?.url, error)
            handler?.proceed()
        }
    }

    companion object {
        fun start(context: Context, singleTop: Boolean, origin: String, title: String? = null, url: String? = null, startHtml: String? = null) {
            context.startActivity<ReadRssActivity> {
                putExtra("origin", origin)
                putExtra("title", title)
                putExtra("openUrl", url)
                putExtra("startHtml", startHtml)
                if (singleTop) addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        }

        /** 知晓 rssArticle 的打开 */
        fun start(context: Context, origin: String, title: String?, link: String, sort: String) {
            context.startActivity<ReadRssActivity> {
                putExtra("origin", origin)
                putExtra("title", title)
                putExtra("link", link)
                putExtra("sort", sort)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        }

        private val webCookieManager by lazy { android.webkit.CookieManager.getInstance() }
    }
}
