package io.legado.app.core.a2.pathsafe2

/**
 * Windows 保留设备名表（辅助件，纯查表无 IO）。
 *
 * 为什么单列：保留名判定要被段清洗与测试两处复用，口径收在一处，避免散抄两份名单。
 * 比对按扩展名前的主名、大小写不敏感；`con.txt` 这类带扩展名的同样命中。
 */
object PathSafeReserved2 {

    /** 保留设备主名集合（大写存放，比对前统一转大写）。 */
    private val BASE_NAMES: Set<String> = buildSet {
        add("CON")
        add("PRN")
        add("AUX")
        add("NUL")
        for (i in 1..9) {
            add("COM$i")
            add("LPT$i")
        }
    }

    /** 段名是否命中保留设备名；空段不命中。 */
    fun isReserved(segment: String): Boolean {
        if (segment.isEmpty()) return false
        val base = segment.substringBefore('.').trim().uppercase()
        return base in BASE_NAMES
    }
}
