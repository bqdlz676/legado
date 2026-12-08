package io.legado.app.core.charset.decide

/**
 * 结论渲染：把 DecideReport 输出为可读串，置信度保留两位小数。
 */
object DecideRender {

    /**
     * 输出形如「UTF-8 (0.92) low-confidence」。
     * 置信度先夹到 0..1 再四舍五入；reason 原样透传，渲染层不改写判定结论。
     */
    fun describe(r: DecideReport): String {
        val clamped = r.confidence.coerceIn(0f, 1f)
        val scaled = (clamped * 100f + 0.5f).toInt()
        val frac = scaled % 100
        val fracText = if (frac < 10) "0$frac" else frac.toString() // 小数位不足两位补零
        return "${r.charset} (${scaled / 100}.$fracText) ${r.reason}"
    }
}
