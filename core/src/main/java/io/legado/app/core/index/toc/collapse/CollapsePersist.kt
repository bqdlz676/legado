package io.legado.app.core.index.toc.collapse

/**
 * 折叠集合可序列化快照编解码纯规则内核；非法串一律走默认（空集合），不抛异常、不猜半截。
 *
 * 为什么归 core/index：编解码是给定字符串与集合后的纯字符串 / 集合规则，可在纯 JVM 下单测；
 * 本件不碰文件 / 网络 / 时钟，不引用平台包与视觉层包。真正落库 / 读盘归接线层，本件只出
 * 字符串与内存集合之间的双向转换。
 *
 * 〔快照格式冻结〕`toc-collapse:1|3|5`：前缀 + 竖线分隔的非负章序；段内允许空白（trim 后解析）。
 * 〔非法回落〕null / 空白串 / 无前缀旧串 / 任一段不是非负整数 / 出现负数 → 整体回落空集合，
 * 不保留可解析的前缀段，避免把残缺快照当成上次记忆继续生效。
 */
object CollapsePersist {

    /** 快照前缀；旧串无前缀时按裸章序列表兼容解析，任一段非法仍整体回落。 */
    private const val PREFIX: String = "toc-collapse:"

    /** 段分隔符。 */
    private const val SEPARATOR: String = "|"

    /** 集合 → 快照字符串；空集合输出仅前缀的空快照。 */
    fun serialize(set: CollapseSet): String =
        PREFIX + set.toSortedList().joinToString(SEPARATOR)

    /**
     * 快照字符串 → 集合；非法串回落 [CollapseSet.empty]。
     *
     * @param raw 原始快照；null / 空白按无上次记忆处理。
     */
    fun deserialize(raw: String?): CollapseSet {
        if (raw == null || raw.isBlank()) return CollapseSet.empty()
        val body = if (raw.startsWith(PREFIX)) raw.removePrefix(PREFIX) else raw
        if (body.isEmpty()) return CollapseSet.empty()

        val tokens = body.split(SEPARATOR)
        val nos = mutableListOf<Int>()
        for (token in tokens) {
            val trimmed = token.trim()
            val n = trimmed.toIntOrNull() ?: return CollapseSet.empty()
            if (n < 0) return CollapseSet.empty()
            nos += n
        }
        return CollapseSet.of(*nos.toIntArray())
    }
}
