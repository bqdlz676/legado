package io.legado.app.help.widget

/**
 * WIDGET-HOME-01 桌面组件隐私过滤 / 退出占位 / 刷新幂等内核。
 *
 * 规格落点（§6.6 WIDGET-HOME-01）：单一阅读 Widget 按尺寸渲染；组件响应登录/退出/隐私/后台/主题
 * 切换，刷新幂等、不显示旧用户数据；退出登录后组件只显示占位；刷新两次结果一致。
 * kill switch：刷新失败显示占位不显示旧用户数据。
 *
 * 基线差距：三壳已注册但 `WidgetDataProvider` 默认空实现；无登录/退出/隐私/后台/主题广播接线与
 * 幂等断言。本件把会话态判定、隐私过滤、占位口径与刷新签名收口为纯内核（不碰 Context/RemoteViews），
 * 宿主桥接层按决策结果渲染。
 *
 * 二阶影响：
 *  - 未同意隐私 / 未登录：组件只出占位，不显示书名、书单、进度；
 *  - 退出登录：清掉旧个人数据展示，残留缓存不回灌组件；
 *  - 刷新幂等：同一会话态两次刷新签名一致，不重复写 RemoteViews；
 *  - 后台 / 主题切换：重算决策，后台态按隐私口径收敛敏感书名。
 */
data class WidgetSessionState(
    /** 是否已同意隐私协议。 */
    val agreedPrivacy: Boolean,
    /** 是否处于登录态。 */
    val loggedIn: Boolean,
    /** 是否在后台（后台收敛敏感书名）。 */
    val inBackground: Boolean,
    /** 当前主题 key（主题切换时重算配色）。 */
    val themeKey: String,
) {

    /** 是否允许展示个人数据：隐私同意 + 登录态。 */
    val personalDataAllowed: Boolean
        get() = agreedPrivacy && loggedIn
}

/**
 * 组件渲染决策。
 *
 * @param showPlaceholder 是否只渲染占位。
 * @param placeholderReason 占位原因（隐私/退出/后台/无数据）。
 * @param poem 今日诗句；占位时为 null。
 * @param progress 在读进度；占位时为空字段。
 */
data class WidgetDecision(
    val showPlaceholder: Boolean,
    val placeholderReason: String?,
    val poem: WidgetPoem?,
    val progress: WidgetProgress,
) {

    companion object {
        /** 占位决策：不携带任何个人数据。 */
        fun placeholder(reason: String): WidgetDecision = WidgetDecision(
            showPlaceholder = true,
            placeholderReason = reason,
            poem = null,
            progress = WidgetProgress(
                bookName = null,
                chapterName = null,
                progressFraction = null,
                recentChars = emptyList(),
            ),
        )
    }
}

/**
 * 刷新幂等记录：同一会话态 + 同一数据源签名，两次刷新产物一致。
 */
data class WidgetRefreshSignature(
    val token: String,
    val poemText: String?,
    val bookName: String?,
    val chapterName: String?,
)

/**
 * 组件隐私与刷新裁决纯内核。
 */
object WidgetPrivacyGuard {

    const val REASON_PRIVACY_NOT_AGREED = "未同意隐私协议，组件暂不显示内容"
    const val REASON_LOGGED_OUT = "已退出登录，组件显示占位"
    const val REASON_NO_DATA = "暂无在读与章句"

    /**
     * 按会话态与数据源出渲染决策。
     *
     * 规则：
     *  1. 隐私未同意 / 未登录 → 占位，不带个人数据；
     *  2. 后台态 → 收敛书名（进度组件书名置空），诗句可保留；
     *  3. 正常态 → 透传 Provider 数据；无数据走空占位。
     */
    fun decide(session: WidgetSessionState, provider: WidgetDataProvider): WidgetDecision {
        if (!session.agreedPrivacy) return WidgetDecision.placeholder(REASON_PRIVACY_NOT_AGREED)
        if (!session.loggedIn) return WidgetDecision.placeholder(REASON_LOGGED_OUT)

        val poem = provider.poem()
        val progress = if (session.inBackground) {
            provider.progress().copy(bookName = null)
        } else {
            provider.progress()
        }

        val hasData = poem != null || !progress.bookName.isNullOrBlank() ||
            progress.chapterName != null
        if (!hasData) return WidgetDecision.placeholder(REASON_NO_DATA)

        return WidgetDecision(
            showPlaceholder = false,
            placeholderReason = null,
            poem = poem,
            progress = progress,
        )
    }

    /**
     * 计算刷新签名：幂等核对用。同签名两次刷新不应产生不同个人数据。
     */
    fun signature(decision: WidgetDecision, session: WidgetSessionState): WidgetRefreshSignature =
        WidgetRefreshSignature(
            token = "${session.themeKey}|${session.agreedPrivacy}|${session.loggedIn}|${session.inBackground}",
            poemText = decision.poem?.text,
            bookName = decision.progress.bookName,
            chapterName = decision.progress.chapterName,
        )

    /** 两次刷新是否幂等：签名一致即产物一致。 */
    fun isIdempotent(first: WidgetRefreshSignature, second: WidgetRefreshSignature): Boolean =
        first == second

    /**
     * 广播响应模型：登录 / 退出 / 隐私 / 后台 / 主题切换后重算决策。
     */
    enum class WidgetBroadcast {
        LOGIN_CHANGE,
        PRIVACY_AGREED,
        IN_BACKGROUND,
        THEME_CHANGE,
    }
}
