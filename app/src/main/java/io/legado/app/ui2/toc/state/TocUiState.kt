package io.legado.app.ui2.toc.state

/**
 * 目录页四态契约：加载中 / 就绪 / 空 / 失败。
 * 四态各有可见内容——空态给引导文案，失败态带原因与重试标记，加载中由骨架兜底，不留空白页。
 * 纯 Kotlin 数据契约，零 Compose 依赖，可在 JVM 单测里构造与比对。
 */
sealed interface TocUiState {

    /** 加载中：目录数据尚未回灌；渲染层展示骨架呼吸条，不画空列表。 */
    object Loading : TocUiState

    /**
     * 就绪：[chapters] 为卷/章树；[current] 为当前阅读章全局序号，-1 表示尚无定位。
     * [chapters] 允许为空表（章节刚解析、尚未回灌），渲染层回落空态文案，不崩。
     */
    data class Ready(val chapters: List<ChapterNode>, val current: Int) : TocUiState

    /** 空态：书内未解析出任何章节；渲染层给引导文案，不画幽灵按钮。 */
    object Empty : TocUiState

    /** 失败态：[msg] 给人读的原因；[canRetry] 为 true 时渲染层出重试键。 */
    data class Failed(val msg: String) : TocUiState

    /** 屏上主文案：加载/空态给占位引导，就绪态给章数，失败态回传原因（空白原因回落兜底句）。 */
    fun headline(): String = when (this) {
        Loading -> "目录加载中…"
        is Ready -> "共 ${flatten(chapters).size} 章"
        Empty -> "尚无目录"
        is Failed -> msg.ifBlank { "目录解析失败" }
    }

    /** 是否允许重试：仅失败态可重试；空态需换书或换源，加载中不重复触发请求。 */
    fun canRetry(): Boolean = this is Failed
}
