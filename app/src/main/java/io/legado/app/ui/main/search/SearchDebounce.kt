package io.legado.app.ui.main.search

/**
 * 输入即查的发放判定（纯 JVM，无 Compose / 协程依赖，可直接单测）。
 *
 * 为什么要有这一层：切片-13 要求「输入时下方渐显结果列表」且「无搜索按钮」，
 * 但「每敲一键就全量搜一遍所有书源」既打网络也刷新列表到不可读；计时器本身放画面层
 * （`LaunchedEffect(delay)` 每次输入即重启，天然去抖），本对象只回答一个问题：
 * **停手这一下，该不该真的发一次检索**。
 *
 * 三条不发放口径：
 *  - 归一化后为空：空词不是检索，是回到历史 / 热门空闲面板；
 *  - 与上一次已自动检索的词相同：去抖窗内重复触发会白跑一遍（例如删字再打回同一词）；
 *  - 距上一次发放不足窗口：手快连打时由画面层重启计时器兜住，这里再兜一层防跨路径漏网。
 */
object SearchDebounce {

    /** 自动检索的最小归一化词长：1 个字也查（中文单字词如「墨」就是有效查询）。 */
    const val MIN_QUERY_LENGTH: Int = 1

    /**
     * @param query 输入框当前原文（内部归一化）
     * @param lastFiredQuery 上一次自动检索的词（已归一化）
     * @param elapsedMs 距上一次自动检索流逝的毫秒数
     * @param windowMs 去抖窗口，默认取 [SearchTokens.QUERY_DEBOUNCE_MS]
     */
    fun shouldFire(
        query: String,
        lastFiredQuery: String,
        elapsedMs: Long,
        windowMs: Long = SearchTokens.QUERY_DEBOUNCE_MS,
    ): Boolean {
        val normalized = SearchMatcher.normalize(query)
        if (normalized.length < MIN_QUERY_LENGTH) return false
        if (normalized == SearchMatcher.normalize(lastFiredQuery)) return false
        return elapsedMs >= windowMs
    }
}
