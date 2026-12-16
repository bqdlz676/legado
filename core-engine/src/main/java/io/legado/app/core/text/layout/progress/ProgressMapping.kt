package io.legado.app.core.text.layout.progress

import kotlin.math.roundToLong

/**
 * 行 ↔ 章 ↔ 比值双向定位：正向由全局行取进度点，反向由比值取回全局行；另出二分查章与按页跳转。
 *
 * 〔互逆口径〕正向 [ofLine] 把行钳到合法域后算章与章内行；反向 [toLine] 把比值钳到 [0,1]
 * 后按 `ratio * (total - 1)` 四舍五入取整。合法行往返偏差 ≤1 行（整数取整误差），
 * 比值往返偏差 ≤0.01。
 *
 * 〔页跳转口径〕[jumpByPage] 按「页序号 × 每页行数」反算页首行；每页行数由排版层注入，
 * 与实际版式一致时落点才准，版式漂移后须按新纸带重算（见报告二阶影响）。
 */
object ProgressMapping {

    /** 正向：全局行 → 进度点；行越界钳到首 / 末行；空书返零位进度点，不抛。 */
    fun ofLine(tape: BookTape, line: Int): ProgressPoint {
        if (tape.totalLines == 0) return ProgressPoint(0, 0, 0, 0.0)
        val clamped = line.coerceIn(0, tape.totalLines - 1)
        val chapter = chapterAt(tape, clamped) ?: 0
        val start = tape.startLine(chapter)
        return ProgressPoint.of(
            globalLine = clamped,
            chapterIndex = chapter,
            lineInChapter = clamped - start,
            totalLines = tape.totalLines,
        )
    }

    /** 反向：比值 → 全局行；比值越界钳 [0,1]，NaN 落回首行；空书 / 单行返 0。往返误差 ≤1 行。 */
    fun toLine(tape: BookTape, ratio: Double): Int {
        val total = tape.totalLines
        if (total <= 1) return 0
        if (ratio.isNaN()) return 0
        val clamped = ratio.coerceIn(0.0, 1.0)
        val line = (clamped * (total - 1)).roundToLong().toInt()
        return line.coerceIn(0, total - 1)
    }

    /**
     * 二分定位：落在 [startLine, endLine) 半开区间内的章序号；空书 / 行越界返 null。
     * 章末边界行（恰等于下一章首行）归下一章。
     */
    fun chapterAt(tape: BookTape, line: Int): Int? {
        val count = tape.chapterCount
        if (count == 0) return null
        if (line < 0 || line >= tape.totalLines) return null
        var lo = 0
        var hi = count - 1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            val start = tape.startLine(mid)
            val end = tape.endLine(mid)
            when {
                line < start -> hi = mid - 1
                line >= end -> lo = mid + 1
                else -> return mid
            }
        }
        return null
    }

    /**
     * 按页序号跳转：页首行 = pageOrdinal × linesPerPage；钳到合法范围。
     * [linesPerPage] ≤0 视为版式未注入，落回首行；空书返 0。乘法走 Long，防大页序 Int 溢出。
     */
    fun jumpByPage(tape: BookTape, pageOrdinal: Int, linesPerPage: Int): Int {
        val total = tape.totalLines
        if (total == 0 || linesPerPage <= 0) return 0
        val page = pageOrdinal.coerceAtLeast(0).toLong()
        val firstLine = page * linesPerPage.toLong()
        return firstLine.coerceIn(0, (total - 1).toLong()).toInt()
    }
}
