package io.legado.app.core.emptystate.text

/**
 * 落地到兜底块的成品文案：标题 / 说明 / 动作键 / 替代方案。
 *
 * 规格落点（§6.7 FEED-ERROR-01）：任何失败给「原因 + 下一步动作 + 替代方案」三要素。
 * 本类只持成品字符串，不再做改写；长度夹取、缺参回落、占位符剔除统一由 [CopySanitizer]
 * 在构建期完成，呈现层直接落字。允许说明、动作与替代方案为空串（就绪态 / 无替代场景）。
 *
 * 二阶影响：替代方案独立成字段，避免把「换源 / 手动录入 / 离线查看」塞进动作键单出口；
 * 旧调用点只传三参时 [alternativePlan] 回落空串，不破坏既有构造。
 */
data class StateCopy(
    val title: String,
    val description: String,
    val actionLabel: String,
    /** 替代方案（如「换书源」「手动录入」「查看缓存」）；空串表示无独立替代出口。 */
    val alternativePlan: String = "",
)
