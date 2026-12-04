package io.legado.app.core.text.layout.splitpoint

import kotlin.math.abs

/**
 * 分卷切点计算：按章边界把整书切成若干份，切点不许落在章中间。
 *
 * 〔口径〕字数模式取累计字数最接近等分点的章边界；章数模式按章数均分；parts 大于
 * 实际章数压到章数，不出空份；全书字数 0 返空并标 [emptyBook]。本层只算切点与章区间，
 * 不写文件、不画版心。
 */
object Split {

    /**
     * 一份切分结果中的章区间。
     *
     * @property firstChapter 首章在有效章表中的下标（含）。
     * @property lastChapter 末章在有效章表中的下标（含）。
     * @property charCount 份内字数（空章计 0 权重）。
     */
    data class SplitPiece(
        val firstChapter: Int,
        val lastChapter: Int,
        val charCount: Int,
    )

    /**
     * 一趟切分回执。
     *
     * @property cuts 切点边界位置（该份末章下标 +1），严格递增且落在有效章边界上。
     * @property pieces 各份章区间与字数。
     * @property parts 实际份数。
     * @property cutCount 切点数 = parts − 1。
     * @property tooManyParts 申请份数大于实际章数，已压到章数。
     * @property emptyBook 全书字数为 0，返空。
     * @property invalid 入参章 / 目标存在非法回落。
     * @property assumed 目标由非法值假设回落。
     */
    data class SplitResult(
        val cuts: List<Int>,
        val pieces: List<SplitPiece>,
        val parts: Int,
        val cutCount: Int,
        val tooManyParts: Boolean,
        val emptyBook: Boolean,
        val invalid: Boolean,
        val assumed: Boolean,
    )

    /** 空书兜底回执：不产出份、不产出切点。 */
    private fun emptyResult(target: Target): SplitResult = SplitResult(
        cuts = emptyList(),
        pieces = emptyList(),
        parts = 0,
        cutCount = 0,
        tooManyParts = false,
        emptyBook = true,
        invalid = target.invalid,
        assumed = target.assumed,
    )

    /**
     * 算切点：先剔除序号非法章，再按模式选边界，最后落章区间。
     *
     * @param chapters 入参章表；序号 <0 的章跳过，空章保留但权重 0。
     * @param target 分卷目标；parts 越界压到章数，模式由 byChars 决定。
     */
    fun split(chapters: List<Chapter>, target: Target): SplitResult {
        val valid = chapters.filterNot { it.dropped }
        val totalChars = valid.sumOf { it.charCount }
        if (valid.isEmpty() || totalChars <= 0) {
            return emptyResult(target)
        }

        var tooManyParts = false
        val parts = if (target.parts > valid.size) {
            tooManyParts = true
            valid.size
        } else {
            target.parts
        }

        val cuts = if (target.byCharMode) {
            cutsByChars(valid, totalChars, parts)
        } else {
            cutsByChapters(valid.size, parts)
        }

        val pieces = assemble(valid, cuts)
        return SplitResult(
            cuts = cuts,
            pieces = pieces,
            parts = parts,
            cutCount = cuts.size,
            tooManyParts = tooManyParts,
            emptyBook = false,
            invalid = target.invalid || chapters.any { it.invalid },
            assumed = target.assumed,
        )
    }

    /**
     * 章数模式：按章数均分，第 k 份取 [k·n/parts, (k+1)·n/parts) 章。
     * 边界严格递增；压到章数后每份至少一章，不出空份。
     */
    private fun cutsByChapters(n: Int, parts: Int): List<Int> {
        if (parts <= 1 || n <= 1) return emptyList()
        val cuts = mutableListOf<Int>()
        var prev = 0
        for (k in 1 until parts) {
            if (prev >= n - 1) break
            val desired = k * n / parts
            val boundary = desired.coerceIn(prev + 1, n - 1)
            cuts.add(boundary)
            prev = boundary
        }
        return cuts
    }

    /**
     * 字数模式：等分点 = 全书字数 × k / parts，取累计字数最接近该点的章边界；
     * 平局取较早边界，避免前一份被多切；切点随上一卡点递增。
     */
    private fun cutsByChars(chapters: List<Chapter>, totalChars: Int, parts: Int): List<Int> {
        val n = chapters.size
        if (parts <= 1 || n <= 1) return emptyList()
        val cum = IntArray(n + 1)
        for (i in chapters.indices) {
            cum[i + 1] = cum[i] + chapters[i].charCount
        }

        val cuts = mutableListOf<Int>()
        var prev = 0
        for (k in 1 until parts) {
            if (prev >= n - 1) break
            val targetPoint = totalChars.toDouble() * k / parts
            var best = prev + 1
            var bestDist = Double.MAX_VALUE
            for (j in 1 until n) {
                if (j <= prev) continue
                val dist = abs(cum[j] - targetPoint)
                if (dist < bestDist) {
                    bestDist = dist
                    best = j
                }
            }
            val boundary = best.coerceIn(prev + 1, n - 1)
            cuts.add(boundary)
            prev = boundary
        }
        return cuts
    }

    /** 由切点落各份章区间；边界成对取 [start, end)，空章计入区间但字数 0。 */
    private fun assemble(chapters: List<Chapter>, cuts: List<Int>): List<SplitPiece> {
        val boundaries = listOf(0) + cuts + listOf(chapters.size)
        val pieces = mutableListOf<SplitPiece>()
        for (i in 0 until cuts.size + 1) {
            val start = boundaries[i]
            val end = boundaries[i + 1]
            var chars = 0
            for (j in start until end) {
                chars += chapters[j].charCount
            }
            pieces.add(SplitPiece(firstChapter = start, lastChapter = end - 1, charCount = chars))
        }
        return pieces
    }
}
