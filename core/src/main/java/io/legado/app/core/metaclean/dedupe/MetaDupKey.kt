package io.legado.app.core.metaclean.dedupe

/**
 * 同名消歧稳定键：标题 + 作者归一化后拼成可复现的 key。
 * 归一化只去标点与空白并转小写，不做同义词展开，保证同一本书在不同来源下产出同一 key。
 */
object MetaDupKey {

    // 半角标点区段 + 常见中文标点；比对前剔除，避免“三、体”与“三体”被判为两本。
    private fun isPunct(c: Char): Boolean = when {
        c.code in 0x21..0x2F -> true
        c.code in 0x3A..0x40 -> true
        c.code in 0x5B..0x60 -> true
        c.code in 0x7B..0x7E -> true
        c in "，。！？、；：“”‘’（）《》【】…—·" -> true
        else -> false
    }

    // 标题/作者统一小写并去掉空白与标点；空白与标点位置不影响最终 key。
    private fun norm(s: String): String =
        s.lowercase().filter { !it.isWhitespace() && !isPunct(it) }

    /** 稳定 key：归一化标题 + 分隔符 + 归一化作者；两侧任一为空时仍保留空段，保证结构稳定。 */
    fun of(title: String, author: String): String = "${norm(title)}|${norm(author)}"
}
