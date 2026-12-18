package io.legado.app.core.importing

/**
 * 路由结论：归一类型 + 不可路由分支留原因（供可行动提示回显）。
 *
 * @param kind 归一后的导入类型。
 * @param reason 不可路由时的原因；可路由分支为 null。
 */
data class ImportRoute(
    val kind: ImportKind,
    val reason: String? = null,
)
