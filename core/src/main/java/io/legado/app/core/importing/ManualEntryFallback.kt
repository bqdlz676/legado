package io.legado.app.core.importing

/**
 * kill switch：识别/OCR 失败时的手动录入入口模型（可用，非空白）。
 *
 * 规格 NAV-IMPORT-01：识别失败给手动录入入口，不留空白态。纯 JVM 层不绑平台跳转，
 * 只给动作键与文案，由上层接手动录入页。
 *
 * @param actionKey 上层接线动作键。
 * @param title 入口标题。
 * @param hint 录入提示文案。
 */
data class ManualEntryFallback(
    val actionKey: String,
    val title: String,
    val hint: String,
) {
    companion object {
        /** 手动录入动作键：书封/OCR 失败后回挂的入口。 */
        const val ACTION_MANUAL_ENTRY = "import.manual-entry"

        /** 书封/OCR 识别失败默认手动录入：保留书名、作者、链接手填通道。 */
        fun default(): ManualEntryFallback = ManualEntryFallback(
            actionKey = ACTION_MANUAL_ENTRY,
            title = "手动录入",
            hint = "识别失败，可手动填写书名、作者或粘贴文本继续",
        )
    }
}
