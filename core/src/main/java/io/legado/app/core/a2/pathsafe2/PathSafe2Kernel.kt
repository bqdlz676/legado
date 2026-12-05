package io.legado.app.core.a2.pathsafe2

/**
 * 路径安全内核：`..` 逃逸检测、绝对路径剥离、保留名与尾随点空格清理、最长路径夹取、非法标注。
 *
 * 纯算口径：可变状态全部封闭在单次调用栈内，不读时钟、不联网、不做 IO、不持线程、
 * 无可变全局；同一入参两次调用结果逐字段一致。全程字符与段迭代实现，不用正则，
 * 不引用 java.io.File，不碰 app/ui 与 core/text、core/render。
 *
 * 口径边界：
 * - 分隔符统一：反斜杠 `\` 归一成 `/`；空段与 `.` 段直接跳过。
 * - 逃逸判定：栈空时再遇 `..` 即越界逃逸，整趟判 INVALID，回执空串。
 * - 绝对剥离：前导 `/` 与盘符前缀（`X:`）剥掉，不留根锚点。
 * - 夹取口径：先压段数上限，再压总字符上限；任一触发即标 CLAMPED。
 */
object PathSafe2 {

    /** 段数上限兜底：入参 ≤0 时按此值钳制。 */
    private const val DEFAULT_MAX_SEGMENTS = 16

    /** 总字符上限兜底：入参 ≤0 时按此值钳制。 */
    private const val DEFAULT_MAX_TOTAL_CHARS = 256

    /** 段清洗中间件：清洗后段名、是否保留名、剥掉的尾部填充字符数。 */
    private data class Cleaned(val name: String, val reserved: Boolean, val trailingTrimmed: Int)

    /**
     * 归一一条原始路径串。
     *
     * @param raw 原始相对 / 绝对路径串
     * @param maxSegments 段数上限；≤0 按 16 兜底
     * @param maxTotalChars 归一后总字符上限；≤0 按 256 兜底
     */
    fun normalize(
        raw: String,
        maxSegments: Int = DEFAULT_MAX_SEGMENTS,
        maxTotalChars: Int = DEFAULT_MAX_TOTAL_CHARS,
    ): PathSafeOutcome {
        if (raw.isBlank()) {
            return PathSafeOutcome(".", emptyList(), false, false, 0, 0, PathSafeMark2.ASSUMED)
        }

        val parts = raw.replace('\\', '/').split('/')
        val stack = ArrayDeque<String>()
        var absoluteStripped = parts.firstOrNull()?.isEmpty() == true
        var reservedCleaned = 0
        var trailingTrimmed = 0

        parts.forEachIndexed { index, part ->
            if (part.isEmpty()) return@forEachIndexed
            // 盘符前缀：单字符 + 冒号，如 C:、d:；视为绝对锚点一并剥掉。
            if (index == 0 && isDrivePrefix(part)) {
                absoluteStripped = true
                return@forEachIndexed
            }
            if (part == ".") return@forEachIndexed
            if (part == "..") {
                // 栈空再遇父目录即越界逃逸：整趟非法，不留半截路径。
                if (stack.isEmpty()) {
                    return PathSafeOutcome(
                        normalized = "",
                        segments = emptyList(),
                        escaped = true,
                        absoluteStripped = absoluteStripped,
                        reservedCleaned = reservedCleaned,
                        trailingTrimmed = trailingTrimmed,
                        mark = PathSafeMark2.INVALID,
                    )
                }
                stack.removeLast()
                return@forEachIndexed
            }
            val cleaned = cleanSegment(part)
            if (cleaned.name.isEmpty()) return@forEachIndexed
            if (cleaned.reserved) reservedCleaned++
            trailingTrimmed += cleaned.trailingTrimmed
            stack.addLast(cleaned.name)
        }

        val limitSeg = if (maxSegments > 0) maxSegments else DEFAULT_MAX_SEGMENTS
        val limitChars = if (maxTotalChars > 0) maxTotalChars else DEFAULT_MAX_TOTAL_CHARS

        var clamped = false
        val segList = stack.toList()
        val kept = if (segList.size > limitSeg) {
            clamped = true
            segList.subList(0, limitSeg)
        } else {
            segList
        }

        var joined = kept.joinToString("/")
        if (joined.length > limitChars) {
            clamped = true
            joined = joined.substring(0, limitChars).trimEnd(' ', '/', '_')
        }

        val mark = if (clamped) PathSafeMark2.CLAMPED else PathSafeMark2.PLAIN
        return PathSafeOutcome(
            normalized = joined,
            segments = kept,
            escaped = false,
            absoluteStripped = absoluteStripped,
            reservedCleaned = reservedCleaned,
            trailingTrimmed = trailingTrimmed,
            mark = mark,
        )
    }

    /** 是否盘符前缀：长度 2、第二字符为冒号、首字符为字母。 */
    private fun isDrivePrefix(part: String): Boolean =
        part.length == 2 && part[1] == ':' && part[0].isLetter()

    /** 段清洗：去首尾空白、剥尾部点与空格、保留名加下划线前缀、控制字符替换为下划线。 */
    private fun cleanSegment(part: String): Cleaned {
        var seg = part.trim()
        var trimmed = 0
        while (seg.isNotEmpty() && (seg.last() == '.' || seg.last() == ' ')) {
            seg = seg.substring(0, seg.length - 1)
            trimmed++
        }
        seg = seg.trim()
        val reserved = PathSafeReserved2.isReserved(seg)
        val prefixed = if (reserved) "_$seg" else seg
        val sb = StringBuilder(prefixed.length)
        for (ch in prefixed) {
            if (ch.code < 32) sb.append('_') else sb.append(ch)
        }
        return Cleaned(sb.toString(), reserved, trimmed)
    }
}
