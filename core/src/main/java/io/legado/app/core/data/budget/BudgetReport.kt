package io.legado.app.core.data.budget

/**
 * 一行文本摘要：各域档位 + 占用字节 + 剩余字节；可直接进日志与体检页，可单测钉住格式。
 *
 * 为什么只出一行：降级日志环形缓冲（`core/data/source/DegradationLog`）按条留痕，摘要过长
 * 会把缓冲容量吃光；明细缺口与挤占来源走 [BudgetVerdict.whyNot]，本件只做总览。
 */
object BudgetReport {

    /**
     * 拼一行摘要。条目顺序与 [Plan.entries] 一致；字节用实数，不写百分比。
     */
    fun summarize(plan: Plan): String {
        val parts = plan.entries.joinToString("；") { entry ->
            "${entry.domainId}=${entry.tier.label}(${entry.usedBytes} 字节)"
        }
        val body = if (parts.isEmpty()) "无数据域" else parts
        return "预算裁决：$body；剩余 ${plan.remainingBytes} 字节"
    }
}
