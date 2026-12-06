package io.legado.app.ui2.searchpage.state

/**
 * 输入中浮层建议：前缀命中优先，其次包含命中；组内按字典序稳定排序。
 * 纯 Kotlin 纯函数，零 Android 依赖，可 JVM 单测。
 *
 * 规则：
 * - [keyword] 空白时返回空表；
 * - 前缀组（`startsWith`）排在包含组（`contains`）之前；
 * - 候选先去重，重复词只留首次出现；
 * - [limit] 夹到 1..20；超出上限截断，不抛异常。
 */
fun suggest(keyword: String, pool: List<String>, limit: Int): List<String> {
    val key = keyword.trim()
    val safeLimit = limit.coerceIn(1, 20)
    if (key.isEmpty()) return emptyList()

    val distinct = pool.distinct()
    val prefix = distinct.filter { it.startsWith(key) }.sorted()
    val contain = distinct.filter { !it.startsWith(key) && it.contains(key) }.sorted()

    return (prefix + contain).take(safeLimit)
}
