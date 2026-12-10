package io.legado.app.ui.browser

/**
 * WB318 · 内置浏览器返回栈归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 入栈：先校验空白与栈深上限，再做协议 / 白名单分类；连续重复同一地址不二次入栈；
 *  - 栈深超上限时淘汰最早条目（栈头），保留最新 [maxDepth] 条；
 *  - 返回：逐级弹出；栈空或弹空时裁决 [BrowserBackstackDecision.ClosedByBack]；
 *  - 外部协议与非白名单域名一律 [BrowserBackstackDecision.ExternalIntercepted]，不入栈；
 *  - 非法输入走 [BrowserBackstackDecision.Rejected]，不做静默兜底。
 *
 * 本对象不碰平台 API、不联网、不读写存储；栈深上限由调用方按会话传入，本件不内置默认阈值。
 */
object BrowserBackstackResolver {

    /**
     * 内置协议集合：与 `WebViewActivity.shouldOverrideUrlLoading` 既有口径衔接——
     * http/https 在内置 WebView 打开；legado/yuedu 为应用内深链；其余协议拦截为外部动作。
     */
    private val INTERNAL_SCHEMES: Set<String> = setOf("http", "https", "legado", "yuedu")

    /**
     * 纯函数归约：[state] + [event] + [maxDepth] → 裁决。
     *
     * @param state 当前栈快照
     * @param event 待处理事件
     * @param maxDepth 返回栈深度上限；小于等于 0 时入栈请求拒绝，返回判定不受其影响
     */
    fun reduce(
        state: BrowserBackstackState,
        event: BrowserBackstackEvent,
        maxDepth: Int,
    ): BrowserBackstackDecision = when (event) {
        is BrowserBackstackEvent.OpenAddress -> openAddress(state, event, maxDepth)
        BrowserBackstackEvent.GoBack -> goBack(state)
    }

    /** 打开地址：空白 → 上限非法 → 协议 / 白名单拦截 → 连续去重 → 入栈裁剪。 */
    private fun openAddress(
        state: BrowserBackstackState,
        event: BrowserBackstackEvent.OpenAddress,
        maxDepth: Int,
    ): BrowserBackstackDecision {
        val address = event.address.trim()
        if (address.isEmpty()) {
            return BrowserBackstackDecision.Rejected(
                reason = BrowserRejectReason.ADDRESS_BLANK,
                state = state,
            )
        }
        if (maxDepth <= 0) {
            return BrowserBackstackDecision.Rejected(
                reason = BrowserRejectReason.STACK_DEPTH_LIMIT_INVALID,
                state = state,
            )
        }
        val interceptReason = classify(address, state.allowedHostSuffixes)
        if (interceptReason != null) {
            return BrowserBackstackDecision.ExternalIntercepted(
                reason = interceptReason,
                address = address,
                state = state,
            )
        }
        if (state.entries.isNotEmpty() && state.entries.last() == address) {
            return BrowserBackstackDecision.Accepted(state)
        }
        val pushed = state.entries + address
        val retained = if (pushed.size > maxDepth) {
            pushed.drop(pushed.size - maxDepth)
        } else {
            pushed
        }
        return BrowserBackstackDecision.Accepted(
            state = state.copy(entries = retained),
        )
    }

    /** 返回：空栈直接关闭；弹后为空栈关闭；否则弹出一级。 */
    private fun goBack(state: BrowserBackstackState): BrowserBackstackDecision {
        if (state.entries.isEmpty()) {
            return BrowserBackstackDecision.ClosedByBack(
                state = state.copy(entries = emptyList<String>()),
            )
        }
        val popped = state.entries.dropLast(1)
        return if (popped.isEmpty()) {
            BrowserBackstackDecision.ClosedByBack(
                state = state.copy(entries = emptyList<String>()),
            )
        } else {
            BrowserBackstackDecision.Accepted(
                state = state.copy(entries = popped),
            )
        }
    }

    /**
     * 分类地址：返回拦截原因；null 表示可在内置浏览器放行。
     *
     * 协议不在内置集合 → [BrowserInterceptReason.EXTERNAL_SCHEME]；协议放行后，
     * 白名单非空时主机须命中某一后缀，否则 [BrowserInterceptReason.DOMAIN_NOT_WHITELISTED]。
     */
    private fun classify(
        address: String,
        allowedSuffixes: Set<String>,
    ): BrowserInterceptReason? {
        val scheme = schemeOf(address)
        if (scheme !in INTERNAL_SCHEMES) {
            return BrowserInterceptReason.EXTERNAL_SCHEME
        }
        if (allowedSuffixes.isEmpty()) {
            return null
        }
        val host = hostOf(address)
        if (host.isBlank()) {
            return BrowserInterceptReason.DOMAIN_NOT_WHITELISTED
        }
        val matched = allowedSuffixes.any { suffix -> hostMatchesSuffix(host, suffix) }
        return if (matched) null else BrowserInterceptReason.DOMAIN_NOT_WHITELISTED
    }

    /** 取协议名：先按 `://` 切，退化到首个冒号；无协议片段返回空串，按外部协议拦截。 */
    private fun schemeOf(address: String): String {
        val separator = address.indexOf("://")
        if (separator > 0) {
            return address.substring(0, separator).lowercase()
        }
        val colon = address.indexOf(':')
        if (colon > 0) {
            return address.substring(0, colon).lowercase()
        }
        return ""
    }

    /** 从地址解析主机：去掉协议段、路径 / 查询 / 锚点、用户信息与端口，小写去尾点。 */
    private fun hostOf(address: String): String {
        val separator = address.indexOf("://")
        if (separator < 0) {
            return ""
        }
        val authority = address.substring(separator + 3)
        val end = authority.indexOfFirst { it == '/' || it == '?' || it == '#' }
        var auth = if (end >= 0) authority.substring(0, end) else authority
        val at = auth.lastIndexOf('@')
        if (at >= 0) {
            auth = auth.substring(at + 1)
        }
        val portColon = auth.indexOf(':')
        if (portColon >= 0) {
            auth = auth.substring(0, portColon)
        }
        return auth.lowercase().trim('.')
    }

    /** 主机命中后缀：全等或后缀域（`host` 以 `.<suffix>` 结尾）；空后缀不参与匹配。 */
    private fun hostMatchesSuffix(host: String, rawSuffix: String): Boolean {
        val suffix = rawSuffix.trim().lowercase().trim('.')
        if (suffix.isEmpty()) {
            return false
        }
        return host == suffix || host.endsWith(".$suffix")
    }
}
