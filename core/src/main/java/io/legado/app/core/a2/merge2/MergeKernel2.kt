package io.legado.app.core.a2.merge2

/**
 * 文本合并内核：行级三方合并、冲突区间标注、相邻重叠去重、结果可复现。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局。
 * 对齐口径：按行号逐位对齐，行表偏短的一侧缺行补位；本层不做字符级 diff、不渲染版面。
 */
object MergeKernel2 {

    /** 对齐位两侧同时改动且不一致的成因。 */
    private const val REASON_DIVERGED: String = "两侧同时改动且不一致"

    /** 单侧缺失下两侧内容不一致的成因。 */
    private const val REASON_PADDED_DIVERGED: String = "单侧缺失下两侧内容不一致"

    /**
     * 单行变更分类（相对 base）。
     */
    fun classify(base: String, ours: String, theirs: String): Merge2Change2 = when {
        ours == base && theirs == base -> Merge2Change2.UNCHANGED
        ours == base -> Merge2Change2.THEIRS_ONLY
        theirs == base -> Merge2Change2.OURS_ONLY
        ours == theirs -> Merge2Change2.BOTH_AGREE
        else -> Merge2Change2.CONFLICT
    }

    /**
     * 相邻重复行去重：保留首次出现，剔除紧随的完全相同行。
     * 空序列返空序列，剔除 0。
     */
    fun dedupeConsecutive(lines: List<String>): Merge2Dedup2 {
        if (lines.isEmpty()) return Merge2Dedup2(emptyList(), 0)
        val out = mutableListOf(lines.first())
        var removed = 0
        for (line in lines.drop(1)) {
            if (line == out.last()) {
                removed++
            } else {
                out.add(line)
            }
        }
        return Merge2Dedup2(out, removed)
    }

    /**
     * 三方合并：base / ours / theirs 按行号对齐。
     *
     * - 未改动取 base；单侧改动取改动侧；两侧合意取共同文本；两侧不一致落冲突区间。
     * - 任一侧该行缺失记补位：存在侧内容优先（ours → theirs → base），两侧都有且不一致落冲突。
     * - 合并链路末尾做相邻重叠去重；同一组输入两次产出逐行一致（可复现）。
     *
     * 整份标记优先级：INVALID（有冲突）> CLAMPED（有补位）> ASSUMED（合意或去重）> PLAIN。
     */
    fun merge(base: List<String>, ours: List<String>, theirs: List<String>): Merge2Result2 {
        if (base.isEmpty() && ours.isEmpty() && theirs.isEmpty()) {
            return Merge2Result2(emptyList(), emptyList(), 0, 0, Merge2Probe2.INVALID)
        }

        val width = maxOf(base.size, ours.size, theirs.size)
        val raw = mutableListOf<String>()
        val conflicts = mutableListOf<Merge2Conflict2>()
        var padded = 0
        var agreed = 0

        for (i in 0 until width) {
            val b = base.getOrNull(i)
            val o = ours.getOrNull(i)
            val t = theirs.getOrNull(i)

            if (b == null || o == null || t == null) {
                padded++
                if (o != null && t != null && o != t) {
                    conflicts.add(Merge2Conflict2(i, i, o, t, REASON_PADDED_DIVERGED))
                    raw.add(o)
                    raw.add(t)
                } else {
                    raw.add(listOfNotNull(o, t, b).first())
                }
                continue
            }

            when (classify(b, o, t)) {
                Merge2Change2.UNCHANGED -> raw.add(b)
                Merge2Change2.OURS_ONLY -> raw.add(o)
                Merge2Change2.THEIRS_ONLY -> raw.add(t)
                Merge2Change2.BOTH_AGREE -> {
                    agreed++
                    raw.add(o)
                }
                Merge2Change2.CONFLICT -> {
                    conflicts.add(Merge2Conflict2(i, i, o, t, REASON_DIVERGED))
                    raw.add(o)
                    raw.add(t)
                }
            }
        }

        val dedup = dedupeConsecutive(raw)
        val mark = when {
            conflicts.isNotEmpty() -> Merge2Probe2.INVALID
            padded > 0 -> Merge2Probe2.CLAMPED
            agreed > 0 || dedup.removed > 0 -> Merge2Probe2.ASSUMED
            else -> Merge2Probe2.PLAIN
        }
        return Merge2Result2(dedup.lines, conflicts, dedup.removed, padded, mark)
    }
}
