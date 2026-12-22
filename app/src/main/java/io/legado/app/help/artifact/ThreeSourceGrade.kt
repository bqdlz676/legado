package io.legado.app.help.artifact

/**
 * KNOW-EXIST-01 · 名物 / 典故三源交叉打分收口（纯 JVM）。
 *
 * 规格 §6.1：既有 schema 与三源交叉打分，坏数据按三源打分降级。人物 / 地名已有各自
 * 置信枚举；名物种子表与典故表此前只挂出处串、未见逐表 high/medium/low 闭环，本件按
 * 同一把尺子收口：3 源一致 high，2 源 medium，≤1 源 low。
 *
 * 出处串口径：多条出处以「；」或「;」分隔，去空去重后计源数；空串按 0 源落 low。
 */
object ThreeSourceGrade {

    /** 计源数：分隔符切分、去空白、去重。 */
    fun sourceCount(source: String?): Int {
        if (source.isNullOrBlank()) return 0
        return source.split('；', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .size
    }

    /**
     * 三源打分：≥3 → high；2 → medium；≤1 → low。
     * 返回 wire 串（high / medium / low），与人物 [io.legado.app.help.person.ConfidenceTier]、
     * 地名 [io.legado.app.help.place.PlaceConfidence] 口径一致。
     */
    fun grade(source: String?): String = when (sourceCount(source)) {
        0, 1 -> "low"
        2 -> "medium"
        else -> "high"
    }

    /** 是否允许进默认命中：low 不进默认，high / medium 可进（与地名口径一致）。 */
    fun canDefault(source: String?): Boolean = grade(source) != "low"
}
