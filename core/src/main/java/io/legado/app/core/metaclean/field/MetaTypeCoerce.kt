package io.legado.app.core.metaclean.field

/**
 * 类型强转与标签拆分。
 * 所有转换都带 fallback：解析失败不抛异常，由调用方用默认值兜底，避免坏数据中断整条清洗链。
 */
object MetaTypeCoerce {

    // 先 trim 再解析；空白/非法数字直接走 fallback，不抛出。
    fun toIntOr(raw: String, fallback: Int): Int = raw.trim().toIntOrNull() ?: fallback

    // 长整型同理；卷数、字数等可能超 Int 范围，单独提供 Long 版本。
    fun toLongOr(raw: String, fallback: Long): Long = raw.trim().toLongOrNull() ?: fallback

    // 分隔符兼容中英文逗号与分号；拆分后逐项 trim 并丢空项，防止出现空白标签。
    fun splitTags(raw: String): List<String> =
        raw.split(',', '，', ';', '；')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
}
