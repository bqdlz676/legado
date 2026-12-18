package io.legado.app.core.permission

/**
 * 三段式权限说明（PRIV-PERM-01，v3 §6.0）：触发场景 + 用途 + 拒绝后仍可用功能。
 *
 * 〔口径〕
 * 1. 三段字段均非空白；缺项由注册表兜底诊断说明器补齐，不允许空白态；
 * 2. [alternatives] 为拒绝后替代方案（通知栏控制 / 文本输入 / 手动选图），至少一条；
 * 3. [kind] 为 null 表示注册表回落的未知/空权限件，界面仍按三段式展示诊断文案。
 */
data class PermissionExplainer(
    /** 对应权限；回落兜底件为 null。 */
    val kind: PermissionKind?,
    /** 触发场景：什么动作下会申请本权限。 */
    val sceneTrigger: String,
    /** 用途：拿到权限后用来做什么。 */
    val purpose: String,
    /** 拒绝后仍可用的功能清单（人读条目）。 */
    val availableAfterDeny: List<String>,
    /** 拒绝后的替代方案清单。 */
    val alternatives: List<PermissionAlternative>,
) {
    /** 三段式完整性自检：任一核心字段空白或替代为空则不完整，供诊断兜底。 */
    val isComplete: Boolean
        get() = sceneTrigger.isNotBlank() &&
            purpose.isNotBlank() &&
            availableAfterDeny.any { it.isNotBlank() } &&
            alternatives.any { !it.isBlank() }
}
