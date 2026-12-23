package io.legado.app.help.http

import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.help.CacheManager
import io.legado.app.help.config.AppConfig
import io.legado.app.help.glide.progress.ProgressManager.LISTENER
import io.legado.app.help.security.NetworkRiskAudit
import io.legado.app.help.glide.progress.ProgressResponseBody
import io.legado.app.help.http.CookieManager.cookieJarHeader
import io.legado.app.model.ReadManga
import io.legado.app.utils.NetworkUtils
import okhttp3.ConnectionSpec
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Credentials
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

private val proxyClientCache: ConcurrentHashMap<ProxyConfig, OkHttpClient> by lazy {
    ConcurrentHashMap()
}

val cookieJar by lazy {
    object : CookieJar {

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            return emptyList()
        }

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            if (cookies.isEmpty()) return
            //临时保存 书源启用cookie选项再添加到数据库
            val cookieBuilder = StringBuilder()
            cookies.forEachIndexed { index, cookie ->
                if (index > 0) cookieBuilder.append(";")
                cookieBuilder.append(cookie.name).append('=').append(cookie.value)
            }
            val domain = NetworkUtils.getSubDomain(url.toString())
            CacheManager.putMemory("${domain}_cookieJar", cookieBuilder.toString())
        }

    }
}

// 宽松证书客户端只装配一次，避免每次请求重建；与严格客户端各自单例缓存。
// 选择依据在每次取用时读取当前偏好：开关改变后无需重启即可选用对应实例。
private val strictClient: OkHttpClient by lazy { buildClient(relaxSsl = false) }
private val looseClient: OkHttpClient by lazy { buildClient(relaxSsl = true) }

/**
 * 共享 OkHttp 客户端。
 *
 * 默认按系统 TLS 栈做证书与主机名校验；仅当用户显式开启「信任所有证书」
 * （[AppConfig.trustAllCerts]，默认 false）时，才选用放行自签 / 旧证书的宽松实例。
 * 属性形状（名称与类型）与既有公开 API 保持不变。
 */
val okHttpClient: OkHttpClient
    get() = if (AppConfig.trustAllCerts) looseClient else strictClient

/**
 * 装配共享客户端。[relaxSsl] 为 true 时挂载既有 unsafe TrustManager / HostnameVerifier，
 * 兼容存量自签证书旧书源；为 false 时不覆盖 TLS 栈，走系统默认严格校验。
 */
private fun buildClient(relaxSsl: Boolean): OkHttpClient {
    val specs = arrayListOf(
        ConnectionSpec.MODERN_TLS,
        ConnectionSpec.COMPATIBLE_TLS,
        ConnectionSpec.CLEARTEXT
    )

    val builder = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .connectionSpecs(specs)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor(OkHttpExceptionInterceptor)
        .addInterceptor { chain ->
            val request = chain.request()
            // R15 网络风险留痕：明文 / 私网 / 非常见端口逐条记录，不阻断既有 http 书源。
            NetworkRiskAudit.auditTarget(request.url, "okHttp")
            val builder = request.newBuilder()
            if (request.header(AppConst.UA_NAME) == null) {
                builder.addHeader(AppConst.UA_NAME, AppConfig.userAgent)
            } else if (request.header(AppConst.UA_NAME) == "null") {
                builder.removeHeader(AppConst.UA_NAME)
            }
            builder.addHeader("Keep-Alive", "300")
            builder.addHeader("Connection", "Keep-Alive")
            builder.addHeader("Cache-Control", "no-cache")
            chain.proceed(builder.build())
        }
        .addNetworkInterceptor { chain ->
            var request = chain.request()
            val enableCookieJar = request.header(cookieJarHeader) != null

            if (enableCookieJar) {
                val requestBuilder = request.newBuilder()
                requestBuilder.removeHeader(cookieJarHeader)
                request = CookieManager.loadRequest(requestBuilder.build())
            }

            val networkResponse = chain.proceed(request)

            if (enableCookieJar) {
                CookieManager.saveResponse(networkResponse)
            }
            networkResponse
        }
    if (relaxSsl) {
        // 仅在用户显式开启宽松证书时挂载 unsafe 校验；默认客户端不触碰 TLS 栈。
        builder.sslSocketFactory(SSLHelper.unsafeSSLSocketFactory, SSLHelper.unsafeTrustManager)
        builder.hostnameVerifier(SSLHelper.unsafeHostnameVerifier)
        // 留痕一次即可，避免每个请求刷屏；宽松实例整个进程内只装配一次。
        if (!looseClientLogged) {
            looseClientLogged = true
            AppLog.put("已开启宽松证书校验：TLS 证书与主机名不做严格校验，仅用于兼容自签证书的旧书源，存在中间人攻击风险。")
        }
        // R15：登记宽松证书策略风险（仅宽松客户端装配时登记一次）。
        NetworkRiskAudit.recordRelaxedSslPolicy()
    }
    if (AppConfig.addressCache.isNotEmpty()) {
        builder.dns { hostname ->
            val cachedAddress = AppConfig.addressCache[hostname]
            cachedAddress ?: Dns.SYSTEM.lookup(hostname)
        }
    }
    builder.addInterceptor(HttpLogInterceptor())
    // The shared client outlives settings changes; the interceptor reads the current switch.
    Cronet.interceptor?.let {
        builder.addInterceptor(it)
    }
    builder.addInterceptor(DecompressInterceptor)
    return builder.build().apply {
        val okHttpName =
            OkHttpClient::class.java.name.removePrefix("okhttp3.").removeSuffix("Client")
        val executor = dispatcher.executorService as ThreadPoolExecutor
        val threadName = "$okHttpName Dispatcher"
        executor.threadFactory = ThreadFactory { runnable ->
            Thread(runnable, threadName).apply {
                isDaemon = false
                uncaughtExceptionHandler = OkhttpUncaughtExceptionHandler
            }
        }
    }
}

// 宽松客户端装配留痕只记一次；进程内 looseClient 单例只构建一次，标志位防止重复装配重复留痕。
private var looseClientLogged = false

val okHttpClientManga by lazy {
    okHttpClient.newBuilder().run {
        val interceptors = interceptors()
        interceptors.add(1) { chain ->
            val request = chain.request()
            val response = chain.proceed(request)
            val url = request.url.toString()
            response.newBuilder()
                .body(ProgressResponseBody(url, LISTENER, response.body))
                .build()
        }
        interceptors.add(1) { chain ->
            ReadManga.rateLimiter.withLimitBlocking {
                chain.proceed(chain.request())
            }
        }
        build()
    }
}

/**
 * 缓存代理okHttp
 */
fun getProxyClient(proxy: String? = null): OkHttpClient {
    if (proxy.isNullOrBlank()) {
        return okHttpClient
    }
    val proxyConfig = parseProxyConfig(proxy)
    proxyClientCache[proxyConfig]?.let {
        return it
    }
    val builder = okHttpClient.newBuilder()
    if (proxyConfig.protocol == ProxyProtocol.SOCKS5 && proxyConfig.credentials != null) {
        builder
            .proxy(Proxy.NO_PROXY)
            .dns(socks5ProxyDns)
            .socketFactory(
                Socks5SocketFactory(
                    proxyConfig.host,
                    proxyConfig.port,
                    proxyConfig.credentials,
                )
            )
    } else {
        builder.proxy(
            Proxy(
                proxyConfig.protocol.proxyType,
                InetSocketAddress(proxyConfig.host, proxyConfig.port),
            )
        )
    }
    Cronet.interceptor?.let { builder.interceptors().remove(it) }
    proxyConfig.credentials?.takeIf { proxyConfig.protocol == ProxyProtocol.HTTP }
        ?.let { credentials ->
            builder.proxyAuthenticator { _, response ->
                val challengeCount = response.consecutiveProxyChallengeCount()
                val hasAuthorization = response.request.header("Proxy-Authorization") != null
                if (!shouldRetryProxyAuthentication(response.code, hasAuthorization, challengeCount)) {
                    return@proxyAuthenticator null
                }
                response.request.newBuilder()
                    .header(
                        "Proxy-Authorization",
                        Credentials.basic(credentials.username, credentials.password),
                    )
                    .build()
            }
        }
    val proxyClient = builder.build()
    return proxyClientCache.putIfAbsent(proxyConfig, proxyClient) ?: proxyClient
}

private fun okhttp3.Response.consecutiveProxyChallengeCount(): Int {
    var count = 0
    var current: okhttp3.Response? = this
    while (current?.code == 407) {
        count++
        current = current.priorResponse
    }
    return count
}
