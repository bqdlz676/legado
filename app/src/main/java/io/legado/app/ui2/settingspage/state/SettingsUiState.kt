package io.legado.app.ui2.settingspage.state

/**
 * 设置页四态契约。纯 Kotlin sealed interface，渲染层按穷尽 `when` 分派，
 * 不允许出现第五个隐式分支；每态都有人读标题与明确的重试可否（见 [canRetry]）。
 */
sealed interface SettingsUiState {

    /** 加载中：分组尚未就绪，不展示空列表。 */
    data object Loading : SettingsUiState

    /** 就绪态：[groups] 为当前可见分组；空列表也由本态承接，标题降级为「暂无设置」。 */
    data class Ready(val groups: List<SettingGroup>) : SettingsUiState

    /** 空态：无可用设置（含搜索无结果等无出路场景），由空态组件给引导。 */
    data object Empty : SettingsUiState

    /** 失败态：[msg] 是人读错误说明；可重试，草稿在重试路径上保留。 */
    data class Failed(val msg: String) : SettingsUiState

    /** 顶栏 / 骨架位展示的人读标题，四态各有兜底文案，不留空。 */
    fun headline(): String = when (this) {
        Loading -> "读取设置中…"
        is Ready -> if (groups.isEmpty()) "暂无设置" else "设置"
        Empty -> "无可用设置"
        is Failed -> "读取失败"
    }

    /** 当前态是否允许点重试：加载中与就绪态不可重试；空态与失败态可重试。 */
    fun canRetry(): Boolean = when (this) {
        Loading -> false
        is Ready -> false
        Empty -> true
        is Failed -> true
    }
}
