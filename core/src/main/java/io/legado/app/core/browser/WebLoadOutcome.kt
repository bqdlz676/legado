package io.legado.app.core.browser

/**
 * NAV-WEBVIEW-01 加载结果纯分类（落文3.0 总规格 v3 §6.6）。
 *
 * 纯 JVM 判定：加载前按「离线 / 白名单 / 加载失败 / 空链接」分类，错误分类一律映射到
 * 内置离线错误页（可重试/可返回），不白屏。白名单判定不在本文件新写安全实现，
 * 由接入层注入谓词/端口（可适配 core/security/webview 的既有校验）。
 */

/** 加载结果分类。 */
enum class LoadOutcome {
    /** 场景豁免、链接过白名单、非离线、未加载失败，可加载原页。 */
    ALLOWED,

    /** 离线：回落内置离线错误页，可重试。 */
    OFFLINE_ERROR,

    /** 链接被白名单拦截：回落拦截错误页，不可重试。 */
    BLOCKED_ERROR,

    /** 加载失败或链接为空：回落失败错误页，不白屏。 */
    FAILED,
}

/**
 * 单次加载判定结果。
 *
 * @param outcome 结果分类；
 * @param url 原始请求链接（可空/畸形，原样留痕便于排查）；
 * @param errorPage 内置错误页；ALLOWED 时为 null，其余分类必为非空错误页；
 * @param retryable 结果是否可重试（与错误页按钮口径一致）；
 * @param reasonCode 机器可读原因码，便于埋点与分支处理。
 */
data class WebLoadOutcome(
    val outcome: LoadOutcome,
    val url: String?,
    val errorPage: OfflineErrorPage?,
    val retryable: Boolean,
    val reasonCode: String,
)

/** 加载判定器：注入白名单谓词，产出分类与错误页映射。 */
object WebLoadClassifier {

    /**
     * 判定入口。
     *
     * 判定次序（短路优先）：
     * 1. 离线 → OFFLINE_ERROR；
     * 2. 空/空白链接 → FAILED（不调谓词，不崩）；
     * 3. 白名单谓词拒绝 → BLOCKED_ERROR；
     * 4. 已加载失败 → FAILED；
     * 5. 其余 → ALLOWED。
     *
     * @param url 请求链接，可空；
     * @param offline 当前是否离线；
     * @param loadFailed 页面是否已加载失败；
     * @param whitelist 白名单谓词：入参为非空链接，返回 true 放行；谓词由接入层注入，
     *        本判定器不内置安全规则。
     */
    fun classify(
        url: String?,
        offline: Boolean,
        loadFailed: Boolean,
        whitelist: (String) -> Boolean,
    ): WebLoadOutcome {
        val safeUrl = url?.takeIf { it.isNotBlank() }

        // 离线优先：断网时白名单再合法也先回落离线错误页（§4.2 断网兜底）。
        if (offline) {
            return WebLoadOutcome(
                outcome = LoadOutcome.OFFLINE_ERROR,
                url = url,
                errorPage = OfflineErrorPageModel.offline(safeUrl),
                retryable = true,
                reasonCode = "offline",
            )
        }

        // 空链接：无地址可加载，判失败；重试无意义，置不可重试，不抛异常。
        if (safeUrl == null) {
            val emptyPage = OfflineErrorPageModel.pageFor(OfflineErrorKind.LOAD_FAILED, null)
                .copy(retryAvailable = false, retryAction = null)
            return WebLoadOutcome(
                outcome = LoadOutcome.FAILED,
                url = url,
                errorPage = emptyPage,
                retryable = false,
                reasonCode = "empty_url",
            )
        }

        // 白名单拦截：谓词拒绝则回落拦截错误页，重试不改变判定。
        if (!whitelist(safeUrl)) {
            return WebLoadOutcome(
                outcome = LoadOutcome.BLOCKED_ERROR,
                url = url,
                errorPage = OfflineErrorPageModel.blocked(safeUrl),
                retryable = false,
                reasonCode = "url_not_allowed",
            )
        }

        // kill switch：加载失败回落错误页，可重试，不白屏。
        if (loadFailed) {
            return WebLoadOutcome(
                outcome = LoadOutcome.FAILED,
                url = url,
                errorPage = OfflineErrorPageModel.loadFailed(safeUrl),
                retryable = true,
                reasonCode = "load_failed",
            )
        }

        return WebLoadOutcome(
            outcome = LoadOutcome.ALLOWED,
            url = url,
            errorPage = null,
            retryable = true,
            reasonCode = "allowed",
        )
    }
}
