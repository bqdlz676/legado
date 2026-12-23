package io.legado.app.ui.rss.source.debug

/**
 * 帮助面板背景归属契约（R68）。
 *
 * 对齐旧布局 `activity_rss_source_debug.xml`：滚动面板 `@+id/help` 根节点挂一次
 * `@color/background`，其唯一直接子 View（内容容器）不挂背景；内层可点行不叠卡片底，
 * 只靠暖金细描边与间距分层。
 *
 * 本契约为纯 JVM 只读快照：不引用 Compose / Android 类型，可在普通 JVM 单测中断言；
 * 渲染接线由 `RssSourceDebugScreen.HelpPanel` 读取同一组既有令牌落地，不在屏内自造取色。
 */
data class HelpPanelBackgroundContract(
    /** 面板根容器是否自持背景（旧 XML：help 根 `android:background=@color/background`）。 */
    val panelOwnsBackground: Boolean,
    /** 面板背景取色接缝令牌标识（RSS 壳冻结纸底 rssPaper）。 */
    val panelBackgroundToken: String,
    /** 内层内容子视图是否透明（不重复叠加卡片底）。 */
    val childCardsTransparent: Boolean,
    /** 内层可点行分层描边令牌标识（暖金细描边 EasternTokens.goldStroke）。 */
    val childCardStrokeToken: String,
    /** 内层卡片纵向间距（dp），分层呼吸档。 */
    val childCardGapDp: Int,
) {
    companion object {
        /** 面板背景：RSS 壳冻结纸底 rssPaper（RssInkKit，= InkTokens.BG_PAGE）。 */
        const val TOKEN_PANEL_PAPER: String = "rss.rssPaper"

        /** 内层描边：暖金 45% 细描边 EasternTokens.goldStroke。 */
        const val TOKEN_GOLD_STROKE: String = "eastern.goldStroke"

        /** 当前 HelpPanel 落地的背景归属契约快照。 */
        val current: HelpPanelBackgroundContract = HelpPanelBackgroundContract(
            panelOwnsBackground = true,
            panelBackgroundToken = TOKEN_PANEL_PAPER,
            childCardsTransparent = true,
            childCardStrokeToken = TOKEN_GOLD_STROKE,
            childCardGapDp = 12,
        )
    }
}
