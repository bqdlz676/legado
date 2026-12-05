package io.legado.app.core.a2.xmlfrag2

/**
 * 轻量 XML 片段解析内核（纯计算）。
 *
 * 职责边界：只吃 [String]，不读文件、不接 IO、不持线程；覆盖标签栈平衡、
 * 属性抽取、实体展开、自闭合识别与非法嵌套标注。完整 DTD / 命名空间校验
 * 归上层，本件只做片段级平衡与合法性标注。
 */
object XmlFragParser2 {

    /**
     * 解析一段 XML 片段。
     *
     * @param fragment 原始片段（可混排开闭标签、自闭合标签、注释、处理指令与文本）
     * @return 片段回执；栈失配 / 未闭合 / 非法标签名记 INVALID，引号未闭合记 CLAMPED
     */
    fun parse(fragment: String): XmlFragFragment2 {
        if (fragment.isBlank()) {
            return XmlFragFragment2(
                tags = emptyList(),
                textSegments = emptyList(),
                balanced = false,
                unclosed = emptyList(),
                illegalNesting = emptyList(),
                mark = XmlFrag2Mark2.INVALID,
            )
        }

        val tags = mutableListOf<XmlFragTag2>()
        val segments = mutableListOf<String>()
        val stack = mutableListOf<String>()
        val illegalNesting = mutableListOf<String>()
        val text = StringBuilder()
        var assumed = false
        var clamped = false
        var invalid = false
        var i = 0

        fun flushText() {
            if (text.isNotEmpty()) {
                val (expanded, mark) = Entity2.expand(text.toString())
                if (mark == XmlFrag2Mark2.ASSUMED) assumed = true
                segments.add(expanded)
                text.clear()
            }
        }

        while (i < fragment.length) {
            val ch = fragment[i]
            if (ch == '<') {
                flushText()
                when {
                    i + 1 < fragment.length && fragment[i + 1] == '!' -> {
                        // 注释 `<!-- -->` 或声明：整体跳过，不进回执。
                        if (fragment.startsWith("!--", i)) {
                            val end = fragment.indexOf("-->", i + 4)
                            i = if (end == -1) fragment.length else end + 3
                        } else {
                            val end = fragment.indexOf('>', i + 2)
                            i = if (end == -1) fragment.length else end + 1
                        }
                    }
                    i + 1 < fragment.length && fragment[i + 1] == '?' -> {
                        // 处理指令 `<? ... ?>`：整体跳过。
                        val end = fragment.indexOf("?>", i + 2)
                        i = if (end == -1) fragment.length else end + 2
                    }
                    i + 1 < fragment.length && fragment[i + 1] == '/' -> {
                        // 闭合标签：与栈顶对账，失配记非法嵌套。
                        val nameStart = i + 2
                        var j = nameStart
                        while (j < fragment.length && fragment[j] != '>' && !fragment[j].isWhitespace()) j++
                        val name = fragment.substring(nameStart, j)
                        val mark = closeTag(name, stack, illegalNesting)
                        if (mark == XmlFrag2Mark2.INVALID) invalid = true
                        tags.add(
                            XmlFragTag2(
                                name = name,
                                attrs = emptyList(),
                                selfClosed = false,
                                index = tags.size,
                                mark = mark,
                            ),
                        )
                        val end = fragment.indexOf('>', j)
                        i = if (end == -1) fragment.length else end + 1
                    }
                    else -> {
                        val bodyStart = i + 1
                        var j = bodyStart
                        while (j < fragment.length && fragment[j] != '>') j++
                        val body = fragment.substring(bodyStart, j)
                        val selfClosed = body.endsWith("/")
                        val rawBody = if (selfClosed) body.substring(0, body.length - 1) else body
                        val attrList = splitAttrs(rawBody)
                        val name = readTagName(rawBody)
                        val nameValid = isValidName(name)
                        val attrMarks = attrList.map { it.mark }
                        val tagMark = when {
                            !nameValid -> XmlFrag2Mark2.INVALID
                            attrMarks.any { it == XmlFrag2Mark2.INVALID } -> XmlFrag2Mark2.INVALID
                            attrMarks.any { it == XmlFrag2Mark2.CLAMPED } -> XmlFrag2Mark2.CLAMPED
                            attrMarks.any { it == XmlFrag2Mark2.ASSUMED } -> XmlFrag2Mark2.ASSUMED
                            else -> XmlFrag2Mark2.PLAIN
                        }
                        if (tagMark == XmlFrag2Mark2.INVALID) invalid = true
                        if (attrMarks.any { it == XmlFrag2Mark2.CLAMPED }) clamped = true
                        if (attrMarks.any { it == XmlFrag2Mark2.ASSUMED }) assumed = true
                        tags.add(
                            XmlFragTag2(
                                name = name,
                                attrs = attrList,
                                selfClosed = selfClosed,
                                index = tags.size,
                                mark = tagMark,
                            ),
                        )
                        if (nameValid && !selfClosed) stack.add(name)
                        i = if (j == fragment.length) fragment.length else j + 1
                    }
                }
            } else {
                text.append(ch)
                i++
            }
        }
        flushText()

        val unclosed = stack.toList()
        val balanced = unclosed.isEmpty() && illegalNesting.isEmpty()
        if (unclosed.isNotEmpty() || illegalNesting.isNotEmpty()) invalid = true
        val mark = when {
            invalid -> XmlFrag2Mark2.INVALID
            clamped -> XmlFrag2Mark2.CLAMPED
            assumed -> XmlFrag2Mark2.ASSUMED
            else -> XmlFrag2Mark2.PLAIN
        }
        return XmlFragFragment2(
            tags = tags,
            textSegments = segments,
            balanced = balanced,
            unclosed = unclosed,
            illegalNesting = illegalNesting.toList(),
            mark = mark,
        )
    }

    /** 闭合标签对账：栈顶命中弹出；夹层失配弹出至该标签；栈外 stray 闭合记留痕。 */
    private fun closeTag(
        name: String,
        stack: MutableList<String>,
        illegalNesting: MutableList<String>,
    ): XmlFrag2Mark2 {
        if (stack.isNotEmpty() && stack.last() == name) {
            stack.removeAt(stack.lastIndex)
            return XmlFrag2Mark2.PLAIN
        }
        if (name in stack) {
            illegalNesting.add("open:${stack.last()} close:$name")
            while (stack.isNotEmpty() && stack.last() != name) stack.removeAt(stack.lastIndex)
            if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
            return XmlFrag2Mark2.INVALID
        }
        illegalNesting.add("open:~ close:$name")
        return XmlFrag2Mark2.INVALID
    }

    /** 取开标签名：跳过前导空白，读到空白或 `=` 为止。 */
    private fun readTagName(body: String): String {
        var i = 0
        while (i < body.length && body[i].isWhitespace()) i++
        val start = i
        while (i < body.length && !body[i].isWhitespace() && body[i] != '=') i++
        return body.substring(start, i)
    }

    /** 标签名合法性：首字符字母或下划线，其余字母 / 数字 / `_` / `-` / `:`。 */
    private fun isValidName(name: String): Boolean {
        if (name.isEmpty()) return false
        val first = name[0]
        if (!(first.isLetter() || first == '_')) return false
        return name.all { it.isLetterOrDigit() || it == '_' || it == '-' || it == ':' }
    }

    /** 属性切分：空白分隔；值可成对引号包裹；未闭合引号夹回标签尾。 */
    private fun splitAttrs(body: String): List<XmlFragAttr2> {
        val list = mutableListOf<XmlFragAttr2>()
        var i = 0
        while (i < body.length) {
            while (i < body.length && body[i].isWhitespace()) i++
            if (i >= body.length) break
            val keyStart = i
            while (
                i < body.length && !body[i].isWhitespace() && body[i] != '=' &&
                body[i] != '"' && body[i] != '\''
            ) i++
            val key = body.substring(keyStart, i)
            while (i < body.length && body[i].isWhitespace()) i++
            if (i < body.length && body[i] == '=') {
                i++
                while (i < body.length && body[i].isWhitespace()) i++
                val quote = if (i < body.length && (body[i] == '"' || body[i] == '\'')) body[i] else '\u0000'
                var valueRaw: String
                var quoted = false
                var clamp = false
                if (quote != '\u0000') {
                    quoted = true
                    i++
                    val vStart = i
                    while (i < body.length && body[i] != quote) i++
                    clamp = i >= body.length
                    valueRaw = body.substring(vStart, i)
                    if (!clamp) i++ // 跳过收尾引号
                } else {
                    val vStart = i
                    while (i < body.length && !body[i].isWhitespace()) i++
                    valueRaw = body.substring(vStart, i)
                }
                val (value, entMark) = Entity2.expand(valueRaw)
                val mark = when {
                    key.isEmpty() -> XmlFrag2Mark2.INVALID
                    clamp -> XmlFrag2Mark2.CLAMPED
                    entMark == XmlFrag2Mark2.ASSUMED -> XmlFrag2Mark2.ASSUMED
                    else -> XmlFrag2Mark2.PLAIN
                }
                list.add(XmlFragAttr2(name = key, value = value, quoted = quoted, mark = mark))
            } else {
                // 布尔属性：无 `=`，值为空串。
                val mark = if (key.isEmpty()) XmlFrag2Mark2.INVALID else XmlFrag2Mark2.PLAIN
                list.add(XmlFragAttr2(name = key, value = "", quoted = false, mark = mark))
            }
        }
        return list
    }
}
