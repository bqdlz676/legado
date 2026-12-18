package io.legado.app.core.search.defaults

/** 空态类型：搜不到 / 历史已清空 / 离线且本地无内容。 */
enum class SearchEmptyKind {
    NOT_FOUND,
    HISTORY_CLEARED,
    OFFLINE_EMPTY,
}

/**
 * 可行动空态文案三要素（对齐 FEED-ERROR-01：原因 + 下一步动作 + 替代方案）。
 * 三要素均非空；任一文案缺失由 [SearchEmptyPolicies] 兜通用文案，不允许出空白要素。
 */
data class SearchEmptyCopy(
    val reason: String,
    val action: String,
    val alternative: String,
)

/** 空态卡对象：显式空态标识 + 可行动引导（不是无内容的空白态）。 */
data class SearchEmptyCard(
    val kind: SearchEmptyKind,
    val copy: SearchEmptyCopy,
    val guide: String,
)

/** 空态文案出厂策略：三要素齐全，离线 / 历史清空 / 搜不到分态给引导。 */
object SearchEmptyPolicies {

    /** 有查询词但无结果：换关键词 / 检查离线内容 / 清筛选。 */
    fun notFound(): SearchEmptyCard = SearchEmptyCard(
        kind = SearchEmptyKind.NOT_FOUND,
        copy = SearchEmptyCopy(
            reason = "当前关键词没有匹配到书籍或内容",
            action = "换一个更短或更准的关键词重试",
            alternative = "检查离线已下载内容，或清除筛选条件后再试",
        ),
        guide = "试试输入书名、作者或篇章名",
    )

    /** 历史清空或离线无本地内容：按网络状态分态。 */
    fun cleared(offline: Boolean): SearchEmptyCard = if (offline) {
        SearchEmptyCard(
            kind = SearchEmptyKind.OFFLINE_EMPTY,
            copy = SearchEmptyCopy(
                reason = "当前离线，且本地暂无可显示的阅读记录",
                action = "检查网络连接后重新进入搜索",
                alternative = "先去书架继续阅读已下载的书籍",
            ),
            guide = "联网后可查看最近阅读与热门推荐",
        )
    } else {
        SearchEmptyCard(
            kind = SearchEmptyKind.HISTORY_CLEARED,
            copy = SearchEmptyCopy(
                reason = "搜索历史已经清空",
                action = "在书架选择正在阅读的书继续阅读",
                alternative = "或输入新的关键词开始搜索",
            ),
            guide = "历史清空后仍可随时重新检索",
        )
    }
}
