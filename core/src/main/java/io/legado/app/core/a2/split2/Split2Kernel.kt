package io.legado.app.core.a2.split2

/**
 * 分卷拆分内核：按标题正则与长度阈值切分，保序、叠词消解、切点回退。
 *
 * 纯函数口径：入参为不可变段落表，出参为只读回执；无 IO、无线程、无可变全局。
 * 本层只切段落，不读文件、不画版心、不回写目录。
 *
 * 〔流程〕
 * 1. 归一：空白段剔出进 [Split2Outcome.rejected]，其余 trim 后保序入趟。
 * 2. 贪心建卷：命中标题正则的段开新卷；未命中挂当前卷。
 * 3. 长度钳制：单卷累计超 [maxChars] 时，回退到卷内最后一个达标段落边界另起；
 *    首段即超长则整段保留不腰斩，整卷标 [CutBasis2.CLAMPED]。
 * 4. 叠词消解：相邻卷裁掉后卷开头与前卷结尾重复的段（保首）。
 */
object Split2Kernel {

    /** 默认单卷字数上限；真实正文一卷约数千字，取 4000 作为兜底档位。 */
    const val DEFAULT_MAX_CHARS: Int = 4000

    /** 一趟建卷草稿（内核内部使用，不出包）。 */
    private class Draft(
        val title: String,
        val paras: MutableList<String>,
        var basis: CutBasis2,
    )

    /**
     * 执行分卷。
     *
     * @param paragraphs 原段落序列（保序）
     * @param titleRegex 标题正则；null 或空模式判 [CutBasis2.INVALID]
     * @param maxChars 单卷字数上限；<=0 判 [CutBasis2.INVALID]
     */
    fun split(
        paragraphs: List<String>,
        titleRegex: Regex?,
        maxChars: Int = DEFAULT_MAX_CHARS,
    ): Split2Outcome {
        if (paragraphs.isEmpty()) {
            return Split2Outcome(emptyList(), emptyList(), 0, CutBasis2.INVALID)
        }
        if (titleRegex == null || titleRegex.pattern.isEmpty() || maxChars <= 0) {
            return Split2Outcome(emptyList(), paragraphs.toList(), 0, CutBasis2.INVALID)
        }

        val kept = ArrayList<String>()
        val rejected = ArrayList<String>()
        paragraphs.forEach { p ->
            if (p.trim().isEmpty()) rejected.add(p) else kept.add(p.trim())
        }
        if (kept.isEmpty()) {
            return Split2Outcome(emptyList(), rejected, 0, CutBasis2.INVALID)
        }

        val drafts = ArrayList<Draft>()
        var current: Draft? = null
        var clampedAny = false

        for (p in kept) {
            val isTitle = titleRegex.matches(p)
            if (isTitle) {
                if (current != null) drafts.add(current)
                current = Draft(title = p, paras = ArrayList(), basis = CutBasis2.ASSUMED)
                current.paras.add(p)
            } else {
                if (current == null) {
                    current = Draft(title = "", paras = ArrayList(), basis = CutBasis2.ASSUMED)
                }
                current.paras.add(p)
            }

            val cur = current!!
            val total = cur.paras.sumOf { Cut2.charCount(it) }
            if (total > maxChars) {
                val boundary = Cut2.lastBoundaryUnder(cur.paras, maxChars)
                if (boundary >= 1) {
                    val head = cur.paras.subList(0, boundary + 1).toList()
                    val tail = cur.paras.subList(boundary + 1, cur.paras.size).toList()
                    cur.paras.clear()
                    cur.paras.addAll(head)
                    drafts.add(cur)
                    val tailTitle = tail.firstOrNull()?.takeIf { titleRegex.matches(it) } ?: ""
                    current = Draft(title = tailTitle, paras = ArrayList(tail), basis = CutBasis2.CLAMPED)
                    clampedAny = true
                } else {
                    // 首段即超长：不腰斩段落，整段保留并标 CLAMPED。
                    cur.basis = CutBasis2.CLAMPED
                    clampedAny = true
                }
            }
        }
        if (current != null) drafts.add(current)

        val volumes = ArrayList<Volume2>()
        var trimmed = 0
        var prev: List<String>? = null
        var volumeIndex = 0
        drafts.forEach { d ->
            var paras = d.paras.toList()
            if (prev != null) {
                val (_, next, k) = Cut2.resolveOverlap(prev!!, paras)
                trimmed += k
                paras = next
            }
            if (paras.isEmpty()) return@forEach
            val title = d.title.ifEmpty { paras.firstOrNull().orEmpty() }
            volumes.add(
                Volume2(
                    index = volumeIndex,
                    title = title,
                    paragraphs = paras,
                    charCount = paras.sumOf { Cut2.charCount(it) },
                    basis = d.basis,
                ),
            )
            volumeIndex++
            prev = paras
        }

        val basis = when {
            volumes.isEmpty() -> CutBasis2.INVALID
            clampedAny || volumes.any { it.basis == CutBasis2.CLAMPED } -> CutBasis2.CLAMPED
            else -> CutBasis2.ASSUMED
        }
        return Split2Outcome(volumes, rejected, trimmed, basis)
    }
}
