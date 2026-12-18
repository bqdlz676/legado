package io.legado.app.core.permission

/**
 * 拒绝后的替代方案（PRIV-PERM-01）：不给权限时用户仍可走的降级路径。
 *
 * 三段式说明之外，替代方案单独成条，便于界面逐条陈列；[label] / [detail] 均不得空白。
 * 纯数据：不持平台类型、不联网、不读时钟。
 */
data class PermissionAlternative(
    /** 替代方案短名，如「通知栏控制」「手动输入」「手动选图」。 */
    val label: String,
    /** 替代方案怎么做的一句话细节。 */
    val detail: String,
) {
    /** 整条替代方案是否空白（两端修剪后均为空即视为空）。 */
    fun isBlank(): Boolean = label.isBlank() && detail.isBlank()
}
