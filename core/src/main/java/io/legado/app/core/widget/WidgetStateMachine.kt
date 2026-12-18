package io.legado.app.core.widget

/**
 * 组件可响应的事件（WIDGET-HOME-01 / PRIV-PERM-02，v3 §6.6）。
 * 枚举名供外壳上报与诊断用；真正的状态转移走对应 `onXxx` 方法，避免事件串参。
 */
enum class WidgetEvent {
    LOGIN_CHANGE,
    PRIVACY_AGREED,
    PRIVACY_REVOKED,
    IN_BACKGROUND,
    THEME_CHANGE,
    LOGOUT,
    REFRESH_FAIL,
}

/**
 * 桌面组件纯 JVM 状态机：登录/隐私/后台/主题/退出/刷新失败 → 渲染模型。
 *
 * 三条硬约束（规格断言与 kill switch）：
 * 1. 隐私未同意、退出登录、刷新失败任一成立 → 只出占位模型，内容字段清空，不显示旧用户数据；
 * 2. 主题切换只换主题键，不改任何内容键；
 * 3. 刷新幂等：同一输入序列两次 [render] 输出逐字一致，顺序固定、无随机与时间依赖。
 *
 * 初始态按受限处理（PRIV-PERM-02：隐私状态未知按受限/占位兜底），首帧不出用户数据。
 */
class WidgetStateMachine(
    private val size: WidgetSize = WidgetSize.SMALL,
    initialThemeKey: String = THEME_DEFAULT,
) {
    private var loggedIn: Boolean = false
    private var privacyAgreed: Boolean = false
    private var inBackground: Boolean = false
    private var themeKey: String = initialThemeKey.ifBlank { THEME_DEFAULT }
    private var content: WidgetContent? = null
    private var refreshFailed: Boolean = false

    /** 登录态变化：true=已登录，false=未登录。 */
    fun onLoginChange(loggedIn: Boolean) {
        this.loggedIn = loggedIn
    }

    /** 隐私协议同意：解除隐私阻塞的必要条件之一。 */
    fun onPrivacyAgreed() {
        privacyAgreed = true
    }

    /** 隐私协议撤回：回到受限态，旧内容一并清掉。 */
    fun onPrivacyRevoked() {
        privacyAgreed = false
        content = null
    }

    /** 进入/离开后台（含锁屏、驾驶场景）；true=后台，隐藏敏感书名。 */
    fun onBackgroundChanged(inBackground: Boolean) {
        this.inBackground = inBackground
    }

    /** 主题切换：只改主题键，内容与槽位原样保留。 */
    fun onThemeChanged(themeKey: String) {
        this.themeKey = themeKey.ifBlank { this.themeKey }
    }

    /** 退出登录：清登录态与全部个人内容，只留占位；不保留旧书名/进度。 */
    fun onLogout() {
        loggedIn = false
        content = null
        refreshFailed = false
    }

    /** 刷新失败 kill switch：标记失败并丢弃旧内容，下次渲染只出占位，不贴旧用户数据。 */
    fun onRefreshFail() {
        refreshFailed = true
        content = null
    }

    /** 一次健康刷新成功：落内容、解除失败标记。幂等前提——同内容重复调用产出同模型。 */
    fun refresh(content: WidgetContent) {
        refreshFailed = false
        this.content = content
    }

    /** 纯函数渲染：阻塞三态任一命中即占位；否则按尺寸出模板，后台隐藏敏感书名。 */
    fun render(): WidgetRenderModel {
        val blocked = !privacyAgreed || !loggedIn || refreshFailed
        if (blocked) {
            return WidgetRenderModel.placeholder(size, themeKey)
        }

        val snapshot = content ?: WidgetContent()
        // 后台/锁屏隐藏敏感书名与章节名；章句、听书开关、更新提醒不属账号隐私，保留展示。
        val bookTitle = if (inBackground) "" else snapshot.bookTitle
        val chapterTitle = if (inBackground) "" else snapshot.chapterTitle

        return WidgetRenderModel(
            size = size,
            placeholder = false,
            sensitiveHidden = inBackground,
            themeKey = themeKey,
            templates = WidgetTemplateCatalog.templatesFor(size),
            bookTitle = bookTitle,
            chapterTitle = chapterTitle,
            dailyVerse = snapshot.dailyVerse,
            audioPlaying = snapshot.audioPlaying,
            updateReminder = snapshot.updateReminder,
        )
    }

    companion object {
        /** 缺省主题键：主题键允许为空输入时的回落值，避免渲染出空主题。 */
        const val THEME_DEFAULT: String = "default"
    }
}
