package io.legado.app.ui2.sourcepage.state

/**
 * 书源健康度快照：正常 / 异常 / 未测三计数。纯数值契约，零 Compose 依赖。
 * 全零（尚未做过任何检查）时百分比归 0，不出 NaN、不除零；负计数按 0 兜。
 */
data class SourceHealthUi(
    val ok: Int,
    val failed: Int,
    val unknown: Int,
) {

    /** 总条目数：三计数之和；负值按 0 兜，避免负分母。 */
    private val total: Int
        get() = maxOf(0, ok) + maxOf(0, failed) + maxOf(0, unknown)

    /** 汇总文案：「正常 X · 异常 Y · 未测 Z」，负值计数在文案里同样按 0 显示。 */
    fun text(): String =
        "正常 ${maxOf(0, ok)} · 异常 ${maxOf(0, failed)} · 未测 ${maxOf(0, unknown)}"

    /**
     * 健康占比：正常 / 总数，夹到 0f..1f；总数为 0（含全零与全负）返回 0f。
     */
    fun healthPercent(): Float {
        val t = total
        if (t == 0) return 0f
        val good = maxOf(0, ok)
        return (good.toFloat() / t).coerceIn(0f, 1f)
    }
}
