package io.legado.app.core.browser

/**
 * NAV-WEBVIEW-01 内置离线错误页模型（落文3.0 总规格 v3 §6.6 / §4.2 断网兜底）。
 *
 * 纯 JVM 模型：只描述错误页有哪些文案与按钮，不做 HTML 渲染；HTML 模板与转义在
 * core/security/webview 已交付，本模型不重复安全实现。
 *
 * 三类失败原因：离线 / 加载失败 / 被白名单拦截；错误页始终非空白，携带可重试按钮与
 * 返回按钮；retry 产出重新加载动作模型，接入层据此发起重载。
 */

/** 错误页原因分类。 */
enum class OfflineErrorKind(
    /** 错误页标题。 */
    val title: String,
    /** 原因文案（行动化：原因 + 下一步动作）。 */
    val reason: String,
    /** 是否可重试：离线/加载失败可重试；被白名单拦截重试无意义，不可重试。 */
    val retryAvailable: Boolean,
) {
    /** 离线：当前无网络，恢复后可重试。 */
    OFFLINE("页面暂不可用", "当前处于离线状态，请检查网络后点击重试", true),

    /** 加载失败：页面进程加载出错，可稍后重试。 */
    LOAD_FAILED("页面加载失败", "页面加载失败，请稍后点击重试", true),

    /** 被白名单拦截：链接越出豁免范围，重试不改变判定，不可重试。 */
    BLOCKED("链接未放行", "该链接未通过白名单校验，已被拦截", false),
}

/**
 * 重新加载动作模型。
 *
 * @param url 待重载的原始链接；为空表示重载当前页（接入层兜底取当前地址）。
 * @param action 动作键，接入层据此分发重载。
 */
data class ReloadAction(
    val url: String?,
    val action: String = ReloadAction.ACTION_RELOAD,
) {
    companion object {
        /** 重载动作键常量：模型不解释动作语义，只给稳定键。 */
        const val ACTION_RELOAD = "web.reload"
    }
}

/**
 * 内置离线错误页。
 *
 * @param title 错误页标题，非空；
 * @param reason 原因文案，非空；
 * @param retryAvailable 是否显示可重试按钮；
 * @param backAvailable 是否显示返回按钮（恒为 true：任何错误页都允许退出返回）；
 * @param retryAction 重试动作模型；不可重试时为 null。
 */
data class OfflineErrorPage(
    val title: String,
    val reason: String,
    val retryAvailable: Boolean,
    val backAvailable: Boolean = true,
    val retryAction: ReloadAction?,
)

/** 错误页装配器：按失败原因产出非空白错误页，文案缺失时兜底通用文案。 */
object OfflineErrorPageModel {

    /** 离线错误页（可重试）。 */
    fun offline(url: String?): OfflineErrorPage = pageFor(OfflineErrorKind.OFFLINE, url)

    /** 加载失败错误页（可重试，kill switch：不白屏）。 */
    fun loadFailed(url: String?): OfflineErrorPage = pageFor(OfflineErrorKind.LOAD_FAILED, url)

    /** 白名单拦截错误页（不可重试）。 */
    fun blocked(url: String?): OfflineErrorPage = pageFor(OfflineErrorKind.BLOCKED, url)

    /**
     * 按原因分类装配错误页。
     * 可重试时重试动作携带原始链接；不可重试时重试动作置 null。
     * 标题/文案取自分类枚举，任何异常输入都不返回空白页。
     */
    fun pageFor(kind: OfflineErrorKind, url: String?): OfflineErrorPage {
        val safeUrl = url?.takeIf { it.isNotBlank() }
        return OfflineErrorPage(
            title = kind.title.ifBlank { "页面暂不可用" },
            reason = kind.reason.ifBlank { "当前页面无法打开，请稍后重试" },
            retryAvailable = kind.retryAvailable,
            backAvailable = true,
            retryAction = if (kind.retryAvailable) ReloadAction(safeUrl) else null,
        )
    }
}
