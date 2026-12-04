package io.legado.app.core.text.layout.mark

/**
 * 专名线 / 着重号种类：决定绘制层用直线、波浪线、双线还是点圈；本内核只携带种类，不画形。
 *
 * 为什么种类独立成枚举：同一段排版里人名、地名、书名、着重号可能并存；落位、避让、统计
 * 三层都要按种类分流，混进一个字符串标签会让串色与错标无法机检。
 */
enum class MarkKind {

    /** 人名直线：人名下的单直线。 */
    PERSON_LINE,

    /** 地名波浪：地名下的波浪线。 */
    PLACE_WAVE,

    /** 书名双线：书名下的平行双线；重叠裁决中优先级最高。 */
    BOOK_DOUBLE,

    /** 着重点：字旁实心点，点密度由 [MarkStyle.dotDensity] 注入。 */
    DOT,

    /** 圈点：字旁圆圈，圈径随字身度量。 */
    RING,
}

/**
 * 标记样式：线粗、离字身偏移、点密度全部由上层按主题字号注入；本层不持字体、不读资产。
 *
 * 〔为什么注入而不是内建〕字号、行距、主题换肤都在上层；内核只做几何裁决，换一套样式
 * 不需要改动本包，复用同一份区间即可重算。
 *
 * @property thickness 线粗 / 点径（格）；着重点与圈点取其点径。
 * @property offset 标记离字身附着边的距离（格）；横排为下沿下距，竖排为右沿右距。
 * @property dotDensity 点密度：着重点 / 圈点在字身上的排布疏密；线型种类置 1 即可。
 */
data class MarkStyle(
    val thickness: Float,
    val offset: Float,
    val dotDensity: Float,
)

/**
 * 一条专名线 / 着重号区间：半开 `[startOrdinal, endOrdinal)`，对应正文原文字位序。
 *
 * 〔区间口径〕含首不含尾：与排版字位的半开区间一致，命中判定不把相邻词的首字重复算进本词；
 * 空区间（`endOrdinal <= startOrdinal`）不产生任何落位，由切段与落位两层共同兜住。
 *
 * @property id 区间编号：回链原文、跨段配对、统计对账用，由调用方保证本批内唯一。
 * @property startOrdinal 首字字位序（含）。
 * @property endOrdinal 尾字之后的字位序（不含）。
 * @property kind 标记种类。
 * @property style 注入样式；缺省可走 [defaultStyle] 兜底，不静默丢标记。
 */
data class MarkSpan(
    val id: Int,
    val startOrdinal: Int,
    val endOrdinal: Int,
    val kind: MarkKind,
    val style: MarkStyle,
) {

    /** 空区间：起点不早于终点即视为空；负长度不进落位。 */
    val isEmpty: Boolean get() = endOrdinal <= startOrdinal

    /** 半开命中：ordinal 落在 `[startOrdinal, endOrdinal)` 内；尾字贴线不算本词。 */
    fun contains(ordinal: Int): Boolean = ordinal >= startOrdinal && ordinal < endOrdinal

    /** 区间覆盖字数；空区间记 0，供长度对账与统计使用。 */
    val length: Int get() = (endOrdinal - startOrdinal).coerceAtLeast(0)

    companion object {

        /** 兜底样式：细线、贴字身、密度 1；仅在调用方未注入样式时使用。 */
        val defaultStyle: MarkStyle = MarkStyle(thickness = 1f, offset = 0f, dotDensity = 1f)
    }
}
