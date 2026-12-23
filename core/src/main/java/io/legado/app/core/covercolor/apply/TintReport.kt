package io.legado.app.core.covercolor.apply

/**
 * 配色报告：把 CoverTint 渲染为稳定逐行文本，供调试与日志展示。
 * 适用条件：纯 JVM；行序固定（主色 → 点缀 → 情绪），hex 大写两位补零。
 */
object TintReport {

    /** 单通道转两位大写 hex；不足两位左侧补 0。 */
    private fun hex2(v: Int): String = v.toString(16).uppercase().padStart(2, '0')

    /** ARGB 转 #RRGGBB，alpha 不进报告文本。 */
    private fun hexColor(argb: Int): String {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return "#" + hex2(r) + hex2(g) + hex2(b)
    }

    /** 返回固定三行：主色、点缀、情绪；同一输入输出顺序与格式稳定。 */
    fun describe(t: CoverTint): List<String> = listOf(
        "主色 " + hexColor(t.seedColor),
        "点缀 " + hexColor(t.accentColor),
        "情绪 " + t.mood.name
    )
}
