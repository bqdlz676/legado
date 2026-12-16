package io.legado.app.core.text.layout.metric

/**
 * 单字宽判定：内置极小字符档表，测量器可覆盖全宽/半宽档结果。
 *
 * 口径：宽度以字号为基准量纲——全宽 = fontSize，半宽 ≈ 0.5·fontSize，
 * 组合附加符记零宽、附着在前一基字上；代理对由调用方先解成码点，按整字取首码点，
 * 本层不再把代理对拆成两个 UTF-16 单元重复计宽。
 */
object CharWidth {

    /** 字符档：窄（零宽附加符/零宽符）、半宽（ASCII 比例窄字）、全宽（CJK/假名/全角标点）。 */
    enum class Kind { NARROW, HALF, FULL }

    /** 半宽实字相对字号的比例；西文为比例宽，这里取一个保守中位值，真实比例交测量器覆盖。 */
    const val HALF_RATIO: Float = 0.5f

    /** ASCII 空格比半宽实字更窄，留西文词内空隙。 */
    const val SPACE_RATIO: Float = 0.25f

    /** 组合附加符与零宽符：不占字位。 */
    fun isCombining(codePoint: Int): Boolean =
        codePoint in 0x0300..0x036F ||
            codePoint in 0x1AB0..0x1AFF ||
            codePoint in 0x20D0..0x20FF ||
            codePoint == 0x200C ||
            codePoint == 0x200D

    /** 判档；表外未知字保守落全宽，与兜底测量器口径一致，避免未知字被排得过窄。 */
    fun classify(codePoint: Int): Kind {
        if (isCombining(codePoint)) return Kind.NARROW
        return when {
            codePoint in 0x20..0x7E -> Kind.HALF
            codePoint == 0x3000 -> Kind.FULL
            isCjkOrKana(codePoint) -> Kind.FULL
            else -> Kind.FULL
        }
    }

    private fun isCjkOrKana(cp: Int): Boolean =
        cp in 0x3040..0x30FF || // 平假名、片假名
            cp in 0x3400..0x4DBF || // 扩展 A
            cp in 0x4E00..0x9FFF || // 基本表意
            cp in 0xF900..0xFAFF || // 兼容表意
            cp in 0xFF00..0xFFEF || // 全角形式
            cp in 0x20000..0x2A6DF  // 补充平面代理对

    /**
     * 表内基准宽；[measurer] 非兜底时用实测覆盖全宽/半宽档，窄档不覆盖（附加符仍零宽）。
     * 测量器返回负值视为异常，回退表口径。
     */
    fun widthOf(codePoint: Int, fontSize: Float, measurer: GlyphMeasurer? = null): Float {
        val kind = classify(codePoint)
        if (kind == Kind.NARROW) return 0f
        if (measurer != null && !measurer.isFallback) {
            val measured = measurer.widthOf(codePoint, fontSize)
            if (measured >= 0f) return measured
        }
        return when (kind) {
            Kind.FULL -> fontSize
            Kind.HALF -> if (codePoint == 0x20) fontSize * SPACE_RATIO else fontSize * HALF_RATIO
            Kind.NARROW -> 0f
        }
    }
}
