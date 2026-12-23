package io.legado.app.ui2.reading.state

/**
 * 阅读页四态契约：加载中 / 正文 / 空 / 错。
 * 四态各有可见内容——空态必须带引导文案与可选动作，错误态必须带原因与重试标记，不许留空白页。
 * 纯 Kotlin 数据契约，零 Compose 依赖，可在 JVM 单测里构造与比对。
 */
sealed interface ReadingUiState {

    /** 加载中：[progress] 0f..1f，骨架层据此画灰条；无正文也要有骨架兜底。 */
    data class Loading(val progress: Float) : ReadingUiState

    /**
     * 正文：书名、章名、段落列表、阅读进度。
     * [paragraphs] 允许为空列表（章节刚载入、段落尚未回灌），渲染层用兜底文案占位，不崩。
     */
    data class Content(
        val bookTitle: String,
        val chapterTitle: String,
        val paragraphs: List<String>,
        val progress: Float,
    ) : ReadingUiState

    /**
     * 空态：[reason] 区分空因；[hint] 必须具体到能指导下一步操作；
     * [actionLabel] 非空时渲染层画主按钮，为空则只给文案，不画幽灵按钮。
     */
    data class Empty(
        val reason: EmptyReason,
        val hint: String,
        val actionLabel: String?,
    ) : ReadingUiState

    /** 错误态：[reason] 给人读的原因文案；[retryable] 为 true 时渲染层给重试键。 */
    data class Error(val reason: String, val retryable: Boolean) : ReadingUiState
}

/** 空态成因：未选到书 / 章节无正文 / 被筛选条件过滤掉。 */
enum class EmptyReason { NoBook, NoContent, FilteredOut }
