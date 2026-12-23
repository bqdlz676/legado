package io.legado.app.help.webView

import android.net.Uri
import android.webkit.CookieManager
import android.net.http.SslError
import android.webkit.WebSettings
import android.webkit.WebView
import io.legado.app.help.security.AuditLevel
import io.legado.app.help.security.SecurityAudit

/**
 * WebView 场景剖面。
 *
 * - [RemoteSource]：在线书源 / 订阅源抓取与展示 WebView（后台抓取、浏览器、底部弹窗、书籍详情、视频详情）。
 * - [LocalAsset]：只读仓内 assets 本地页面（古今地图沙盘）；需要读 android_asset，但不允许跨文件读任意本地文件。
 * - [LocalEditor]：本地生成的编辑器文档；网络加载、文件访问全部关闭。
 */
enum class WebProfile { RemoteSource, LocalAsset, LocalEditor }

/**
 * JS 桥授权结论。
 *
 * - [Allowed]：该桥在当前剖面白名单内，可绑定；[scopeNote] 为用途说明。
 * - [Denied]：该桥不在当前剖面授权集内，禁止绑定；[reason] 说明是未知桥还是剖面越界。
 */
sealed interface BridgePermission {
    data class Allowed(val scopeNote: String) : BridgePermission
    data class Denied(val reason: String) : BridgePermission
}

/**
 * WebView 统一安全基线入口。
 *
 * 现状（main 快照）：WebSettings 与 scheme 拦截散落在 BackstageWebView、WebViewPool、
 * WebViewActivity、CodeEditActivity、BookInfoActivity、PlaceMapActivity、BottomWebViewDialog、
 * VideoPlayerActivity 八处，混合内容 ALLOW、content 访问常开、第三方 cookie 未收口、未知 scheme
 * 外跳不留痕。本对象把可统一的设置收口到一处，场景差异通过 [WebProfile] 显式声明，例外必须写明理由。
 *
 * 硬边界：本基线不替换各场景既有的 JS 业务桥，不改书源解析引擎；既有桥按 [BRIDGE_WHITELIST]
 * 逐个登记用途，并按 [BRIDGE_PROFILE_SCOPE] 收窄到对应剖面，越界剖面一律拒绑。
 */
object WebViewSecurityBaseline {

    // region 规则编号

    const val RULE_FILE_ACCESS = "R-WV-FILE-01"
    const val RULE_MIXED_CONTENT = "R-WV-MIXED-01"
    const val RULE_THIRD_COOKIE = "R-WV-COOKIE-01"
    const val RULE_BRIDGE = "R-WV-BRIDGE-01"
    const val RULE_SCHEME = "R-WV-SCHEME-01"
    const val RULE_SSL = "R-WV-SSL-01"
    const val RULE_HOST = "R-WV-HOST-01"

    // endregion

    /**
     * JS 桥白名单与用途说明。键为桥在页面侧暴露的名字；随机名桥按宿主对象类别登记。
     * 新增桥必须先在此登记用途，否则基线审计会按未知桥记录 WARN。
     */
    val BRIDGE_WHITELIST: Map<String, String> = mapOf(
        // WebJsExtensions 内随机名：基础交互桥（宿主页面按钮 / 章节回调 / 文本选择等）
        "nameBasic" to "基础交互桥：回调宿主页面交互动作（按钮点击、章节回调、文本选择等）",
        // 书源 JS 扩展：cookie、内存缓存、规则解析、网络请求等运行时能力
        "nameJava" to "书源 JS 扩展桥：cookie / 缓存 / 规则 / 网络等运行时能力",
        // 书源实体桥：暴露源信息与源方法供页面脚本调用
        "nameSource" to "书源实体桥：源信息与源方法",
        // 内存结果缓存桥：在页面脚本与宿主之间传递本次抓取结果
        "nameCache" to "结果缓存桥：页面脚本与宿主间传递本次抓取结果",
        // 地图沙盘陀螺仪桥：拉取姿态四元数与降级状态（仅 LocalAsset 剖面）
        "GyroBridge" to "陀螺仪桥：姿态四元数与降级状态查询（仅地图沙盘）",
        // 代码编辑器草稿桥：把编辑器文本 / 光标 / 脏标记回写宿主（仅 LocalEditor 剖面）
        "EditorDraft" to "编辑器草稿桥：文本 / 光标 / 脏标记回写宿主（仅编辑器）",
    )

    /**
     * 桥的剖面授权集：桥只能在登记的剖面绑定，跨剖面即越界拒绑。
     * 书源解析豁免只覆盖 [WebProfile.RemoteSource] 的四个运行时桥；本地剖面不得借书源桥放开宿主能力。
     */
    private val BRIDGE_PROFILE_SCOPE: Map<WebProfile, Set<String>> = mapOf(
        WebProfile.RemoteSource to setOf("nameBasic", "nameJava", "nameSource", "nameCache"),
        WebProfile.LocalAsset to setOf("GyroBridge"),
        WebProfile.LocalEditor to setOf("EditorDraft"),
    )

    /** 本地剖面允许回连的主机：仅空主机（asset 同源）/ 回环地址；远程主机一律拒。 */
    private val LOCAL_ALLOWED_HOSTS = setOf("localhost", "127.0.0.1", "::1")

    /**
     * 统一施加 WebSettings 基线。
     *
     * @param settings 目标 WebView 的 settings
     * @param profile 场景剖面
     * @param tag 场景定位标签，用于证据回源
     */
    @Suppress("DEPRECATION") // 旧 file/Universal 访问开关在新系统上为只读 no-op；保留关闭口径兜底旧版本
    fun apply(settings: WebSettings, profile: WebProfile, tag: String) {
        // JS 开关：三类剖面既有业务都需要脚本（书源规则、地图脚本、编辑器文档），不在这里砍 JS。
        settings.javaScriptEnabled = true
        settings.javaScriptCanOpenWindowsAutomatically = false

        when (profile) {
            WebProfile.RemoteSource -> {
                // 远程页面不得读本地文件 / 内容提供者；跨域 file 访问关闭。
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.allowFileAccessFromFileURLs = false
                settings.allowUniversalAccessFromFileURLs = false
                settings.domStorageEnabled = true
                settings.setSupportMultipleWindows(false)
            }

            WebProfile.LocalAsset -> {
                // 仓内 assets 页面需要读 android_asset 同源脚本；但不允许 file:// 跨文件读任意本地文件，
                // 也不允许 content:// 访问。three.html 仅经 <script src> 引同源 sibling 脚本，不做 XHR，
                // 故 FileAccessFromFileURLs / UniversalAccess 可安全关闭。
                settings.allowFileAccess = true
                settings.allowContentAccess = false
                settings.allowFileAccessFromFileURLs = false
                settings.allowUniversalAccessFromFileURLs = false
                settings.domStorageEnabled = true
                settings.setSupportMultipleWindows(false)
            }

            WebProfile.LocalEditor -> {
                // 编辑器文档本地生成、不联网；文件 / 内容访问全关，DOM 存储关闭。
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.allowFileAccessFromFileURLs = false
                settings.allowUniversalAccessFromFileURLs = false
                settings.domStorageEnabled = false
                settings.setSupportMultipleWindows(false)
            }
        }

        // 混合内容：https 页面不加载 http 子资源。主框架本身是 http 时不受此开关影响，
        // 因此存量纯 http 书源的主页面与 http 子资源不会被这一项打死。
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    }

    /**
     * 第三方 Cookie 策略：默认不接受跨站第三方 Cookie。
     * 单站会话 Cookie 由既有 CookieManager / CookieStore 链路承载，不受影响。
     */
    fun applyCookiePolicy(webView: WebView, tag: String) {
        runCatching {
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, false)
            SecurityAudit.record(
                level = AuditLevel.INFO,
                area = "webview",
                source = tag,
                field = "cookie",
                ruleId = RULE_THIRD_COOKIE,
                excerpt = "thirdPartyCookies=false",
                message = "第三方 Cookie 已收口为不接受",
            )
        }
    }

    /**
     * 桥授权判定（纯字符串口径，可在纯 JVM 单测复用）：
     * 桥必须同时落在全局白名单与当前剖面授权集内，才允许绑定。
     */
    fun bridgePermission(profile: WebProfile, bridgeName: String): BridgePermission {
        val purpose = BRIDGE_WHITELIST[bridgeName]
            ?: return BridgePermission.Denied("未登记的 JS 桥，禁止绑定：$bridgeName")
        val allowed = BRIDGE_PROFILE_SCOPE[profile].orEmpty()
        if (bridgeName in allowed) {
            return BridgePermission.Allowed(purpose)
        }
        return BridgePermission.Denied("桥 $bridgeName 不属于剖面 $profile 的授权集，越界拒绑")
    }

    /**
     * 登记一个已绑定的 JS 桥。白名单内记录用途；不在白名单的桥记录 WARN 供复核。
     * 越出剖面授权集的桥按 WARN 记录（与 [bridgePermission] 同口径），不得静默放行。
     *
     * @param tag 场景标签
     * @param bridgeName 页面侧桥名（随机名桥传宿主类别名）
     * @param profile 场景剖面；旧调用点默认 [WebProfile.RemoteSource]，本地剖面场景必须显式传入
     */
    fun auditBridge(tag: String, bridgeName: String, profile: WebProfile = WebProfile.RemoteSource) {
        when (val permission = bridgePermission(profile, bridgeName)) {
            is BridgePermission.Allowed -> SecurityAudit.record(
                level = AuditLevel.INFO,
                area = "webview",
                source = tag,
                field = bridgeName,
                ruleId = RULE_BRIDGE,
                excerpt = permission.scopeNote,
                message = "JS 桥已登记：${permission.scopeNote}",
            )
            is BridgePermission.Denied -> SecurityAudit.record(
                level = AuditLevel.WARN,
                area = "webview",
                source = tag,
                field = bridgeName,
                ruleId = RULE_BRIDGE,
                excerpt = permission.reason,
                message = "JS 桥 $bridgeName 未通过剖面授权：${permission.reason}",
            )
        }
    }

    /**
     * 主机口径（纯字符串判定，可在纯 JVM 单测复用）：
     * - [WebProfile.RemoteSource]：书源解析豁免，http/https 远程主机非空即放行（主机白名单仍归网络层与源校验）；
     * - [WebProfile.LocalAsset] / [WebProfile.LocalEditor]：只允许空主机（asset 同源）与回环地址，
     *   任何远程主机一律拒，避免本地页面借 WebView 外联。
     */
    fun isHostAllowed(profile: WebProfile, host: String?): Boolean {
        val normalized = host?.trim()?.lowercase().orEmpty()
        return when (profile) {
            WebProfile.RemoteSource -> normalized.isNotEmpty()
            WebProfile.LocalAsset, WebProfile.LocalEditor ->
                normalized.isEmpty() || normalized in LOCAL_ALLOWED_HOSTS
        }
    }

    /** scheme 分类结果，供各场景保留自有路由的同时统一收口判定与留痕。 */
    sealed interface SchemeDecision {
        /** 常规 http/https，交由 WebView 继续加载。 */
        object Load : SchemeDecision

        /** 应用内书源 / 订阅源导入 scheme（legado / yuedu），走既有内部导入路由。 */
        object InternalImport : SchemeDecision

        /** 未知 scheme：先拦截，经既有确认弹窗外跳；记录可回源证据。 */
        data class ExternalConfirm(val rawUri: Uri?) : SchemeDecision {
            /** 调用侧统一取非空 Uri；纯字符串分类未带 Uri 时回退 EMPTY（延迟取，避免纯 JVM 单测触 android.net.Uri 桩）。 */
            val uri: Uri get() = rawUri ?: Uri.EMPTY
        }
    }

    /**
     * 纯字符串 scheme 分类（不触 Uri，便于单测）：
     * http/https → Load；legado/yuedu → InternalImport；其余 → Blocked 口径。
     */
    fun schemeDecision(scheme: String?): SchemeDecision {
        return when (scheme?.lowercase()) {
            "http", "https" -> SchemeDecision.Load
            "legado", "yuedu" -> SchemeDecision.InternalImport
            else -> SchemeDecision.ExternalConfirm(null)
        }
    }

    /**
     * 对导航 URL 做 scheme 分类并留痕。
     * 既有场景的外跳确认弹窗 / 内部导入路由保持不变；本方法只统一判定口径与证据记录。
     */
    fun classify(uri: Uri, tag: String): SchemeDecision {
        return when (schemeDecision(uri.scheme)) {
            SchemeDecision.Load -> SchemeDecision.Load
            SchemeDecision.InternalImport -> SchemeDecision.InternalImport
            is SchemeDecision.ExternalConfirm -> {
                SecurityAudit.record(
                    level = AuditLevel.WARN,
                    area = "webview",
                    source = tag,
                    field = "scheme",
                    ruleId = RULE_SCHEME,
                    excerpt = uri.scheme ?: "(null)",
                    message = "未知 scheme 导航被拦截待确认：${uri}",
                )
                SchemeDecision.ExternalConfirm(uri)
            }
        }
    }

    /**
     * 证书异常留痕。既有兼容口径是对自签 / 弱证书 proceed（存量书源证书参差，硬拦会打死场景）；
     * 这里在 proceed 之前落一条可回源证据，便于事后排查中间人风险。
     */
    fun recordSslError(tag: String, url: String?, error: SslError?) {
        // 直接调 Java getter 原名，避开合成属性命名歧义词（getDName 合成属性首二字符均大写）。
        val certificate = error?.getCertificate()
        val issuer = certificate?.getIssuedBy()?.getDName() ?: "unknown"
        SecurityAudit.record(
            level = AuditLevel.WARN,
            area = "webview",
            source = tag,
            field = "ssl",
            ruleId = RULE_SSL,
            excerpt = "url=${url ?: "-"}; issuer=$issuer; type=${error?.getPrimaryError() ?: -1}",
            message = "WebView 证书异常已暂行放行，建议复核站点证书",
        )
    }
}
