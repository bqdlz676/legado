package io.legado.app.core.imports.path

/**
 * 路径归一器（纯字符串，不访问文件系统）。
 *
 * 为什么不读 FS：导入前置校验阶段文件未必可达，归一必须可离线复算；本件只做字符串变换。
 *
 * 口径：反斜杠→正斜杠；折叠多余分隔；裁末尾分隔；去 `./` 段；非法字符兜底替换；
 * 扩展名小写；超长截断留痕。`..` 段保留原样——无 FS 上下文不可解析上级，强行消歧会改错路径。
 */
object PathNormalizer {

    /**
     * 归一一条路径串。
     *
     * @param raw 原始路径，可空；空白走拒绝分支。
     * @param nowMs 时间戳入参：本件不读系统时钟，留痕时刻由上层携带。
     * @param maxLength 总长上限，默认 [PathRules.MAX_PATH_LENGTH]。
     */
    fun normalize(raw: String?, nowMs: Long, maxLength: Int = PathRules.MAX_PATH_LENGTH): PathResult {
        // 边界一：空输入直接拒绝，不猜路径；时间戳由入参携带。
        if (raw.isNullOrBlank()) {
            return PathResult.Invalid(raw, "输入路径为空或空白，无法归一", nowMs)
        }

        val notes = mutableListOf<PathNote>()

        // 步骤一：分隔符统一；原始串含反斜杠才留痕，避免无改写也记账。
        var path = PathRules.toSlash(raw)
        if (raw.contains('\\')) notes += PathNote.BackslashConverted

        // 步骤二：折叠连续分隔；折叠前后比较，仅发生过折叠才留痕。
        val collapsed = PathRules.collapseSeparators(path)
        if (collapsed != path) notes += PathNote.SeparatorCollapsed
        path = collapsed

        // 步骤三：裁末尾分隔符（根路径无段名，不影响语义）。
        if (path.endsWith('/')) {
            path = path.trimEnd('/')
            notes += PathNote.TrailingSeparatorTrimmed
        }

        // 步骤四：分段清洗；丢 `.` 段，保留 `..` 段（见类注释口径：不可解析上级）。
        val segments = path.split('/').filter { it.isNotEmpty() }
        val kept = mutableListOf<String>()
        var dotRemoved = false
        for (seg in segments) {
            if (seg == ".") {
                dotRemoved = true
                continue
            }
            val (clean, replaced) = PathRules.sanitizeSegment(seg)
            if (replaced) notes += PathNote.IllegalCharReplaced
            kept += clean
        }
        if (dotRemoved) notes += PathNote.DotSegmentRemoved

        // 步骤五：末段拆扩展名并小写；原扩展名含大写才记 ExtLowercased。
        val last = kept.lastOrNull().orEmpty()
        val rawExt = last.substringAfterLast('.', "")
        val (base, ext) = PathRules.splitExtension(last)
        if (rawExt.isNotEmpty() && rawExt.lowercase() != rawExt) notes += PathNote.ExtLowercased
        if (kept.isNotEmpty()) kept[kept.lastIndex] = "$base.$ext".removeSuffix(".")

        // 步骤六：重组与超长截断；截断优先保扩展名，从主名尾部削。
        var clean = kept.joinToString("/")
        if (clean.length > maxLength) {
            clean = truncateKeepingExt(clean, ext, maxLength)
            notes += PathNote.Truncated
        }

        return PathResult.Normalized(clean = clean, ext = ext, notes = notes.toList(), nowMs = nowMs)
    }

    /** 截断到 maxLength：有扩展名时保留 `.ext`，主名按余量削短；无扩展名直接截。 */
    private fun truncateKeepingExt(path: String, ext: String, maxLength: Int): String {
        if (ext.isEmpty()) return path.substring(0, maxLength)
        val suffix = ".$ext"
        // 余量不足容纳后缀时退化为纯截断：宁可短，不产出非法尾缀。
        if (maxLength <= suffix.length) return path.substring(0, maxLength)
        val body = path.substringBeforeLast(suffix, path)
        val keptBody = body.substring(0, maxLength - suffix.length)
        return "$keptBody$suffix"
    }
}
