package io.legado.app.core.security.webview

/**
 * SEC-WEBVIEW-01 WebView 沙箱策略内核（落文3.0 总规格 v3 §4.3 安全底线 / §4.1 / §6.6 NAV-WEBVIEW-01）。
 *
 * 本对象为纯 JVM 策略判定层，不持有任何 Android 运行时；WebView 实例、生命周期与加载回调
 * 在接入层按本策略落地（接线见本线交接项）。红线口径：
 * 1. 禁 JS bridge：页面脚本不得经由 addJavascriptInterface 触达原生敏感能力；
 * 2. URL 白名单：仅 https 且宿主命中白名单（严格相等或点边界子域）才放行；
 * 3. 仅豁免场景（书源 / 帮助）允许开 WebView；单实例复用、不预热池；
 * 4. 转义渲染见 [HtmlEscapeRenderer]；敏感权限拒绝见 [WebViewPermissionGuard]。
 *
 * 边界约定：null、空串、畸形 URL 一律不抛异常，按拒绝处理；判定结果带机器可读原因码，
 * 便于接入层埋点与回落内置错误页。
 */
object WebViewSandboxPolicy {

    /** 禁 JS bridge（C 级红线）：false 表示接入层不得注册任何原生桥接对象。 */
    const val JS_BRIDGE_ENABLED: Boolean = false

    /** 单实例复用：true 表示同一 WebView 跨场景复用，不多开。 */
    const val SINGLE_INSTANCE: Boolean = true

    /** 不预热池：0 表示后台不常驻任何 WebView 实例，压缩内存占用与攻击面。 */
    const val PREWARM_POOL_SIZE: Int = 0

    /**
     * WebView 场景枚举。仅书源 / 帮助为白名单豁免场景，其余场景不开 WebView。
     */
    enum class WebViewScene {
        /** 书源页（豁免）。 */
        BOOK_SOURCE,

        /** 帮助页（豁免）。 */
        HELP,

        /** 其他场景（不豁免，拒绝开 WebView）。 */
        OTHER
    }

    /**
     * 单次判定结果。
     *
     * @param allowed 是否放行；
     * @param reason 机器可读原因码（allowed / scene_not_exempt / url_not_allowed / js_bridge_forbidden）；
     * @param diagnosis 面向接入层的诊断说明，非空。
     */
    data class Verdict(
        val allowed: Boolean,
        val reason: String,
        val diagnosis: String
    )

    /**
     * 是否为豁免场景：仅 [WebViewScene.BOOK_SOURCE] / [WebViewScene.HELP] 返回 true。
     * 非豁免场景即使 URL 合法也不进入 WebView，收口攻击面。
     */
    fun isExemptScene(scene: WebViewScene): Boolean =
        scene == WebViewScene.BOOK_SOURCE || scene == WebViewScene.HELP

    /**
     * URL 白名单校验。
     *
     * 放行条件（须同时满足）：
     * - 非 null、非空白；
     * - 方案为 https；http、javascript:、file:、data:、intent: 等一律拒绝；
     * - 宿主不含 userinfo（user:pass@host）与空格；
     * - 宿主与白名单严格相等，或为白名单宿主的点边界子域（host == a 或 host 以 ".$a" 结尾）。
     *
     * 子域匹配强制点边界：白名单 example.com 时 notexample.com 不得命中，防后缀仿冒。
     *
     * @param url 待校验链接，可空；
     * @param allowedHosts 宿主白名单（纯宿主名，不带方案与端口），可空集合。
     * @return true 表示可放行；任何畸形/越界输入返回 false，不抛异常。
     */
    fun isUrlAllowed(url: String?, allowedHosts: Set<String>): Boolean {
        if (url == null) return false
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false

        // 方案只认 https：非 https 前缀直接拒绝，顺带挡掉 javascript:/file:/data:/intent: 等。
        val lower = trimmed.lowercase()
        if (!lower.startsWith(HTTPS_PREFIX)) return false

        // 去掉方案后切出 authority（路径/查询/锚点不参与宿主判定）。
        val authority = trimmed.substring(HTTPS_PREFIX.length)
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
        if (authority.isEmpty()) return false

        // 拒绝 userinfo 形态（user:pass@host）：@ 是凭据混入标记，整串判畸形。
        if ('@' in authority) return false

        // 剥掉端口再比对；宿主统一小写化做大小写不敏感匹配。
        val host = authority.substringBefore(':').lowercase()
        if (host.isEmpty()) return false
        // 宿主不得含空格；空格只可能来自混淆拼接，判畸形。
        if (host.contains(' ')) return false

        return allowedHosts.any { allowed ->
            val whitelistHost = allowed.trim().lowercase()
            if (whitelistHost.isEmpty()) return@any false
            host == whitelistHost || host.endsWith(".$whitelistHost")
        }
    }

    /**
     * 按场景与 URL 给出放行判定（短路优先）：场景未豁免 → 拒绝；URL 未过白名单 → 拒绝；否则放行。
     *
     * @param scene 请求场景；
     * @param url 请求链接，可空；
     * @param allowedHosts 宿主白名单。
     */
    fun allowUrl(url: String?, scene: WebViewScene, allowedHosts: Set<String>): Verdict {
        if (!isExemptScene(scene)) {
            return Verdict(
                allowed = false,
                reason = "scene_not_exempt",
                diagnosis = "当前场景未在白名单豁免内，不开 WebView（仅书源 / 帮助豁免）"
            )
        }
        if (!isUrlAllowed(url, allowedHosts)) {
            return Verdict(
                allowed = false,
                reason = "url_not_allowed",
                diagnosis = "链接未通过 https + 宿主白名单校验，拒绝加载"
            )
        }
        return Verdict(allowed = true, reason = "allowed", diagnosis = "场景豁免且链接命中白名单，可加载")
    }

    /** JS bridge 全局恒关：接入层不得注册任何原生桥接对象。 */
    fun isJsBridgeAllowed(): Boolean = JS_BRIDGE_ENABLED

    /**
     * 受理一次开启 JS bridge 的请求：恒拒绝并给出诊断。任何原生对象名（含空名）都不得放行。
     *
     * @param nativeObjectName 拟注册的原生桥接对象名，可空（留痕排查用）。
     */
    fun requestJsBridge(nativeObjectName: String?): Verdict {
        val name = nativeObjectName?.trim().orEmpty()
        val who = if (name.isEmpty()) "未命名对象" else "对象「$name」"
        return Verdict(
            allowed = false,
            reason = "js_bridge_forbidden",
            diagnosis = "WebView 沙箱禁 JS bridge，拒绝注册 $who；原生能力须经豁免后的原生入口调用"
        )
    }

    /** https 方案前缀常量，提取出来避免重复字面量与拼写漂移。 */
    private const val HTTPS_PREFIX = "https://"
}
