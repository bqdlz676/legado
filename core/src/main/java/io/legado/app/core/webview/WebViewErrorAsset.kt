package io.legado.app.core.webview

/**
 * NAV-WEBVIEW-01 WebView 离线错误页资产与紧凑菜单内核。
 *
 * 规格落点（§6.6 NAV-WEBVIEW-01）：紧凑菜单 阅读器模式/省流/适应屏幕/收藏页面/复制链接；
 * 内置离线错误页（SSL / 错误页 HTML）；单实例复用（池不预热）；禁 JS bridge、URL 白名单、转义渲染。
 * 断言：离线打开书源页显示内置错误页可重试。kill switch：页面加载失败显示错误页不白屏。
 *
 * 基线差距：`WebViewActivity.onReceivedSslError` 记录后 `handler.proceed()` 接受 SSL 错误继续加载，
 * 与「内置离线错误页」口径不一致；assets 内无 WebView 错误页 HTML；菜单缺阅读器/省流/适应/收藏。
 * 本件把错误分类、资产键、SSL 停止口径与紧凑菜单模型收口为纯内核；桥白名单仍走 `WebViewSecurityBaseline`。
 *
 * 二阶影响：
 *  - SSL 错误不再 proceed：停在错误页，给重试与返回入口，不把不安全内容渲染进壳；
 *  - 离线错误页随包内置：断网也有静态页可显示，不白屏；
 *  - 紧凑菜单只暴露规格五项，不预热 WebView 实例。
 */
enum class WebViewErrorKind {

    /** 断网 / 无连接。 */
    OFFLINE,

    /** SSL 证书错误。 */
    SSL,

    /** 页面未找到（404）。 */
    NOT_FOUND,

    /** 加载超时。 */
    TIMEOUT,

    /** 其他加载错误。 */
    OTHER,
}

/**
 * WebView 错误页模型。
 *
 * @param kind 错误分类。
 * @param message 展示文案（原因 + 下一步）。
 * @param retryable 是否给重试入口。
 * @param assetKey 内置错误页资产键（对应 assets 下 HTML）。
 */
data class WebViewErrorModel(
    val kind: WebViewErrorKind,
    val message: String,
    val retryable: Boolean,
    val assetKey: String,
)

/** 紧凑菜单项模型。 */
data class WebViewMenuItem(
    val id: String,
    val label: String,
    val enabled: Boolean,
)

/**
 * WebView 错误页与菜单纯内核。
 */
object WebViewErrorAsset {

    /** 内置离线错误页资产键（对应 `app/src/main/assets/` 下 HTML）。 */
    const val ASSET_OFFLINE = "webview_error_offline.html"
    const val ASSET_SSL = "webview_error_ssl.html"
    const val ASSET_NOT_FOUND = "webview_error_not_found.html"
    const val ASSET_TIMEOUT = "webview_error_timeout.html"

    private const val MSG_OFFLINE = "当前网络不可用，检查网络后点击重试；已缓存内容可离线查看"
    private const val MSG_SSL = "证书安全校验未通过，已停止加载；可返回后重试或更换书源"
    private const val MSG_NOT_FOUND = "页面未找到，链接可能已失效"
    private const val MSG_TIMEOUT = "加载超时，网络较慢时可切换省流模式后重试"
    private const val MSG_OTHER = "页面加载失败，可重试或更换书源"

    /**
     * 由错误描述归类出错误页模型。
     * @param description 系统回调的错误描述；空白回落 [WebViewErrorKind.OTHER]。
     * @param sslError 是否 SSL 错误。
     */
    fun modelFor(description: String?, sslError: Boolean): WebViewErrorModel = when {
        sslError -> WebViewErrorModel(
            kind = WebViewErrorKind.SSL,
            message = MSG_SSL,
            retryable = true,
            assetKey = ASSET_SSL,
        )
        description.isNullOrBlank() -> WebViewErrorModel(
            kind = WebViewErrorKind.OTHER,
            message = MSG_OTHER,
            retryable = true,
            assetKey = ASSET_OFFLINE,
        )
        description.contains("timeout", ignoreCase = true) ||
            description.contains("超时", ignoreCase = true) -> WebViewErrorModel(
            kind = WebViewErrorKind.TIMEOUT,
            message = MSG_TIMEOUT,
            retryable = true,
            assetKey = ASSET_TIMEOUT,
        )
        description.contains("404", ignoreCase = true) ||
            description.contains("not found", ignoreCase = true) -> WebViewErrorModel(
            kind = WebViewErrorKind.NOT_FOUND,
            message = MSG_NOT_FOUND,
            retryable = false,
            assetKey = ASSET_NOT_FOUND,
        )
        description.contains("net", ignoreCase = true) ||
            description.contains("network", ignoreCase = true) ||
            description.contains("网络", ignoreCase = true) -> WebViewErrorModel(
            kind = WebViewErrorKind.OFFLINE,
            message = MSG_OFFLINE,
            retryable = true,
            assetKey = ASSET_OFFLINE,
        )
        else -> WebViewErrorModel(
            kind = WebViewErrorKind.OTHER,
            message = MSG_OTHER,
            retryable = true,
            assetKey = ASSET_OFFLINE,
        )
    }

    /**
     * SSL 错误处理口径：规格要求停在错误页，不再 `proceed()`。
     * 返回 false 表示不得继续加载不安全内容。
     */
    fun shouldProceedOnSslError(): Boolean = false

    /**
     * 紧凑菜单五项（阅读器模式 / 省流 / 适应屏幕 / 收藏页面 / 复制链接）。
     */
    fun compactMenu(): List<WebViewMenuItem> = listOf(
        WebViewMenuItem("reader_mode", "阅读器模式", true),
        WebViewMenuItem("saveflow", "省流", true),
        WebViewMenuItem("fitscreen", "适应屏幕", true),
        WebViewMenuItem("favorite", "收藏页面", true),
        WebViewMenuItem("copy_link", "复制链接", true),
    )

    /** 资产键是否随包内置（供齐备性断言）。 */
    fun builtInAssets(): Set<String> = setOf(ASSET_OFFLINE, ASSET_SSL, ASSET_NOT_FOUND, ASSET_TIMEOUT)
}
