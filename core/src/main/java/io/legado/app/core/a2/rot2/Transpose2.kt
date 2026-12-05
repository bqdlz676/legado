package io.legado.app.core.a2.rot2

/**
 * 列转置内核（纯算：只吃 String 与标量，无 IO / 流 / 线程 / 可变全局）。
 *
 * 口径：文本按 row-major 填入 [cols] 列网格，再按列读出；逆变换按列写入、按行读出。
 * 非整除长度的尾格不补占位符，逆变换按 ceil(len/cols) 行同形还原，保证可回环。
 */
object Transpose2 {

    /** 正向列转置：行写列读。列数大于文本长度时钳制为文本长度并标 CLAMPED。 */
    fun forward(text: String, cols: Int): Transpose2Result {
        if (text.isEmpty()) return Transpose2Result("", RotMark2.ASSUMED)
        if (cols <= 0) return Transpose2Result("", RotMark2.INVALID)
        val c = cols.coerceAtMost(text.length)
        val clamped = c != cols
        val rows = rowsOf(text.length, c)
        val out = StringBuilder(text.length)
        for (col in 0 until c) {
            for (row in 0 until rows) {
                val idx = row * c + col
                if (idx < text.length) out.append(text[idx])
            }
        }
        val mark = if (clamped) RotMark2.CLAMPED else RotMark2.PLAIN
        return Transpose2Result(out.toString(), mark)
    }

    /** 逆向列转置：列写行读，还原 [forward] 的输出。 */
    fun inverse(text: String, cols: Int): Transpose2Result {
        if (text.isEmpty()) return Transpose2Result("", RotMark2.ASSUMED)
        if (cols <= 0) return Transpose2Result("", RotMark2.INVALID)
        val c = cols.coerceAtMost(text.length)
        val clamped = c != cols
        val rows = rowsOf(text.length, c)
        val grid = Array(rows) { CharArray(c) }
        var k = 0
        for (col in 0 until c) {
            for (row in 0 until rows) {
                if (row * c + col < text.length) grid[row][col] = text[k++]
            }
        }
        val out = StringBuilder(text.length)
        for (row in 0 until rows) {
            for (col in 0 until c) {
                if (row * c + col < text.length) out.append(grid[row][col])
            }
        }
        val mark = if (clamped) RotMark2.CLAMPED else RotMark2.PLAIN
        return Transpose2Result(out.toString(), mark)
    }

    /** 可逆性自校验：正向后逆向，回执 [Roundtrip2Report.ok] 为 true 表示还原原文。 */
    fun roundtrip(text: String, cols: Int): Roundtrip2Report {
        val f = forward(text, cols)
        if (f.mark == RotMark2.INVALID || f.mark == RotMark2.ASSUMED) {
            return Roundtrip2Report(ok = false, mark = f.mark)
        }
        val b = inverse(f.text, cols)
        return Roundtrip2Report(ok = b.text == text, mark = b.mark)
    }

    /** 行数口径：n 个字符、c 列时的网格行数，向上取整。 */
    private fun rowsOf(n: Int, c: Int): Int = (n + c - 1) / c
}
