package io.legado.app.ui.browser

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.constant.AppConst.imagePathKey
import io.legado.app.constant.AppLog
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.WebCacheManager
import io.legado.app.help.config.AppConfig
import io.legado.app.help.http.CookieStore
import io.legado.app.help.http.ForegroundWebViewGate
import io.legado.app.help.http.CookieManager as AppCookieManager
import io.legado.app.help.source.SourceVerificationHelp
import io.legado.app.help.webView.PooledWebView
import io.legado.app.help.webView.WebJsExtensions
import io.legado.app.help.webView.WebJsExtensions.Companion.basicJs
import io.legado.app.help.webView.WebJsExtensions.Companion.nameBasic
import io.legado.app.help.webView.WebJsExtensions.Companion.nameCache
import io.legado.app.help.webView.WebJsExtensions.Companion.nameJava
import io.legado.app.help.webView.WebViewPool
import io.legado.app.help.webView.WebViewPool.BLANK_HTML
import io.legado.app.help.webView.WebViewPool.DATA_HTML
import io.legado.app.help.webView.toWebViewRequestConfig
import io.legado.app.model.Download
import io.legado.app.ui.association.OnLineImportActivity
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolActionButton
import io.legado.app.ui.components.ToolTopBar
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.ACache
import io.legado.app.utils.keepScreenOn
import io.legado.app.utils.openUrl
import io.legado.app.utils.setOnApplyWindowInsetsListenerCompat
import io.legado.app.utils.sendToClip
import io.legado.app.utils.startActivity
import io.legado.app.utils.toggleSystemBar
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import splitties.systemservices.powerManager
import splitties.views.bottomPadding
import java.lang.ref.WeakReference
import java.net.URLDecoder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit.SECONDS
import androidx.core.graphics.createBitmap

/**
 * 落文 · 内置浏览器（C8 Compose 自绘壳）。
 *
 * 旧实现为 `VMBaseActivity` + `activity_web_view.xml`；迁移后壳只做宿主 / 生命周期 / 回退栈 / 全屏编排，
 * 池化 WebView 经 AndroidView 内嵌。前台在飞闸（Q-858）配对持有归还、Cookie 同步、外链拦截、
 * 校验结果回写、JS 桥与下载 / 存图链路口径不变。
 *
 * 保留 AppCompatActivity 宿主仅为承接共享 JS 桥 [WebJsExtensions] 的历史类型契约；壳内无 XML / Binding 编排。
 */
class WebViewActivity : AppCompatActivity() {

    companion object {
        // 是否输出日志
        var sessionShowWebLog = false
    }

    private lateinit var pooledWebView: PooledWebView
    private lateinit var currentWebView: WebView
    // Q-858：前台在飞闸许可持有标记；与池实例同生同灭，onDestroy 配对归还。
    private var foregroundPermitHeld = false

    private var customWebViewCallback: WebChromeClient.CustomViewCallback? = null
    private var webPic: String? = null
    private var isCloudflareChallenge = false
    private var isFullScreen = false
    private var isWebFullscreen = false
    private var orientationBeforeWebFullscreen: Int? = null
    private var pendingWebOrientation: Int? = null
    private var wasScreenOff = false
    private var needClearHistory = true

    private val viewModel by viewModels<WebViewModel>()

    // Compose 容器引用（AndroidView 工厂回填），保留旧 R.id 便于结构回证。
    private var webContainer: android.widget.FrameLayout? = null
    private var customContainer: android.widget.FrameLayout? = null

    private var titleState by mutableStateOf("")
    private var subtitleState by mutableStateOf("")
    private var progressState by mutableStateOf(0)
    private var showMain by mutableStateOf(true)
    private var imagePicState by mutableStateOf<String?>(null)
    private var confirmDeleteState by mutableStateOf(false)
    private var downloadPromptState by mutableStateOf<String?>(null)

    private val saveImage = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            ACache.get().put(imagePathKey, uri.toString())
            viewModel.saveImage(webPic, uri.toString())
        }
    }

    private fun refresh() {
        currentWebView.reload()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            // Q-858：前台取池先过独立在飞闸；许可不足 FIFO 排队，不静默丢弃。
            ForegroundWebViewGate.acquire()
            if (!isActive) {
                ForegroundWebViewGate.release()
                return@launch
            }
            foregroundPermitHeld = true
            setupBrowserWebView()
        }
        setContent {
            Column(Modifier.fillMaxSize().background(ComponentTokens.bgPage)) {
                ToolTopBar(
                    title = titleState.ifBlank { getString(R.string.loading) },
                    onBack = { onBackPressedDispatcher.onBackPressed() },
                    actions = buildToolbarActions(),
                )
                if (subtitleState.isNotBlank()) {
                    BasicText(
                        subtitleState,
                        style = androidx.compose.ui.text.TextStyle(
                            color = ComponentTokens.textSecondary,
                            fontSize = 12.sp,
                        ),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp)) {
                    if (progressState < 100) {
                        Box(
                            Modifier
                                .fillMaxWidth(progressState / 100f)
                                .height(1.dp)
                                .background(ComponentTokens.brandGold),
                        )
                    }
                }
                Box(Modifier.fillMaxSize()) {
                    AndroidView(
                        factory = { ctx ->
                            android.widget.FrameLayout(ctx).apply {
                                id = R.id.web_view_container
                                webContainer = this
                                setOnApplyWindowInsetsListenerCompat { view, windowInsets ->
                                    val typeMask =
                                        WindowInsetsCompat.Type.systemBars() or
                                            WindowInsetsCompat.Type.ime()
                                    view.bottomPadding = windowInsets.getInsets(typeMask).bottom
                                    windowInsets
                                }
                            }
                        },
                        update = { container ->
                            if (::currentWebView.isInitialized && currentWebView.parent !== container) {
                                container.removeAllViews()
                                container.addView(currentWebView)
                            }
                        },
                        modifier = Modifier.fillMaxSize().then(
                            if (showMain) Modifier else Modifier.width(0.dp).height(0.dp),
                        ),
                    )
                    AndroidView(
                        factory = { ctx ->
                            android.widget.FrameLayout(ctx).apply {
                                id = R.id.custom_web_view
                                customContainer = this
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            ImagePickDialog()
            DeleteConfirmDialog()
            DownloadPromptDialog()
            ExternalSchemeDialog()
        }
    }

    private fun buildToolbarActions(): List<ToolAction> {
        val actions = mutableListOf<ToolAction>()
        actions.add(ToolAction(getString(R.string.refresh), onClick = { refresh() }))
        actions.add(ToolAction(getString(R.string.open_in_browser), onClick = { openUrl(viewModel.baseUrl) }))
        actions.add(ToolAction(getString(R.string.copy_text), onClick = { sendToClip(viewModel.baseUrl) }))
        actions.add(ToolAction(getString(R.string.ok), onClick = { onConfirmOk() }))
        actions.add(ToolAction(getString(R.string.full_screen), onClick = { toggleFullScreen() }))
        actions.add(
            ToolAction(getString(R.string.show_web_log), onClick = {
                sessionShowWebLog = !sessionShowWebLog
            }),
        )
        if (viewModel.sourceOrigin.isNotEmpty()) {
            actions.add(ToolAction(getString(R.string.disable_source), onClick = {
                viewModel.disableSource { finish() }
            }))
            actions.add(ToolAction(getString(R.string.delete_source), onClick = {
                confirmDeleteState = true
            }, danger = true))
        }
        return actions
    }

    private fun onConfirmOk() {
        if (viewModel.sourceVerificationEnable) {
            viewModel.saveVerificationResult(currentWebView) { finish() }
        } else {
            finish()
        }
    }

    private fun setupBrowserWebView() {
        pooledWebView = WebViewPool.acquire(this)
        currentWebView = pooledWebView.realWebView
        webContainer?.addView(currentWebView)
        if (!SourceVerificationHelp.attachVerificationUi(
                intent.getStringExtra("verificationResultKey"),
                ::finishVerificationUi,
            )
        ) {
            finish()
            return
        }
        currentWebView.post { currentWebView.clearHistory() }
        titleState = intent.getStringExtra("title") ?: getString(R.string.loading)
        subtitleState = intent.getStringExtra("sourceName").orEmpty()
        viewModel.initData(intent) {
            val url = viewModel.baseUrl
            val headerMap = viewModel.headerMap
            val requestConfig = headerMap.toWebViewRequestConfig(AppConfig.userAgent)
            initWebView(url, requestConfig.userAgent)
            val html = viewModel.html
            if (html.isNullOrEmpty()) {
                currentWebView.loadUrl(url, requestConfig.additionalHeaders)
            } else {
                if (viewModel.localHtml) {
                    viewModel.source?.let {
                        val webJsExtensions = WebJsExtensions(it, this, currentWebView)
                        currentWebView.addJavascriptInterface(webJsExtensions, nameJava)
                    }
                    currentWebView.addJavascriptInterface(WebCacheManager, nameCache)
                }
                currentWebView.loadDataWithBaseURL(url, html, "text/html", "utf-8", url)
            }
        }
        currentWebView.clearHistory()
        onBackPressedDispatcher.addCallback(this) {
            customContainer?.let { if (it.childCount > 0) { hideCustomView(); return@addCallback } }
            if (isFullScreen) {
                toggleFullScreen()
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
                var steps = 1
                for (i in currentIndex - 1 downTo 0) {
                    val item = list.getItemAtIndex(i)
                    val itemUrl = item.originalUrl
                    if (itemUrl == BLANK_HTML) {
                        finish()
                        return@addCallback
                    }
                    if (itemUrl != currentUrl || currentTitle != item.title) {
                        break
                    }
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

    //实现starBrowser调起页面全屏
    private fun toggleFullScreen() {
        isFullScreen = !isFullScreen
        toggleSystemBar(!isFullScreen)
        if (isFullScreen) supportActionBar?.hide() else supportActionBar?.show()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun initWebView(url: String, userAgent: String) {
        currentWebView.webChromeClient = CustomWebChromeClient()
        // 添加 JavaScript 接口
        currentWebView.addJavascriptInterface(JSInterface(this), nameBasic)
        currentWebView.webViewClient = CustomWebViewClient()
        currentWebView.settings.apply {
            useWideViewPort = true
            loadWithOverviewMode = true
            userAgentString = userAgent
        }
        AppCookieManager.applyToWebView(url)
        currentWebView.setOnLongClickListener {
            val hitTestResult = currentWebView.hitTestResult
            if (hitTestResult.type == WebView.HitTestResult.IMAGE_TYPE ||
                hitTestResult.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
            ) {
                hitTestResult.extra?.let { pic ->
                    webPic = pic
                    imagePicState = pic
                    return@setOnLongClickListener true
                }
            }
            return@setOnLongClickListener false
        }
        currentWebView.setDownloadListener { url, _, contentDisposition, _, _ ->
            var fileName = URLUtil.guessFileName(url, contentDisposition, null)
            fileName = URLDecoder.decode(fileName, "UTF-8")
            downloadPromptState = fileName
            pendingDownloadUrl = url
        }
    }

    private var pendingDownloadUrl: String? = null

    private fun saveImage(webPic: String) {
        this.webPic = webPic
        val path = ACache.get().getAsString(imagePathKey)
        if (path.isNullOrEmpty()) {
            selectSaveFolder()
        } else {
            viewModel.saveImage(webPic, path)
        }
    }

    private fun selectSaveFolder() {
        val default = arrayListOf<io.legado.app.lib.dialogs.SelectItem<Int>>()
        val path = ACache.get().getAsString(imagePathKey)
        if (!path.isNullOrEmpty()) {
            default.add(io.legado.app.lib.dialogs.SelectItem(path, -1))
        }
        saveImage.launch {
            otherActions = default
        }
    }

    override fun finish() {
        SourceVerificationHelp.checkResult(intent.getStringExtra("verificationResultKey"))
        super.finish()
    }

    private fun finishVerificationUi() {
        val finished = CountDownLatch(1)
        runOnUiThread {
            try {
                finish()
            } finally {
                finished.countDown()
            }
        }
        finished.await(5, SECONDS)
    }

    private fun close() {
        if (!isCloudflareChallenge) {
            if (viewModel.sourceVerificationEnable) {
                viewModel.saveVerificationResult(currentWebView) { finish() }
            } else {
                finish()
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
        if (!wasScreenOff) {
            currentWebView.onResume()
        }
    }

    override fun onDestroy() {
        hideCustomView()
        // 推迟取池时可能尚未完成初始化，lateinit 守卫避免销毁期二次崩溃。
        if (::pooledWebView.isInitialized) WebViewPool.release(pooledWebView)
        if (foregroundPermitHeld) {
            ForegroundWebViewGate.release()
            foregroundPermitHeld = false
        }
        super.onDestroy()
    }

    private fun lockWebOrientation(orientation: String) {
        if (orientation == "unlock") {
            pendingWebOrientation = null
            if (isWebFullscreen) {
                orientationBeforeWebFullscreen?.let { requestedOrientation = it }
            }
            return
        }
        val requested = when (orientation) {
            "portrait", "portrait-primary" -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            "portrait-secondary" -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
            "landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            "landscape-primary" -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            "landscape-secondary" -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            "any", "unspecified" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR
            else -> return
        }
        if (isWebFullscreen) {
            requestedOrientation = requested
        } else {
            // The JavascriptInterface thread can receive a lock before onShowCustomView.
            pendingWebOrientation = requested
        }
    }

    private fun hideCustomView() {
        if (!isWebFullscreen) return
        isWebFullscreen = false
        val callback = customWebViewCallback
        customWebViewCallback = null
        customContainer?.removeAllViews()
        showMain = true
        orientationBeforeWebFullscreen?.let { requestedOrientation = it }
        orientationBeforeWebFullscreen = null
        pendingWebOrientation = null
        keepScreenOn(false)
        toggleSystemBar(!isFullScreen)
        // Clear the state first: Chromium may re-enter onHideCustomView here.
        callback?.onCustomViewHidden()
    }

    @Suppress("unused")
    private class JSInterface(activity: WebViewActivity) {
        private val activityRef: WeakReference<WebViewActivity> = WeakReference(activity)

        @JavascriptInterface
        fun lockOrientation(orientation: String) {
            val ctx = activityRef.get() ?: return
            ctx.runOnUiThread {
                if (!ctx.isFinishing && !ctx.isDestroyed) {
                    ctx.lockWebOrientation(orientation)
                }
            }
        }

        @JavascriptInterface
        fun onCloseRequested() {
            val ctx = activityRef.get()
            if (ctx != null && !ctx.isFinishing && !ctx.isDestroyed) {
                ctx.runOnUiThread { ctx.close() }
            }
        }
    }

    inner class CustomWebChromeClient : WebChromeClient() {
        override fun getDefaultVideoPoster(): Bitmap {
            return super.getDefaultVideoPoster() ?: createBitmap(100, 100)
        }

        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            super.onProgressChanged(view, newProgress)
            progressState = newProgress
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            if (view == null || isWebFullscreen) {
                if (callback !== customWebViewCallback) callback?.onCustomViewHidden()
                return
            }
            orientationBeforeWebFullscreen = requestedOrientation
            isWebFullscreen = true
            showMain = false
            customContainer?.addView(view)
            customWebViewCallback = callback
            keepScreenOn(true)
            toggleSystemBar(false)
            requestedOrientation = pendingWebOrientation
                ?: ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            pendingWebOrientation = null
        }

        override fun onHideCustomView() {
            hideCustomView()
        }

        /* 覆盖window.close() */
        override fun onCloseWindow(window: WebView?) {
            close()
        }

        /* 监听网页日志 */
        override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
            viewModel.source?.let { source ->
                if (sessionShowWebLog) {
                    val messageLevel = consoleMessage.messageLevel().name
                    val message = consoleMessage.message()
                    AppLog.put(
                        "${source.getTag()}${messageLevel}: $message",
                        NoStackTraceException(
                            "\n$message\n- Line ${consoleMessage.lineNumber()} of ${consoleMessage.sourceId()}"
                        ),
                    )
                    return true
                }
            }
            return false
        }
    }

    inner class CustomWebViewClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?,
        ): Boolean {
            request?.let {
                return shouldOverrideUrlLoading(it.url)
            }
            return true
        }

        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION", "KotlinRedundantDiagnosticSuppress")
        override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
            url?.let {
                return shouldOverrideUrlLoading(it.toUri())
            }
            return true
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            hideCustomView()
            pendingWebOrientation = null
            if (needClearHistory) {
                needClearHistory = false
                currentWebView.clearHistory() //清除历史
            }
            super.onPageStarted(view, url, favicon)
            currentWebView.evaluateJavascript(basicJs, null)
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            // The document created after onPageStarted may replace its injected globals.
            view?.evaluateJavascript(basicJs, null)
            val cookieManager = CookieManager.getInstance()
            url?.let {
                CookieStore.setCookie(it, cookieManager.getCookie(it))
            }
            view?.title?.let { title ->
                if (title != url && title != view.url && title.isNotBlank()) {
                    titleState = title
                } else {
                    titleState = intent.getStringExtra("title").orEmpty()
                }
                view.evaluateJavascript("!!window._cf_chl_opt") {
                    if (it == "true") {
                        isCloudflareChallenge = true
                    } else if (isCloudflareChallenge && viewModel.sourceVerificationEnable) {
                        viewModel.saveVerificationResult(currentWebView) { finish() }
                    }
                }
            }
        }

        private fun shouldOverrideUrlLoading(url: Uri): Boolean {
            return when (url.scheme) {
                "http", "https" -> false
                "legado", "yuedu" -> {
                    startActivity<OnLineImportActivity> { data = url }
                    true
                }

                else -> {
                    confirmUrlState = url
                    true
                }
            }
        }

        @SuppressLint("WebViewClientOnReceivedSslError")
        override fun onReceivedSslError(
            view: WebView?,
            handler: SslErrorHandler?,
            error: SslError?,
        ) {
            handler?.proceed()
        }
    }

    private var confirmUrlState by mutableStateOf<Uri?>(null)

    @androidx.compose.runtime.Composable
    private fun ImagePickDialog() {
        val pic = imagePicState ?: return
        androidx.compose.ui.window.Dialog(onDismissRequest = { imagePicState = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(ComponentTokens.bgSurface)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BasicText(
                    getString(R.string.action_save),
                    style = androidx.compose.ui.text.TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 16.sp,
                    ),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    InkButton(
                        getString(R.string.cancel),
                        { imagePicState = null },
                        variant = InkButtonVariant.GHOST,
                    )
                    Spacer(Modifier.width(8.dp))
                    InkButton(getString(R.string.action_save), {
                        saveImage(pic)
                        imagePicState = null
                    })
                    Spacer(Modifier.width(8.dp))
                    InkButton(getString(R.string.select_folder), {
                        selectSaveFolder()
                        imagePicState = null
                    })
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun DeleteConfirmDialog() {
        if (!confirmDeleteState) return
        androidx.compose.ui.window.Dialog(onDismissRequest = { confirmDeleteState = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(ComponentTokens.bgSurface)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BasicText(
                    getString(R.string.draw),
                    style = androidx.compose.ui.text.TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 16.sp,
                    ),
                )
                BasicText(
                    getString(R.string.sure_del) + "\n" + viewModel.sourceName,
                    style = androidx.compose.ui.text.TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 14.sp,
                    ),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    InkButton(
                        getString(R.string.cancel),
                        { confirmDeleteState = false },
                        variant = InkButtonVariant.GHOST,
                    )
                    Spacer(Modifier.width(8.dp))
                    InkButton(getString(R.string.confirm), {
                        confirmDeleteState = false
                        viewModel.deleteSource { finish() }
                    })
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun DownloadPromptDialog() {
        val fileName = downloadPromptState ?: return
        androidx.compose.ui.window.Dialog(onDismissRequest = { downloadPromptState = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(ComponentTokens.bgSurface)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BasicText(
                    fileName,
                    style = androidx.compose.ui.text.TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 15.sp,
                    ),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    InkButton(
                        getString(R.string.cancel),
                        { downloadPromptState = null },
                        variant = InkButtonVariant.GHOST,
                    )
                    Spacer(Modifier.width(8.dp))
                    InkButton(getString(R.string.action_download), {
                        pendingDownloadUrl?.let { Download.start(this@WebViewActivity, it, fileName) }
                        downloadPromptState = null
                    })
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun ExternalSchemeDialog() {
        val url = confirmUrlState ?: return
        androidx.compose.ui.window.Dialog(onDismissRequest = { confirmUrlState = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(ComponentTokens.bgSurface)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BasicText(
                    getString(R.string.jump_to_another_app),
                    style = androidx.compose.ui.text.TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 16.sp,
                    ),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    InkButton(
                        getString(R.string.cancel),
                        { confirmUrlState = null },
                        variant = InkButtonVariant.GHOST,
                    )
                    Spacer(Modifier.width(8.dp))
                    InkButton(getString(R.string.confirm), {
                        openUrl(url)
                        confirmUrlState = null
                    })
                }
            }
        }
    }
}
