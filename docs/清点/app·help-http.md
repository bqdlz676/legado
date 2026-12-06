# app / help/http 类清单（机检）

类 24 个，跨文件 19 个，其中简单类名在他处另有同名 0 个。

- `BackstageScrapeGate` internal object，`help/http/BackstageScrapeGate.kt:24`，文件 53 行 —— Q-851：后台 JS 抓取在飞并发闸。 背景：[WebViewPool] 的 `CACHED_WEB_VIEW_MAX_NUM` 只约束闲
- `BackstageWebView` class，`help/http/BackstageWebView.kt:54`，文件 438 行 —— 后台webView
- `CookieManager` object，`help/http/CookieManager.kt:18`，文件 171 行
- `CookieStore` object，`help/http/CookieStore.kt:21`，文件 155 行
- `Cronet` object，`help/http/Cronet.kt:7`，文件 29 行
- `DecompressInterceptor` object，`help/http/DecompressInterceptor.kt:51`，文件 65 行
- `ForegroundWebViewGate` internal object，`help/http/ForegroundWebViewGate.kt:28`，文件 88 行 —— Q-858：前台 WebView 屏幕在飞并发闸。 背景：Q-851 落地的 [BackstageScrapeGate] 只罩后台 JS 抓
- `HttpLogInterceptor` class，`help/http/HttpLogInterceptor.kt:11`，文件 106 行
- `HttpLogRecord` data class，`help/http/HttpLogRecord.kt:9`，文件 100 行
- `HttpLogStore` object，`help/http/HttpLogRecord.kt:68`，文件 100 行
- `HttpLogSanitizer` internal object，`help/http/HttpLogSanitizer.kt:10`，文件 145 行
- `ProxyProtocol` internal enum class，`help/http/HttpProxyConfig.kt:11`，文件 182 行
- `ProxyCredentials` internal data class，`help/http/HttpProxyConfig.kt:17`，文件 182 行
- `ProxyConfig` internal data class，`help/http/HttpProxyConfig.kt:24`，文件 182 行
- `ObsoleteUrlFactory` class，`help/http/ObsoleteUrlFactory.kt:71`，文件 1197 行
- `OkHttpExceptionInterceptor` object，`help/http/OkHttpExceptionInterceptor.kt:7`，文件 21 行
- `OkhttpUncaughtExceptionHandler` object，`help/http/OkhttpUncaughtExceptionHandler.kt:5`，文件 12 行
- `RequestMethod` enum class，`help/http/RequestMethod.kt:3`，文件 5 行
- `SSLHelper` object，`help/http/SSLHelper.kt:20`，文件 195 行
- `Socks5SocketFactory` internal class，`help/http/Socks5Proxy.kt:25`，文件 290 行
- `Socks5Socket` private class，`help/http/Socks5Proxy.kt:61`，文件 290 行
- `Socks5Protocol` internal object，`help/http/Socks5Proxy.kt:165`，文件 290 行
- `StrResponse` class，`help/http/StrResponse.kt:16`，文件 89 行
- `CookieManagerInterface` interface，`help/http/api/CookieManagerInterface.kt:3`，文件 28 行
