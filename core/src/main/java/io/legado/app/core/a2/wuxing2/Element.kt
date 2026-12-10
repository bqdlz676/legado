package io.legado.app.core.a2.wuxing2

/**
 * 五行条目；UNKNOWN 是查表失败的兜底位，不参与生克推演。
 *
 * @param label 传统名（木火土金水）
 * @param r/g/b 对应基准色经验值：木青、火赤、土黄、金白、水黑，可回调
 */
enum class Element(val label: String, val r: Int, val g: Int, val b: Int) {
    MU("木", 64, 158, 96),
    HUO("火", 196, 52, 44),
    TU("土", 190, 150, 70),
    JIN("金", 232, 232, 228),
    SHUI("水", 40, 44, 56),
    UNKNOWN("未知", 128, 128, 128),
    ;

    /**
     * 五行查表与生克关系。
     *
     * 为什么生克边用两张邻接表而不是一串索引：相生、相克是两套不同方向的环，混在
     * 一个序表里靠偏移推算，换一种排法就得重推偏移；邻接表把「谁生谁、谁克谁」写成
     * 显式事实，校验与回调都只动表，判定函数不动。
     */
    companion object {

        /** 相生邻接：木生火、火生土、土生金、金生水、水生木。 */
        private val GENERATES: Map<Element, Element> = mapOf(
            Element.MU to Element.HUO,
            Element.HUO to Element.TU,
            Element.TU to Element.JIN,
            Element.JIN to Element.SHUI,
            Element.SHUI to Element.MU,
        )

        /** 相克邻接：木克土、土克水、水克火、火克金、金克木。 */
        private val OVERCOMES: Map<Element, Element> = mapOf(
            Element.MU to Element.TU,
            Element.TU to Element.SHUI,
            Element.SHUI to Element.HUO,
            Element.HUO to Element.JIN,
            Element.JIN to Element.MU,
        )

        /** 按传统名查表；空白或未收录返 [Element.UNKNOWN]。 */
        fun byLabel(label: String): Element {
            val key = label.trim()
            return values().firstOrNull { it.label == key } ?: Element.UNKNOWN
        }

        /** 取五行基准色；UNKNOWN 走中性灰支路。 */
        fun colorOf(element: Element): ElementColor {
            val argb = (0xFF shl 24) or (element.r shl 16) or (element.g shl 8) or element.b
            return ElementColor(element = element, argb = argb, unknown = element == Element.UNKNOWN)
        }

        /**
         * 判定 a 对 b 的生克方向。
         * 任一方未知时判 invalid；方向只在两已知五行之间给 SAME/GENERATES/OVERCOMES/NONE。
         */
        fun relation(a: Element, b: Element): RelationResult {
            if (a == Element.UNKNOWN || b == Element.UNKNOWN) {
                return RelationResult(RelationKind.NONE, invalid = true)
            }
            val kind = when {
                a == b -> RelationKind.SAME
                GENERATES[a] == b -> RelationKind.GENERATES
                OVERCOMES[a] == b -> RelationKind.OVERCOMES
                else -> RelationKind.NONE
            }
            return RelationResult(kind, invalid = false)
        }
    }
}

/** 生克方向判定结果。 */
enum class RelationKind {
    /** 同类。 */
    SAME,

    /** a 生 b（相生序相邻）。 */
    GENERATES,

    /** a 克 b（相克序相邻）。 */
    OVERCOMES,

    /** 既非同体也不相邻生克。 */
    NONE,
}

/**
 * 五行配色结果。
 *
 * @param element 解析后的五行；UNKNOWN 时为兜底位
 * @param argb 基准色 ARGB
 * @param unknown true＝入参五行未收录，走兜底中性灰
 */
data class ElementColor(
    val element: Element,
    val argb: Int,
    val unknown: Boolean,
)

/**
 * 生克关系判定结果。
 *
 * @param kind 方向类别；invalid 时为 [RelationKind.NONE]
 * @param invalid 任一方为 UNKNOWN，生克方向非法，不参与推演
 */
data class RelationResult(
    val kind: RelationKind,
    val invalid: Boolean,
)
