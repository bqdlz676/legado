package io.legado.app.core.importing

/**
 * 深链落地目标：注册表命中后由上层导航；纯 JVM 只带定位串与标题。
 *
 * @param route 上层路由定位串。
 * @param title 目标标题，供落地页回显。
 */
data class DeepLinkTarget(val route: String, val title: String)

/**
 * 落地页可操作入口：动作键 + 文案，上层接平台跳转。
 *
 * @param actionKey 上层接线动作键。
 * @param label 入口文案。
 */
data class LandingAction(val actionKey: String, val label: String) {

    companion object {
        /** 返回上一页入口。 */
        val GO_BACK = LandingAction("landing.go-back", "返回上一页")

        /** 手动录入入口，动作键与 [ManualEntryFallback] 对齐。 */
        val MANUAL_ENTRY = LandingAction(
            ManualEntryFallback.ACTION_MANUAL_ENTRY,
            "手动录入",
        )
    }
}

/**
 * 失效/异常落地页模型：标题、说明（含搜索引擎收录声明）、失效态文案、可操作入口。
 *
 * 规格 NAV-IMPORT-01 / PRIV-PERM-02：深链与分享落地页失效要有说明页，明确标注
 * "允许被搜索引擎收录"；页面可操作，不白屏、不崩。
 *
 * @param title 说明页标题。
 * @param body 说明正文，必须带收录声明。
 * @param invalidStateText 失效态文案，回显无法打开的具体原因。
 * @param actions 可操作入口，至少保留返回与手动录入。
 */
data class NotFoundPageModel(
    val title: String,
    val body: String,
    val invalidStateText: String,
    val actions: List<LandingAction>,
) {
    /** 收录声明：对外分享落地页固定标注允许被搜索引擎收录。 */
    val allowIndexedBySearchEngine: Boolean = true

    companion object {
        /** 收录声明原文，落地页正文必须包含此句。 */
        const val DECLARATION = "本页面内容允许被搜索引擎收录"

        /** 链接失效/为空：说明页带失效态文案与返回、手动录入入口。 */
        fun ofInvalid(link: String?): NotFoundPageModel {
            val shown = link?.trim().orEmpty().ifBlank { "空链接" }
            return NotFoundPageModel(
                title = "链接已失效",
                body = "该分享链接对应的内容不存在或已被移除。$DECLARATION。",
                invalidStateText = "链接无法打开：$shown",
                actions = listOf(LandingAction.GO_BACK, LandingAction.MANUAL_ENTRY),
            )
        }

        /** 未知协议：说明页带未知 scheme 文案与返回、手动录入入口。 */
        fun ofUnknownScheme(scheme: String): NotFoundPageModel = NotFoundPageModel(
            title = "无法识别的链接",
            body = "链接使用了落文不支持的协议（$scheme）。$DECLARATION。",
            invalidStateText = "未知协议：$scheme",
            actions = listOf(LandingAction.GO_BACK, LandingAction.MANUAL_ENTRY),
        )
    }
}
