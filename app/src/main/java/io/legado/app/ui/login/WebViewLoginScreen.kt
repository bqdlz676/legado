package io.legado.app.ui.login

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.WindowInsetsCompat
import io.legado.app.R
import io.legado.app.data.entities.BaseSource
import io.legado.app.help.config.AppConfig
import io.legado.app.help.http.CookieStore
import io.legado.app.help.http.ForegroundWebViewGate
import io.legado.app.help.webView.PooledWebView
import io.legado.app.help.webView.WebViewPool
import io.legado.app.help.webView.toWebViewRequestConfig
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.setOnApplyWindowInsetsListenerCompat
import io.legado.app.utils.openUrl
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import splitties.views.bottomPadding

/**
 * 落文 · WebView 登录页（C8 Compose 自绘壳，替代旧 WebViewLoginFragment）。
 *
 * 池化 WebView 经 AndroidView 内嵌；前台在飞闸（Q-858）配对持有 / 归还口径不变，
 * Cookie 同步、外链拦截、SSL 放行、进度回写均沿用旧机器口径。
 */
@SuppressLint("SetJavaScriptEnabled")
@androidx.compose.runtime.Composable
fun WebViewLoginScreen(viewModel: SourceLoginViewModel) {
    val context = LocalContext.current
    val source = viewModel.source

    var webView by remember { mutableStateOf<WebView?>(null) }
    var pooledWebView by remember { mutableStateOf<PooledWebView?>(null) }
    var progress by remember { mutableStateOf(0) }
    var checking by remember { mutableStateOf(false) }
    var confirmUrl by remember { mutableStateOf<Uri?>(null) }
    var permitHeld by remember { mutableStateOf(false) }

    fun loadUrl(src: BaseSource) {
        val loginUrl = src.loginUrl ?: return
        val absoluteUrl = NetworkUtils.getAbsoluteURL(src.getKey(), loginUrl)
        val requestConfig = viewModel.headerMap.toWebViewRequestConfig(AppConfig.userAgent)
        webView?.apply {
            settings.userAgentString = requestConfig.userAgent
            loadUrl(absoluteUrl, requestConfig.additionalHeaders)
        }
    }

    fun setupLoginWebView(src: BaseSource) {
        val pooled = WebViewPool.acquire(context).also { pooledWebView = it }
        val wv = pooled.realWebView
        wv.onResume()
        webView = wv
        val requestConfig = viewModel.headerMap.toWebViewRequestConfig(AppConfig.userAgent)
        wv.settings.apply {
            useWideViewPort = true
            loadWithOverviewMode = true
            userAgentString = requestConfig.userAgent
        }
        val cookieManager = CookieManager.getInstance()
        wv.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                val cookie = cookieManager.getCookie(url)
                CookieStore.setCookie(src.getKey(), cookie)
                super.onPageStarted(view, url, favicon)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val cookie = cookieManager.getCookie(url)
                CookieStore.setCookie(src.getKey(), cookie)
                if (checking) {
                    context.toastOnUi(R.string.success)
                    (context as? android.app.Activity)?.finish()
                }
                super.onPageFinished(view, url)
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                return shouldOverrideUrlLoading(request.url)
            }

            @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION", "KotlinRedundantDiagnosticSuppress")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                return shouldOverrideUrlLoading(url.toUri())
            }

            private fun shouldOverrideUrlLoading(url: Uri): Boolean {
                when (url.scheme) {
                    "http", "https" -> return false
                    else -> {
                        confirmUrl = url
                        return true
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
        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                progress = newProgress
            }
        }
        loadUrl(src)
    }

    LaunchedEffect(Unit) {
        // Q-858：前台取池先过独立在飞闸；许可不足 FIFO 排队，不静默丢弃。
        ForegroundWebViewGate.acquire()
        if (!isActive) {
            ForegroundWebViewGate.release()
            return@LaunchedEffect
        }
        permitHeld = true
        source?.let { setupLoginWebView(it) }
    }

    DisposableEffect(Unit) {
        onDispose {
            pooledWebView?.let { WebViewPool.release(it) }
            if (permitHeld) {
                ForegroundWebViewGate.release()
                permitHeld = false
            }
            pooledWebView = null
            webView = null
        }
    }

    Column(Modifier.fillMaxSize().background(io.legado.app.ui.components.ComponentTokens.bgPage)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.foundation.text.BasicText(
                source?.let { context.getString(R.string.login_source, it.getTag()) }
                    ?: context.getString(R.string.login),
                style = androidx.compose.ui.text.TextStyle(
                    color = io.legado.app.ui.components.ComponentTokens.textPrimary,
                    fontSize = 17.sp,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                ),
                modifier = Modifier.weight(1f),
            )
            io.legado.app.ui.components.ToolActionButton(
                io.legado.app.ui.components.ToolAction(
                    context.getString(R.string.check_host_cookie),
                    onClick = {
                        if (!checking) {
                            checking = true
                            context.toastOnUi(R.string.check_host_cookie)
                            source?.let { loadUrl(it) }
                        }
                    },
                ),
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp)) {
            if (progress < 100) {
                Box(
                    Modifier
                        .fillMaxWidth(progress / 100f)
                        .height(1.dp)
                        .background(io.legado.app.ui.components.ComponentTokens.brandGold),
                )
            }
        }
        Box(Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    android.widget.FrameLayout(ctx).apply {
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
                    val wv = webView ?: return@AndroidView
                    if (wv.parent !== container) {
                        container.removeAllViews()
                        container.addView(wv)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    confirmUrl?.let { url ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { confirmUrl = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(io.legado.app.ui.components.ComponentTokens.bgSurface)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                androidx.compose.foundation.text.BasicText(
                    context.getString(R.string.jump_to_another_app),
                    style = androidx.compose.ui.text.TextStyle(
                        color = io.legado.app.ui.components.ComponentTokens.textPrimary,
                        fontSize = 16.sp,
                    ),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    io.legado.app.ui.components.InkButton(
                        context.getString(R.string.cancel),
                        { confirmUrl = null },
                        variant = io.legado.app.ui.components.InkButtonVariant.GHOST,
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(horizontal = 8.dp))
                    io.legado.app.ui.components.InkButton(
                        context.getString(R.string.confirm),
                        {
                            context.openUrl(url)
                            confirmUrl = null
                        },
                    )
                }
            }
        }
    }
}
