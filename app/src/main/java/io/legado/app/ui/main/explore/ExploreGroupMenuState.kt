package io.legado.app.ui.main.explore

/**
 * 发现页分组查询纯函数（从旧 `ExploreFragment` 壳层摘出的无状态收口件）。
 *
 * 〔搬迁口径〕旧 `ExploreFragment` 是已无挂载的 View 壳（VC 台账 #23），其分组查询解析、
 * 全部分组判定、滚动状态推算均为不持 Context / ViewModel / SP 的纯逻辑，随壳退役时整段
 * 迁入本文件；新发现壳 [ExploreScreenHost] 的行级跳转仍经 [ExploreNavigation] 收口。
 * 本文件不新建第二套分组菜单状态，只承接旧壳可复用的纯函数语义。
 */

private const val GROUP_QUERY_PREFIX = "group:"

/** 解析 `group:<分组名>` 查询前缀；非分组查询返回 null。 */
internal fun exploreGroupFromQuery(query: CharSequence?): String? {
    return query?.toString()
        ?.takeIf { it.startsWith(GROUP_QUERY_PREFIX) }
        ?.removePrefix(GROUP_QUERY_PREFIX)
}

/** 无分组限定（全部分组）查询判定。 */
internal fun isExploreAllQuery(query: CharSequence?): Boolean =
    exploreGroupFromQuery(query) == null

/**
 * 滚动状态推算：待定位偏移与当前顶位置收口为「下一次待定位项 + 偏移」。
 *
 * @param pending 上一次未完成的待定位项（位置, 偏移）
 * @param position 本次目标位置
 * @param currentTop 当前列表顶位置
 */
internal fun exploreScrollState(
    pending: Pair<Int, Int>?,
    position: Int,
    currentTop: Int?,
): Pair<Pair<Int, Int>?, Int> {
    val offset = pending?.takeIf { it.first == position }?.second ?: currentTop ?: 0
    val nextPending: Pair<Int, Int>? = if (pending?.first == position) null else position to offset
    return nextPending to offset
}

/** 从查询中取当前分组名；分组不在既存分组集合内则回落 null（不保留悬空分组）。 */
internal fun selectedExploreGroup(
    query: CharSequence?,
    groups: Set<String>,
): String? = exploreGroupFromQuery(query)?.takeIf(groups::contains)
