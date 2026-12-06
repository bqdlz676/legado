package io.legado.app.core.search.query

import io.legado.app.core.search.index.Tokenizer

/**
 * 查询语法树（纯数据，零平台依赖）。
 *
 * 〔节点语义〕
 * - [Term]：普通词项，走倒排表 postings 召回；
 * - [Phrase]：精确短语，要求词在正文中连续相邻出现；
 * - [And]：左右两侧结果交集；
 * - [Or]：左右两侧结果并集；
 * - [Not]：对 [inner] 结果取补集（在已入库文档范围内补集，不外扩到全书以外）。
 */
sealed interface Query {

    /** 普通词项；value 已归一化。 */
    data class Term(val value: String) : Query

    /** 精确短语；value 已归一化，要求连续子串命中。 */
    data class Phrase(val value: String) : Query

    /** 交集：同时命中左右两侧。 */
    data class And(val left: Query, val right: Query) : Query

    /** 并集：命中任意一侧。 */
    data class Or(val left: Query, val right: Query) : Query

    /** 补集：命中已入库文档中不属于 [inner] 的文档。 */
    data class Not(val inner: Query) : Query
}

/**
 * 查询解析器：把检索框原始串编译成 [Query] 语法树。
 *
 * 〔语法〕
 * - `"…"`：双引号包裹为精确短语，引号内空白保留为短语的一部分；
 * - 空白：相邻词项之间默认 AND；
 * - `|`：左右两侧 OR；
 * - `-` 前缀：紧随其后的词项取 NOT；
 * - 优先级：OR 低于 AND，NOT 只作用于紧随的一个原子。
 *
 * 〔语法错误退化〕引号未闭合等无法解析的情况，不抛异常：整串归一化后当作单个 [Query.Term]
 * 兜底，保证检索链路永远有结论可出，空白态与异常态都不许冒到上层。
 */
object QueryParser {

    /** 双引号定界符；成对出现才构成短语。 */
    private const val QUOTE: Char = '"'

    /** OR 分隔符。 */
    private const val OR_OP: Char = '|'

    /** NOT 前缀符。 */
    private const val NOT_OP: Char = '-'

    /**
     * 解析原始串；语法错误退化为整串 Term，不抛异常。
     */
    fun parse(raw: String): Query {
        val tokens = scan(raw)
            ?: return Query.Term(Tokenizer.normalize(raw.trim()))

        val andGroups = mutableListOf<MutableList<Atom>>()
        var current = mutableListOf<Atom>()
        for (tok in tokens) {
            when (tok) {
                is Tok.Or -> {
                    andGroups.add(current)
                    current = mutableListOf()
                }
                is Tok.AtomTok -> current.add(tok.atom)
            }
        }
        andGroups.add(current)

        val andQueries = andGroups.map { group ->
            group.map(::atomToQuery)
                .reduceOrNull { left, right -> Query.And(left, right) }
                ?: Query.Term("")
        }
        return andQueries.reduceOrNull { left, right -> Query.Or(left, right) }
            ?: Query.Term("")
    }

    /** 解析后的原子：词面 / 是否短语 / 是否取反。 */
    private data class Atom(val value: String, val isPhrase: Boolean, val negated: Boolean)

    private sealed interface Tok {
        object Or : Tok
        data class AtomTok(val atom: Atom) : Tok
    }

    /** 词法扫描；引号未闭合返回 null（由上层走退化分支）。 */
    private fun scan(raw: String): List<Tok>? {
        val out = mutableListOf<Tok>()
        var i = 0
        val n = raw.length
        val buffer = StringBuilder()
        while (i < n) {
            val ch = raw[i]
            when {
                ch == QUOTE -> {
                    buffer.clear()
                    i++
                    var closed = false
                    while (i < n) {
                        if (raw[i] == QUOTE) {
                            closed = true
                            break
                        }
                        buffer.append(raw[i])
                        i++
                    }
                    if (!closed) return null
                    out += Tok.AtomTok(
                        Atom(Tokenizer.normalize(buffer.toString()), isPhrase = true, negated = false),
                    )
                    i++
                }
                ch == OR_OP -> {
                    out += Tok.Or
                    i++
                }
                ch.isWhitespace() -> i++
                else -> {
                    buffer.clear()
                    while (i < n && !raw[i].isWhitespace() && raw[i] != QUOTE && raw[i] != OR_OP) {
                        buffer.append(raw[i])
                        i++
                    }
                    var text = buffer.toString()
                    var negated = false
                    if (text.startsWith(NOT_OP)) {
                        negated = true
                        text = text.substring(1)
                    }
                    text = Tokenizer.normalize(text)
                    out += Tok.AtomTok(Atom(text, isPhrase = false, negated = negated))
                }
            }
        }
        return out
    }

    /** 原子转语法树节点；取反包一层 [Query.Not]。 */
    private fun atomToQuery(atom: Atom): Query {
        val base: Query = if (atom.isPhrase) Query.Phrase(atom.value) else Query.Term(atom.value)
        return if (atom.negated) Query.Not(base) else base
    }
}
