package io.legado.app.ui2.detail.state

/**
 * 书籍详情页四态契约：加载中 / 就绪 / 空 / 失败。
 *
 * 四态各自实现 [headline]（屏上可见的主文案，永不返回空串）与 [canRetry]
 * （是否给重试入口）；不允许留空分支、不允许出现空白态。
 * 纯 Kotlin 数据契约，零 Compose 依赖，可在 JVM 单测里构造与比对。
 */
sealed interface DetailUiState {

    /** 加载中：骨架层兜底渲染；无正文也要有骨架，不给重试键。 */
    data object Loading : DetailUiState {
        override fun headline(): String = "正在加载书籍详情…"
        override fun canRetry(): Boolean = false
    }

    /** 就绪：[book] 为完整展示模型；主文案取书名，书名为空时回落占位名。 */
    data class Ready(val book: BookDetail) : DetailUiState {
        override fun headline(): String = book.name.ifBlank { "未命名书籍" }
        override fun canRetry(): Boolean = false
    }

    /** 空态：[reason] 给人读的空因；空因串空白时回落兜底文案；空态可重试。 */
    data class Empty(val reason: String) : DetailUiState {
        override fun headline(): String = reason.ifBlank { "暂无可用书籍信息" }
        override fun canRetry(): Boolean = true
    }

    /** 失败态：[msg] 给人读的失败原因；消息空白时回落兜底文案；失败态可重试。 */
    data class Failed(val msg: String) : DetailUiState {
        override fun headline(): String = msg.ifBlank { "详情加载失败" }
        override fun canRetry(): Boolean = true
    }

    /** 屏上主文案：四态都必须返回非空中文串，渲染层据此直接落字。 */
    fun headline(): String

    /** 是否渲染重试入口：仅空态 / 失败态为 true，加载中与就绪态不给重试键。 */
    fun canRetry(): Boolean
}
