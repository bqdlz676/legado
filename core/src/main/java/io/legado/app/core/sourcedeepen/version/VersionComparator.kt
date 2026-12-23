package io.legado.app.core.sourcedeepen.version

/**
 * 规则版本比较器（纯计算对象，纯 JVM，可纯 JVM 单测）。
 *
 * 为什么归 core：版本串怎么解析、谁新谁旧，是给定两段字符串后的纯规则判定；
 * 不接视图、不读时钟、不打日志、不调随机数，不 import `android.*` / `androidx.*` /
 * `java.io.*` / `java.time.*` / 协程。
 *
 * 〔确定性口径〕
 * - 语义版本：按 `.` 切至多三段，逐段非负整数；缺段补 0（`1` 记 1.0.0）。
 * - 缺失兜底：原始串空白 → [ParseState.MISSING]，按最旧处理；双侧缺失记相等。
 * - 非法兜底：含非数字段、空段或四段以上 → [ParseState.INVALID]，全程不抛异常；
 *   任一侧非法即出 [CompareVerdict.UNCOMPARABLE]，不强行排名。
 * - 比较方向：结论相对左侧标签 a；双侧 OK 时按 major → minor → patch 字典序。
 */
object VersionComparator {

    /** 语义版本最多三段；超出即结构非法，避免把长串静默截断成新版。 */
    private const val MAX_SEGMENTS = 3

    /**
     * 主入口：一对版本标签 → 封闭比较结果。
     *
     * 校验顺序：先拦空白 ruleId（结构性非法），再解析双侧版本串，最后按状态矩阵出结论。
     *
     * @param a 左侧标签，结论相对它表述
     * @param b 右侧标签
     */
    fun compare(a: VersionTag, b: VersionTag): VersionPlan {
        val badIds = collectBlankIds(a.ruleId, b.ruleId)
        if (badIds.isNotEmpty()) {
            return VersionPlan.InvalidParameter(
                reason = "存在空白 ruleId，无法确定性回查，未进入版本比较",
                badIds = badIds,
            )
        }

        val parsedA = parse(a.raw)
        val parsedB = parse(b.raw)
        val traces = buildTraces(a, parsedA, "a") + buildTraces(b, parsedB, "b")
        val verdict = judge(parsedA, parsedB)

        return VersionPlan.Success(
            VersionReport(
                a = a,
                b = b,
                parsedA = parsedA,
                parsedB = parsedB,
                verdict = verdict,
                traces = traces,
            ),
        )
    }

    /**
     * 解析单段版本串；任何坏形态都收口为状态标记，不抛异常。
     *
     * 为什么 toIntOrNull 兜底：段内可能有前导零、加号或乱码，解析失败落 INVALID 而非中断。
     */
    fun parse(raw: String): SemVersion {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            // 空白即缺失：按最旧处理，数值占位 0，状态交给比较矩阵。
            return SemVersion(0, 0, 0, ParseState.MISSING, raw)
        }

        val segments = trimmed.split(".")
        if (segments.size > MAX_SEGMENTS) {
            return SemVersion(0, 0, 0, ParseState.INVALID, raw)
        }
        val numbers = ArrayList<Int>(MAX_SEGMENTS)
        for (segment in segments) {
            val body = segment.trim()
            if (body.isEmpty() || !body.all { it.isDigit() }) {
                // 空段（`1..2`）或非数字段（`1.2.abc`）：非法兜底。
                return SemVersion(0, 0, 0, ParseState.INVALID, raw)
            }
            val value = body.toIntOrNull() ?: return SemVersion(0, 0, 0, ParseState.INVALID, raw)
            numbers.add(value)
        }
        val major = numbers[0]
        val minor = numbers.getOrElse(1) { 0 }
        val patch = numbers.getOrElse(2) { 0 }
        return SemVersion(major, minor, patch, ParseState.OK, raw)
    }

    /** 状态矩阵出结论；任一侧非法即不可比，缺失恒低于可用版本。 */
    private fun judge(a: SemVersion, b: SemVersion): CompareVerdict {
        if (a.state == ParseState.INVALID || b.state == ParseState.INVALID) {
            return CompareVerdict.UNCOMPARABLE
        }
        if (a.state == ParseState.MISSING && b.state == ParseState.MISSING) {
            return CompareVerdict.EQUAL
        }
        if (a.state == ParseState.MISSING) {
            return CompareVerdict.OLDER
        }
        if (b.state == ParseState.MISSING) {
            return CompareVerdict.NEWER
        }
        return when {
            a.major != b.major -> if (a.major > b.major) CompareVerdict.NEWER else CompareVerdict.OLDER
            a.minor != b.minor -> if (a.minor > b.minor) CompareVerdict.NEWER else CompareVerdict.OLDER
            a.patch != b.patch -> if (a.patch > b.patch) CompareVerdict.NEWER else CompareVerdict.OLDER
            else -> CompareVerdict.EQUAL
        }
    }

    /** 非 OK 状态写留痕；双侧正常识别时 traces 为空表。 */
    private fun buildTraces(tag: VersionTag, parsed: SemVersion, side: String): List<VersionTrace> {
        if (parsed.state == ParseState.OK) return emptyList()
        val note = when (parsed.state) {
            ParseState.MISSING -> "版本号缺失，按最旧处理"
            ParseState.INVALID -> "版本串非法，不参与新旧排名"
            ParseState.OK -> ""
        }
        return listOf(VersionTrace(side = side, state = parsed.state, raw = tag.raw, note = note))
    }

    /** 收集空白 ruleId；去重升序，供结构性非法回执回源展示。 */
    private fun collectBlankIds(vararg ids: String): List<String> {
        val bad = LinkedHashSet<String>()
        for (id in ids) {
            if (id.isBlank()) bad.add("<空id>")
        }
        return bad.sorted()
    }
}
