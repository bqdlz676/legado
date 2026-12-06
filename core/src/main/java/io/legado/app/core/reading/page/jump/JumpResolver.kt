package io.legado.app.core.reading.page.jump

import io.legado.app.core.reading.page.pos.AnchorRepair
import io.legado.app.core.reading.page.pos.ReadAnchor

/**
 * 跳转目标解析：越界一律夹取；空目录回落 `(0,0)`，不抛异常。
 *
 * 〔解析口径〕
 * - 章号越界：负 → 0，超末章 → 末章。
 * - 章末：页号取本章末页；本章无页数记 0。
 * - 百分比：按章数均摊落章，页记本章首页；percent 夹 `[0,100]`。
 * - 书签锚：走 [AnchorRepair] 按当前章表修复后落位，带出修复后锚点。
 *
 * @param chapterCount 当前目录章数；`≤0` 视为空目录。
 * @param chapterLengths 各章字符长度，供书签锚夹章尾。
 * @param pageCounts 各章页数，供章末 / 书签锚夹末页。
 */
object JumpResolver {

    data class Resolved(
        val chapterIndex: Int,
        val pageIndex: Int,
        val anchor: ReadAnchor?,
    )

    fun resolve(
        target: JumpTarget,
        chapterCount: Int,
        chapterLengths: List<Int>,
        pageCounts: List<Int>,
    ): Resolved {
        if (chapterCount <= 0) return Resolved(0, 0, null)

        fun clampChapter(ch: Int): Int = ch.coerceIn(0, chapterCount - 1)

        return when (target) {
            is JumpTarget.ChapterStart -> {
                val ch = clampChapter(target.chapterIndex)
                Resolved(ch, 0, null)
            }

            is JumpTarget.ChapterEnd -> {
                val ch = clampChapter(target.chapterIndex)
                val pages = pageCounts.getOrNull(ch)?.coerceAtLeast(0) ?: 0
                val lastPage = if (pages == 0) 0 else pages - 1
                Resolved(ch, lastPage, null)
            }

            is JumpTarget.ByPercent -> {
                val p = target.percent.coerceIn(0, 100)
                val ch = if (chapterCount == 1) 0 else p * (chapterCount - 1) / 100
                Resolved(clampChapter(ch), 0, null)
            }

            is JumpTarget.Bookmark -> {
                val repaired = AnchorRepair
                    .repair(target.anchor, chapterCount, chapterLengths, pageCounts)
                    .anchor
                Resolved(repaired.chapterIndex, repaired.pageIndex, repaired)
            }
        }
    }
}
