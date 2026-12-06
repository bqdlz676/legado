package io.legado.app.ui2.detail.state

/**
 * 详情页附属阅读统计：打开次数 [opens]、累计阅读分钟 [readMinutes]。
 * 负值在汇总时按 0 兜底，不抛异常；纯数据类可在 JVM 单测里构造。
 */
data class DetailStats(
    val opens: Int,
    val readMinutes: Int,
)

/**
 * 单行中文汇总，例：`打开 3 次 · 累计阅读 126 分钟`。
 * 不输出换行、不带零值省略（0 也如实展示）；负数计数先夹到 0 再入文案。
 */
fun summarize(s: DetailStats): String {
    val opens = s.opens.coerceAtLeast(0)
    val minutes = s.readMinutes.coerceAtLeast(0)
    return "打开 $opens 次 · 累计阅读 $minutes 分钟"
}
