package io.legado.app.ui2.backuppage.state

/**
 * 备份包预览信息：生成时间、条目数、体积、打包时的应用版本。
 * 纯数据类，零 Compose 依赖；时间字符串由上层格式化后填入，本件不读时钟。
 *
 * 版本不一致时 [mismatchWarning] 返回暖金警示条文案；版本未知（两端任一为空）
 * 不判不兼容，返回 null，避免老包无版本字段时误报警。
 */
data class RestorePreviewUi(
    val createdAt: String,
    val itemCount: Int,
    val totalBytes: Long,
    val appVersion: String,
) {

    /**
     * 与当前版本比对：
     *  - 两端版本任一为空：缺版本信息，不报警，返回 null；
     *  - 版本字符串一致：兼容，返回 null；
     *  - 不一致：返回同时带出两端版本号的提示，供预览卡画暖金警示条。
     */
    fun mismatchWarning(current: String): String? {
        if (appVersion.isBlank() || current.isBlank()) return null
        if (appVersion == current) return null
        return "备份版本 $appVersion 与当前版本 $current 不一致，恢复后可能不兼容"
    }
}
