package io.legado.app.core.a2.selmatch2

/**
 * 简易选择器匹配内核（纯计算）。
 *
 * 职责边界：只吃选择器字符串与只读节点树，不读文件、不接 IO、不持线程与全局可变状态。
 * 覆盖：标签 / 类 / ID 复合段、后代组合（空白分隔）、特异性三元组计数与比较、
 * 不匹配原因标注。属性选择器、伪类、兄弟 / 相邻组合器归上层扩展，本件不解析。
 */
object SelMatch2 {

    /**
     * 解析选择器为复合段列表；空白即后代组合。空串返回空列表。
     */
    fun parseSelector(selector: String): List<SelCompound2> {
        if (selector.isBlank()) return emptyList()
        return splitWhitespace(selector).map { parseCompound(it) }
    }

    /**
     * 在给定节点上匹配选择器，返回命中与否、特异性与不匹配原因。
     */
    fun match(selector: String, node: SelNode2): SelMatchResult2 {
        val parts = parseSelector(selector)
        if (parts.isEmpty()) {
            return SelMatchResult2(
                matched = false,
                specificity = SelSpecTriple2.ZERO,
                parts = emptyList(),
                reason = SelReason2.SELECTOR_EMPTY,
                mark = SelMark2.INVALID,
            )
        }
        if (parts.any { it.mark == SelMark2.INVALID }) {
            return SelMatchResult2(
                matched = false,
                specificity = specificity(parts),
                parts = parts,
                reason = SelReason2.COMPOUND_INVALID,
                mark = SelMark2.INVALID,
            )
        }

        var reason = SelReason2.NONE
        var current: SelNode2? = node
        var partIndex = parts.lastIndex
        while (partIndex >= 0) {
            val compound = parts[partIndex]
            if (current == null) {
                reason = SelReason2.NO_ANCESTOR_MATCH
                break
            }
            val miss = mismatchReason(compound, current)
            if (miss == null) {
                partIndex--
                current = current.parent
            } else {
                reason = miss
                current = current.parent
            }
        }

        val matched = partIndex < 0
        val mark = when {
            !matched -> SelMark2.INVALID
            parts.any { it.mark == SelMark2.ASSUMED } -> SelMark2.ASSUMED
            else -> SelMark2.PLAIN
        }
        return SelMatchResult2(
            matched = matched,
            specificity = specificity(parts),
            parts = parts,
            reason = if (matched) SelReason2.NONE else reason,
            mark = mark,
        )
    }

    /** 汇总各复合段特异性：每个 ID 计 1、每个类计 1、每个标签计 1。 */
    fun specificity(parts: List<SelCompound2>): SelSpecTriple2 {
        var acc = SelSpecTriple2.ZERO
        for (p in parts) {
            acc = SelSpecTriple2.add(
                acc,
                SelSpecTriple2(
                    id = if (p.id != null) 1 else 0,
                    cls = p.classes.size,
                    tag = if (p.tag != null) 1 else 0,
                ),
            )
        }
        return acc
    }

    /** 复合段对单节点的命中校验；返回首个不匹配原因，命中返回 null。 */
    private fun mismatchReason(compound: SelCompound2, node: SelNode2): SelReason2? {
        compound.tag?.let { tag ->
            if (!tag.equals(node.tag, ignoreCase = true)) return SelReason2.NO_TAG_MATCH
        }
        compound.id?.let { id ->
            if (id != node.id) return SelReason2.NO_ID_MATCH
        }
        for (cls in compound.classes) {
            if (!node.classes.contains(cls)) return SelReason2.NO_CLASS_MATCH
        }
        return null
    }

    private fun parseCompound(raw: String): SelCompound2 {
        val lower = raw.lowercase()
        var i = 0
        var tag: String? = null
        val classes = mutableListOf<String>()
        var id: String? = null
        var invalid = false

        val tagEnd = readName(lower, 0)
        if (tagEnd > 0) {
            tag = lower.substring(0, tagEnd)
            i = tagEnd
        }

        while (i < lower.length) {
            val ch = lower[i]
            when (ch) {
                '.' -> {
                    val j = readName(lower, i + 1)
                    if (j == i + 1) { invalid = true; break }
                    classes.add(lower.substring(i + 1, j))
                    i = j
                }
                '#' -> {
                    val j = readName(lower, i + 1)
                    if (j == i + 1) { invalid = true; break }
                    id = lower.substring(i + 1, j)
                    i = j
                }
                else -> { invalid = true; break }
            }
        }

        val empty = tag == null && id == null && classes.isEmpty()
        val mark = if (invalid || empty) SelMark2.INVALID else SelMark2.PLAIN
        return SelCompound2(
            tag = tag,
            id = id,
            classes = classes.toList(),
            raw = raw,
            mark = mark,
        )
    }

    /** 读取标签 / 类名 / ID 名：字母、数字、连字符、下划线。 */
    private fun readName(text: String, from: Int): Int {
        var i = from
        while (i < text.length) {
            val ch = text[i]
            val ok = ch.isLetterOrDigit() || ch == '-' || ch == '_'
            if (!ok) break
            i++
        }
        return i
    }

    /** 按空白切分选择器，压缩连续空白；不使用正则。 */
    private fun splitWhitespace(text: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        for (ch in text) {
            if (ch.isWhitespace()) {
                if (current.isNotEmpty()) {
                    out.add(current.toString())
                    current.clear()
                }
            } else {
                current.append(ch)
            }
        }
        if (current.isNotEmpty()) out.add(current.toString())
        return out
    }
}
