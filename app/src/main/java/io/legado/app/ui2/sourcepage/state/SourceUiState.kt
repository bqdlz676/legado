package io.legado.app.ui2.sourcepage.state

/**
 * 书源管理页四态契约：载入中 / 就绪 / 空 / 失败。
 * 纯 Kotlin sealed interface，零 Compose 依赖，可在 JVM 单测里构造与穷尽分派。
 * 每态都有可见文案 [headline]；是否给出重试 / 导入入口由 [canRetry] 推导。
 */
sealed interface SourceUiState {

    /** 载入中：书源清单尚未回灌；列表区由骨架层占位兜底。 */
    data object Loading : SourceUiState {
        override fun headline(): String = "正在载入书源"
        override fun canRetry(): Boolean = false
    }

    /**
     * 就绪：[sources] 为当前可见书源。允许为空表（过滤 / 搜索后无结果），
     * 空表不抛异常，由上层空态层接管渲染。
     */
    data class Ready(val sources: List<SourceItemUi>) : SourceUiState {
        override fun headline(): String = "共 ${sources.size} 条书源"

        override fun canRetry(): Boolean = false
    }

    /**
     * 空态：[reason] 为成因串（未导入 / 全部停用 / 搜索无结果）；
     * 三档详细文案由骨架层 [io.legado.app.ui2.sourcepage.skeleton.SourceEmpty] 映射。
     */
    data class Empty(val reason: String = "") : SourceUiState {
        override fun headline(): String = when {
            reason.contains("停用") -> "全部书源已停用"
            reason.contains("搜索") -> "搜索结果为空"
            else -> "还没导入书源"
        }

        /** 空态给一条导入 / 重试入口，故标记可重试。 */
        override fun canRetry(): Boolean = true
    }

    /** 失败态：[msg] 为给人读的原因（规则解析失败 / 网络超时 / 权限不足）；可走重试。 */
    data class Failed(val msg: String) : SourceUiState {
        override fun headline(): String = msg.ifBlank { "书源载入失败" }

        override fun canRetry(): Boolean = true
    }

    /** 屏上主标题文案；空串兜底由渲染层补占位，不在此返回空白。 */
    fun headline(): String

    /** 是否允许重试 / 重新导入：仅空态与失败态给出入口；其余态不画重试键。 */
    fun canRetry(): Boolean
}
