package io.legado.app.ui2.searchpage.state

/**
 * 全库搜索页六态契约：空闲 / 输入中 / 检索中 / 有结果 / 空结果 / 失败。
 * 纯 Kotlin sealed interface，零 Compose 依赖，可在 JVM 单测里构造与穷尽分派。
 * 每态都有可见文案（[headline]）；是否给出重试 / 重建入口由 [canRetry] 推导。
 */
sealed interface SearchUiState {

    /** 空闲：输入框为空、尚未发起检索；渲染层给默认提示词与历史词墙兜底。 */
    data object Idle : SearchUiState {
        override fun headline(): String = "全库搜索"
        override fun canRetry(): Boolean = false
    }

    /** 输入中：用户正在敲字，尚未提交；[query] 为当前输入串（可能为空串）。 */
    data class Typing(val query: String) : SearchUiState {
        override fun headline(): String =
            if (query.isBlank()) "输入关键词" else "检索「$query」"

        override fun canRetry(): Boolean = false
    }

    /** 检索中：已提交关键词，索引扫描中；[query] 为提交词，列表区由骨架层兜底。 */
    data class Searching(val query: String) : SearchUiState {
        override fun headline(): String = "正在检索「$query」"
        override fun canRetry(): Boolean = false
    }

    /**
     * 有结果：[query] 命中词，[hits] 为命中片段列表。
     * [hits] 允许为空列表（结果尚未回灌），渲染层先挂骨架，不崩、不留空白。
     */
    data class Results(
        val query: String,
        val hits: List<SearchHitUi>,
    ) : SearchUiState {
        override fun headline(): String = "命中 ${hits.size} 条"

        override fun canRetry(): Boolean = false
    }

    /** 空结果：按 [query] 全库未命中；渲染层给「换说法 / 只在已下载书里找」的引导。 */
    data class Empty(val query: String) : SearchUiState {
        override fun headline(): String = "没找到「$query」"

        /** 空态给一条换说法重搜的入口，故标记可重试。 */
        override fun canRetry(): Boolean = true
    }

    /** 失败态：[msg] 为给人读的原因（索引未就绪 / 扫描异常）；可走重建索引或重试。 */
    data class Failed(val msg: String) : SearchUiState {
        override fun headline(): String = msg.ifBlank { "检索失败" }

        override fun canRetry(): Boolean = true
    }

    /** 屏上主标题文案；空串兜底由渲染层补占位，不在此返回空白。 */
    fun headline(): String

    /** 是否允许重试 / 重建：仅空结果与失败态给出入口；其余态不画重试键。 */
    fun canRetry(): Boolean
}
