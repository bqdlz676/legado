package io.legado.app.core.text.layout.campaign

/**
 * 天候系数回执。
 *
 * @property coefficient 行程折减系数：在基速上相乘。
 * @property assumed 天候未登记，按晴兜底。
 */
data class WeatherResult(
    val coefficient: Double,
    val assumed: Boolean,
)

/**
 * 天候折减表：雨泥泞、雪阻路、大雾失向，各按常例折慢。
 */
object Weather {

    private val TABLE = mapOf(
        "晴" to 1.0,
        "雨" to 0.7,
        "雪" to 0.5,
        "大雾" to 0.6,
    )

    /** 未知天候兜底系数：晴。 */
    const val FALLBACK: Double = 1.0

    fun factor(label: String): WeatherResult {
        val known = TABLE[label]
        if (known != null) return WeatherResult(known, false)
        // 天候缺记不擅自判成恶劣天气：按晴记账，偏慢的折减交给上层天气层补录。
        return WeatherResult(FALLBACK, true)
    }
}
