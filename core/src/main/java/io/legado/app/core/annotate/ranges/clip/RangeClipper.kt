package io.legado.app.core.annotate.ranges.clip

/**
 * 高亮叠压裁切纯规则内核（纯 JVM）：新加高亮裁掉旧高亮的重叠段。
 *
 * 为什么归 core：同一章内新批注压住旧批注时，展示 / 存储口径要把旧段的重叠部分减掉，
 * 剩余部分仍挂原注 id；这是给定两组区间后的差集计算，不碰视图、不读时钟、不持有状态。
 *
 * 〔口径冻结〕
 * - 半开 [start,end)；跨章段互不相交，绝不跨章求差。
 * - 旧段 - 新段并集：一条旧高亮可被裁成左右两片；两片都非零长才输出。
 * - 旧段被完整覆盖：整段进 [ClipResult.covered] 留痕，不静默丢。
 * - 新段逆序先交换归一；归一后零长者忽略并计数。旧段零长不参与裁切。
 * - 输出确定性：按章序、起点、终点、noteId 升序；同输入两次调用逐字一致。
 */
object RangeClipper {

    /**
     * 裁切入口：新段按章归并出遮罩并集 → 逐条旧段求差集 → 存活片 / 全盖留痕分流。
     *
     * @param old 旧高亮段清单（身份挂在 noteId 上）
     * @param fresh 新高亮段清单（作为叠压遮罩）
     */
    fun clip(old: List<ClipSegment>, fresh: List<ClipSegment>): ClipResult {
        // 新高亮归一：逆序交换；零长忽略计数。脏章序新段不参与叠压。
        val freshByChapter = mutableMapOf<Int, MutableList<ClipSegment>>()
        var freshZero = 0
        for (raw in fresh) {
            if (raw.chapterIndex < 0) continue
            var start = raw.start
            var end = raw.end
            if (start > end) {
                val swap = start
                start = end
                end = swap
            }
            if (end <= start) {
                freshZero++
                continue
            }
            freshByChapter.getOrPut(raw.chapterIndex) { mutableListOf() } +=
                ClipSegment(raw.chapterIndex, start, end, raw.noteId)
        }
        val freshUnion = freshByChapter.mapValues { (_, segs) -> union(segs) }

        val survivors = mutableListOf<ClipSegment>()
        val covered = mutableListOf<ClipSegment>()
        val traces = mutableListOf<ClipTrace>()
        var split = 0

        for (raw in old) {
            if (raw.chapterIndex < 0) continue
            var start = raw.start
            var end = raw.end
            if (start > end) {
                val swap = start
                start = end
                end = swap
            }
            // 旧段零长：不覆盖任何字，直接跳过，不进存活也不进全盖留痕。
            if (end <= start) continue

            val masks = freshUnion[raw.chapterIndex].orEmpty()
            val remain = subtract(ClipSegment(raw.chapterIndex, start, end, raw.noteId), masks)
            when {
                remain.isEmpty() -> {
                    covered += ClipSegment(raw.chapterIndex, start, end, raw.noteId)
                    traces += ClipTrace(
                        raw.chapterIndex, start, end, raw.noteId,
                        "整段被新高亮覆盖，留痕备查",
                    )
                }
                remain.size > 1 -> {
                    split += 1
                    survivors += remain
                }
                else -> survivors += remain
            }
        }

        val survivorList = survivors.sortedWith(
            compareBy({ it.chapterIndex }, { it.start }, { it.end }, { it.noteId }),
        )
        val coveredList = covered.sortedWith(
            compareBy({ it.chapterIndex }, { it.start }, { it.end }, { it.noteId }),
        )
        val report = ClipReport(
            inputOldCount = old.size,
            inputFreshCount = fresh.size,
            survivorCount = survivorList.size,
            coveredCount = coveredList.size,
            splitCount = split,
            freshZeroIgnored = freshZero,
            traces = traces,
        )
        return ClipResult(survivorList, coveredList, report)
    }

    /**
     * 同章新段并集：排序后贪心合并相接 / 重叠段；并集段不带 id，仅作减法遮罩。
     * 为什么先并集：多条新段互相叠压时，逐条相减会重复裂片；并集后遮罩边界唯一，差集稳定。
     */
    private fun union(segs: List<ClipSegment>): List<ClipSegment> {
        val sorted = segs.sortedWith(compareBy({ it.start }, { it.end }))
        val out = mutableListOf<ClipSegment>()
        var cursor: ClipSegment? = null
        for (seg in sorted) {
            val cur = cursor
            if (cur == null) {
                cursor = seg
                continue
            }
            if (seg.start <= cur.end) {
                cursor = ClipSegment(cur.chapterIndex, cur.start, maxOf(cur.end, seg.end), "")
            } else {
                out += cur
                cursor = seg
            }
        }
        cursor?.let { out += it }
        return out
    }

    /**
     * 单段减并集：按遮罩起点顺序切，返回非零长残余片；全被覆盖返回空表。
     * 左残片 [cursorStart, mask.start)、右残片 [mask.end, seg.end) 分别收口，边界不重不漏。
     */
    private fun subtract(seg: ClipSegment, masks: List<ClipSegment>): List<ClipSegment> {
        var cursorStart = seg.start
        val out = mutableListOf<ClipSegment>()
        for (mask in masks) {
            if (mask.end <= cursorStart) continue
            if (mask.start >= seg.end) break
            if (mask.start > cursorStart) {
                out += ClipSegment(
                    seg.chapterIndex, cursorStart, minOf(mask.start, seg.end), seg.noteId,
                )
            }
            cursorStart = maxOf(cursorStart, mask.end)
            if (cursorStart >= seg.end) break
        }
        if (cursorStart < seg.end) {
            out += ClipSegment(seg.chapterIndex, cursorStart, seg.end, seg.noteId)
        }
        return out.filter { it.end > it.start }
    }
}
