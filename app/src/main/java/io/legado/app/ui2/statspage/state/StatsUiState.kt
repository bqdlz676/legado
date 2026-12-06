package io.legado.app.ui2.statspage.state

/**
 * 阅读统计页四态契约。纯 Kotlin sealed interface，渲染层按穷尽 `when` 分派，
 * 不允许出现第五个隐式分支；每态都有可见内容，失败态视 [canRetry] 决定是否给重试按钮。
 */
sealed interface StatsUiState {

    /** 加载中：骨架呼吸占位，不显示任何数字；无可见文案缺口。 */
    object Loading : StatsUiState

    /** 就绪态：[data] 为当前区间汇总；数据可能整表为空（daily / milestones 空），由视图兜空态。 */
    data class Ready(val data: StatsPageData) : StatsUiState

    /**
     * 空态：[reason] 三选一文案——「还没开始读」/「数据未同步」/「该时间段无记录」。
     * 空态仍给重试入口（同步 / 换区间），不只画一幅画不出路。
     */
    data class Empty(val reason: String) : StatsUiState

    /**
     * 失败态：[msg] 是人读说明（计算失败 / 断网两类措辞）；[retryable] 是否可重试。
     * 断网态渲染缓存说明 + 重试；普通计算失败按 [retryable] 决定按钮。
     */
    data class Failed(
        val msg: String,
        val retryable: Boolean = true,
    ) : StatsUiState

    /**
     * 页头人读标题：各态给一句主标题；空 msg / 空 reason 走兜底文案，不返回空白串、不抛异常。
     */
    fun headline(): String = when (this) {
        is Loading -> "统计中"
        is Ready -> "阅读统计"
        is Empty -> reason.ifBlank { "暂无记录" }
        is Failed -> msg.ifBlank { "计算失败" }
    }

    /** 是否可重试：仅 [Failed] 且 retryable=true；其余态不画重试按钮。 */
    fun canRetry(): Boolean = this is Failed && retryable
}
