package io.legado.app.core.glossary.term

/**
 * 别名链接：把口语/异体写法归一到主词条写法。
 * 适用条件：别名表 key 为已归一化词；未命中不抛异常，回归一化原词，保证流程可继续。
 */
object TermAliasLink {

    fun resolve(raw: String, aliases: Map<String, String>): String {
        // 先归一化再查表，容忍别名输入带全角、大小写或零宽字符。
        val normalized = TermNormalizer.normalize(raw)
        return aliases[normalized] ?: normalized
    }
}
