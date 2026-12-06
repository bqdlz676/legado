package io.legado.app.ui2.searchpage.state

/**
 * 搜索历史词栈：最新在前，去重前置，超容淘汰最旧。
 * 纯内存、纯 Kotlin，零 Android 依赖；不持久化，持久化由上层存储层接线。
 *
 * 规则：
 * - [push] 先 trim；空白词不入栈；
 * - 已存在的词先移除原位置，再插到栈首（去重前置）；
 * - 容量超出时从栈尾淘汰最旧词；容量非法（≤0）按 1 兜底，不抛异常。
 */
class SearchHistoryModel(capacity: Int) {

    private val capacity: Int = capacity.coerceAtLeast(1)
    private val items = mutableListOf<String>()

    /** 推入一条历史词：去重前置，超容淘汰栈尾最旧词。 */
    fun push(q: String) {
        val word = q.trim()
        if (word.isEmpty()) return
        items.remove(word)
        items.add(0, word)
        while (items.size > capacity) {
            items.removeAt(items.size - 1)
        }
    }

    /** 当前历史词快照，最新在前；返回副本，外部改不动内部栈。 */
    fun list(): List<String> = items.toList()

    /** 清空全部历史词。 */
    fun clear() {
        items.clear()
    }
}
