package io.legado.app.core.text.layout.xrefit

/**
 * 连线状态：唯一命中 / 多目标歧义 / 无目标悬空。
 *
 * [MISSING] 仍返占位结果，原样带 marker 供上层提示，不许静默把注号丢掉。
 */
enum class ResolveStatus { HIT, AMBIGUOUS, MISSING }

/**
 * 一条注号的连线结果。
 *
 * @property mark 原始注号（含原样 marker，悬空时回显靠它）。
 * @property status 命中 / 歧义 / 悬空。
 * @property target 选中的目标；[ResolveStatus.MISSING] 时为 null。
 * @property candidates 同 id 全部命中目标；歧义时留痕供上层复核，唯一命中为一条，悬空为空。
 * @property duplicate 同一注号身份在本轮输入里出现多次；首次出现不标，其后重复条目标 true。
 */
data class ResolveResult(
    val mark: NoteMark,
    val status: ResolveStatus,
    val target: Target?,
    val candidates: List<Target>,
    val duplicate: Boolean,
)

/**
 * 注号 ↔ 目标逐条解析：按 id 配目标，判定命中 / 歧义 / 悬空，重复条目留痕。
 *
 * 〔口径〕匹配键是 noteId ↔ targetId；无效注号（[NoteMark.invalid]）整条跳过，不进结果；
 * 歧义时取章序最前、章内页序最前的一条先跳，其余候选全部留在 [ResolveResult.candidates]；
 * 悬空返占位结果，marker 原样保留。本层不做点击、不改入参。
 */
object Resolve {

    /** 注号身份键：同 id 同章同偏移同字形才算重复；录入序不同不算重复。 */
    private fun identity(mark: NoteMark): String =
        "${mark.noteId}|${mark.chapterIndex}|${mark.charOffset}|${mark.marker}"

    /** 章序最前 → 章内页序最前 → targetId 字典序兜底，保证同批输入取舍结果稳定可复现。 */
    private val ambiguousOrder = compareBy<Target>({ it.chapterIndex }, { it.pageIndex }, { it.targetId })

    /**
     * 逐条解析。
     *
     * @param marks 注号序列（含无效注号；无效者跳过）。
     * @param targets 目标序列；同一 targetId 可登记多条，多条即歧义留痕。
     */
    fun resolve(marks: List<NoteMark>, targets: List<Target>): List<ResolveResult> {
        val byId = targets.groupBy { it.targetId }
        val seen = HashSet<String>()
        val results = ArrayList<ResolveResult>(marks.size)

        for (mark in marks) {
            if (mark.invalid) continue
            val key = identity(mark)
            val duplicate = !seen.add(key)
            val candidates = byId[mark.noteId].orEmpty()

            val result = when {
                candidates.isEmpty() -> ResolveResult(
                    mark = mark,
                    status = ResolveStatus.MISSING,
                    target = null,
                    candidates = emptyList(),
                    duplicate = duplicate,
                )
                candidates.size == 1 -> ResolveResult(
                    mark = mark,
                    status = ResolveStatus.HIT,
                    target = candidates.first(),
                    candidates = candidates,
                    duplicate = duplicate,
                )
                else -> {
                    val picked = candidates.minWith(ambiguousOrder)
                    ResolveResult(
                        mark = mark,
                        status = ResolveStatus.AMBIGUOUS,
                        target = picked,
                        candidates = candidates,
                        duplicate = duplicate,
                    )
                }
            }
            results += result
        }
        return results
    }
}
