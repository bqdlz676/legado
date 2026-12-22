package io.legado.app.help.person.ner

/**
 * KNOW-NER-01 · 书详情页「人物」入口接线契约（纯 JVM 描述符）。
 *
 * 规格 §6.1：NER 双入口 = 书详情页「人物」入口 + 阅读页点人名气泡。阅读气泡链路既有
 * （InkBubble → PersonDetailActivity）；本件收口书详情页入口的路由描述，供详情壳
 * （BookInfo 宿主）装配时挂「人物」卡片 / chip：点击带 [EXTRA_BOOK_URL] 打开既有
 * 关系图宿主 `RelationActivity`，与阅读菜单「关系」入口同一出口，不另起页面。
 *
 * 边界：详情壳 Compose 挂载点归详情域 UI；本件只冻结路由键、标签与目标 Activity 名，
 * 不在此写界面。NER 无人物时，宿主按 [NerGraph.emptyMessage] 挂空态卡。
 */
object NerEntryRoute {

    /** 关系图宿主 Activity（既有阅读菜单入口同目标）。 */
    const val TARGET_ACTIVITY: String = "io.legado.app.ui.main.RelationActivity"

    /** Intent  extras：书卷主键（bookUrl），透传给关系图宿主做按书过滤。 */
    const val EXTRA_BOOK_URL: String = "bookUrl"

    /** 详情卡片 / chip 展示标签。 */
    const val LABEL: String = "人物"

    /** 入口副标题：说明出图口径（主角 / 配角分层，路人不进图）。 */
    const val SUBTITLE: String = "按出场频次分层，路人不进关系图"

    /**
     * 入口可见性裁决：有书卷主键即可挂入口；图内是否有人由抽取结论空态卡兜底，
     * 不在入口层隐藏按钮（避免 NER 偶发失败导致入口永久消失）。
     */
    fun visible(bookUrl: String?): Boolean = !bookUrl.isNullOrBlank()
}
