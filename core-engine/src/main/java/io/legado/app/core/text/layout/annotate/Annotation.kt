package io.legado.app.core.text.layout.annotate

/**
 * 排版取向：横排从左向右、竖排从上向下；划线附着边随取向翻转。
 */
enum class Orientation {

    /** 横排：主走向 x，附着边取字底。 */
    HORIZONTAL,

    /** 竖排：主走向 y，附着边取字左。 */
    VERTICAL,
}

/**
 * 批注种类：决定附着形态，并自带「是否需要带线厚」的标记。
 *
 * 〔厚度口径〕[carriesThickness] 为真表示该形态是描边线条（直线 / 双线 / 波浪），
 * 线粗由上层按主题字号注入；高亮色带取行高折成带厚、便签取角标块，都不走写字线厚，
 * 故标 false。为什么标记挂在枚举上：落位、避让、统计三层都要按种类分流，
 * 串色与错标若混进一个字符串标签就无法机检。
 */
enum class AnnotateStyle(val carriesThickness: Boolean) {

    /** 字底单直线。 */
    UNDERLINE(carriesThickness = true),

    /** 字底平行双线；双股间距归渲染层，本内核只记种类。 */
    DOUBLE_LINE(carriesThickness = true),

    /** 字底波浪折线；周期与振幅由几何件注入。 */
    WAVE(carriesThickness = true),

    /** 半透明高亮色带；带厚随行高，不沿写字线厚走。 */
    HIGHLIGHT(carriesThickness = false),

    /** 边注便签；主体是页边角标块，不带描边线厚。 */
    NOTE_STICKY(carriesThickness = false),
}

/**
 * 批注颜色值对象：打包 ARGB，不直传裸 Int，避免 0x 色值与透明色在记账时混淆。
 *
 * @property argb 32 位 ARGB，字节序同平台色值约定，本层不做 premultiplied 换算。
 */
data class AnnotateColor(val argb: Int) {

    val alpha: Int get() = (argb ushr 24) and 0xFF

    val red: Int get() = (argb ushr 16) and 0xFF

    val green: Int get() = (argb ushr 8) and 0xFF

    val blue: Int get() = argb and 0xFF

    /** 是否不透明；透明色在叠标裁决里必须让底层透出来。 */
    val isOpaque: Boolean get() = alpha == 0xFF

    companion object {

        /** 由四通道合成；各通道越界先钳到 0..255，坏输入不顶翻几何层。 */
        fun argb(a: Int, r: Int, g: Int, b: Int): AnnotateColor {
            val ch = { v: Int -> v.coerceIn(0, 0xFF) }
            val packed = (ch(a) shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
            return AnnotateColor(packed)
        }
    }
}

/**
 * 读者批注：半开区间 `[startOrdinal, endOrdinal)`，与 Kotlin `until` 同口径。
 *
 * 〔起止口径〕触点先后不保证先左后右（反向拖选、竖排回拖都可能颠倒），
 * 存储保留原始起止，落位一律以归一化后的 [lo] / [hi] 为准。
 *
 * @property startOrdinal 起始字序号（含）。
 * @property endOrdinal 结束字序号（不含）。
 * @property style 批注种类；是否带线厚见 [AnnotateStyle.carriesThickness]。
 * @property color 批注颜色值对象。
 * @property noteId 边注 / 便签引用；纯划线批注可为 null。
 */
data class Annotation(
    val startOrdinal: Int,
    val endOrdinal: Int,
    val style: AnnotateStyle,
    val color: AnnotateColor,
    val noteId: String? = null,
) {

    /** 归一化后较小端（含）。 */
    val lo: Int get() = minOf(startOrdinal, endOrdinal)

    /** 归一化后较大端（不含）。 */
    val hi: Int get() = maxOf(startOrdinal, endOrdinal)

    /** 空批注：两端序号相等，半开区间不含任何字，几何层不产出划线 / 色带 / 引出线。 */
    val isEmpty: Boolean get() = lo == hi
}

/** 二维点：纯几何不可变，坐标单位继承上层排版系。 */
data class PointF(val x: Float, val y: Float)

/**
 * 批注覆盖的字符 / 行带矩形：左、上、右、下，坐标 x 向右、y 向下。
 */
data class AnnotateRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {

    val centerX: Float get() = (left + right) / 2f

    val centerY: Float get() = (top + bottom) / 2f

    val width: Float get() = right - left

    val height: Float get() = bottom - top

    /** 退化矩形：宽或高非正，不构成可覆盖的字身。 */
    val isEmpty: Boolean get() = right <= left || bottom <= top

    /** 与另一矩形是否相交；半开边界相接不算重叠，避免贴边误标 stacked。 */
    fun intersects(other: AnnotateRect): Boolean =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom
}

/**
 * 页面边界：坐标出页时钳回版心，并回传是否被钳过（clamped）。
 *
 * 为什么几何层自带钳制：批注线 / 色带 / 引出线一旦画出页边，读者会以为内容被裁掉；
 * 钳制后坐标仍在版心内，越界事实用 [clamped] 标记交给回执，不静默丢边距。
 */
data class PageBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {

    fun clampX(x: Float): Float = x.coerceIn(left, right)

    fun clampY(y: Float): Float = y.coerceIn(top, bottom)

    /** 矩形是否整体落在版心内；任一顶点出页即 false。 */
    fun contains(rect: AnnotateRect): Boolean =
        rect.left >= left && rect.right <= right && rect.top >= top && rect.bottom <= bottom
}
