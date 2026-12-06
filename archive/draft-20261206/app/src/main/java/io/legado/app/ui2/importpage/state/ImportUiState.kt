package io.legado.app.ui2.importpage.state

/**
 * 导入页六态契约：空闲 / 选取中 / 扫描中 / 导入中 / 完成 / 失败。
 * 纯 Kotlin sealed interface，零 Compose 依赖，可在 JVM 单测里构造与穷尽分派。
 * 每态都有可见文案 [headline]；是否给出重试入口由 [canRetry] 推导。
 */
sealed interface ImportUiState {

    /** 空闲：尚未选择任何导入来源；渲染层给四入口卡与默认引导兜底。 */
    data object Idle : ImportUiState {
        override fun headline(): String = "选择导入来源"
        override fun canRetry(): Boolean = false
    }

    /** 选取中：文件 / 文件夹选择器已拉起，等待系统回传结果。 */
    data object Picking : ImportUiState {
        override fun headline(): String = "等待文件选取"
        override fun canRetry(): Boolean = false
    }

    /** 扫描中：候选文件正在遍历识别；[tasks] 为已发现候选（允许空表，骨架层兜底）。 */
    data class Scanning(val tasks: List<ImportItemUi>) : ImportUiState {
        override fun headline(): String = "已发现 ${tasks.size} 个候选"
        override fun canRetry(): Boolean = false
    }

    /**
     * 导入中：[done] 已完成条数，[total] 总条数，[current] 当前正在处理的条目名。
     * 计数由上层步进回灌；越界值在进度模型内夹取，本态只做快照留存。
     */
    data class Running(
        val done: Int,
        val total: Int,
        val current: String,
    ) : ImportUiState {
        override fun headline(): String =
            if (total <= 0) "正在导入" else "导入中 $done/$total"

        override fun canRetry(): Boolean = false
    }

    /** 完成态：[report] 为批次汇总文案（成功 / 跳过 / 失败计数）；空串由 headline 兜底。 */
    data class Done(val report: String) : ImportUiState {
        override fun headline(): String = report.ifBlank { "导入完成" }
        override fun canRetry(): Boolean = false
    }

    /** 失败态：[msg] 为给人读的原因（编码 / 损坏 / 权限等）；可走重试或换来源。 */
    data class Failed(val msg: String) : ImportUiState {
        override fun headline(): String = msg.ifBlank { "导入失败" }
        override fun canRetry(): Boolean = true
    }

    /** 屏上主标题文案；空串兜底由各态 headline 内部补占位，不在此返回空白。 */
    fun headline(): String

    /** 是否允许重试：仅失败态给出入口；其余态不画重试键。 */
    fun canRetry(): Boolean
}
