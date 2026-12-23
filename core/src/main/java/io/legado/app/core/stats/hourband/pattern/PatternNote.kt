package io.legado.app.core.stats.hourband.pattern

/**
 * 六档分布的一句话读法：取读数最高档，拼成「多在夜间阅读」这类短句。
 *
 * 恒非空：全零 / 空切片给兜底句「暂无阅读时段记录」，不吐空串。
 * 并列口径：切片按枚举序传入，最高档并列时保留靠前档（夜间先于清晨……）。
 */
object PatternNote {

    /** 由六档切片生成读法短句；入参为空或全零走兜底句。 */
    fun of(slices: List<PatternSplit.BandSlice>): String {
        val top = slices.maxByOrNull { it.seconds } ?: return "暂无阅读时段记录"
        if (top.seconds == 0L) return "暂无阅读时段记录"
        return "多在${top.band.label}阅读"
    }
}
