package io.legado.app.core.emptystate.text

/**
 * 落地到兜底块的三档成品文案：标题 / 说明 / 动作键。
 *
 * 本类只持成品字符串，不再做改写；长度夹取、缺参回落、占位符剔除统一由 [CopySanitizer]
 * 在构建期完成，呈现层直接落字即可。允许说明与动作为空串（就绪态 / 无动作键场景）。
 */
data class StateCopy(
    val title: String,
    val description: String,
    val actionLabel: String,
)
