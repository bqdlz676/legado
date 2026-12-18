package io.legado.app.core.search.defaults

/**
 * 搜索页页面状态三态（互斥）：默认列表 / 空态卡 / 占位输入框。
 *
 * - [Content]：面板有可显示内容（最近阅读 / 历史 / 热门任一组非空）。
 * - [EmptyCard]：无结果或本地为空，给显式空态卡 + 可行动引导。
 * - [Placeholder]：内置默认数据缺失 / 损坏 kill switch，回落可输入占位框。
 */
sealed class SearchPageState {

    /** 显示默认列表面板；query 为当前输入框文本（可能为空）。 */
    data class Content(
        val defaults: SearchDefaults,
        val query: String,
    ) : SearchPageState()

    /** 空态卡：带类型标识与可行动文案。 */
    data class EmptyCard(
        val card: SearchEmptyCard,
        val query: String,
    ) : SearchPageState()

    /** 占位输入框：kill switch 兜底，placeholder 非空、可输入。 */
    data class Placeholder(
        val input: PlaceholderInputModel,
    ) : SearchPageState()
}

/**
 * 页面状态纯函数装配器。
 *
 * @param query 输入框当前文本（trim 后判定）
 * @param offline 是否离线；离线仍产出内置本地三组，不依赖网络
 * @param history 本地搜索历史（最近在前）
 * @param recent 本地最近阅读记录
 * @param hot 已解析的热门词；与 [builtInHotJson] 二选一，JSON 优先
 * @param builtInHotJson 内置热门词原始 JSON；缺失 / 坏 JSON 走占位框 kill switch
 * @param config 历史上限等配置
 */
object SearchPageStateBuilder {

    fun build(
        query: String,
        offline: Boolean,
        history: List<HistoryEntry>,
        recent: List<RecentBookEntry>,
        hot: List<HotEntry>,
        builtInHotJson: String? = null,
        config: SearchDefaultsConfig = SearchDefaultsConfig(),
    ): SearchPageState {
        // ③ kill switch：内置热门 JSON 被显式提供但缺失（空白）/ 损坏 → 占位输入框，不白屏不抛异常。
        val decodedHot = if (builtInHotJson != null) {
            HotJsonDecoder.decode(builtInHotJson)
                ?: return SearchPageState.Placeholder(PlaceholderInputModel.fallback())
        } else {
            hot
        }
        val provider = SearchDefaultsProvider(config)
        val defaults = provider.assemble(history, recent, decodedHot, offline)
        val trimmed = query.trim()

        return if (trimmed.isEmpty()) {
            if (defaults.hasContent()) {
                SearchPageState.Content(defaults, trimmed)
            } else {
                SearchPageState.EmptyCard(SearchEmptyPolicies.cleared(offline), trimmed)
            }
        } else {
            // 有查询词：本内核不持有在线结果集；结果为空由上层判定后走 NOT_FOUND 空态卡。
            SearchPageState.EmptyCard(SearchEmptyPolicies.notFound(), trimmed)
        }
    }
}
