package io.legado.app.core.host.jamblowblank

// 统计件：当前兜底归类、是否用过修复、被修复的参数件数，加上累计处置次数；明细留在报告里
data class JamblowblankStats(
    val valid: Boolean,
    val kindLabel: String,
    val fallbackUsed: Boolean,
    val repairedFieldCount: Int,
    val entryCount: Int,
    val note: String,
    val inspectCount: Int,
    val fallbackCount: Int,
    val normalCount: Int,
) {

    fun snapshot(): JamblowblankStats = this

    companion object {
        // 空态：valid=false，计数归零；上层取统计件不会拿到 null
        val Empty = JamblowblankStats(
            valid = false,
            kindLabel = BlankKind.EMPTY_FAN.label,
            fallbackUsed = true,
            repairedFieldCount = 0,
            entryCount = 0,
            note = "",
            inspectCount = 0,
            fallbackCount = 0,
            normalCount = 0,
        )
    }
}

// 报告转统计：累计计数由宿主带入；valid 只认 OK 码，归类标签取当前报告的类别
internal fun BlankReport.toStats(
    inspectCount: Int,
    fallbackCount: Int,
    normalCount: Int,
    repairedFieldCount: Int,
): JamblowblankStats = JamblowblankStats(
    valid = valid,
    kindLabel = kind.label,
    fallbackUsed = fallbackUsed,
    repairedFieldCount = repairedFieldCount,
    entryCount = entries.size,
    note = note,
    inspectCount = inspectCount,
    fallbackCount = fallbackCount,
    normalCount = normalCount,
)
