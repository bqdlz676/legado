package io.legado.app.core.a2.rot2

/**
 * 行轮转内核（纯算：只吃 String 与标量，无 IO / 流 / 线程 / 可变全局）。
 *
 * 口径：按 '\n' 切行，逐行按位移左 / 右回绕；空行原样保留；
 * 位移按行长度取模，负数先归一到非负；取模前位移与归一后不一致标 CLAMPED。
 */
object RowRotate2 {

    /** 逐行轮转；空输入标 ASSUMED。 */
    fun rotate(text: String, shift: Int, direction: RotDir2): RowRotate2Result {
        if (text.isEmpty()) return RowRotate2Result("", RotMark2.ASSUMED)
        val lines = text.split("\n")
        val out = ArrayList<String>(lines.size)
        var clamped = false
        for (line in lines) {
            if (line.isEmpty()) {
                out.add(line)
                continue
            }
            val n = line.length
            var s = shift % n
            if (s < 0) s += n
            if (shift != s) clamped = true
            out.add(
                when (direction) {
                    RotDir2.LEFT -> if (s == 0) line else line.substring(s) + line.substring(0, s)
                    RotDir2.RIGHT -> if (s == 0) line else line.substring(n - s) + line.substring(0, n - s)
                }
            )
        }
        val mark = if (clamped) RotMark2.CLAMPED else RotMark2.PLAIN
        return RowRotate2Result(out.joinToString("\n"), mark)
    }
}
