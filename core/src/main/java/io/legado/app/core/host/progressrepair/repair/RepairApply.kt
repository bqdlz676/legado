package io.legado.app.core.host.progressrepair.repair

import io.legado.app.core.host.progressrepair.detect.ProgressSnapshot

/**
 * 一次修复的产出：原记录不被改写，另产出一条新快照 + 变更说明。
 *
 * @property source 被对照的原记录引用；修复全程未修改该对象。
 * @property result 修复后新记录；保持不动时是原记录的等值副本。
 * @property option 实际落档的档位；折中自检未过时会回落为 [RepairOption.KEEP_OLD]。
 * @property changed true 表示产出位置与原记录不同；false 表示仅刷新时刻或保持不动。
 * @property changeNote 变更说明，非空。
 */
data class RepairedSnapshot(
    val source: ProgressSnapshot,
    val result: ProgressSnapshot,
    val option: RepairOption,
    val changed: Boolean,
    val changeNote: String,
)

/**
 * 修复应用器：按选定档位产出新快照。全程纯值拷贝，不回写、不改入参对象；
 * 折中结果先过 [RepairGuard] 自检，自检不过则退回旧记录，不把有效进度修成越界。
 */
object RepairApply {

    fun apply(
        previous: ProgressSnapshot?,
        current: ProgressSnapshot?,
        option: RepairOption,
        maxChapter: Int,
    ): RepairedSnapshot {
        when (option) {
            RepairOption.KEEP_OLD -> {
                val kept = previous ?: current
                    ?: return RepairedSnapshot(
                        source = emptySnapshot(),
                        result = emptySnapshot(),
                        option = RepairOption.KEEP_OLD,
                        changed = false,
                        changeNote = "两侧均无可用记录，保持空态待补录",
                    )
                return RepairedSnapshot(
                    source = kept,
                    result = kept.copy(),
                    option = RepairOption.KEEP_OLD,
                    changed = false,
                    changeNote = "保留原有进度，未按新记录回写",
                )
            }

            RepairOption.ADOPT_NEW -> {
                val adopted = current ?: previous
                    ?: return RepairedSnapshot(
                        source = emptySnapshot(),
                        result = emptySnapshot(),
                        option = RepairOption.KEEP_OLD,
                        changed = false,
                        changeNote = "两侧均无可用记录，保持空态待补录",
                    )
                val changed = previous == null || !previous.samePositionAs(adopted)
                val note = if (changed) {
                    "采用新进度：第 ${previous?.chapter ?: 0} 章下标 ${previous?.charOffset ?: 0} → " +
                        "第 ${adopted.chapter} 章下标 ${adopted.charOffset}"
                } else {
                    "新旧位置一致，仅刷新记录时刻"
                }
                return RepairedSnapshot(
                    source = previous ?: adopted,
                    result = adopted.copy(),
                    option = RepairOption.ADOPT_NEW,
                    changed = changed,
                    changeNote = note,
                )
            }

            RepairOption.MIDDLE -> {
                if (previous == null || current == null) {
                    // 缺一侧无法折中，回落保旧，不硬算中间值。
                    val kept = previous ?: current ?: emptySnapshot()
                    return RepairedSnapshot(
                        source = kept,
                        result = kept.copy(),
                        option = RepairOption.KEEP_OLD,
                        changed = false,
                        changeNote = "缺对照记录无法折中，保留原有进度",
                    )
                }
                // 整型除法向下取整；两值相等时折中即原值。
                val midChapter = (previous.chapter + current.chapter) / 2
                val midOffset = (previous.charOffset + current.charOffset) / 2
                val candidate = current.copy(chapter = midChapter, charOffset = midOffset)
                if (RepairGuard.isValid(candidate, maxChapter)) {
                    return RepairedSnapshot(
                        source = previous,
                        result = candidate,
                        option = RepairOption.MIDDLE,
                        changed = !previous.samePositionAs(candidate),
                        changeNote = "折中：章 ${previous.chapter}/${current.chapter} → $midChapter，" +
                            "下标 ${previous.charOffset}/${current.charOffset} → $midOffset",
                    )
                }
                // 自检未过：退回旧记录，绝不把有效进度修成越界或负章。
                return RepairedSnapshot(
                    source = previous,
                    result = previous.copy(),
                    option = RepairOption.KEEP_OLD,
                    changed = false,
                    changeNote = "折中结果未通过越界自检，保留旧进度",
                )
            }
        }
    }

    /** 空态兜底快照；仅用于两侧记录都缺失时占位，章 / 下标均为 0。 */
    private fun emptySnapshot() = ProgressSnapshot(
        bookId = "",
        chapter = 0,
        charOffset = 0,
        updatedAtMs = 0L,
        totalChapters = -1,
    )
}
